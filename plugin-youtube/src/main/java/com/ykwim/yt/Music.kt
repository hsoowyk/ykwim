package com.ykwim.yt

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * YouTube Music's own web API (WEB_REMIX): home, charts, radio ("up next"), library, likes and
 * the account. Parsing walks the JSON for item renderers instead of trusting exact paths.
 */
class Music(private val host: Host) {
    private val origin = "https://music.youtube.com"
    @Volatile private var clientVersion = "1.20251208.03.00"
    @Volatile var visitorData: String? = null; private set
    @Volatile private var booted = false

    /** Pull the live client version from the web page once, so requests look current. */
    fun boot() {
        if (booted) return
        booted = true
        runCatching {
            val html = Net.get(origin).body
            Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(html)?.let { clientVersion = it.groupValues[1] }
            Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)?.let { visitorData = it.groupValues[1] }
        }.onFailure { host.log("W:boot: ${it.message}") }
    }

    fun authHeader(cookie: String, origin: String): String? {
        val sapisid = Regex("""(?:^|;\s*)(?:__Secure-3PAPISID|SAPISID)=([^;]+)""").find(cookie)?.groupValues?.get(1) ?: return null
        val ts = System.currentTimeMillis() / 1000
        val sha = MessageDigest.getInstance("SHA-1").digest("$ts $sapisid $origin".toByteArray()).joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha"
    }

    fun call(endpoint: String, extra: JSONObject = JSONObject(), signed: Boolean = true): JSONObject {
        boot()
        val body = JSONObject(extra.toString())
        body.put("context", obj("client" to obj(
            "clientName" to "WEB_REMIX", "clientVersion" to clientVersion, "hl" to host.lang, "gl" to host.country,
            "visitorData" to visitorData,
        )))
        val cookie = host.cookie.takeIf { signed && it.contains("SAPISID") }
        val headers = buildMap {
            put("Origin", origin); put("Referer", "$origin/"); put("X-Origin", origin); put("X-Goog-AuthUser", "0")
            put("X-YouTube-Client-Name", "67"); put("X-YouTube-Client-Version", clientVersion)
            visitorData?.let { put("X-Goog-Visitor-Id", it) }
            if (cookie != null) { put("Cookie", cookie); authHeader(cookie, origin)?.let { put("Authorization", it) } }
        }
        val r = Net.post("$origin/youtubei/v1/$endpoint?prettyPrint=false", body.toString(), headers)
        if (r.code !in 200..299) error("YouTube Music said ${r.code}")
        return JSONObject(r.body)
    }

    fun browse(id: String, params: String? = null) = call("browse", obj("browseId" to id, "params" to params))

    // ── features ──

    fun home(): List<JSONObject> {
        val home = runCatching { shelves(browse("FEmusic_home")) }.onFailure { host.log("W:home: ${it.message}") }.getOrDefault(emptyList())
        val charts = runCatching { shelves(browse("FEmusic_charts")) }.getOrDefault(emptyList())
            .map { s -> s.put("title", "Charts · " + s.str("title")) }
        return home + charts
    }

    /** The radio YouTube Music itself plays after a song: the "RDAMVM" mix of the watch endpoint. */
    fun radio(videoId: String): List<JSONObject> {
        val r = call("next", obj("videoId" to videoId, "playlistId" to "RDAMVM$videoId", "isAudioOnly" to true, "enablePersistentPlaylistPanel" to true))
        val out = mutableListOf<JSONObject>()
        walk(r) { k, v ->
            if (k == "playlistPanelVideoRenderer") { panel(v)?.let { if (it.str("videoId") != videoId) out += it }; true } else false
        }
        return out.distinctBy { it.str("videoId") }
    }

    fun account(): JSONObject? {
        if (!host.cookie.contains("SAPISID")) return null
        val r = call("account/account_menu")
        val h = find(r, "activeAccountHeaderRenderer").firstOrNull() ?: return null
        val name = text(h.optJSONObject("accountName")) ?: return null
        return obj("name" to name, "avatar" to thumbs(h.opt("accountPhoto")))
    }

    fun like(videoId: String, on: Boolean) {
        if (!host.cookie.contains("SAPISID")) return
        call(if (on) "like/like" else "like/removelike", obj("target" to obj("videoId" to videoId)))
    }

    /** Library playlists, with "Liked songs" first. */
    fun playlists(): List<JSONObject> {
        if (!host.cookie.contains("SAPISID")) return emptyList()
        val lists = items(browse("FEmusic_liked_playlists")).filter { it.optString("kind") != "" && it.has("subtitle") && !it.str("id").endsWith("list=LM") }
        val liked = obj("id" to "https://www.youtube.com/playlist?list=LM", "kind" to "playlist", "title" to "Liked songs", "subtitle" to "Your likes on YouTube Music", "cover" to "")
        return listOf(liked) + lists
    }

    /** A playlist through the signed-in web API (private playlists, Liked songs). */
    fun playlist(listId: String): JSONObject {
        val r = browse("VL$listId")
        val header = find(r, "musicResponsiveHeaderRenderer").firstOrNull() ?: find(r, "musicDetailHeaderRenderer").firstOrNull()
        val tracks = items(r).filter { it.has("videoId") }
        return obj("title" to (text(header?.optJSONObject("title")) ?: if (listId == "LM") "Liked songs" else ""),
            "subtitle" to "${tracks.size} songs", "cover" to upscale(thumbs(header)), "tracks" to tracks)
    }

    // ── search (YouTube Music's own, like ytmusicapi) ──

    private val searchParams = mapOf(
        "songs" to "EgWKAQIIAWoMEA4QChADEAQQCRAF", "videos" to "EgWKAQIQAWoMEA4QChADEAQQCRAF",
        "albums" to "EgWKAQIYAWoMEA4QChADEAQQCRAF", "artists" to "EgWKAQIgAWoMEA4QChADEAQQCRAF",
        "playlists" to "Eg-KAQwIABAAGAAgACgBMABqChAEEAMQCRAFEAo%3D",
    )

    /** "All" (no filter): the Songs/Videos/Albums/Artists/Playlists shelves. One filter: a paged list. */
    fun search(q: String, filter: String, page: String): JSONObject {
        val params = searchParams[filter]
        if (params == null) {
            val shelves = shelves(call("search", obj("query" to q)))
            fun shelf(vararg words: String) = shelves.filter { s -> words.any { s.str("title").contains(it, true) } }
            val songs = shelf("song", "top result").flatMap { it.list("tracks") }.filter { it.str("kind") == "song" }
            val videos = shelf("video").flatMap { it.list("tracks") }.onEach { it.put("kind", "video") }
            return obj(
                "tracks" to (songs.take(8) + videos.take(10)).distinctBy { it.str("videoId") },
                "collections" to (shelf("album") + shelf("playlist")).flatMap { it.list("collections") },
                "artists" to shelf("artist").flatMap { it.list("artists") },
            )
        }
        val r = if (page.isEmpty()) call("search", obj("query" to q, "params" to java.net.URLDecoder.decode(params, "UTF-8")))
        else call("search", obj("continuation" to page))
        val list = items(r)
        if (filter == "videos") list.forEach { if (it.has("videoId")) it.put("kind", "video") }
        if (filter == "songs") list.forEach { if (it.has("videoId")) it.put("kind", "song") }
        val next = find(r, "nextContinuationData").firstOrNull()?.str("continuation")
            ?: find(r, "continuationCommand").firstOrNull()?.str("token") ?: ""
        return obj(
            "tracks" to list.filter { it.has("videoId") },
            "collections" to list.filter { it.has("kind") && !it.has("videoId") && it.str("kind") != "artist" },
            "artists" to list.filter { it.str("kind") == "artist" },
            "next" to next,
        )
    }

    /**
     * A YouTube Music artist page: top songs, the discography split by kind (albums, singles & EPs,
     * appearances, compilations), videos, similar artists, the about text, monthly audience and
     * subscribers, and the artist's own radio and shuffle mixes. Every shelf also says what it is
     * (`kind`) and where its full list is (`more`, an `explore` id).
     */
    fun artist(channelId: String): JSONObject {
        val r = browse(channelId)
        val h = find(r, "musicImmersiveHeaderRenderer").firstOrNull() ?: find(r, "musicVisualHeaderRenderer").firstOrNull()
        val name = text(h?.optJSONObject("title")).orEmpty()
        val shelves = shelves(r).onEach { it.put("kind", artistShelfKind(it.str("title"), it)) }
        fun of(kind: String) = shelves.filter { it.str("kind") == kind }
        val songsShelf = of("songs").firstOrNull()
        val top = songsShelf?.list("tracks").orEmpty()
        val subs = text(find(h, "subscriberCountText").firstOrNull() ?: find(h, "subscriberCountWithSubscribeText").firstOrNull())
        val banner = thumbs(h?.opt("thumbnail"))
        val radio = find(h?.optJSONObject("startRadioButton"), "watchEndpoint").firstNotNullOfOrNull { it.str("playlistId").ifEmpty { null } }
        val shuffle = find(h?.optJSONObject("playButton"), "watchPlaylistEndpoint").firstNotNullOfOrNull { it.str("playlistId").ifEmpty { null } }
        fun mix(id: String?, title: String) = id?.let { obj("id" to "https://www.youtube.com/playlist?list=$it", "kind" to "playlist", "title" to title, "subtitle" to name, "cover" to upscale(banner, 540)) }
        fun cols(kind: String) = of(kind).flatMap { it.list("collections") }.distinctBy { it.str("id") }
        return obj(
            "name" to name, "cover" to upscale(banner, 540), "banner" to upscale(banner, 1440),
            "description" to (text(h?.optJSONObject("description")) ?: ""),
            "subscribers" to parseCount(subs),
            "listeners" to parseCount(text(h?.optJSONObject("monthlyListenerCount"))),
            "tracks" to top.onEach { it.put("kind", "song") },
            "songsMore" to songsShelf?.str("more")?.ifEmpty { null },
            "albums" to cols("albums"), "singles" to cols("singles"),
            "appearances" to cols("appearances"), "compilations" to cols("compilations"),
            "playlists" to cols("playlists"),
            "videos" to of("videos").flatMap { it.list("tracks") }.onEach { it.put("kind", "video") },
            "similar" to of("similar").flatMap { it.list("artists") },
            "radio" to mix(radio, "$name radio"), "shuffle" to mix(shuffle, "Shuffle $name"),
            "more" to obj(*shelves.filter { it.str("more").isNotEmpty() && it.str("kind") != "songs" }.map { it.str("kind") to it.str("more") }.distinctBy { it.first }.toTypedArray()),
            "sections" to shelves.filter { it !== songsShelf },
        )
    }

    /** What an artist-page shelf holds, from its title (English UI) and contents. */
    internal fun artistShelfKind(title: String, shelf: JSONObject): String {
        val t = title.lowercase()
        return when {
            t.contains("fans") || t.contains("similar") || t.contains("also like") || t.contains("related") -> "similar"
            (shelf.optJSONArray("artists")?.length() ?: 0) > 0 && (shelf.optJSONArray("collections")?.length() ?: 0) == 0 -> "similar"
            t.contains("single") || Regex("""\beps?\b""").containsMatchIn(t) -> "singles"
            t.contains("compilation") -> "compilations"
            t.contains("appears on") || t.contains("featured on") || t.contains("featuring") -> "appearances"
            t.contains("album") -> "albums"
            t.contains("live") -> "live"
            t.contains("playlist") -> "playlists"
            t.contains("video") -> "videos"
            t.contains("song") -> "songs"
            (shelf.optJSONArray("tracks")?.length() ?: 0) > 0 -> "songs"
            else -> "other"
        }
    }

    /** A mix or radio playlist ("RD…") through the watch queue: NewPipe can't open those. */
    fun mix(playlistId: String, pages: Int = 3): JSONObject {
        val out = mutableListOf<JSONObject>()
        var r = call("next", obj("playlistId" to playlistId, "isAudioOnly" to true, "enablePersistentPlaylistPanel" to true))
        var title = text(find(r, "playlistPanelRenderer").firstOrNull()?.optJSONObject("title")).orEmpty()
        repeat(pages) {
            walk(r) { k, v -> if (k == "playlistPanelVideoRenderer") { panel(v)?.let { out += it }; true } else false }
            val token = find(r, "nextRadioContinuationData").firstOrNull()?.str("continuation")?.ifEmpty { null }
                ?: find(r, "nextContinuationData").firstOrNull()?.str("continuation")?.ifEmpty { null } ?: return@repeat
            r = runCatching { call("next", obj("continuation" to token, "playlistId" to playlistId, "isAudioOnly" to true, "enablePersistentPlaylistPanel" to true)) }.getOrNull() ?: return@repeat
        }
        val tracks = out.distinctBy { it.str("videoId") }
        if (title.isEmpty()) title = "Mix"
        return obj("title" to title, "subtitle" to "${tracks.size} songs", "cover" to (tracks.firstOrNull()?.str("cover") ?: ""), "tracks" to tracks)
    }

    internal fun parseCount(s: String?): Long {
        val m = Regex("""([\d.,]+)\s*([KMB]?)""").find(s ?: return -1) ?: return -1
        val n = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return -1
        return (n * when (m.groupValues[2]) { "K" -> 1e3; "M" -> 1e6; "B" -> 1e9; else -> 1.0 }).toLong()
    }

    internal fun JSONObject.list(k: String): List<JSONObject> = optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    // ── parsing ──

    private val shelfKeys = setOf("musicCarouselShelfRenderer", "musicShelfRenderer", "gridRenderer", "musicPlaylistShelfRenderer")

    fun shelves(root: JSONObject): List<JSONObject> {
        val found = mutableListOf<JSONObject>()
        walk(root) { k, v -> if (k in shelfKeys) { found += v; true } else false }
        return found.mapNotNull { s ->
            val header = s.optJSONObject("header") ?: JSONObject()
            val title = text(find(header, "title").firstOrNull()) ?: text(s.optJSONObject("title")) ?: ""
            val list = items(s.opt("contents") ?: s.opt("items") ?: return@mapNotNull null)
            if (list.isEmpty()) return@mapNotNull null
            obj("title" to title,
                "tracks" to list.filter { it.has("videoId") },
                "collections" to list.filter { it.has("kind") && !it.has("videoId") && it.str("kind") != "artist" },
                "artists" to list.filter { it.str("kind") == "artist" },
                "more" to moreId(header, s))
        }
    }

    /** The "More" / "See all" of a shelf as an `explore` id ("b:<browseId>[:<params>]"). */
    private fun moreId(header: JSONObject, shelf: JSONObject): String? {
        val be = find(header.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.optJSONObject("moreContentButton") ?: header, "browseEndpoint").firstOrNull()
            ?: find(shelf.optJSONObject("bottomEndpoint"), "browseEndpoint").firstOrNull() ?: shelf.optJSONObject("bottomEndpoint")?.optJSONObject("browseEndpoint")
            ?: return null
        return browseRef(be)
    }

    /** "b:<browseId>[:<params>]" for a browse endpoint, so the app can open it with `explore`. */
    fun browseRef(be: JSONObject): String? {
        val id = be.str("browseId").ifEmpty { return null }
        val params = be.str("params")
        return if (params.isEmpty()) "b:$id" else "b:$id:$params"
    }

    /** Tracks (have videoId), collections (kind album/playlist) and artists (kind artist). */
    fun items(root: Any): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        walk(root) { k, v ->
            when (k) {
                "musicResponsiveListItemRenderer" -> { responsive(v)?.let { out += it }; true }
                "musicTwoRowItemRenderer" -> { twoRow(v)?.let { out += it }; true }
                else -> false
            }
        }
        return out
    }

    internal fun panel(o: JSONObject): JSONObject? {
        val id = o.str("videoId").ifEmpty { return null }
        val title = text(o.optJSONObject("title")) ?: return null
        val by = runs(o.optJSONObject("longBylineText") ?: o.optJSONObject("shortBylineText"))
        val artist = by.filter { it.second?.startsWith("UC") == true }.joinToString(", ") { it.first }.ifBlank { by.firstOrNull()?.first.orEmpty() }
        val album = by.firstOrNull { it.second?.startsWith("MPRE") == true }?.first.orEmpty()
        val video = isVideo(find(o, "watchEndpointMusicConfig").firstOrNull()?.str("musicVideoType").orEmpty())
        return track(id, title, artist, upscale(thumbs(o.opt("thumbnail"))), dur(text(o.optJSONObject("lengthText"))), if (video) "video" else "song", album)
    }

    private fun isVideo(type: String) = type == "MUSIC_VIDEO_TYPE_UGC" || type == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"

    private fun responsive(o: JSONObject): JSONObject? = responsive0(o)?.also { r ->
        // Chart rows: position and whether it went up or down.
        val idx = o.optJSONObject("customIndexColumn")?.optJSONObject("musicCustomIndexColumnRenderer") ?: return@also
        text(idx.optJSONObject("text"))?.trim()?.toIntOrNull()?.let { r.put("rank", it) }
        when (idx.optJSONObject("icon")?.str("iconType").orEmpty()) {
            "ARROW_DROP_UP" -> r.put("trend", "up")
            "ARROW_DROP_DOWN" -> r.put("trend", "down")
            "ARROW_CHART_NEUTRAL", "" -> r.put("trend", "same")
            else -> r.put("trend", "new")
        }
    }

    private fun responsive0(o: JSONObject): JSONObject? {
        val cols = o.optJSONArray("flexColumns")?.let { a -> (0 until a.length()).map { find(a.opt(it), "text").firstOrNull() } } ?: return null
        val title = text(cols.getOrNull(0)) ?: return null
        val sub = runs(cols.getOrNull(1))
        val thumb = upscale(thumbs(o.opt("thumbnail")))
        val videoId = find(o, "playlistItemData").firstOrNull()?.str("videoId")?.ifEmpty { null }
            ?: find(o, "watchEndpoint").firstNotNullOfOrNull { it.str("videoId").ifEmpty { null } }
        if (videoId != null) {
            val artist = sub.filter { it.second?.startsWith("UC") == true }.joinToString(", ") { it.first }.ifBlank { sub.firstOrNull()?.first.orEmpty() }
            val album = sub.firstOrNull { it.second?.startsWith("MPRE") == true }?.first.orEmpty()
            val d = cols.drop(1).flatMap { runs(it) }.map { it.first }.lastOrNull { Regex("""^\d+:\d{2}(:\d{2})?$""").matches(it) }
                ?: text(find(o, "fixedColumns").firstOrNull()?.let { find(it, "text").firstOrNull() })
            val type = find(o, "watchEndpointMusicConfig").firstOrNull()?.str("musicVideoType").orEmpty()
            return track(videoId, title, artist, thumb, dur(d), if (isVideo(type)) "video" else "song", album)
        }
        return browseItem(o, title, sub.joinToString("") { it.first }, thumb)
    }

    private fun twoRow(o: JSONObject): JSONObject? {
        val title = text(o.optJSONObject("title")) ?: return null
        val sub = runs(o.optJSONObject("subtitle"))
        val thumb = upscale(thumbs(o.opt("thumbnailRenderer")))
        val watch = o.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val videoId = watch?.str("videoId")?.ifEmpty { null }
        if (videoId != null) {
            val artist = sub.filter { it.second?.startsWith("UC") == true }.joinToString(", ") { it.first }
                .ifBlank { sub.lastOrNull { it.first.isNotBlank() && it.first.trim() != "•" }?.first.orEmpty() }
            val type = find(o, "watchEndpointMusicConfig").firstOrNull()?.str("musicVideoType").orEmpty()
            return track(videoId, title, artist, thumb, 0, if (isVideo(type)) "video" else "song")
        }
        return browseItem(o, title, sub.joinToString("") { it.first }, thumb)
    }

    private fun browseItem(o: JSONObject, title: String, subtitle: String, thumb: String): JSONObject? {
        val be = find(o, "browseEndpoint").firstOrNull() ?: return null
        val id = be.str("browseId").ifEmpty { return null }
        val type = find(be, "browseEndpointContextMusicConfig").firstOrNull()?.str("pageType").orEmpty()
        return when {
            id.startsWith("UC") || type.contains("ARTIST") ->
                obj("id" to "https://www.youtube.com/channel/$id", "kind" to "artist", "name" to title, "cover" to thumb, "subtitle" to subtitle.ifEmpty { null })
            id.startsWith("MPREb") || type.contains("ALBUM") -> {
                val list = find(o, "watchPlaylistEndpoint").firstNotNullOfOrNull { it.str("playlistId").ifEmpty { null } }
                    ?: find(o, "watchEndpoint").firstNotNullOfOrNull { it.str("playlistId").ifEmpty { null } } ?: return null
                val parts = subtitle.split('•').map { it.trim() }.filter { it.isNotEmpty() }
                obj("id" to "https://www.youtube.com/playlist?list=$list", "kind" to "album", "title" to title, "subtitle" to subtitle, "cover" to thumb,
                    "browseId" to id,
                    "type" to parts.firstOrNull { it.equals("Album", true) || it.equals("Single", true) || it.equals("EP", true) }?.lowercase(),
                    "year" to parts.firstNotNullOfOrNull { p -> p.takeIf { Regex("""^(19|20)\d{2}$""").matches(it) }?.toInt() })
            }
            id.startsWith("VL") -> obj("id" to "https://www.youtube.com/playlist?list=${id.removePrefix("VL")}", "kind" to "playlist", "title" to title, "subtitle" to subtitle, "cover" to thumb)
            else -> null
        }
    }

    private fun dur(s: String?): Long = s?.split(':')?.fold(0L) { acc, p -> acc * 60 + (p.trim().toLongOrNull() ?: return 0) } ?: 0

    internal fun runs(e: Any?): List<Pair<String, String?>> {
        val a = (e as? JSONObject)?.optJSONArray("runs") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val r = a.optJSONObject(i) ?: return@mapNotNull null
            val t = r.str("text").ifEmpty { return@mapNotNull null }
            t to find(r, "browseEndpoint").firstOrNull()?.str("browseId")
        }
    }

    fun text(e: Any?): String? {
        val o = e as? JSONObject ?: return null
        o.str("simpleText").ifEmpty { null }?.let { return it }
        return runs(o).joinToString("") { it.first }.ifBlank { null }
    }

    fun thumbs(e: Any?): String {
        val a = findAll(e ?: return "", "thumbnails").firstOrNull() as? JSONArray ?: return ""
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.str("url")?.ifEmpty { null } }.lastOrNull().orEmpty()
    }
}
