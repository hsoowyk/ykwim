package com.ykwim.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.Locale

/** Something shown in a feed row. */
sealed interface FeedItem {
    data class S(val song: Song) : FeedItem
    data class A(val album: Album) : FeedItem
    data class R(val artist: Artist) : FeedItem
}

data class Shelf(val title: String, val items: List<FeedItem>)

/**
 * Talks to YouTube Music's own web API (WEB_REMIX) for the signed-in parts: home feed, likes,
 * library playlists, account name, charts. Parsing is deliberately loose: it walks the JSON
 * for the item renderers instead of trusting exact paths, which change often.
 */
object InnerTube {
    private const val ORIGIN = "https://music.youtube.com"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var clientVersion = "1.20250310.01.00"
    @Volatile private var visitorData: String? = null
    @Volatile private var bootstrapped = false

    private val gl get() = Locale.getDefault().country.ifBlank { "US" }

    /** Pull the live client version from the web page once so requests look current. */
    private fun bootstrap() {
        if (bootstrapped) return
        bootstrapped = true
        runCatching {
            val html = Http.client.newCall(Request.Builder().url(ORIGIN).header("User-Agent", UA).build()).execute().use { it.body.string() }
            Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(html)?.let { clientVersion = it.groupValues[1] }
            Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)?.let { visitorData = it.groupValues[1] }
        }
    }

    /** visitorData for other InnerTube clients (stream fallbacks). */
    fun visitor(): String? { bootstrap(); return visitorData }
    fun authHeader(cookie: String, origin: String): String? {
        val sapisid = Regex("""(?:^|;\s*)(?:__Secure-3PAPISID|SAPISID)=([^;]+)""").find(cookie)?.groupValues?.get(1) ?: return null
        val ts = System.currentTimeMillis() / 1000
        val sha = MessageDigest.getInstance("SHA-1").digest("$ts $sapisid $origin".toByteArray()).joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha"
    }

    private fun sapisidHash(cookie: String): String? {
        val sapisid = Regex("""(?:^|;\s*)(?:__Secure-3PAPISID|SAPISID)=([^;]+)""").find(cookie)?.groupValues?.get(1) ?: return null
        val ts = System.currentTimeMillis() / 1000
        val sha = MessageDigest.getInstance("SHA-1").digest("$ts $sapisid $ORIGIN".toByteArray()).joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha"
    }

    private suspend fun call(endpoint: String, extra: JsonObject.() -> JsonObject = { this }): JsonElement = withContext(Dispatchers.IO) {
        bootstrap()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX"); put("clientVersion", clientVersion)
                    put("hl", "en"); put("gl", gl)
                    visitorData?.let { put("visitorData", it) }
                }
            }
        }.extra()
        val cookie = Account.cookie.value
        val req = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", UA)
            .header("Origin", ORIGIN).header("Referer", "$ORIGIN/").header("X-Origin", ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("X-YouTube-Client-Name", "67").header("X-YouTube-Client-Version", clientVersion)
            .apply {
                if (cookie != null) {
                    header("Cookie", cookie)
                    sapisidHash(cookie)?.let { header("Authorization", it) }
                }
            }
            .build()
        Http.client.newCall(req).execute().use { res ->
            val text = res.body.string()
            if (!res.isSuccessful) error("YouTube said ${res.code}")
            json.parseToJsonElement(text)
        }
    }

    private fun JsonObject.with(key: String, value: String) = JsonObject(this + (key to JsonPrimitive(value)))

    suspend fun browse(id: String, params: String? = null): JsonElement =
        call("browse") { var o = with("browseId", id); if (params != null) o = o.with("params", params); o }

    // ---- Public API

    suspend fun accountName(): Account.Me? = runCatching {
        val r = call("account/account_menu")
        val header = find(r, "activeAccountHeaderRenderer").firstOrNull() ?: return null
        val name = text(header["accountName"]) ?: return null
        Account.Me(name, thumbs(header["accountPhoto"]))
    }.getOrNull()

    suspend fun home(): List<Shelf> = shelves(browse("FEmusic_home"))

    suspend fun charts(): List<Shelf> = shelves(browse("FEmusic_charts"))

    suspend fun likedSongs(): List<Song> = items(browse("VLLM")).mapNotNull { (it as? FeedItem.S)?.song }

    suspend fun libraryPlaylists(): List<Album> = items(browse("FEmusic_liked_playlists")).mapNotNull { (it as? FeedItem.A)?.album }
        .filter { !it.url.endsWith("list=LM") }

    suspend fun like(videoId: String, on: Boolean) {
        call(if (on) "like/like" else "like/removelike") { JsonObject(this + ("target" to buildJsonObject { put("videoId", videoId) })) }
    }

    // ---- Parsing

    private val shelfKeys = setOf("musicCarouselShelfRenderer", "musicShelfRenderer", "gridRenderer", "musicPlaylistShelfRenderer")

    private fun shelves(root: JsonElement): List<Shelf> {
        val found = mutableListOf<JsonObject>()
        fun go(e: JsonElement) {
            when (e) {
                is JsonObject -> for ((k, v) in e) if (k in shelfKeys && v is JsonObject) found += v else go(v)
                is JsonArray -> e.forEach { go(it) }
                else -> {}
            }
        }
        go(root)
        return found.mapNotNull { shelf ->
            val title = text(find(shelf["header"] ?: JsonObject(emptyMap()), "title").firstOrNull()) ?: text(shelf["title"]) ?: ""
            val items = items(shelf["contents"] ?: shelf["items"] ?: return@mapNotNull null)
            if (items.isEmpty()) null else Shelf(title, items)
        }
    }

    fun items(root: JsonElement): List<FeedItem> {
        val list = mutableListOf<FeedItem>()
        walk(root) { k, v ->
            when (k) {
                "musicResponsiveListItemRenderer" -> responsive(v)?.let { list += it }
                "musicTwoRowItemRenderer" -> twoRow(v)?.let { list += it }
            }
        }
        return list
    }

    private fun responsive(o: JsonObject): FeedItem? {
        val cols = (o["flexColumns"] as? JsonArray)?.map { col -> find(col, "text").firstOrNull() } ?: return null
        val title = text(cols.getOrNull(0)) ?: return null
        val sub = runs(cols.getOrNull(1))
        val thumb = Repo.upscale(thumbs(o["thumbnail"]))
        val videoId = str(find(o, "playlistItemData").firstOrNull()?.get("videoId"))
            ?: find(o, "watchEndpoint").firstNotNullOfOrNull { str(it["videoId"]) }
        if (videoId != null) {
            val artist = sub.filter { it.second?.startsWith("UC") == true }.joinToString(", ") { it.first }
                .ifBlank { sub.firstOrNull()?.first.orEmpty() }
            val dur = cols.drop(1).flatMap { runs(it) }.map { it.first }.lastOrNull { Regex("""^\d+:\d{2}(:\d{2})?$""").matches(it) }
                ?: text(find(o, "fixedColumns").firstOrNull()?.let { find(it, "text").firstOrNull() })
            return FeedItem.S(Song(videoId, title, artist, thumb, parseDur(dur)))
        }
        return browseItem(o, title, sub.joinToString("") { it.first }, thumb)
    }

    private fun twoRow(o: JsonObject): FeedItem? {
        val title = text(o["title"]) ?: return null
        val sub = runs(o["subtitle"])
        val thumb = Repo.upscale(thumbs(o["thumbnailRenderer"]))
        val nav = o["navigationEndpoint"] as? JsonObject
        val videoId = str((nav?.get("watchEndpoint") as? JsonObject)?.get("videoId"))
        if (videoId != null) {
            val artist = sub.filter { it.second?.startsWith("UC") == true }.joinToString(", ") { it.first }
                .ifBlank { sub.lastOrNull { it.first.isNotBlank() && it.first != " • " }?.first.orEmpty() }
            return FeedItem.S(Song(videoId, title, artist, thumb))
        }
        return browseItem(o, title, sub.joinToString("") { it.first }, thumb)
    }

    private fun browseItem(o: JsonObject, title: String, subtitle: String, thumb: String): FeedItem? {
        val be = find(o, "browseEndpoint").firstOrNull() ?: return null
        val id = str(be["browseId"]) ?: return null
        val type = str(find(be, "browseEndpointContextMusicConfig").firstOrNull()?.get("pageType")).orEmpty()
        return when {
            id.startsWith("UC") || type.contains("ARTIST") -> FeedItem.R(Artist("https://www.youtube.com/channel/$id", title, thumb))
            id.startsWith("MPREb") || type.contains("ALBUM") -> {
                val list = find(o, "watchPlaylistEndpoint").firstNotNullOfOrNull { str(it["playlistId"]) } ?: return null
                FeedItem.A(Album("https://www.youtube.com/playlist?list=$list", title, subtitle, thumb, isAlbum = true))
            }
            id.startsWith("VL") -> FeedItem.A(Album("https://www.youtube.com/playlist?list=${id.removePrefix("VL")}", title, subtitle, thumb, isAlbum = false))
            else -> null
        }
    }

    private fun parseDur(s: String?): Long {
        if (s == null) return 0
        return s.split(':').fold(0L) { acc, p -> acc * 60 + (p.toLongOrNull() ?: return 0) }
    }

    // ---- JSON helpers

    private fun str(e: JsonElement?) = (e as? JsonPrimitive)?.contentOrNull

    private fun runs(e: JsonElement?): List<Pair<String, String?>> {
        val arr = (e as? JsonObject)?.get("runs") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val t = str(o["text"]) ?: return@mapNotNull null
            t to find(o, "browseEndpoint").firstOrNull()?.let { str(it["browseId"]) }
        }
    }

    private fun text(e: JsonElement?): String? {
        val o = e as? JsonObject ?: return null
        str(o["simpleText"])?.let { return it }
        return runs(o).joinToString("") { it.first }.ifBlank { null }
    }

    private fun thumbs(e: JsonElement?): String {
        val arr = findAny(e ?: return "", "thumbnails").firstOrNull() as? JsonArray ?: return ""
        return arr.mapNotNull { str((it as? JsonObject)?.get("url")) }.lastOrNull().orEmpty()
    }

    /** All values under [key] anywhere in the tree (not descending into matches). */
    private fun findAny(root: JsonElement, key: String): List<JsonElement> {
        val out = mutableListOf<JsonElement>()
        fun go(e: JsonElement) {
            when (e) {
                is JsonObject -> for ((k, v) in e) if (k == key) out += v else go(v)
                is JsonArray -> e.forEach { go(it) }
                else -> {}
            }
        }
        go(root)
        return out
    }

    private fun find(root: JsonElement, key: String): List<JsonObject> = findAny(root, key).filterIsInstance<JsonObject>()

    private fun walk(e: JsonElement, f: (String, JsonObject) -> Unit) {
        when (e) {
            is JsonObject -> for ((k, v) in e) { if (v is JsonObject && (k == "musicResponsiveListItemRenderer" || k == "musicTwoRowItemRenderer")) f(k, v) else walk(v, f) }
            is JsonArray -> e.forEach { walk(it, f) }
            else -> {}
        }
    }
}
