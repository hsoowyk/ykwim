package com.ykwim.lyrics

import android.content.Context
import android.util.Base64
import com.ykwim.data.Http
import com.ykwim.data.Prefs
import com.ykwim.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File
import java.util.zip.Inflater
import kotlin.math.abs

sealed interface LyricsState {
    data object Idle : LyricsState
    data object Loading : LyricsState
    data object NotFound : LyricsState
    data class Ready(val doc: LyricsDoc) : LyricsState
}

/** Query every enabled source in parallel; the first word-synced hit wins, else the best by priority. */
object Lyrics {
    /** key → display name, in priority order. */
    val sources = listOf(
        "better" to "Better Lyrics (word-synced)",
        "kugou" to "Kugou KRC (word-synced)",
        "netease" to "NetEase (line-synced)",
        "lrclib" to "LRCLIB (line-synced)",
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val state: StateFlow<LyricsState> = _state
    private var currentId: String? = null
    private lateinit var dir: File

    /** Per-song offset the user nudged, in ms. */
    private val _offset = MutableStateFlow(0L)
    val offset: StateFlow<Long> = _offset

    fun init(context: Context) { dir = File(context.filesDir, "lyrics").apply { mkdirs() } }

    fun nudge(deltaMs: Long) {
        _offset.value += deltaMs
        currentId?.let { File(dir, "$it.off").writeText(_offset.value.toString()) }
    }

    suspend fun load(song: Song?) {
        if (song == null) { currentId = null; _state.value = LyricsState.Idle; return }
        if (song.id == currentId && _state.value !is LyricsState.NotFound) return
        currentId = song.id
        _offset.value = runCatching { File(dir, "${song.id}.off").readText().toLong() }.getOrDefault(0L)
        val cached = File(dir, "${song.id}.json")
        if (cached.exists()) {
            runCatching { json.decodeFromString(LyricsDoc.serializer(), cached.readText()) }.getOrNull()?.let {
                _state.value = LyricsState.Ready(it); return
            }
        }
        _state.value = LyricsState.Loading
        val doc = withContext(Dispatchers.IO) { fetch(song) }
        if (currentId != song.id) return
        _state.value = if (doc != null) {
            runCatching { cached.writeText(json.encodeToString(LyricsDoc.serializer(), doc)) }
            com.ykwim.plugins.Plugins.emit("lyrics.found", mapOf("track" to song, "provider" to doc.source, "sync" to if (doc.wordSynced) "word" else if (doc.synced) "line" else "none"))
            LyricsState.Ready(doc)
        } else LyricsState.NotFound
    }

    /** Throw away the cached pick and search again. */
    suspend fun refetch(song: Song) {
        File(dir, "${song.id}.json").delete(); currentId = null; load(song)
    }

    private suspend fun fetch(song: Song): LyricsDoc? = coroutineScope {
        val q = Query(cleanTitle(song.title), cleanArtist(song.artist), song.durationSec)
        val enabled = Prefs.lyricsSources.value.split(',')
        val jobs = (sources + com.ykwim.plugins.Plugins.lyricSources()).map { it.first }.filter { it in enabled }.map { key ->
            key to async {
                val t0 = System.currentTimeMillis()
                val r = withTimeoutOrNull(9000) {
                    runCatching {
                        when (key) {
                            "better" -> better(q); "kugou" -> kugou(q); "netease" -> netease(q); "lrclib" -> lrclib(q)
                            else -> com.ykwim.plugins.Plugins.lyrics(key, song)
                        }
                    }.onFailure { com.ykwim.util.Log.w("lyrics", "$key failed", it) }.getOrNull()
                }
                com.ykwim.util.Log.d("lyrics", "$key → " + (r?.let { "${it.lines.size} lines" + (if (it.wordSynced) ", word-synced" else if (it.synced) ", line-synced" else ", plain") } ?: "nothing") + " · ${System.currentTimeMillis() - t0} ms")
                r
            }
        }
        if (jobs.isEmpty()) return@coroutineScope null
        // Return as soon as any source has word-synced lyrics.
        val pending = jobs.map { it.second }.toMutableList()
        while (pending.isNotEmpty()) {
            val (done, doc) = select { pending.forEach { d -> d.onAwait { d to it } } }
            pending.remove(done)
            if (doc?.wordSynced == true) { pending.forEach { it.cancel() }; return@coroutineScope doc }
        }
        // Otherwise the richest result, ties going to the higher-priority source.
        jobs.mapNotNull { it.second.await() }.maxByOrNull { it.rank }
    }

    private data class Query(val title: String, val artist: String, val durationSec: Long)

    private val junk = Regex("""\s*[(\[](official|lyric|lyrics|audio|video|visualizer|music video|mv|hd|4k|explicit|clean|remaster|prod)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    fun cleanTitle(t: String) = t.replace(junk, "").replace(Regex("""\s*\|.*$"""), "").trim()
    fun cleanArtist(a: String) = a.removeSuffix(" - Topic").split(",", " & ", " x ", " feat", " ft.").first().trim()

    private fun get(url: String, vararg headers: Pair<String, String>): String? {
        val req = Request.Builder().url(url).apply { headers.forEach { header(it.first, it.second) } }
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) ykwim").build()
        return Http.client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null }
    }

    private fun JsonElement?.str(key: String) = (this as? JsonObject)?.get(key)?.let { (it as? JsonPrimitive)?.contentOrNull }
    private fun JsonElement?.num(key: String) = (this as? JsonObject)?.get(key)?.let { (it as? JsonPrimitive)?.longOrNull }
    private fun durOk(sec: Long?, q: Query) = q.durationSec <= 0 || sec == null || sec <= 0 || abs(sec - q.durationSec) <= 4

    // ---- Better Lyrics: TTML with per-syllable timing.
    private fun better(q: Query): LyricsDoc? {
        val url = "https://lyrics-api.boidu.dev/getLyrics".toHttpUrl().newBuilder()
            .addQueryParameter("s", q.title).addQueryParameter("a", q.artist)
            .apply { if (q.durationSec > 0) addQueryParameter("d", q.durationSec.toString()) }.build().toString()
        val body = get(url) ?: return null
        val ttml = if (body.trimStart().startsWith("<")) body
        else json.parseToJsonElement(body).let { it.str("ttml") ?: it.str("lyrics") } ?: return null
        return Parse.ttml(ttml, "Better Lyrics")
    }

    // ---- Kugou: encrypted KRC (word-synced).
    private val krcKey = intArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206, 210, 110, 105)

    private fun kugou(q: Query): LyricsDoc? {
        val search = get("https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json").addQueryParameter("keyword", "${q.artist} ${q.title}")
            .addQueryParameter("page", "1").addQueryParameter("pagesize", "8").build().toString()) ?: return null
        val info = json.parseToJsonElement(search).jsonObject["data"]?.jsonObject?.get("info")?.jsonArray ?: return null
        val hit = info.firstOrNull { durOk(it.num("duration"), q) } ?: return null
        val hash = hit.str("hash") ?: return null
        val cands = get("https://krcs.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1").addQueryParameter("man", "yes").addQueryParameter("client", "mobi")
            .addQueryParameter("hash", hash).addQueryParameter("duration", ((hit.num("duration") ?: 0) * 1000).toString())
            .build().toString()) ?: return null
        val c = json.parseToJsonElement(cands).jsonObject["candidates"]?.jsonArray?.firstOrNull() ?: return null
        val dl = get("https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1").addQueryParameter("client", "pc").addQueryParameter("fmt", "krc")
            .addQueryParameter("charset", "utf8").addQueryParameter("id", c.str("id") ?: return null)
            .addQueryParameter("accesskey", c.str("accesskey") ?: return null).build().toString()) ?: return null
        val content = json.parseToJsonElement(dl).str("content") ?: return null
        val bytes = Base64.decode(content, Base64.DEFAULT)
        if (bytes.size < 5) return null
        val enc = bytes.copyOfRange(4, bytes.size)
        for (i in enc.indices) enc[i] = (enc[i].toInt() xor krcKey[i % 16]).toByte()
        val inflater = Inflater().apply { setInput(enc) }
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) { val n = inflater.inflate(buf); if (n == 0 && inflater.needsInput()) break; out.write(buf, 0, n) }
        inflater.end()
        return Parse.krc(out.toString("UTF-8").removePrefix("\uFEFF"), "Kugou")
    }

    // ---- NetEase: YRC (word-synced) or LRC.
    private fun netease(q: Query): LyricsDoc? {
        val ref = "Referer" to "https://music.163.com/"
        val search = get("https://music.163.com/api/search/get".toHttpUrl().newBuilder()
            .addQueryParameter("s", "${q.title} ${q.artist}").addQueryParameter("type", "1")
            .addQueryParameter("limit", "8").build().toString(), ref) ?: return null
        val songs = json.parseToJsonElement(search).jsonObject["result"]?.jsonObject?.get("songs")?.jsonArray ?: return null
        val hit = songs.firstOrNull { durOk(it.num("duration")?.div(1000), q) } ?: return null
        val id = hit.num("id") ?: return null
        val lyr = get("https://music.163.com/api/song/lyric/v1?id=$id&lv=1&yv=1&tv=0&rv=0", ref) ?: return null
        val root = json.parseToJsonElement(lyr)
        (root as? JsonObject)?.get("yrc")?.str("lyric")?.let { y -> Parse.yrc(y, "NetEase")?.let { return it } }
        return (root as? JsonObject)?.get("lrc")?.str("lyric")?.let { Parse.lrc(it, "NetEase") }
    }

    // ---- LRCLIB: line-synced, sometimes enhanced; plain as last resort.
    private fun lrclib(q: Query): LyricsDoc? {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", q.title).addQueryParameter("artist_name", q.artist)
            .apply { if (q.durationSec > 0) addQueryParameter("duration", q.durationSec.toString()) }.build().toString()
        var obj: JsonElement? = get(url)?.let { json.parseToJsonElement(it) }
        if (obj.str("syncedLyrics") == null) {
            val s = get("https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", "${q.artist} ${q.title}").build().toString())
            val arr = s?.let { json.parseToJsonElement(it) } as? JsonArray
            obj = arr?.firstOrNull { it.str("syncedLyrics") != null && durOk(it.num("duration"), q) } ?: obj
        }
        obj.str("syncedLyrics")?.let { Parse.lrc(it, "LRCLIB")?.let { d -> return d } }
        return obj.str("plainLyrics")?.let { Parse.plain(it, "LRCLIB") }
    }
}
