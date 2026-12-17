package com.ykwim.plugins

import com.ykwim.data.Http
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/** One installed plugin. */
class Plugin internal constructor(val manifest: Manifest, val dir: File) {
    val id get() = manifest.id
    val name get() = manifest.name.ifBlank { manifest.id }
    val log = PluginLog(manifest.id)
    @Volatile var lastError: String? = null
        internal set

    /** Capabilities the plugin implements (scripts: from a scan of their source). */
    val implemented: Set<Cap> by lazy {
        when {
            manifest.unsupported != null || manifest.isAsset -> emptySet()
            manifest.capabilities.isNotEmpty() -> manifest.capabilities.mapNotNull(Cap::of).toSet()
            manifest.isScript -> ScriptRuntime.scanCaps(this)
            manifest.isDex -> runCatching { (runtime() as DexRuntime).capabilities() }.getOrDefault(emptySet())
            else -> Declarative.caps(manifest)
        }
    }
    /** …of which its types allow these. */
    val allowed: Set<Cap> by lazy { implemented.filter { it.type in manifest.kinds }.toSet() }
    /** …and these it implements but may not use. */
    val blocked: Set<Cap> get() = implemented - allowed

    fun can(c: Cap) = c in allowed

    @Volatile internal var runtime: Runtime? = null

    internal fun runtime(): Runtime = runtime ?: synchronized(this) {
        runtime ?: when {
            manifest.isScript -> ScriptRuntime(this)
            manifest.isDex -> DexRuntime(this)
            else -> Declarative(this)
        }.also { runtime = it }
    }

    internal fun close() = synchronized(this) { runtime?.close(); runtime = null }

    /** Settings with defaults filled in. */
    fun settings(): Map<String, String> {
        val saved = Plugins.savedSettings(id)
        return manifest.settings.associate { it.key to (saved[it.key] ?: it.defaultText) } + saved
    }

    internal val storage by lazy { KvStore(File(Plugins.dataDir, "$id.json")) }
}

/** A plugin runtime. Calls are blocking and must not run on the main thread. */
internal abstract class Runtime(val p: Plugin) {
    abstract fun search(q: String, deadline: Long): PResult
    abstract fun home(deadline: Long): PResult
    abstract fun recommend(t: PTrack, deadline: Long): PResult
    open fun playlists(deadline: Long): List<PCollection> = emptyList()
    open fun open(c: PCollection, deadline: Long): PResult = PResult.EMPTY
    /** null = nothing of its own (use the track's streamUrl or matching). */
    abstract fun resolve(t: PTrack, deadline: Long): PStream?
    abstract fun lyrics(q: LQuery, deadline: Long): com.ykwim.lyrics.LyricsDoc?
    abstract fun artwork(q: LQuery, deadline: Long): String?
    open fun event(name: String, payload: kotlinx.serialization.json.JsonElement, deadline: Long) {}
    /** Any other method of the plugin API (ykwim's suggest, artist, link, track, account; paged search…). */
    open fun call(method: String, params: kotlinx.serialization.json.JsonObject, deadline: Long): kotlinx.serialization.json.JsonElement? = null
    /** Settings were changed. */
    open fun settingsChanged() {}
    open fun close() {}
}

/** HTTP for plugins: the shared OkHttp client, `hosts` enforced, time-boxed. */
internal object Net {
    class Res(val status: Int, val headers: Map<String, String>, val body: String, val url: String)

    fun hostAllowed(hosts: List<String>, url: String): Boolean {
        if (hosts.isEmpty()) return true
        val h = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
        return hosts.any { pat ->
            val p = pat.lowercase().trim()
            if (p.startsWith("*.")) h.endsWith(p.substring(1)) || h == p.substring(2) else h == p
        }
    }

    fun request(p: Plugin, method: String, url: String, headers: Map<String, String>, body: String?, contentType: String?, deadline: Long, timeoutMs: Long = 0): Res {
        require(url.startsWith("http://") || url.startsWith("https://")) { "not an http(s) URL: ${url.take(80)}" }
        require(hostAllowed(p.manifest.hosts, url)) { "host not allowed by plugin.json \"hosts\": ${runCatching { java.net.URI(url).host }.getOrNull()}" }
        val left = deadline - System.currentTimeMillis()
        require(left > 50) { "timed out" }
        val budget = if (timeoutMs > 0) minOf(timeoutMs, left) else left
        val m = method.uppercase().ifEmpty { "GET" }
        val reqBody = when {
            body != null && m != "GET" && m != "HEAD" -> body.toRequestBody((contentType ?: "application/json").toMediaTypeOrNull())
            m == "POST" || m == "PUT" || m == "PATCH" -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        val all = LinkedHashMap<String, String>()
        all["User-Agent"] = Plugins.userAgent
        headers.forEach { (k, v) -> all[k] = v }
        val req = Request.Builder().url(url).headers(all.toHeaders()).method(m, reqBody).build()
        val call = Http.client.newCall(req)
        call.timeout().timeout(budget, TimeUnit.MILLISECONDS)
        call.execute().use { r ->
            val src = r.body.source()
            src.request(8L shl 20)
            val text = src.buffer.readUtf8(minOf(src.buffer.size, 8L shl 20))
            return Res(r.code, r.headers.associate { it.first.lowercase() to it.second }, text, r.request.url.toString())
        }
    }
}
