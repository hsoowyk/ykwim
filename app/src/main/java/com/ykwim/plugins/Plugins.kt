package com.ykwim.plugins

import android.content.Context
import com.ykwim.data.Album
import com.ykwim.data.AlbumPage
import com.ykwim.data.Repo
import com.ykwim.data.Song
import com.ykwim.lyrics.LyricsDoc
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Plugin host: meofishes-compatible plugins (plugin.json; declarative or JavaScript).
 * Every public call is safe from any thread, never throws, and never runs plugin code on
 * the main thread. Calls into a plugin are capped at [TIMEOUT_MS].
 */
object Plugins {
    const val TIMEOUT_MS = 8_000L
    private const val EVENT_TIMEOUT_MS = 15_000L

    internal lateinit var dir: File
    internal lateinit var dataDir: File
    internal var appVersion = "0"
    internal var userAgent = "ykwim (Android)"
    private lateinit var stateFile: StateFile

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ready = CompletableDeferred<Unit>()
    private val byId = ConcurrentHashMap<String, Plugin>()

    private val _plugins = MutableStateFlow<List<Plugin>>(emptyList())
    /** Installed plugins in priority order. */
    val plugins: StateFlow<List<Plugin>> = _plugins
    private val _state = MutableStateFlow(HostState())
    /** Enabled flags, settings values, catalogs. */
    val state: StateFlow<HostState> = _state
    private val _logs = MutableStateFlow(0L)
    /** Bumps whenever any plugin logs. */
    val logs: StateFlow<Long> = _logs

    // ------------------------------------------------------------ setup

    fun init(context: Context) {
        if (::dir.isInitialized) return
        val app = context.applicationContext
        dir = File(app.filesDir, "plugins").apply { mkdirs() }
        dataDir = File(app.filesDir, "plugin-data").apply { mkdirs() }
        appVersion = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"
        userAgent = "ykwim/$appVersion (Android ${android.os.Build.VERSION.RELEASE})"
        Bundled.init(app)
        scope.launch {
            try {
                stateFile = StateFile(dir)
                Tracks.init(app)
                runCatching { Bundled.sync(stateFile) }.onFailure { com.ykwim.util.Log.w("plugin", "Bundled plugins", it) }
                reload()
                com.ykwim.util.Log.i("plugin", "${byId.size} plugins, ${byId.values.count { isEnabled(it.id) }} enabled")
            } catch (t: Throwable) {
                com.ykwim.util.Log.e("plugin", "Plugin host failed to start", t)
                if (!::stateFile.isInitialized) stateFile = StateFile(dir)
            } finally {
                ready.complete(Unit)
            }
            while (isActive) { delay(15_000); Tracks.save() }
        }
    }

    private suspend fun awaitReady(): Boolean = withTimeoutOrNull(5_000) { ready.await(); true } ?: false

    /** Re-read every plugin folder. */
    internal fun reload() {
        val found = dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty().mapNotNull { d ->
            runCatching { Plugin(Manifest.parse(File(d, "plugin.json").readText()), d) }
                .onFailure { com.ykwim.util.Log.w("plugin", "Skipping ${d.name}: bad plugin.json", it) }.getOrNull()
                ?.takeIf { it.id == d.name || run { com.ykwim.util.Log.w("plugin", "Skipping ${d.name}: id is ${it.id}"); false } }
        }
        val keep = found.associateBy { it.id }
        byId.keys.filter { it !in keep }.forEach { byId.remove(it)?.close() }
        keep.forEach { (id, p) -> if (byId[id]?.manifest != p.manifest) { byId.remove(id)?.close(); byId[id] = p } }
        publish()
    }

    private fun publish() {
        val s = stateFile.value
        _state.value = s
        val order = s.order
        _plugins.value = byId.values.sortedWith(compareBy<Plugin> { order.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }.thenBy { it.name.lowercase() })
    }

