package com.ykwim.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ykwim.data.Prefs
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Sound modes and effects, all in one pass over the PCM (meofishes' mpv filters, by hand):
 * pre-amp, karaoke (removes the centered voice, keeps the bass), 8D (the sound circles your
 * head), mono, balance, headphone crossfeed, a small Freeverb-style reverb and an ambient
 * bed of rain / wind / noise under the music. When nothing is on it is a plain copy.
 */
@UnstableApi
object Effects : BaseAudioProcessor() {
    /** Sound modes (Prefs.soundMode). Nightcore and slowed also change speed/pitch in the service. */
    val MODES = listOf("Normal", "Nightcore", "Slowed + reverb", "8D", "Karaoke")
    val AMBIENT = listOf("Off", "Rain", "Wind", "Waves", "White noise", "Brown noise")

    private var rate = 44100
    private var channels = 2
    private var t = 0L

    override fun onConfigure(input: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (input.encoding != C.ENCODING_PCM_16BIT || input.channelCount !in 1..2) return AudioProcessor.AudioFormat.NOT_SET
        rate = input.sampleRate; channels = input.channelCount
        buildReverb()
        return input
    }

    private fun active(): Boolean = Prefs.soundMode.value >= 2 || Prefs.reverb.value > 0f || Prefs.mono.value ||
        Prefs.balance.value != 0f || Prefs.crossfeed.value || Prefs.ambient.value > 0 || Prefs.preampDb.value != 0f

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val src = inputBuffer.order(ByteOrder.nativeOrder())
        if (!active()) { out.put(src); out.flip(); return }

        val mode = Prefs.soundMode.value
        val karaoke = mode == 4 && channels == 2
        val eightD = mode == 3 && channels == 2
        val wet = maxOf(Prefs.reverb.value, if (mode == 2) 0.35f else 0f).coerceIn(0f, 1f)
        val mono = Prefs.mono.value
        val bal = Prefs.balance.value.coerceIn(-1f, 1f)
        val gl = minOf(1f, 1f - bal); val gr = minOf(1f, 1f + bal)
        val cross = Prefs.crossfeed.value && channels == 2
        val amb = Prefs.ambient.value
        val ambVol = Prefs.ambientVol.value * 0.35f
        val pre = 10f.pow(Prefs.preampDb.value / 20f)
        val bassA = 1f - kotlin.math.exp(-2f * PI.toFloat() * 180f / rate)
        val crossA = 1f - kotlin.math.exp(-2f * PI.toFloat() * 700f / rate)
        val panStep = 2.0 * PI / (rate * 8.0) // one circle every 8 s

        while (src.remaining() >= 2 * channels) {
            var l = src.short / 32768f
            var r = if (channels == 2) src.short / 32768f else l
            l *= pre; r *= pre

            if (karaoke) {
                val mid = (l + r) * 0.5f
                bass += (mid - bass) * bassA          // keep the low end (kick, bass) that sits in the middle
                val side = (l - r) * 0.7f
                l = side + bass; r = -side + bass
            }
            if (cross) {
                lpL += (l - lpL) * crossA; lpR += (r - lpR) * crossA
                val nl = (l + lpR * 0.3f) / 1.3f; val nr = (r + lpL * 0.3f) / 1.3f
                l = nl; r = nr
            }
            if (wet > 0f) {
                val (wl, wr) = reverb(l, r)
                l = l * (1f - wet * 0.5f) + wl * wet; r = r * (1f - wet * 0.5f) + wr * wet
            }
            if (eightD) {
                phase += panStep; if (phase > 2 * PI) phase -= 2 * PI
                val p = sin(phase).toFloat()                    // -1 left … 1 right
                val a = (p + 1f) * (PI.toFloat() / 4f)
                val m = (l + r) * 0.5f
                val cl = l * 0.35f + m * 0.65f; val cr = r * 0.35f + m * 0.65f
                l = cl * cos(a) * 1.41f; r = cr * sin(a) * 1.41f
            }
            if (mono) { val m = (l + r) * 0.5f; l = m; r = m }
            if (amb > 0) { val n = ambient(amb) * ambVol; l += n; r += if (amb == 3) ambient2 * ambVol else n }
            l *= gl; r *= gr

            out.putShort(clip(l)); if (channels == 2) out.putShort(clip(r))
            t++
        }
        if (src.hasRemaining()) out.put(src)
        out.flip()
    }

    private fun clip(x: Float): Short {
        // Soft knee above 0.9 so boosts and effects never crackle.
        val y = when {
            x > 0.9f -> 0.9f + (x - 0.9f) / (1f + (x - 0.9f) * 10f)
            x < -0.9f -> -0.9f + (x + 0.9f) / (1f - (x + 0.9f) * 10f)
            else -> x
        }
        return (y.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
    }

    // ── state ──
    private var bass = 0f
    private var lpL = 0f; private var lpR = 0f
    private var phase = 0.0

    // ── Reverb: 4 combs + 2 allpasses per side (Freeverb tunings, scaled to the sample rate) ──
    private class Comb(n: Int) { val b = FloatArray(n); var i = 0; var store = 0f }
    private class AllPass(n: Int) { val b = FloatArray(n); var i = 0 }
    private var combsL = emptyArray<Comb>(); private var combsR = emptyArray<Comb>()
    private var apL = emptyArray<AllPass>(); private var apR = emptyArray<AllPass>()

    private fun buildReverb() {
        val k = rate / 44100f
        fun n(x: Int) = (x * k).toInt().coerceAtLeast(8)
        combsL = arrayOf(Comb(n(1116)), Comb(n(1188)), Comb(n(1277)), Comb(n(1356)))
        combsR = arrayOf(Comb(n(1139)), Comb(n(1211)), Comb(n(1300)), Comb(n(1379)))
        apL = arrayOf(AllPass(n(556)), AllPass(n(441)))
        apR = arrayOf(AllPass(n(579)), AllPass(n(464)))
    }

    private fun comb(c: Comb, x: Float): Float {
        val y = c.b[c.i]
        c.store = y * 0.8f + c.store * 0.2f            // damping
        c.b[c.i] = x + c.store * 0.84f                 // room size
        if (++c.i >= c.b.size) c.i = 0
        return y
    }

    private fun allpass(a: AllPass, x: Float): Float {
        val buf = a.b[a.i]
        val y = -x + buf
        a.b[a.i] = x + buf * 0.5f
        if (++a.i >= a.b.size) a.i = 0
        return y
    }

    private fun reverb(l: Float, r: Float): Pair<Float, Float> {
        if (combsL.isEmpty()) return 0f to 0f
        val inp = (l + r) * 0.015f
        var ol = 0f; var or = 0f
        for (c in combsL) ol += comb(c, inp)
        for (c in combsR) or += comb(c, inp)
        for (a in apL) ol = allpass(a, ol)
        for (a in apR) or = allpass(a, or)
        return ol * 3f to or * 3f
    }

    // ── Ambient bed, synthesized (no sound files in the APK) ──
    private var seed = 0x2545F491
    private fun white(): Float { seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5); return (seed and 0xFFFF) / 32768f - 1f }
    private var b0 = 0f; private var b1 = 0f; private var b2 = 0f
    private fun pink(): Float {
        val w = white()
        b0 = 0.99765f * b0 + w * 0.0990460f; b1 = 0.96300f * b1 + w * 0.2965164f; b2 = 0.57000f * b2 + w * 1.0526913f
        return (b0 + b1 + b2 + w * 0.1848f) * 0.18f
    }
    private var brown = 0f
    private fun brownNoise(): Float { brown = (brown + white() * 0.02f) * 0.998f; return brown * 3f }
    private var drop = 0f; private var gust = 0.5f; private var gustTarget = 0.5f; private var hp = 0f; private var hpPrev = 0f
    private var ambient2 = 0f

    private fun ambient(kind: Int): Float = when (kind) {
        1 -> { // rain: hissy pink noise + random drops
            if (white() > 0.9993f) drop = 0.6f + white() * 0.3f
            drop *= 0.996f
            val x = pink()
            val h = x - hpPrev + 0.95f * hp; hpPrev = x; hp = h   // high-pass for the hiss
            h * 0.8f + white() * drop * 0.5f
        }
        2 -> { // wind: brown noise with slow random gusts
            if ((t and 4095L) == 0L) gustTarget = 0.25f + (white() + 1f) * 0.4f
            gust += (gustTarget - gust) * 0.00005f
            brownNoise() * gust
        }
        3 -> { // waves: pink noise swelling every ~9 s, slightly different per ear
            val s = (sin(t * 2.0 * PI / (rate * 9.0)) * 0.5 + 0.5).toFloat()
            val v = pink() * (0.15f + s * s * 0.85f)
            ambient2 = pink() * (0.15f + s * 0.85f)
            v
        }
        4 -> white() * 0.25f
        else -> brownNoise()
    }

    override fun onReset() {
        bass = 0f; lpL = 0f; lpR = 0f
        combsL.forEach { it.b.fill(0f); it.store = 0f }; combsR.forEach { it.b.fill(0f); it.store = 0f }
        apL.forEach { it.b.fill(0f) }; apR.forEach { it.b.fill(0f) }
    }
}
