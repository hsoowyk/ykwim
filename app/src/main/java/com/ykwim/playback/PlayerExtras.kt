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

/** What the decoder is getting: codec, bitrate, sample rate (the quality badge). */
data class AudioInfo(val codec: String, val kbps: Int, val sampleRate: Int, val channels: Int) {
    val badge get() = when {
        codec == "FLAC" || codec == "ALAC" -> if (sampleRate > 48000) "Hi-Res" else "Lossless"
        kbps >= 160 || (codec == "Opus" && kbps >= 128) -> "HQ"
        else -> null
    }
    val detail get() = listOfNotNull(codec, kbps.takeIf { it > 0 }?.let { "$it kbps" }, sampleRate.takeIf { it > 0 }?.let { "%.1f kHz".format(it / 1000f).replace(".0 ", " ") }, if (channels == 1) "mono" else null).joinToString(" · ")
}

object NowFormat { val info = MutableStateFlow<AudioInfo?>(null) }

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
