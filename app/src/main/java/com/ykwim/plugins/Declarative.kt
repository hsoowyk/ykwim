package com.ykwim.plugins

import com.ykwim.lyrics.LyricsDoc
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray

/** JSON-only plugins: endpoints + field mapping (meofishes docs/plugins/declarative.md). */
internal class Declarative(p: Plugin) : Runtime(p) {
    private val m = p.manifest

    companion object {
        fun caps(m: Manifest): Set<Cap> = buildSet {
            m.source?.let { s ->
                if (s.search != null) add(Cap.SEARCH)
                if (s.home != null) add(Cap.HOME)
                if (s.recommend != null) add(Cap.RECOMMEND)
                if (s.resolver != "match") add(Cap.STREAM)
            }
            if (m.lyrics != null) add(Cap.LYRICS)
            if (m.artwork != null) add(Cap.ARTWORK)
        }
    }

    private fun vars(extra: Map<String, JsonElement> = emptyMap()): JsonObject = JsonObject(
        mapOf(
            "settings" to JsonObject(p.settings().mapValues { JsonPrimitive(it.value) }),
            "app" to JsonObject(mapOf("version" to JsonPrimitive(Plugins.appVersion), "userAgent" to JsonPrimitive(Plugins.userAgent), "platform" to JsonPrimitive("android"))),
        ) + extra
    )

    /** Make the request; JSON comes back parsed, anything else as a string. 404 → null. */
    private fun call(base: String, common: Map<String, String>, r: Req, vars: JsonObject, deadline: Long): JsonElement? {
        var u = render(r.url, vars, true)
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = render(base, vars, false).trimEnd('/') + "/" + u.trimStart('/')
        val headers = LinkedHashMap<String, String>()
        (common + r.headers).forEach { (k, v) -> headers[k] = render(v, vars, false) }
        val body = r.body.takeIf { it.isNotEmpty() }?.let { render(it, vars, false) }
        val res = Net.request(p, r.method, u, headers, body, headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value, deadline)
        if (res.status == 404) return null
        if (res.status >= 400) error("${r.method.ifEmpty { "GET" }} ${u.substringBefore('?')}: HTTP ${res.status}")
        return runCatching { Manifest.json.parseToJsonElement(res.body) }.getOrElse { JsonPrimitive(res.body) }
    }

    private fun mapValue(expr: String, item: JsonElement, vars: JsonObject): String =
        if (expr.contains("{{")) render(expr, JsonObject(vars + ("item" to item)), false) else lookup(item, expr).text()

    private fun list(ep: Endpoint, extra: Map<String, JsonElement>, deadline: Long): PResult {
        val src = m.source ?: return PResult.EMPTY
        val vars = vars(extra)
        val doc = call(src.baseUrl, src.headers, ep.req, vars, deadline) ?: return PResult.EMPTY
        val items = (lookup(doc, ep.items.ifEmpty { "$" }) as? JsonArray).orEmpty()
        val tracks = items.mapNotNull { item ->
            var id = ""; var title = ""; var artist = ""; var album = ""; var cover = ""; var stream = ""; var isrc = ""; var vid = ""; var dur = 0L
            val extra2 = LinkedHashMap<String, String>()
            ep.map.forEach { (field, expr) ->
                val s = mapValue(expr, item, vars)
                when (field) {
                    "id" -> id = s; "title" -> title = s; "artist" -> artist = s; "album" -> album = s; "cover" -> cover = s
                    "streamUrl" -> stream = s; "isrc" -> isrc = s; "videoId" -> vid = s
                    "durationMs" -> dur = s.toDoubleOrNull()?.toLong() ?: 0
                    "durationSec" -> dur = ((s.toDoubleOrNull() ?: 0.0) * 1000).toLong()
                    else -> extra2[field] = s
                }
            }
            if (title.isBlank()) null
            else PTrack(id.ifEmpty { stream }, m.id, title, artist, album, dur, cover, stream, isrc, vid, extra2)
        }
        return PResult("", tracks, emptyList())
    }

    override fun search(q: String, deadline: Long): PResult =
        m.source?.search?.let { list(it, mapOf("query" to JsonPrimitive(q)), deadline) } ?: PResult.EMPTY

    override fun home(deadline: Long): PResult = m.source?.home?.let { list(it, emptyMap(), deadline) } ?: PResult.EMPTY

    override fun recommend(t: PTrack, deadline: Long): PResult =
        m.source?.recommend?.let { list(it, mapOf("track" to t.json()), deadline) } ?: PResult.EMPTY

    override fun resolve(t: PTrack, deadline: Long): PStream? {
        val src = m.source ?: return null
        if (src.resolver == "match") return null
        var track = t
        if (t.source != m.id) { // "match": play another plugin's track by searching for it
            track = search("${t.artist} ${t.title}".trim(), deadline).tracks.firstOrNull() ?: return null
        }
        var u = track.streamUrl
        src.resolve?.let { r -> u = lookup(call(src.baseUrl, src.headers, r.req, vars(mapOf("track" to track.json())), deadline), r.path).text() }
        if (u.isEmpty()) return null
        return PStream(u, page = src.resolver == "ytdlp" || Match.looksLikePage(u))
    }

    override fun lyrics(q: LQuery, deadline: Long): LyricsDoc? {
        val ly = m.lyrics ?: return null
        val doc = call(ly.baseUrl, ly.headers, ly.request, vars(q.vars()), deadline) ?: return null
        val content = lookup(doc, ly.path).text()
        if (content.isBlank()) return null
        val format = if (ly.formatPath.isNotEmpty()) lookup(doc, ly.formatPath).text() else ly.format
        return Match.parseLyrics(format, content, ly.credit.ifBlank { p.name })
    }

    override fun artwork(q: LQuery, deadline: Long): String? {
        val aw = m.artwork ?: return null
        val doc = call(aw.baseUrl, aw.headers, aw.request, vars(q.vars()), deadline) ?: return null
        var u = lookup(doc, aw.path).text()
        if (u.isEmpty()) return null
        if (aw.replace.size == 2) u = u.replaceFirst(aw.replace[0], aw.replace[1])
        return u
    }
}

