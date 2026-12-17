package com.ykwim.plugins

import com.ykwim.lyrics.LyricsDoc
import dalvik.system.DexClassLoader
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer
import java.util.function.Function

/**
 * ykwim's native runtime — the Android take on meofishes' process plugins. The plugin is
 * Android code (a .dex, .jar or .apk) with one class:
 *
 * ```
 * class Main(host: java.util.Map<String, Object>) {
 *     fun call(method: String, paramsJson: String): String   // result JSON; throw for errors
 * }
 * ```
 *
 * Methods and JSON are exactly the process protocol (initialize, search, home, resolve,
 * recommend, playlists, open, lyrics, artwork, event, settings) plus ykwim's extensions
 * (suggest, artist, link, track, account). The bridge only uses JDK types, and the plugin gets
 * its own class loader on top of the platform (not the app), so it can bundle any library —
 * NewPipe Extractor, its own Kotlin, OkHttp — without clashing with ykwim's copies.
 *
 * Host map: "plugin", "version", "userAgent", "dataDir", "settings" (JSON), "api",
 * "http" (Function<String,String>: {url, method, headers, body, timeout} → {status, headers, body, url}),
 * "log" (Consumer<String>, "I:message" / "W:…" / "E:…").
 */
internal class DexRuntime(p: Plugin) : Runtime(p) {
    private val instance: Any
    private val callM: java.lang.reflect.Method
    private var caps: Set<Cap> = emptySet()

    companion object {
        /** Class loaders per plugin id, so dep plugins can be parents of the plugins needing them. */
        private val loaders = ConcurrentHashMap<String, ClassLoader>()

        fun loader(p: Plugin): ClassLoader = loaders.getOrPut(p.id) {
            val parent = p.manifest.requires.firstNotNullOfOrNull { dep ->
                val d = Plugins.find(dep) ?: error("needs the dep plugin \"$dep\", which is not installed")
                require(Manifest.T_DEP in d.manifest.kinds) { "\"$dep\" is not a dep plugin" }
                require(Plugins.isEnabled(dep)) { "needs \"$dep\", which is disabled" }
                if (d.manifest.isDex) loader(d) else null
            } ?: ClassLoader.getSystemClassLoader()
            val code = File(p.dir, p.manifest.entry.substringBefore(' '))
            require(code.isFile) { "code file ${p.manifest.entry} is missing" }
            require(code.canonicalPath.startsWith(p.dir.canonicalPath + File.separator)) { "entry leaves the plugin folder" }
            code.setWritable(false) // Android 14+ refuses writable dex files
            val opt = File(Plugins.dataDir, "dex-${p.id}").apply { mkdirs() }
            DexClassLoader(code.path, opt.path, File(p.dir, "lib").takeIf { it.isDirectory }?.path, parent)
        }

        fun forget(id: String) { loaders.remove(id) }
    }

    init {
        val cls = loader(p).loadClass(p.manifest.className)
        val host = HashMap<String, Any>().apply {
            put("plugin", p.id); put("version", Plugins.appVersion); put("userAgent", Plugins.userAgent); put("api", Manifest.API)
            put("dataDir", File(Plugins.dataDir, p.id).apply { mkdirs() }.path)
            put("settings", JsonObject(p.settings().mapValues { JsonPrimitive(it.value) }).toString())
            put("http", Function<String, String> { req -> http(req) })
            put("log", Consumer<String> { line ->
                val lvl = line.getOrNull(0)?.takeIf { line.getOrNull(1) == ':' && it in "DIWE" }
                p.log.add(lvl ?: 'I', if (lvl != null) line.substring(2) else line)
            })
        }
        instance = cls.getConstructor(Map::class.java).newInstance(host)
        callM = cls.getMethod("call", String::class.java, String::class.java)
        val init = raw("initialize", buildJsonObject {
            put("plugin", p.id); put("version", Plugins.appVersion); put("userAgent", Plugins.userAgent)
            put("settings", JsonObject(p.settings().mapValues { JsonPrimitive(it.value) })); put("dataDir", File(Plugins.dataDir, p.id).path)
        })
        caps = (init["capabilities"] as? JsonArray)?.mapNotNull { Cap.of(it.text()) }?.toSet().orEmpty()
        p.log.add('I', "Started (${caps.joinToString { it.key }})")
    }

    fun capabilities() = caps

