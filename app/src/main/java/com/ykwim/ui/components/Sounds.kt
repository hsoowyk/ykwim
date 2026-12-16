package com.ykwim.ui.components

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.ykwim.data.Prefs
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Tiny UI sounds synthesized at startup: no audio files in the APK. */
object Sounds {
    private const val RATE = 44100
    private val tick by lazy { track(tone(1900f, 0.018f, 0.10f, decay = 260f)) }
    private val pop by lazy { track(tone(520f, 0.07f, 0.22f, decay = 55f, sweep = 1.8f)) }
    private val chime by lazy { track(tone(880f, 0.16f, 0.16f, decay = 22f) + tone(1320f, 0.18f, 0.12f, decay = 18f)) }

    fun tick() = play(tick)
    fun pop() = play(pop)
    fun chime() = play(chime)

    private fun play(t: AudioTrack?) {
        if (!Prefs.uiSounds.value || t == null) return
        runCatching { t.stop(); t.reloadStaticData(); t.play() }
    }

    /** Sine with an exponential decay and optional upward pitch sweep. */
    private fun tone(freq: Float, seconds: Float, gain: Float, decay: Float, sweep: Float = 1f): ShortArray {
        val n = (RATE * seconds).toInt()
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toFloat() / RATE
            val f = freq * (1f + (sweep - 1f) * (t / seconds))
            phase += 2 * PI * f / RATE
            val attack = (i / (RATE * 0.002f)).coerceAtMost(1f)
            (sin(phase) * gain * attack * exp(-decay * t) * 32767).toInt().toShort()
        }
    }

    private operator fun ShortArray.plus(o: ShortArray): ShortArray =
        ShortArray(maxOf(size, o.size)) { i -> ((getOrElse(i) { 0 }.toInt() + o.getOrElse(i) { 0 }.toInt()).coerceIn(-32767, 32767)).toShort() }

    private fun track(pcm: ShortArray): AudioTrack? = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build().apply { write(pcm, 0, pcm.size) }
    }.getOrNull()
}