    internal fun bumpLogs() { _logs.value++ }
    internal fun find(id: String): Plugin? = byId[id]
    fun isEnabled(id: String): Boolean = ::stateFile.isInitialized && stateFile.value.enabled[id] == true && byId[id]?.manifest?.unsupported == null
    internal fun savedSettings(id: String): Map<String, String> = if (::stateFile.isInitialized) stateFile.value.settings[id].orEmpty() else emptyMap()

    private fun active(cap: Cap): List<Plugin> = _plugins.value.filter { isEnabled(it.id) && it.can(cap) }

    /** Run a plugin call off the main thread with a deadline; failures are logged and become null. */
    private suspend fun <T> guarded(p: Plugin, what: String, timeout: Long = TIMEOUT_MS, block: (Runtime, Long) -> T): T? {
        val t0 = System.currentTimeMillis()
        val deadline = t0 + timeout
        return try {
            withTimeoutOrNull(timeout + 500) { runInterruptible(Dispatchers.IO) { block(p.runtime(), deadline) } }.also {
                if (it == null && System.currentTimeMillis() >= deadline) p.log.add('W', "$what timed out")
                else p.log.add('D', "$what · ${System.currentTimeMillis() - t0} ms")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            val msg = "$what failed: ${t.message ?: t.javaClass.simpleName}"
            p.lastError = msg
            if (t !is PluginError) p.log.add('E', msg) // script errors are already logged
            null
        }
    }

    // ------------------------------------------------------------ public API

    /** Lyrics from the plugin behind a lyrics-source key ("p:<id>", as listed by [lyricSources]). */
    suspend fun lyrics(key: String, song: Song): LyricsDoc? {
        if (!awaitReady()) return null
        val p = byId[key.removePrefix("p:")]?.takeIf { isEnabled(it.id) && it.can(Cap.LYRICS) } ?: return null
        val doc = guarded(p, "lyrics") { rt, d -> rt.lyrics(query(song), d) }
        if (doc != null) emit("lyrics.found", mapOf("track" to song, "provider" to p.id, "sync" to doc.rank))
        return doc
    }

    /** Lyric plugins for the lyrics-source settings: key → display name. */
    fun lyricSources(): List<Pair<String, String>> = active(Cap.LYRICS).map { "p:${it.id}" to "${it.name} (plugin)" }

    private val searchCache = object : LinkedHashMap<String, Pair<Long, List<PluginSection>>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<PluginSection>>>?) = size > 16
    }

    /** One section per enabled src plugin that found something, in priority order. */
    suspend fun search(query: String): List<PluginSection> {
        val q = query.trim()
        if (q.isEmpty() || !awaitReady()) return emptyList()
        synchronized(searchCache) { searchCache[q]?.takeIf { System.currentTimeMillis() - it.first < 120_000 }?.let { return it.second } }
        val out = sections(active(Cap.SEARCH), "search") { rt, d -> rt.search(q, d) }
        synchronized(searchCache) { searchCache[q] = System.currentTimeMillis() to out }
        return out
    }

    @Volatile private var homeCache: Pair<Long, List<PluginSection>>? = null

    /** Home-page sections from enabled src plugins (cached for 15 minutes). */
    suspend fun home(): List<PluginSection> {
        if (!awaitReady()) return emptyList()
        homeCache?.takeIf { System.currentTimeMillis() - it.first < 15 * 60_000 }?.let { return it.second }
        val out = sections(active(Cap.HOME), "home") { rt, d -> rt.home(d) }
        homeCache = System.currentTimeMillis() to out
        return out
    }

    /** Tracks similar to [song] from enabled src plugins with recommend. */
    suspend fun recommend(song: Song): List<PluginSection> {
        if (!awaitReady()) return emptyList()
        val t = Tracks.of(song)
        return sections(active(Cap.RECOMMEND), "recommend") { rt, d -> rt.recommend(t, d) }
    }

    /** The user's playlists on each enabled service (albums only). */
    suspend fun playlists(): List<PluginSection> {
        if (!awaitReady()) return emptyList()
        return sections(active(Cap.PLAYLISTS), "playlists") { rt, d -> PResult("", emptyList(), rt.playlists(d)) }
    }

    private val collections = ConcurrentHashMap<String, PCollection>()

    /** Open a plugin collection (Album.url "p:<plugin>:<id>"). */
    suspend fun open(url: String): AlbumPage? {
        val (pid, cid) = Tracks.parse(url) ?: return null
        if (!awaitReady()) return null
        val p = byId[pid]?.takeIf { isEnabled(pid) && it.can(Cap.OPEN) } ?: return null
        val c = collections[url] ?: PCollection(cid, pid, "playlist", "", "", "", JsonObject(mapOf("id" to kotlinx.serialization.json.JsonPrimitive(cid))))
        val r = guarded(p, "open") { rt, d -> rt.open(c, d) } ?: return null
        return AlbumPage(r.title.ifEmpty { c.title }, c.subtitle.ifEmpty { p.name }, c.cover, "", r.tracks.map { Tracks.toSong(it.copy(source = pid)) })
    }

    private suspend fun sections(list: List<Plugin>, what: String, f: (Runtime, Long) -> PResult): List<PluginSection> = coroutineScope {
        list.map { p ->
            async {
                val r = guarded(p, what, block = f) ?: return@async null
                val songs = r.tracks.map { Tracks.toSong(it.copy(source = p.id)) }
                val albums = r.collections.map { c ->
                    val url = "p:${p.id}:${c.id}"
                    collections[url] = c
                    Album(url = url, title = c.title, subtitle = c.subtitle.ifEmpty { p.name }, thumb = c.cover, isAlbum = c.kind == "album")
                }
                if (songs.isEmpty() && albums.isEmpty()) null else PluginSection(p.id, r.title.ifEmpty { p.name }, songs, albums)
            }
        }.awaitAll().filterNotNull()
    }

    private class Cached(val url: String, val at: Long)
    private val resolved = ConcurrentHashMap<String, Cached>()

    /** A playable URL for a plugin track id "p:<plugin>:<track>" (YouTube-matched tracks go through Repo). */
    suspend fun resolve(id: String): String? {
        val (pid, tid) = Tracks.parse(id) ?: return null
        resolved[id]?.takeIf { System.currentTimeMillis() - it.at < 30 * 60_000 }?.let { return it.url }
        if (!awaitReady()) return null
        val t = Tracks.get(id) ?: PTrack(id = tid, source = pid)
        val p = byId[pid]
        val stream: PStream? = if (p != null && isEnabled(pid) && p.can(Cap.STREAM)) guarded(p, "resolve") { rt, d -> rt.resolve(t, d) } else null
        val url = runCatching {
            runInterruptible(Dispatchers.IO) {
                when {
                    stream != null && !stream.page -> stream.url
                    stream != null -> Match.youtubeId(stream.url).takeIf { it.isNotEmpty() }?.let { Repo.resolveBlocking(it) }
                        ?: Match.matchYoutube(t)?.let { Repo.resolveBlocking(it) }
                    p?.manifest?.source?.resolver != "match" && p?.manifest?.source?.resolver != "ytdlp" && t.streamUrl.isNotEmpty() && !Match.looksLikePage(t.streamUrl) -> t.streamUrl
                    else -> Match.matchYoutube(t)?.let { Repo.resolveBlocking(it) }
                }
            }
        }.onFailure { com.ykwim.util.Log.w("plugin", "resolve $id", it) }.getOrNull()
        if (url == null) { p?.log?.add('W', "Could not play \"${t.artist} – ${t.title}\""); return null }
        resolved[id] = Cached(url, System.currentTimeMillis())
        return url
    }

    /** Fire-and-forget: deliver a player event to enabled evt plugins that subscribed to it. */
    fun emit(event: String, payload: Map<String, Any?>) {
        if (!::stateFile.isInitialized && !ready.isCompleted) { scope.launch { if (awaitReady()) emit(event, payload) }; return }
        val targets = active(Cap.EVENTS).filter { p -> p.manifest.events.isEmpty() || p.manifest.events.any { matches(it, event) } }
        if (targets.isEmpty()) return
        val json = runCatching { toJson(payload) }.getOrElse { JsonObject(emptyMap()) }
        targets.forEach { p -> scope.launch { guarded(p, "onEvent($event)", EVENT_TIMEOUT_MS) { rt, d -> rt.event(event, json, d) } } }
    }

    private fun matches(pattern: String, event: String) =
        pattern == "*" || pattern == event || (pattern.endsWith(".*") && event.startsWith(pattern.dropLast(1)))

    private val artCache = ConcurrentHashMap<String, String>()

    /** A cover for a song without one, from enabled fnt plugins with artwork, in priority order. */
    suspend fun artwork(song: Song): String? {
        artCache[song.id]?.let { return it.ifEmpty { null } }
        if (!awaitReady()) return null
        val q = query(song)
        for (p in active(Cap.ARTWORK)) {
            val u = guarded(p, "artwork") { rt, d -> rt.artwork(q, d) }
            if (!u.isNullOrBlank()) { artCache[song.id] = u; return u }
        }
        artCache[song.id] = ""
        return null
    }

    private fun query(song: Song): LQuery {
        val t = Tracks.of(song)
        return LQuery(t.title, t.artist, t.album, t.durationMs, t.isrc, t.videoId, t)
    }

    // ------------------------------------------------------------ management (Plugins screen)

    private fun changed(id: String? = null) {
        if (id != null) { byId[id]?.close(); resolved.keys.removeIf { it.startsWith("p:$id:") } }
        synchronized(searchCache) { searchCache.clear() }
        homeCache = null; artCache.clear()
        publish()
    }

    fun setEnabled(id: String, on: Boolean) = scope.launch {
        stateFile.update { it.copy(enabled = it.enabled + (id to on)) }
        if (!on) byId[id]?.close()
        changed()
    }

    /** Move a plugin up (-1) or down (+1) in the priority order. */
    fun move(id: String, delta: Int) = scope.launch {
        val ids = _plugins.value.map { it.id }.toMutableList()
        val i = ids.indexOf(id); val j = i + delta
        if (i < 0 || j !in ids.indices) return@launch
        ids.add(j, ids.removeAt(i))
        stateFile.update { it.copy(order = ids) }
        changed()
    }

    fun setSetting(id: String, key: String, value: String) = scope.launch {
        stateFile.update { s -> s.copy(settings = s.settings + (id to (s.settings[id].orEmpty() + (key to value)))) }
        changed(id)
    }

    fun uninstall(id: String) = scope.launch {
        unload(id)
        File(dir, id).deleteRecursively()
        File(dataDir, "$id.json").delete()
        stateFile.update { s -> s.copy(enabled = s.enabled - id, settings = s.settings - id, order = s.order - id) }
        reload(); changed()
    }

    fun setCatalogs(urls: List<String>) = scope.launch { stateFile.update { it.copy(catalogs = urls.distinct()) }; publish() }

    internal fun unload(id: String) { byId.remove(id)?.close() }

    /** Install through [how] on a background thread; returns the manifest or the error message. */
    suspend fun install(how: () -> Manifest): Result<Manifest> {
        awaitReady()
        return runCatching { runInterruptible(Dispatchers.IO) { how() } }
            .onSuccess { m ->
                stateFile.update { s -> s.copy(enabled = s.enabled + (m.id to (m.unsupported == null && (s.enabled[m.id] ?: true)))) }
                reload(); changed(m.id)
                byId[m.id]?.log?.add('I', "Installed ${m.name} ${m.version}")
            }
            .onFailure { com.ykwim.util.Log.w("plugin", "Install failed", it) }
    }

    suspend fun catalog(url: String): Result<Pair<String, List<CatalogEntry>>> =
        runCatching { runInterruptible(Dispatchers.IO) { Installer.catalog(url) } }
}
