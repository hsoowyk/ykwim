package com.ykwim.plugins

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

/** Persisted host state: order, enabled flags, settings values, catalogs. */
@Serializable
data class HostState(
    val order: List<String> = emptyList(),
    val enabled: Map<String, Boolean> = emptyMap(),
    val settings: Map<String, Map<String, String>> = emptyMap(),
    /** Plugin repositories (catalog index.json URLs). Empty until the first-run setup picks one. */
    val catalogs: List<String> = emptyList(),
    /** Per-capability order (meofishes' Plugin priority): capability key → plugin ids. */
    val capOrder: Map<String, List<String>> = emptyMap(),
    /** The xtm icon pack in use, or "". */
    val iconPack: String = "",
)

internal class StateFile(dir: File) {
    private val file = File(dir, "state.json")
    @Volatile var value: HostState = runCatching { Manifest.json.decodeFromString(HostState.serializer(), file.readText()) }.getOrDefault(HostState())
        private set

    init {
        // The default repository moved to its own folder: follow it.
        if (value.catalogs.any { it in Installer.OLD_DEFAULT_REPOS })
            update { s -> s.copy(catalogs = s.catalogs.map { if (it in Installer.OLD_DEFAULT_REPOS) Installer.DEFAULT_REPO else it }.distinct()) }
    }

    @Synchronized fun update(f: (HostState) -> HostState) {
        value = f(value)
        runCatching {
            val tmp = File(file.parentFile, "state.json.tmp")
            tmp.writeText(Manifest.json.encodeToString(HostState.serializer(), value))
            tmp.renameTo(file)
        }.onFailure { com.ykwim.util.Log.w("plugin", "Could not save plugin state", it) }
    }
}

/** The script `storage` module: a small persistent key-value map per plugin. */
internal class KvStore(private val file: File) {
    private val ser = MapSerializer(String.serializer(), String.serializer())
    private val map: MutableMap<String, String> by lazy {
        runCatching { Manifest.json.decodeFromString(ser, file.readText()).toMutableMap() }.getOrDefault(mutableMapOf())
    }

    @Synchronized fun get(k: String): String? = map[k]
    @Synchronized fun all(): Map<String, String> = map.toMap()
    @Synchronized fun set(k: String, v: String?) {
        if (v == null) map.remove(k) else map[k] = v
        require(map.values.sumOf { it.length } < 2_000_000) { "storage is full (2 MB)" }
        runCatching { file.parentFile?.mkdirs(); file.writeText(Manifest.json.encodeToString(ser, map)) }
    }
    @Synchronized fun clear() { map.clear(); file.delete() }
}

/** Per-plugin log ring buffer (the plugin's Log view), mirrored to the app log. */
class PluginLog(private val id: String) {
    data class Line(val time: Long, val level: Char, val msg: String)
    private val lines = ArrayDeque<Line>()
    @Volatile var version = 0L
        private set

    fun add(level: Char, msg: String) {
        val m = msg.take(2000)
        synchronized(lines) {
            if (lines.size >= 300) lines.removeFirst()
            lines.addLast(Line(System.currentTimeMillis(), level, m))
            version++
        }
        when (level) {
            'E' -> com.ykwim.util.Log.e("plugin", "[$id] $m")
            'W' -> com.ykwim.util.Log.w("plugin", "[$id] $m")
            'I' -> com.ykwim.util.Log.i("plugin", "[$id] $m")
            else -> com.ykwim.util.Log.d("plugin", "[$id] $m")
        }
        Plugins.bumpLogs()
    }

    fun all(): List<Line> = synchronized(lines) { lines.toList() }
    fun clear() { synchronized(lines) { lines.clear(); version++ }; Plugins.bumpLogs() }
}
