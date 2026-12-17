package com.ykwim.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ykwim.data.Prefs
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Gentle loudness levelling: a slow automatic gain that nudges every track toward the same
 * perceived level (about -16 dBFS RMS), capped at +6 dB / -9 dB, with a soft limiter on top.
 */
@UnstableApi
object Normalizer : BaseAudioProcessor() {
    private const val TARGET = 0.158f   // -16 dBFS
    private const val MAX_GAIN = 2.0f   // +6 dB
    private const val MIN_GAIN = 0.355f // -9 dB
    private var gain = 1f
    private var meanSquare = TARGET * TARGET

    override fun onConfigure(input: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (input.encoding == C.ENCODING_PCM_16BIT) input else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val enabled = Prefs.normalize.value
        val src = inputBuffer.order(ByteOrder.nativeOrder())
        if (!enabled && gain > 0.999f && gain < 1.001f) {
            // Off and settled: straight copy, no per-sample math.
            out.put(src); out.flip(); return
        }
        // Gain is recomputed once per block of 256 samples; the smoothing per sample is cheap.
        var want = 1f
        var n = 0
        while (src.remaining() >= 2) {
            val s = src.short / 32768f
            // ~3 s window at 48 kHz stereo.
            meanSquare += (s * s - meanSquare) * 0.000007f
            if (n and 255 == 0) {
                val rms = sqrt(meanSquare).coerceAtLeast(1e-4f)
                want = if (enabled) (TARGET / rms).coerceIn(MIN_GAIN, MAX_GAIN) else 1f
            }
            n++
            gain += (want - gain) * 0.00002f
            var y = s * gain
            if (y > 0.9f) y = 0.9f + (y - 0.9f) / (1f + (y - 0.9f) * 10f)
            else if (y < -0.9f) y = -0.9f + (y + 0.9f) / (1f - (y + 0.9f) * 10f)
            out.putShort((y.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        }
        if (src.hasRemaining()) out.put(src)
        out.flip()
    }

    override fun onReset() { gain = 1f; meanSquare = TARGET * TARGET }
}
