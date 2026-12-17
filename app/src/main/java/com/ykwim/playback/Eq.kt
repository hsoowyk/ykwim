package com.ykwim.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.ykwim.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Android's built-in equalizer + bass boost on the player's audio session.
 * Zero APK cost; the effect runs in the system audio mixer, not on our threads.
 */
object Eq {
    data class Band(val index: Short, val centerHz: Int, val min: Int, val max: Int)

    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private val _bands = MutableStateFlow<List<Band>>(emptyList())
    val bands: StateFlow<List<Band>> = _bands
    private val _presets = MutableStateFlow<List<String>>(emptyList())
    val presets: StateFlow<List<String>> = _presets
    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available

    fun attach(sessionId: Int) {
        release()
        if (sessionId == 0) return
        runCatching {
            val e = Equalizer(0, sessionId)
            eq = e
            val (lo, hi) = e.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
            _bands.value = (0 until e.numberOfBands).map { i -> Band(i.toShort(), e.getCenterFreq(i.toShort()) / 1000, lo, hi) }
            _presets.value = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
            _available.value = true
        }.onFailure { com.ykwim.util.Log.w("eq", "Equalizer unavailable", it); _available.value = false }
        runCatching { bass = BassBoost(0, sessionId) }.onFailure { com.ykwim.util.Log.w("eq", "Bass boost unavailable", it) }
        apply()
    }

    /** Current levels in millibels, one per band. */
    fun levels(): List<Int> {
        val saved = Prefs.eqBands.value.split(',').mapNotNull { it.trim().toIntOrNull() }
        return _bands.value.mapIndexed { i, _ -> saved.getOrElse(i) { 0 } }
    }

    fun setLevel(band: Int, mb: Int) {
        val l = levels().toMutableList()
        if (band !in l.indices) return
        l[band] = mb
        Prefs.eqPreset.set(-1)
        Prefs.eqBands.set(l.joinToString(","))
        apply()
    }

    fun usePreset(i: Int) {
        val e = eq ?: return
        runCatching {
            e.usePreset(i.toShort())
            Prefs.eqBands.set(_bands.value.joinToString(",") { e.getBandLevel(it.index).toString() })
            Prefs.eqPreset.set(i)
        }
        apply()
    }

    fun reset() { Prefs.eqPreset.set(-1); Prefs.eqBands.set(""); apply() }

    fun apply() {
        val on = Prefs.eqOn.value
        eq?.runCatching {
            enabled = on
            if (on) levels().forEachIndexed { i, mb -> setBandLevel(i.toShort(), mb.toShort()) }
        }
        bass?.runCatching {
            val strength = (Prefs.bassBoost.value * 1000).toInt().coerceIn(0, 1000)
            enabled = on && strength > 0
            if (strengthSupported && strength > 0) setStrength(strength.toShort())
        }
    }

    fun release() {
        runCatching { eq?.release() }; runCatching { bass?.release() }
        eq = null; bass = null
    }
}
