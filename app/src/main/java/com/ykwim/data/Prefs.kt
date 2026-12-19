package com.ykwim.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A single persisted setting exposed as a StateFlow. */
class Pref<T>(val key: String, val default: T) {
    internal val flow = MutableStateFlow(default)
    val state: StateFlow<T> get() = flow
    val value: T get() = flow.value
    fun set(v: T) { flow.value = v; Prefs.save(this, v) }
}

/** Everything the user can tune. SharedPreferences-backed, readable from UI and service alike. */
object Prefs {
    private lateinit var sp: SharedPreferences
    private val all = mutableListOf<Pref<*>>()

    /**
     * Declare a setting. Features keep their own settings next to their code
     * (`object QueuePrefs { val x = Prefs.pref("queue.x", 3) }`); keys must be unique app-wide.
     * A setting declared after [init] is loaded on the spot. Every setting goes into backups.
     */
    fun <T> pref(key: String, default: T): Pref<T> = Pref(key, default).also { p ->
        synchronized(all) { require(all.none { it.key == key }) { "duplicate setting key $key" }; all += p }
        if (::sp.isInitialized) load(p)
    }

    // Look
    val theme = pref("theme", 1)                 // 0 system, 1 dark (default: design v2 is dark), 2 light
    val accent = pref("accent", 0)               // index into Accents
    val spin = pref("spin", true)
    val spinSeconds = pref("spinSeconds", 14f)    // seconds per full turn of the disc
    val reactiveBg = pref("reactiveBg", true)
    val pureBlack = pref("pureBlack", false)
    val materialYou = pref("materialYou", false)  // wallpaper colors (Android 12+)
    val uiScale = pref("uiScale", 1f)             // 0.8 … 1.2: sizes and margins
    val startTab = pref("startTab", 0)            // stored as the old tab numbers: 0 Home, 1 Library, (2 Search → Home), 3 Explore
    val marquee = pref("marquee", true)           // long titles scroll by themselves
    val homeHidden = pref("homeHidden", "")       // comma-separated HomeShelf keys
    val squareCovers = pref("squareCovers", false) // song covers as rounded squares instead of discs
    val palette = pref("palette", 0)              // Palettes (0 = ykwim)
    val name = pref("name", "")                   // for the greeting
    val setupDone = pref("setupDone", false)      // first-run plugin setup answered
    val autoUpdatePlugins = pref("autoUpdatePlugins", true) // install plugin updates by themselves
    // Player
    val haptics = pref("haptics", true)
    val autoRadio = pref("autoRadio", true)
    val privateSession = pref("privateSession", false)
    val mood = pref("mood", 0.5f)                 // 0 comfort … 1 adventure (radio + mixes)
    val restoreQueue = pref("restoreQueue", true)
    val skipAware = pref("skipAware", true)
    val labelsHideSec = pref("labelsHideSec", 3f)
    // Audio
    val skipSilence = pref("skipSilence", false)
    val normalize = pref("normalize", true)
    val speed = pref("speed", 1f)
    val pitch = pref("pitch", 1f)
    val fadeSec = pref("fadeSec", 0f)
    val uiSounds = pref("uiSounds", true)
    val eqOn = pref("eqOn", false)
    val eqBands = pref("eqBands", "")             // millibels per band, comma separated
    val eqPreset = pref("eqPreset", -1)
    val bassBoost = pref("bassBoost", 0f)         // 0..1
    val discord = pref("discord", false)
    val soundMode = pref("soundMode", 0)          // Effects.MODES
    val reverb = pref("reverb", 0f)
    val mono = pref("mono", false)
    val balance = pref("balance", 0f)             // -1 left … 1 right
    val crossfeed = pref("crossfeed", false)
    val ambient = pref("ambient", 0)              // Effects.AMBIENT
    val ambientVol = pref("ambientVol", 0.4f)
    val preampDb = pref("preampDb", 0f)
    val pitchFollows = pref("pitchFollows", false) // record player: pitch = speed
    val fadePause = pref("fadePause", true)
    val sponsorBlock = pref("sponsorBlock", true)
    val sbCats = pref("sbCats", "music_offtopic,sponsor,selfpromo,interaction")
    val smartShuffle = pref("smartShuffle", true)
    val alarmAt = pref("alarmAt", -1)             // minutes after midnight, -1 off
    // Lyrics
    val lyricsSize = pref("lyricsSize", 30f)
    val lyricsStretch = pref("lyricsStretch", true)
    val translate = pref("translate", false)      // lyric translation under each line
    val translateTo = pref("translateTo", "")     // language code; "" = the phone's language
    val romanize = pref("romanize", 0)            // 0 off, 1 under the line, 2 instead
    val lyricsAlign = pref("lyricsAlign", 0)      // 0 left, 1 center
    val lyricsDots = pref("lyricsDots", true)     // breathing dots in instrumental gaps
    // Storage
    val cacheGb = pref("cacheGb", 1f)
    // Listen together
    val nickname = pref("nickname", "")

    fun init(context: Context) {
        sp = context.getSharedPreferences("ykwim_prefs", Context.MODE_PRIVATE)
        // Design v2 once: drop old look choices so the new defaults show (dark red, cover player).
        if (!sp.getBoolean("v2Migrated", false)) {
            sp.edit().apply {
                listOf("playerStyle", "palette", "accent", "theme", "materialYou", "pureBlack").forEach { remove(it) }
                putBoolean("v2Migrated", true)
            }.apply()
        }
        synchronized(all) { all.toList() }.forEach { load(it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> load(p: Pref<T>) {
        if (!sp.contains(p.key)) return
        p.flow.value = when (val d = p.default) {
            is Boolean -> sp.getBoolean(p.key, d)
            is Int -> sp.getInt(p.key, d)
            is Float -> sp.getFloat(p.key, d)
            is String -> sp.getString(p.key, d)
            else -> d
        } as T
    }

    internal fun <T> save(p: Pref<T>, v: T) {
        sp.edit().apply {
            when (v) {
                is Boolean -> putBoolean(p.key, v)
                is Int -> putInt(p.key, v)
                is Float -> putFloat(p.key, v)
                is String -> putString(p.key, v)
            }
        }.apply()
    }

    /** Snapshot for backups. */
    fun export(): Map<String, Any?> = synchronized(all) { all.associate { it.key to it.value } }

    fun import(map: Map<String, Any?>) {
        synchronized(all) { all.toList() }.forEach { p -> map[p.key]?.let { setAny(p, it) } }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> setAny(p: Pref<T>, raw: Any) {
        val v: Any? = when (p.default) {
            is Boolean -> raw as? Boolean ?: raw.toString().toBooleanStrictOrNull()
            is Int -> (raw as? Number)?.toInt() ?: raw.toString().toIntOrNull()
            is Float -> (raw as? Number)?.toFloat() ?: raw.toString().toFloatOrNull()
            is String -> raw.toString()
            else -> null
        }
        if (v != null) p.set(v as T)
    }
}
