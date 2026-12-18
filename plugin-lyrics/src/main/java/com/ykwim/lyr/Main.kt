package com.ykwim.lyr

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import java.util.function.Consumer
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * ykwim Lyrics: word-synced lyrics first (Better Lyrics, Unison, lrc.red TTML, Kugou KRC,
 * NetEase YRC), then LRCLIB's line-synced ones, then Genius plain text. Returns the raw format;
 * ykwim parses it.
 */
class Main(map: Map<String, Any?>) {
    @Suppress("UNCHECKED_CAST")
    private val logger = map["log"] as? Consumer<String>
    @Volatile private var settings = runCatching { JSONObject(map["settings"] as? String ?: "{}") }.getOrDefault(JSONObject())

    private class Q(val title: String, val artist: String, val durationSec: Long, val album: String = "", val videoId: String = "", val isrc: String = "")
    private class Found(val format: String, val content: String, val source: String)

    fun call(method: String, paramsJson: String): String {
        val p = runCatching { JSONObject(paramsJson) }.getOrDefault(JSONObject())
        return when (method) {
            "initialize" -> { p.optJSONObject("settings")?.let { settings = it }; JSONObject().put("capabilities", JSONArray(listOf("lyrics"))).toString() }
            "settings" -> { settings = p; "null" }
            "lyrics" -> lyrics(p.optJSONObject("query") ?: p)?.let { JSONObject().put("format", it.format).put("content", it.content).put("source", it.source).toString() } ?: "null"
            "close" -> "null"
            else -> throw UnsupportedOperationException("unknown method $method")
        }
    }

    private companion object { const val DEFAULT_ORDER = "better,unison,lrcred,kugou,netease,lrclib,genius" }

    private fun log(s: String) { runCatching { logger?.accept(s) } }

    private fun lyrics(q0: JSONObject): Found? {
        var title = cleanTitle(q0.optString("title"))
        var artist = cleanArtist(q0.optString("artist"))
        // Video titles: "Artist - Title".
        if (title.contains(" - ")) {
            val (a, t) = title.split(" - ", limit = 2)
            if (artist.isBlank() || a.contains(artist, true) || artist.contains(a.trim(), true)) { artist = cleanArtist(a); title = cleanTitle(t) }
        }
        val q = Q(title, artist, q0.optLong("durationMs") / 1000, q0.optString("album"), q0.optString("videoId"), q0.optString("isrc"))
        if (q.title.isBlank()) return null
        val order = settings.optString("order", "").ifBlank { DEFAULT_ORDER }.split(',').map { it.trim().lowercase() }
        for (src in order) {
            val r = runCatching {
                when (src) {
                    "better" -> better(q); "unison" -> unison(q); "lrcred", "lrc.red" -> lrcred(q)
                    "kugou" -> kugou(q); "netease" -> netease(q); "lrclib" -> lrclib(q); "genius" -> genius(q); else -> null
                }
            }.onFailure { log("W:$src: ${it.javaClass.simpleName} ${it.message}") }.getOrNull()
            if (r != null) { log("I:${q.artist} – ${q.title}: ${r.source}"); return r }
        }
        return null
    }

