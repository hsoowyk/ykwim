package com.ykwim.playback

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ykwim.data.Http
import com.ykwim.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.util.Calendar

/** A-B loop: repeat part of a song. -1 = not set. Cleared when the song changes. */
object AbLoop {
    val a = MutableStateFlow(-1L)
    val b = MutableStateFlow(-1L)
    fun from(ms: Long) { a.value = ms; if (b.value in 0..ms) b.value = -1 }
    fun until(ms: Long) { if (a.value < 0) a.value = 0; if (ms > a.value) b.value = ms }
    fun clear() { a.value = -1; b.value = -1 }
    val on get() = a.value >= 0 && b.value > a.value
}

/** What the decoder is getting: codec, bitrate, sample rate, bit depth (the quality badge). */
data class AudioInfo(val codec: String, val kbps: Int, val sampleRate: Int, val channels: Int, val bits: Int = 0) {
    val lossless get() = codec in LOSSLESS
    val badge get() = when {
        lossless -> if (sampleRate > 48000 || bits > 16) "Hi-Res" else "Lossless"
        kbps >= 160 || (codec == "Opus" && kbps >= 128) -> "HQ"
        else -> null
    }
    val detail get() = listOfNotNull(
        codec,
        bits.takeIf { it > 0 && lossless }?.let { "$it-bit" },
        kbps.takeIf { it > 0 && !lossless }?.let { "$it kbps" },
        sampleRate.takeIf { it > 0 }?.let { "%.1f kHz".format(java.util.Locale.US, it / 1000f).replace(".0 ", " ") },
        when { channels == 1 -> "mono"; channels > 2 -> "$channels ch"; else -> null },
    ).joinToString(" · ")

    companion object {
        private val LOSSLESS = setOf("FLAC", "ALAC", "PCM", "WavPack", "APE")

        /** Names the codec from the format's MIME type and codecs string (never from settings). */
        fun codecName(f: androidx.media3.common.Format): String {
            val m = f.sampleMimeType.orEmpty().lowercase()
            val c = f.codecs.orEmpty().lowercase()
            val cm = f.containerMimeType.orEmpty().lowercase()
            return when {
                "flac" in m || c.startsWith("flac") -> "FLAC"
                "alac" in m || c.startsWith("alac") -> "ALAC"
                "opus" in m || c.startsWith("opus") -> "Opus"
                "vorbis" in m || c.startsWith("vorbis") -> "Vorbis"
                "eac3" in m || c.startsWith("ec-3") -> "E-AC-3"
                "ac3" in m || c.startsWith("ac-3") -> "AC-3"
                "ac4" in m -> "AC-4"
                c.startsWith("mp4a.40.5") || c.startsWith("mp4a.40.29") -> "HE-AAC"
                "mp4a" in m || "aac" in m || c.startsWith("mp4a") -> "AAC"
                m == "audio/mpeg" || c == "mp4a.40.34" || c == "mp3" -> "MP3"
                "mpeg-l2" in m -> "MP2"
                m == "audio/raw" || "wav" in cm -> "PCM"
                "wavpack" in m -> "WavPack"
                "ape" in m -> "APE"
                m.isNotEmpty() -> m.substringAfter('/').uppercase()
                else -> "?"
            }
        }

        private fun bitsOf(enc: Int): Int = when (enc) {
            androidx.media3.common.C.ENCODING_PCM_8BIT -> 8
            androidx.media3.common.C.ENCODING_PCM_16BIT, androidx.media3.common.C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
            androidx.media3.common.C.ENCODING_PCM_24BIT, androidx.media3.common.C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            androidx.media3.common.C.ENCODING_PCM_32BIT, androidx.media3.common.C.ENCODING_PCM_32BIT_BIG_ENDIAN,
            androidx.media3.common.C.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }

        fun of(f: androidx.media3.common.Format): AudioInfo {
            val br = listOf(f.averageBitrate, f.bitrate, f.peakBitrate).firstOrNull { it > 0 }?.div(1000) ?: 0
            return AudioInfo(codecName(f), br, f.sampleRate.coerceAtLeast(0), f.channelCount.coerceAtLeast(0), bitsOf(f.pcmEncoding))
        }
    }
}

