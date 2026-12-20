package com.ykwim.plugins

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Plugin updates from the user's repositories. Everything ykwim plays comes from plugins, so a
 * fixed plugin has to reach the phone without the user hunting for it: the app checks twice a
 * day and, unless turned off, installs new versions while nothing is playing.
 */
object Updates {
    data class Available(val entry: CatalogEntry, val installed: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _available = MutableStateFlow<List<Available>>(emptyList())
    val available: StateFlow<List<Available>> = _available
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private const val EVERY_MS = 12 * 3600_000L

    /** Is version [a] newer than [b]? Compares the numbers in order ("1.10.0" > "1.9.2"); a pre-release tag loses to none. */
    fun newer(a: String, b: String): Boolean {
        if (a.isBlank() || a == b) return false
        val x = Regex("""\d+""").findAll(a.substringBefore('-')).map { it.value.toLongOrNull() ?: 0 }.toList()
        val y = Regex("""\d+""").findAll(b.substringBefore('-')).map { it.value.toLongOrNull() ?: 0 }.toList()
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return b.contains('-') && !a.contains('-')
    }

    /** Asks every repository for newer versions of installed plugins. */
    suspend fun check(): List<Available> {
        val installed = Plugins.plugins.value.associateBy { it.id }
        if (installed.isEmpty()) { _available.value = emptyList(); return emptyList() }
        val entries = coroutineScope {
            Plugins.state.value.catalogs.map { url -> async { Plugins.catalog(url).getOrNull()?.second.orEmpty() } }.awaitAll().flatten()
        }
        val found = entries.mapNotNull { e ->
            val have = installed[e.id] ?: return@mapNotNull null
            if (newer(e.version, have.manifest.version)) Available(e, have.manifest.version) else null
        } + entries.mapNotNull { e ->
            // A merged plugin that takes over installed ones counts as their update.
            if (e.id in installed) return@mapNotNull null
            val old = e.replaces.firstNotNullOfOrNull { installed[it] } ?: return@mapNotNull null
            Available(e, old.manifest.version)
        }
        val merged = found.groupBy { it.entry.id }.values.map { same -> same.reduce { a, b -> if (newer(b.entry.version, a.entry.version)) b else a } }
        _available.value = merged
        return merged
    }

    /** Installs [list] (default: everything available). Returns the names that failed. */
    suspend fun install(list: List<Available> = _available.value): List<String> {
        _busy.value = true
        val failed = mutableListOf<String>()
        try {
            for (u in list) {
                Plugins.install { Installer.fromCatalog(u.entry) }
                    .onSuccess { m -> Plugins.find(m.id)?.log?.add('I', "Updated ${u.installed} → ${m.version}") }
                    .onFailure { failed += "${u.entry.name}: ${it.message ?: "failed"}" }
            }
            _available.value = _available.value.filter { a -> list.none { it.entry.id == a.entry.id } || failed.any { f -> f.startsWith(a.entry.name + ":") } }
        } finally { _busy.value = false }
        return failed
    }

    /** Called once per app start: a quiet check when the last one is old, then auto-install. */
    fun startup(context: Context) {
        val sp = context.applicationContext.getSharedPreferences("ykwim_updates", Context.MODE_PRIVATE)
        scope.launch {
            delay(20_000) // let the first screen and the first song load first
            val last = sp.getLong("checked", 0)
            if (System.currentTimeMillis() - last < EVERY_MS) return@launch
            val found = runCatching { check() }.getOrElse { com.ykwim.util.Log.w("plugin", "Update check failed", it); return@launch }
            sp.edit().putLong("checked", System.currentTimeMillis()).apply()
            if (found.isEmpty()) return@launch
            com.ykwim.util.Log.i("plugin", "Plugin updates: " + found.joinToString { "${it.entry.id} ${it.installed}→${it.entry.version}" })
            if (!com.ykwim.data.Prefs.autoUpdatePlugins.value) return@launch
            // Never swap a source plugin under a playing song: wait for a pause (up to an hour).
            repeat(120) {
                if (!com.ykwim.playback.NowWidget.playing && !com.ykwim.playback.PlayerConnection.ui.value.playing) {
                    val failed = install(found)
                    if (failed.isNotEmpty()) com.ykwim.util.Log.w("plugin", "Some updates failed: $failed")
                    return@launch
                }
                delay(30_000)
            }
        }
    }
}