    private fun http(reqJson: String): String = try {
        val o = Manifest.json.parseToJsonElement(reqJson) as JsonObject
        val headers = (o["headers"] as? JsonObject)?.mapValues { it.value.text() }.orEmpty()
        val timeout = o["timeout"].text().toLongOrNull() ?: 20_000
        val r = Net.request(p, o["method"].text().ifEmpty { "GET" }, o["url"].text(), headers, o["body"]?.takeIf { it != JsonNull }?.text(),
            headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value, System.currentTimeMillis() + timeout + 1000, timeout)
        buildJsonObject {
            put("status", r.status); put("url", r.url); put("body", r.body)
            put("headers", JsonObject(r.headers.mapValues { JsonPrimitive(it.value) }))
        }.toString()
    } catch (t: Throwable) {
        buildJsonObject { put("status", 0); put("error", t.message ?: t.javaClass.simpleName); put("body", "") }.toString()
    }

    /** One call; plugin exceptions become PluginError with the plugin's own message. */
    private fun raw(method: String, params: JsonObject): JsonElement {
        val out = try {
            callM.invoke(instance, method, params.toString()) as String?
        } catch (e: java.lang.reflect.InvocationTargetException) {
            val c = e.targetException
            val msg = "$method: ${c.message ?: c.javaClass.simpleName}"
            p.lastError = msg; p.log.add('E', msg)
            throw PluginError(msg)
        }
        if (out.isNullOrBlank() || out == "null") return JsonNull
        val e = Manifest.json.parseToJsonElement(out)
        (e as? JsonObject)?.get("error")?.takeIf { e.size == 1 }?.let { throw PluginError("$method: ${it.text()}") }
        return e
    }

    private fun has(c: Cap) = c in caps

    private fun res(method: String, params: JsonObject, c: Cap): PResult =
        if (!has(c)) PResult.EMPTY else PResult.from(raw(method, params), p.id)

    override fun search(q: String, deadline: Long) = res("search", buildJsonObject { put("query", q) }, Cap.SEARCH)
    override fun home(deadline: Long) = res("home", JsonObject(emptyMap()), Cap.HOME)
    override fun recommend(t: PTrack, deadline: Long) = res("recommend", buildJsonObject { put("track", t.json()) }, Cap.RECOMMEND)
    override fun playlists(deadline: Long): List<PCollection> {
        if (!has(Cap.PLAYLISTS)) return emptyList()
        val r = raw("playlists", JsonObject(emptyMap()))
        val list = (r as? JsonArray) ?: (r["playlists"] as? JsonArray) ?: (r["collections"] as? JsonArray) ?: JsonArray(emptyList())
        return list.mapNotNull { PCollection.from(it, p.id) }
    }
    override fun open(c: PCollection, deadline: Long) = res("open", buildJsonObject { put("collection", c.raw) }, Cap.OPEN)
    override fun resolve(t: PTrack, deadline: Long): PStream? {
        if (!has(Cap.STREAM)) return null
        return PStream.from(raw("resolve", buildJsonObject { put("track", t.json()) }))
    }
    override fun lyrics(q: LQuery, deadline: Long): LyricsDoc? {
        if (!has(Cap.LYRICS)) return null
        val r = raw("lyrics", buildJsonObject { put("query", q.json()) }) as? JsonObject ?: return null
        val src = r["source"].text().ifEmpty { p.name }
        return Match.structuredLyrics(r, src) ?: Match.parseLyrics(r["format"].text(), r["content"].text(), src)
    }
    override fun artwork(q: LQuery, deadline: Long): String? {
        if (!has(Cap.ARTWORK)) return null
        val r = raw("artwork", buildJsonObject { put("query", q.json()) })
        return (r["url"] ?: r).text().ifEmpty { null }
    }
    override fun event(name: String, payload: JsonElement, deadline: Long) {
        if (has(Cap.EVENTS)) raw("event", buildJsonObject { put("name", name); put("payload", payload) })
    }
    override fun call(method: String, params: JsonObject, deadline: Long): JsonElement? = raw(method, params).takeIf { it != JsonNull }
    override fun settingsChanged() {
        runCatching { raw("settings", JsonObject(p.settings().mapValues { JsonPrimitive(it.value) })) }
    }
    override fun close() { runCatching { raw("close", JsonObject(emptyMap())) } }
}