    private val junk = Regex("""\s*[(\[](official|lyric|lyrics|audio|video|visualizer|music video|mv|hd|4k|explicit|clean|remaster|prod)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private fun cleanTitle(t: String) = t.replace(junk, "").replace(Regex("""\s*\|.*$"""), "").trim()
    private fun cleanArtist(a: String) = a.removeSuffix(" - Topic").split(",", " & ", " x ", " feat", " ft.").first().trim()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun durOk(sec: Long, q: Q) = q.durationSec <= 0 || sec <= 0 || abs(sec - q.durationSec) <= 4

    private val UA = "Mozilla/5.0 (Linux; Android 14) ykwim"
    /** lrc.red asks clients to name themselves with a link. */
    private val NAMED_UA = "ykwim-lyrics/1.1 (+https://github.com/hsoowyk/ykwim)"

    private fun get(url: String, vararg headers: Pair<String, String>): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 6000; c.readTimeout = 8000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Encoding", "gzip")
            headers.forEach { c.setRequestProperty(it.first, it.second) }
            if (c.responseCode !in 200..299) return null
            val input = if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(c.inputStream) else c.inputStream
            return input.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { c.disconnect() }
    }

    // Better Lyrics: TTML with per-syllable timing.
    private fun better(q: Q): Found? {
        val body = get("https://lyrics-api.boidu.dev/getLyrics?s=${enc(q.title)}&a=${enc(q.artist)}" + (if (q.durationSec > 0) "&d=${q.durationSec}" else "")) ?: return null
        val ttml = if (body.trimStart().startsWith("<")) body else JSONObject(body).let { it.optString("ttml").ifEmpty { it.optString("lyrics") } }
        return if (ttml.contains("<p")) Found("ttml", ttml, "Better Lyrics") else null
    }

    // Kugou: encrypted KRC (word-synced).
    private val krcKey = intArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206, 210, 110, 105)

    private fun kugou(q: Q): Found? {
        val s = get("https://mobileservice.kugou.com/api/v3/search/song?format=json&keyword=${enc(q.artist + " " + q.title)}&page=1&pagesize=8") ?: return null
        val info = JSONObject(s).optJSONObject("data")?.optJSONArray("info") ?: return null
        val hit = (0 until info.length()).map { info.getJSONObject(it) }.firstOrNull { durOk(it.optLong("duration"), q) } ?: return null
        val cands = get("https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&hash=${hit.optString("hash")}&duration=${hit.optLong("duration") * 1000}") ?: return null
        val c = JSONObject(cands).optJSONArray("candidates")?.optJSONObject(0) ?: return null
        val dl = get("https://lyrics.kugou.com/download?ver=1&client=pc&fmt=krc&charset=utf8&id=${c.optString("id")}&accesskey=${c.optString("accesskey")}") ?: return null
        val bytes = Base64.getMimeDecoder().decode(JSONObject(dl).optString("content").ifEmpty { return null })
        if (bytes.size < 5) return null
        val e = bytes.copyOfRange(4, bytes.size)
        for (i in e.indices) e[i] = (e[i].toInt() xor krcKey[i % 16]).toByte()
        val inf = Inflater().apply { setInput(e) }
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (!inf.finished()) { val n = inf.inflate(buf); if (n == 0 && inf.needsInput()) break; out.write(buf, 0, n) }
        inf.end()
        val krc = out.toString("UTF-8").removePrefix("\uFEFF")
        return if (krc.contains('<')) Found("krc", krc, "Kugou") else null
    }

    // NetEase: YRC (word-synced) or LRC.
    private fun netease(q: Q): Found? {
        val ref = "Referer" to "https://music.163.com/"
        val s = get("https://music.163.com/api/search/get?s=${enc(q.title + " " + q.artist)}&type=1&limit=8", ref) ?: return null
        val songs = JSONObject(s).optJSONObject("result")?.optJSONArray("songs") ?: return null
        val hit = (0 until songs.length()).map { songs.getJSONObject(it) }.firstOrNull { durOk(it.optLong("duration") / 1000, q) } ?: return null
        val root = JSONObject(get("https://music.163.com/api/song/lyric/v1?id=${hit.optLong("id")}&lv=1&yv=1&tv=0&rv=0", ref) ?: return null)
        root.optJSONObject("yrc")?.optString("lyric")?.takeIf { it.isNotBlank() }?.let { return Found("yrc", it, "NetEase") }
        return root.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.contains('[') }?.let { Found("lrc", it, "NetEase") }
    }

    // LRCLIB: line-synced, sometimes enhanced; plain as last resort.
    private fun lrclib(q: Q): Found? {
        var o: JSONObject? = get("https://lrclib.net/api/get?track_name=${enc(q.title)}&artist_name=${enc(q.artist)}" + (if (q.durationSec > 0) "&duration=${q.durationSec}" else ""))?.let { JSONObject(it) }
        if (o?.optString("syncedLyrics").isNullOrBlank() || o?.isNull("syncedLyrics") == true) {
            val arr = get("https://lrclib.net/api/search?q=${enc(q.artist + " " + q.title)}")?.let { JSONArray(it) }
            if (arr != null) o = (0 until arr.length()).map { arr.getJSONObject(it) }
                .firstOrNull { !it.isNull("syncedLyrics") && durOk(it.optLong("duration"), q) } ?: o
        }
        o ?: return null
        if (!o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotBlank()) return Found("lrc", o.optString("syncedLyrics"), "LRCLIB")
        if (!o.isNull("plainLyrics") && o.optString("plainLyrics").isNotBlank()) return Found("plain", o.optString("plainLyrics"), "LRCLIB")
        return null
    }

    private fun same(a: String, b: String): Boolean {
        fun n(x: String) = x.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
        val x = n(a); val y = n(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x))
    }

    // Unison (Better Lyrics community): TTML, by video id first, then by name.
    private fun unison(q: Q): Found? {
        val base = "https://unison.boidu.dev/lyrics"
        val urls = buildList {
            if (q.videoId.isNotBlank()) add("$base?v=${enc(q.videoId)}")
            add("$base?song=${enc(q.title)}&artist=${enc(q.artist)}" +
                (if (q.album.isNotBlank()) "&album=${enc(q.album)}" else "") +
                (if (q.durationSec > 0) "&duration=${q.durationSec}" else ""))
        }
        for (u in urls) {
            val o = JSONObject(get(u) ?: continue)
            if (!o.optBoolean("success")) continue
            val d = o.optJSONObject("data") ?: continue
            val text = d.optString("lyrics").takeIf { it.isNotBlank() } ?: continue
            val by = d.optJSONObject("submitter")?.optString("displayName").orEmpty()
            return Found(d.optString("format"), text, if (by.isNotBlank()) "Unison · $by" else "Unison")
        }
        return null
    }

    // lrc.red: word-timed TTML by ISRC (credit lrc.red where shown).
    private fun lrcred(q: Q): Found? {
        val ua = "User-Agent" to NAMED_UA
        var isrc = q.isrc
        if (isrc.isBlank()) {
            val s = get("https://lrc.red/search.json?q=${enc(q.artist + " " + q.title)}", ua) ?: return null
            val hits = JSONObject(s).optJSONArray("hits") ?: return null
            val all = (0 until hits.length()).map { hits.getJSONObject(it) }
                .filter { same(it.optString("title"), q.title) && durOk(it.optDouble("duration", 0.0).toLong(), q) }
            val hit = all.firstOrNull { !it.has("byModel") || it.isNull("byModel") || it.optString("byModel").isBlank() } ?: all.firstOrNull() ?: return null
            isrc = hit.optString("isrc").ifBlank { return null }
        }
        get("https://lrc.red/s/${enc(isrc)}.ttml", ua)?.takeIf { it.contains("<p") }?.let { return Found("ttml", it, "lrc.red") }
        return get("https://lrc.red/s/${enc(isrc)}.lrc", ua)?.takeIf { it.contains('[') }?.let { Found("lrc", it, "lrc.red") }
    }

    // Genius: unsynced text from the song page; last resort.
    private fun genius(q: Q): Found? {
        val s = get("https://genius.com/api/search/song?per_page=10&q=${enc(q.artist + " " + q.title)}") ?: return null
        val hits = JSONObject(s).optJSONObject("response")?.optJSONArray("sections")?.optJSONObject(0)?.optJSONArray("hits") ?: return null
        val res = (0 until hits.length()).mapNotNull { hits.getJSONObject(it).optJSONObject("result") }
        val hit = res.firstOrNull { same(it.optString("title"), q.title) && same(it.optJSONObject("primary_artist")?.optString("name").orEmpty(), q.artist) }
            ?: res.firstOrNull { same(it.optString("title"), q.title) } ?: return null
        val page = get(hit.optString("url").ifBlank { return null }) ?: return null
        val text = geniusText(page).takeIf { it.isNotBlank() } ?: return null
        return Found("plain", text, "Genius")
    }

    private fun geniusText(html: String): String {
        val out = StringBuilder()
        val tag = Regex("""<(/?)div\b[^>]*>""", RegexOption.IGNORE_CASE)
        var from = 0
        while (true) {
            val at = html.indexOf("data-lyrics-container=\"true\"", from).takeIf { it >= 0 } ?: break
            val start = html.indexOf('>', at) + 1
            var depth = 1; var end = html.length
            for (m in tag.findAll(html, start)) {
                depth += if (m.groupValues[1].isEmpty()) 1 else -1
                if (depth == 0) { end = m.range.first; break }
            }
            out.append(html, start, end).append("<br>")
            from = end
        }
        if (out.isEmpty()) return ""
        // Drop the "N Contributors / Translations" header Genius puts inside the container.
        val body = out.toString().replace(Regex("""<div[^>]*data-exclude-from-selection="true"[^>]*>.*?</div>""", RegexOption.DOT_MATCHES_ALL), "")
        return body.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .let(::unescape)
            .lines().map { it.trim() }.joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n").trim()
    }

    private fun unescape(s: String): String = Regex("""&(#x?[0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp);""").replace(s) {
        when (val e = it.groupValues[1]) {
            "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "
            else -> runCatching { String(Character.toChars(if (e[1] == 'x' || e[1] == 'X') e.substring(2).toInt(16) else e.substring(1).toInt())) }.getOrDefault(it.value)
        }
    }
}
