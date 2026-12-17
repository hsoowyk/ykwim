package com.ykwim.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pass-through audio processor that measures bass and treble energy of what is playing.
 * Two one-pole filters per sample: a cheap, allocation-free alternative to an FFT.
 * The UI reads [bass] and [treble] (0..1, auto-gained) once per frame.
 */
@OptIn(UnstableApi::class)
object AudioLevels : BaseAudioProcessor() {
    @Volatile var bass = 0f; private set
    @Volatile var treble = 0f; private set
    /** Set by the UI clock: when nothing on screen reacts to the music, skip the analysis. */
    @Volatile var wanted = false

    private var channels = 2
    private var aLow = 0f
    private var aHigh = 0f
    private var low = 0f
    private var high = 0f
    private var bassPeak = 1e-3f
    private var treblePeak = 1e-3f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET
        channels = inputAudioFormat.channelCount
        val sr = inputAudioFormat.sampleRate.toFloat()
        aLow = 1f - exp(-2f * Math.PI.toFloat() * 150f / sr)
        aHigh = 1f - exp(-2f * Math.PI.toFloat() * 4000f / sr)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        if (!wanted) { out.put(inputBuffer); out.flip(); return }
        val shorts = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var bassSum = 0f
        var trebleSum = 0f
        var frames = 0
        val step = channels.coerceAtLeast(1)
        var i = 0
        val n = shorts.remaining()
        while (i + step - 1 < n) {
            var x = 0f
            for (c in 0 until step) x += shorts.get(i + c)
            x /= step * 32768f
            low += aLow * (x - low)
            high += aHigh * (x - high)
            val t = x - high
            bassSum += low * low
            trebleSum += t * t
            frames++
            i += step
        }
        if (frames > 0) {
            val b = sqrt(bassSum / frames)
            val t = sqrt(trebleSum / frames)
            bassPeak = max(b, bassPeak * 0.995f)
            treblePeak = max(t, treblePeak * 0.995f)
            bass = (b / bassPeak).coerceIn(0f, 1f)
            treble = (t / treblePeak).coerceIn(0f, 1f)
        }
        out.put(inputBuffer)
        out.flip()
    }

    override fun onReset() {
        low = 0f; high = 0f; bass = 0f; treble = 0f
    }
}