object NowFormat {
    val info = MutableStateFlow<AudioInfo?>(null)

    /** The format of the audio track selected in [tracks], or null when there is none yet. */
    fun selected(tracks: androidx.media3.common.Tracks): AudioInfo? {
        for (g in tracks.groups) {
            if (g.type != androidx.media3.common.C.TRACK_TYPE_AUDIO || !g.isSelected) continue
            for (i in 0 until g.length) if (g.isTrackSelected(i)) return AudioInfo.of(g.getTrackFormat(i))
        }
        return null
    }

    /**
     * The decoder's format wins on what it knows; fields it leaves unset (a progressive file often
     * has no bitrate) keep the track's value, but only while both agree on the codec.
     */
    fun merge(track: AudioInfo?, decoder: AudioInfo): AudioInfo {
        if (track == null || track.codec != decoder.codec) return decoder
        return AudioInfo(
            decoder.codec,
            decoder.kbps.takeIf { it > 0 } ?: track.kbps,
            decoder.sampleRate.takeIf { it > 0 } ?: track.sampleRate,
            decoder.channels.takeIf { it > 0 } ?: track.channels,
            decoder.bits.takeIf { it > 0 } ?: track.bits,
        )
    }
}

/**
 * SponsorBlock: parts of YouTube videos without music (talking, intros, sponsors, "subscribe"
 * reminders), from the community database at sponsor.ajay.app.
 */
object SponsorBlock {
    val CATEGORIES = listOf(
        "music_offtopic" to "Non-music parts", "sponsor" to "Sponsors", "selfpromo" to "Self-promotion",
        "interaction" to "\"Subscribe\" reminders", "intro" to "Intros", "outro" to "Outros / credits",
    )
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun segments(id: String): List<LongRange> = withContext(Dispatchers.IO) {
        val cats = Prefs.sbCats.value.split(',').filter { it.isNotBlank() }
        if (cats.isEmpty() || id.startsWith("p:")) return@withContext emptyList()
        val q = URLEncoder.encode(cats.joinToString(",", "[", "]") { "\"$it\"" }, "UTF-8")
        runCatching {
            val req = okhttp3.Request.Builder().url("https://sponsor.ajay.app/api/skipSegments?videoID=$id&categories=$q").build()
            Http.client.newCall(req).execute().use { res ->
                if (res.code == 404 || !res.isSuccessful) return@use emptyList()
                json.parseToJsonElement(res.body.string()).jsonArray.mapNotNull { e ->
                    val seg = e.jsonObject["segment"]?.jsonArray ?: return@mapNotNull null
                    val s = (seg[0].jsonPrimitive.float * 1000).toLong(); val en = (seg[1].jsonPrimitive.float * 1000).toLong()
                    if (en - s >= 1000) s..en else null
                }
            }
        }.onFailure { com.ykwim.util.Log.d("sponsor", "No segments for $id: ${it.message}") }.getOrDefault(emptyList())
    }
}

/** Alarm: starts playing at a time, the volume rising over a minute. */
object Alarm {
    const val ACTION = "com.ykwim.ALARM"

    private fun intent(ctx: Context) = PendingIntent.getForegroundService(
        ctx, 7, Intent(ctx, PlaybackService::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun nextAt(minutes: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis() + 5_000) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    /** Sets (or with -1 cancels) the alarm, and re-arms after a reboot or after it rang. */
    fun set(ctx: Context, minutes: Int) {
        Prefs.alarmAt.set(minutes)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = intent(ctx)
        am.cancel(pi)
        if (minutes < 0) return
        val at = nextAt(minutes)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, pi), pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure { com.ykwim.util.Log.w("alarm", "Couldn't set alarm", it) }
        com.ykwim.util.Log.i("alarm", "Alarm at %02d:%02d".format(minutes / 60, minutes % 60))
    }

    fun rearm(ctx: Context) { Prefs.alarmAt.value.takeIf { it >= 0 }?.let { set(ctx, it) } }
}

/** Re-arms the alarm after a reboot. */
class BootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { Alarm.rearm(context) }
}
