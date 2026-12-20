package com.ykwim.plugins

import android.content.Context
import com.ykwim.data.Album
import com.ykwim.data.AlbumPage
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
    val isReady: Boolean get() = ready.isCompleted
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
        scope.launch {
            try {
                stateFile = StateFile(dir)
                Tracks.init(app)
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
        byId.values.forEach { it.implemented } // scan script exports here, off the main thread
        publish()
    }

    private fun publish() {
        val s = stateFile.value
        _state.value = s
        val order = s.order
        _plugins.value = byId.values.sortedWith(compareBy<Plugin> { order.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }.thenBy { it.name.lowercase() })
        runCatching { com.ykwim.data.Account.sync() }
        scope.launch(Dispatchers.IO) { runCatching { Looks.apply(_plugins.value.filter { isEnabled(it.id) }, s.iconPack) } }
        // Native plugins take a moment to load (class loading, dex optimisation): start them now.
        scope.launch(Dispatchers.IO) { _plugins.value.filter { it.manifest.isDex && isEnabled(it.id) }.forEach { p -> runCatching { p.runtime() }.onFailure { e -> p.lastError = e.message; p.log.add('E', "Start failed: ${e.message}") } } }
    }

    internal fun bumpLogs() { _logs.value++ }
    internal fun find(id: String): Plugin? = byId[id]
    fun isEnabled(id: String): Boolean = ::stateFile.isInitialized && stateFile.value.enabled[id] == true && byId[id]?.manifest?.unsupported == null
    internal fun savedSettings(id: String): Map<String, String> = (if (::stateFile.isInitialized) stateFile.value.settings[id].orEmpty() else emptyMap())
        .mapValues { (_, v) -> if (v.startsWith("enc:")) runCatching { com.ykwim.data.Account.decrypt(v.removePrefix("enc:")) }.getOrDefault("") else v }

    private fun active(cap: Cap): List<Plugin> = _plugins.value.filter { isEnabled(it.id) && it.can(cap) }

    /** Run a plugin call off the main thread with a deadline; failures are logged and become null. */
    private suspend fun <T> guarded(p: Plugin, what: String, timeout: Long = TIMEOUT_MS, block: (Runtime, Long) -> T): T? {
        val t0 = System.currentTimeMillis()
        @Suppress("NAME_SHADOWING") val timeout = maxOf(timeout, p.manifest.timeout.coerceAtMost(60_000))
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

    // ------------------------------------------------------------ ykwim API (sources)

    /** Enabled plugins with [cap], in priority order (per-capability order when set). */
    fun providers(cap: Cap): List<Plugin> {
        val list = active(cap)
        val order = if (::stateFile.isInitialized) stateFile.value.capOrder[cap.key].orEmpty() else emptyList()
        if (order.isEmpty()) return list
        return list.sortedBy { order.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    }

    /** True once at least one plugin can search and play: without one the app has no music. */
    fun hasSource(): Boolean = providers(Cap.SEARCH).isNotEmpty()

    /** First plugin with [cap] whose answer to [method] isn't empty. */
    suspend fun first(cap: Cap, method: String, params: JsonObject, only: String? = null): Pair<Plugin, kotlinx.serialization.json.JsonElement>? {
        if (!awaitReady()) return null
        for (p in providers(cap).filter { only == null || it.id == only }) {
            val r = guarded(p, method) { rt, d -> rt.call(method, params, d) } ?: continue
            if (r is kotlinx.serialization.json.JsonArray && r.isEmpty()) continue
            return p to r
        }
        return null
    }

    suspend fun call(pluginId: String, method: String, params: JsonObject): kotlinx.serialization.json.JsonElement? {
        if (!awaitReady()) return null
        val p = byId[pluginId]?.takeIf { isEnabled(it.id) } ?: return null
        return guarded(p, method) { rt, d -> rt.call(method, params, d) }
    }

    /** Raw search on one plugin (paged / filtered), as a PResult. */
    suspend fun searchOn(pluginId: String, query: String, filter: String, page: String): PResult? {
        val r = call(pluginId, "search", obj("query" to query, "filter" to filter, "page" to page)) ?: return null
        return PResult.from(r, pluginId)
    }

    /** Raw home of one plugin, with its shelves. */
    suspend fun homeOf(p: Plugin): PResult? = guarded(p, "home") { rt, d -> rt.home(d) }

    /** Raw recommendations, plugin by plugin. */
    suspend fun recommendRaw(song: Song): List<PResult> {
        if (!awaitReady()) return emptyList()
        val t = Tracks.of(song)
        // The song's own plugin first, then the others.
        val own = Tracks.parse(song.id)?.first
        val list = providers(Cap.RECOMMEND).sortedBy { if (it.id == own || (own == null && it.manifest.youtube)) 0 else 1 }
        for (p in list) {
            val r = guarded(p, "recommend") { rt, d -> rt.recommend(t, d) } ?: continue
            if (r.tracks.isNotEmpty()) return listOf(r)
        }
        return emptyList()
    }

    /** Plugins that play bare YouTube ids, in priority order. */
    fun youtubeProviders(): List<Plugin> = active(Cap.STREAM).filter { it.manifest.youtube }

    /**
     * A playable stream for a YouTube video id. [attempt] counts retries after a failed stream,
     * so a plugin with several extraction methods can move to the next one.
     */
    suspend fun resolveYoutube(id: String, attempt: Int = 0): PStream? {
        if (!awaitReady()) return null
        val t = PTrack(id = id, source = "youtube", videoId = id, streamUrl = "https://www.youtube.com/watch?v=$id")
        val list = youtubeProviders().ifEmpty { active(Cap.STREAM).filter { it.manifest.match } }
        for (p in list) {
            val r = guarded(p, "resolve") { rt, d -> rt.call("resolve", obj("track" to t.json(), "attempt" to attempt, "quality" to com.ykwim.playback.PlaybackRules.quality(), "codec" to com.ykwim.playback.PlaybackPrefs.codec.value), d)?.let { PStream.from(it) } ?: rt.resolve(t, d) }
            if (r != null && !r.page) return r
        }
        return null
    }

    private fun obj(vararg kv: Pair<String, Any?>): JsonObject = toJson(kv.toMap()) as JsonObject

    // ------------------------------------------------------------ public API

    /** Lyrics from the plugin behind a lyrics-source key ("p:<id>", as listed by [lyricSources]). */
    suspend fun lyrics(key: String, song: Song): LyricsDoc? {
        if (!awaitReady()) return null
        val p = byId[key.removePrefix("p:")]?.takeIf { isEnabled(it.id) && it.can(Cap.LYRICS) } ?: return null
        return guarded(p, "lyrics") { rt, d -> rt.lyrics(query(song), d) }
    }

    /** Lyric plugins for the lyrics-source settings: key → display name. */
    fun lyricSources(): List<Pair<String, String>> = providers(Cap.LYRICS).map { "p:${it.id}" to it.name }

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
    fun find0(id: String): Plugin? = byId[id]
    fun remember(c: PCollection) { collections["p:${c.source}:${c.id}"] = c }
    fun collection(url: String): PCollection? = collections[url]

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

    private class Cached(val s: PStream, val at: Long)
    private val resolved = ConcurrentHashMap<String, Cached>()

    /**
     * How a song is played (meofishes): its own plugin's stream → its streamUrl → the match
     * plugins in priority order. Works for "p:<plugin>:<track>" ids.
     */
    suspend fun resolve(id: String, attempt: Int = 0): PStream? {
        val (pid, tid) = Tracks.parse(id) ?: return null
        if (attempt == 0) resolved[id]?.takeIf { System.currentTimeMillis() - it.at < 30 * 60_000 }?.let { return it.s }
        if (!awaitReady()) return null
        val t = Tracks.get(id) ?: PTrack(id = tid, source = pid)
        val p = byId[pid]
        val stream: PStream? = if (p != null && isEnabled(pid) && p.can(Cap.STREAM)) guarded(p, "resolve") { rt, d -> rt.resolve(t, d) } else null
        val out = runCatching {
            when {
                stream != null && !stream.page -> stream
                stream != null -> Match.youtubeId(stream.url).takeIf { it.isNotEmpty() }?.let { resolveYoutube(it, attempt) } ?: matchStream(t, attempt)
                p?.manifest?.source?.resolver != "match" && p?.manifest?.source?.resolver != "ytdlp" && t.streamUrl.isNotEmpty() && !Match.looksLikePage(t.streamUrl) -> PStream(t.streamUrl, false)
                Match.youtubeId(t.streamUrl).isNotEmpty() -> resolveYoutube(Match.youtubeId(t.streamUrl), attempt)
                else -> matchStream(t, attempt)
            }
        }.onFailure { com.ykwim.util.Log.w("plugin", "resolve $id", it) }.getOrNull()
        if (out == null) { p?.log?.add('W', "Could not play \"${t.artist} – ${t.title}\""); return null }
        resolved[id] = Cached(out, System.currentTimeMillis())
        return out
    }

    /** Plays any track through the match plugins: they find it by title + artist. */
    private suspend fun matchStream(t: PTrack, attempt: Int): PStream? {
        for (m in active(Cap.STREAM).filter { it.manifest.match && it.id != t.source }) {
            val s = guarded(m, "match") { rt, d -> rt.resolve(t, d) } ?: continue
            if (!s.page) return s
            Match.youtubeId(s.url).takeIf { it.isNotEmpty() }?.let { y -> resolveYoutube(y, attempt)?.let { return it } }
        }
        // Last resort: search the YouTube plugin by title + artist.
        return Match.matchYoutube(t)?.let { resolveYoutube(it, attempt) }
    }

    fun forgetStream(id: String) { resolved.remove(id) }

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
        if (id != null) { resolved.keys.removeIf { it.startsWith("p:$id:") } }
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

    fun setSetting(id: String, key: String, value0: String) = scope.launch {
        // Password settings (cookies, tokens) are encrypted at rest with a Keystore key.
        val secret = byId[id]?.manifest?.settings?.firstOrNull { it.key == key }?.kind == "password" || byId[id]?.manifest?.login?.let { it.setting.isNotEmpty() && it.setting == key } == true
        val value = if (secret && value0.isNotEmpty()) "enc:" + com.ykwim.data.Account.encrypt(value0) else value0
        stateFile.update { s -> s.copy(settings = s.settings + (id to (s.settings[id].orEmpty() + (key to value)))) }
        byId[id]?.runtime?.settingsChanged()
        changed(id)
    }

    /** Per-capability priority (Settings → Plugin priority). */
    fun setCapOrder(cap: Cap, ids: List<String>) = scope.launch {
        stateFile.update { s -> s.copy(capOrder = s.capOrder + (cap.key to ids)) }
        changed()
    }

    fun setIconPack(id: String?) = scope.launch { stateFile.update { it.copy(iconPack = id.orEmpty()) }; publish() }

    /** Default repository / catalogs the user picked on first launch. */
    fun addCatalog(url: String) = scope.launch { stateFile.update { it.copy(catalogs = (it.catalogs + url).distinct()) }; publish() }

    fun uninstall(id: String) = scope.launch {
        unload(id)
        File(dir, id).deleteRecursively()
        File(dataDir, "$id.json").delete()
        stateFile.update { s -> s.copy(enabled = s.enabled - id, settings = s.settings - id, order = s.order - id) }
        reload(); changed()
    }

    fun setCatalogs(urls: List<String>) = scope.launch { stateFile.update { it.copy(catalogs = urls.distinct()) }; publish() }

    internal fun unload(id: String) { byId.remove(id)?.close(); DexRuntime.forget(id) }

    /** Install through [how] on a background thread; returns the manifest or the error message. */
    suspend fun install(how: () -> Manifest): Result<Manifest> {
        awaitReady()
        return runCatching {
            runInterruptible(Dispatchers.IO) {
                how().also { m ->
                    val old = m.replaces.filter { it != m.id && File(dir, it).exists() }
                    stateFile.update { s ->
                        // A plugin that takes over others inherits their settings (its own win) and their on/off.
                        val inherited = old.fold(emptyMap<String, String>()) { acc, o -> s.settings[o].orEmpty() + acc }
                        val on = s.enabled[m.id] ?: if (old.isEmpty()) true else old.any { s.enabled[it] == true }
                        s.copy(
                            enabled = s.enabled - old.toSet() + (m.id to (m.unsupported == null && on)),
                            settings = s.settings - old.toSet() + (m.id to (inherited + s.settings[m.id].orEmpty())),
                            order = s.order.map { if (it in old) m.id else it }.distinct(),
                        )
                    }
                    old.forEach { o ->
                        unload(o)
                        val data = File(dataDir, "$o.json"); val mine = File(dataDir, "${m.id}.json")
                        if (data.isFile && !mine.exists()) data.renameTo(mine) else data.delete()
                        File(dir, o).deleteRecursively()
                    }
                    reload(); changed(m.id)
                    if (old.isNotEmpty()) byId[m.id]?.log?.add('I', "Took over ${old.joinToString()}")
                    byId[m.id]?.log?.add('I', "Installed ${m.name} ${m.version}")
                }
            }
        }.onFailure { com.ykwim.util.Log.w("plugin", "Install failed", it) }
    }

    suspend fun catalog(url: String): Result<Pair<String, List<CatalogEntry>>> =
        runCatching { runInterruptible(Dispatchers.IO) { Installer.catalog(url) } }
}
