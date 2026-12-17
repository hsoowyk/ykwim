package com.ykwim.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * meofishes' playlist format (.mepw: UTF-8 JSON, optionally gzipped) plus .m3u/.m3u8, so
 * playlists travel between meofishes on the computer and ykwim on the phone.
 */
object Mepw {
    @Serializable data class Track(
        val source: String = "", val id: String = "", val title: String = "", val artist: String = "",
        val album: String = "", val durationMs: Long = 0, val cover: String = "", val isrc: String = "",
        val videoId: String = "", val streamUrl: String = "",
    )
    @Serializable data class Playlist(
        val name: String = "Imported", val description: String = "", val cover: String = "",
        val kind: String = "local", val source: String = "", val remoteId: String = "", val created: String = "",
        val tracks: List<Track> = emptyList(),
    )
    @Serializable data class Doc(val mepw: Int = 1, val generator: String = "", val exported: String = "", val playlists: List<Playlist> = emptyList())

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; prettyPrint = true }
    private val ytId = Regex("^[A-Za-z0-9_-]{11}$")
    private fun iso(ms: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    private fun Song.track() = Track(source = "youtube", id = id, videoId = id, title = title, artist = artist, durationMs = durationSec * 1000, cover = thumb)

    fun export(playlists: List<LocalPlaylist>, liked: List<Song>? = null): String {
        val lists = playlists.map { p -> Playlist(name = p.name, kind = "local", created = iso(p.created), tracks = p.songs.map { it.track() }) } +
            listOfNotNull(liked?.let { Playlist(name = "Liked songs", kind = "liked", tracks = it.map { s -> s.track() }) })
        return json.encodeToString(Doc.serializer(), Doc(1, "ykwim", iso(System.currentTimeMillis()), lists))
    }

    fun m3u(p: LocalPlaylist): String = buildString {
        append("#EXTM3U\n#PLAYLIST:").append(p.name).append('\n')
        p.songs.forEach { s -> append("#EXTINF:${s.durationSec},${s.artist} - ${s.title}\nhttps://music.youtube.com/watch?v=${s.id}\n") }
    }

    /** Reads a .mepw (plain or gzipped), a bare playlist object, or an .m3u/.m3u8. */
    fun parse(bytes: ByteArray): Doc {
        val raw = if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
            GZIPInputStream(ByteArrayInputStream(bytes)).readBytes() else bytes
        val text = raw.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
        if (!text.startsWith("{")) return m3uDoc(text)
        val obj = json.parseToJsonElement(text).jsonObject
        if ("playlists" in obj) {
            val doc = json.decodeFromJsonElement(Doc.serializer(), obj)
            require(doc.mepw <= 1) { "This file is from a newer meofishes (mepw ${doc.mepw})" }
            require(doc.playlists.isNotEmpty()) { "The file has no playlists" }
            return doc
        }
        return Doc(playlists = listOf(json.decodeFromJsonElement(Playlist.serializer(), obj as JsonObject)))
    }

    private fun m3uDoc(text: String): Doc {
        var name = "Imported"; var title = ""
        val tracks = mutableListOf<Track>()
        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.isEmpty() || line == "#EXTM3U" -> {}
                line.startsWith("#PLAYLIST:") -> name = line.removePrefix("#PLAYLIST:").trim()
                line.startsWith("#EXTINF:") -> title = line.substringAfter(',', "").trim()
                line.startsWith("#") -> {}
                else -> {
                    val (artist, t) = if (" - " in title) title.substringBefore(" - ") to title.substringAfter(" - ") else "" to title
                    tracks += Track(source = "url", id = line, streamUrl = line, title = t.ifBlank { line.substringAfterLast('/') }, artist = artist)
                    title = ""
                }
            }
        }
        require(tracks.isNotEmpty()) { "Empty playlist" }
        return Doc(playlists = listOf(Playlist(name = name, tracks = tracks)))
    }

    /**
     * Turns tracks into playable songs: YouTube ids are used as they are; anything else
     * (Deezer, Subsonic, a file path…) is matched on YouTube Music by title + artist.
     */
    suspend fun songs(tracks: List<Track>, progress: (Int) -> Unit = {}): List<Song> = coroutineScope {
        val gate = Semaphore(4)
        var done = 0
        tracks.map { t ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val id = t.videoId.ifBlank { null }
                        ?: t.id.takeIf { ytId.matches(it) && (t.source.isBlank() || "yt" in t.source || "youtube" in t.source || t.source == "ykwim") }
                        ?: (Repo.parseLink(t.streamUrl.ifBlank { t.id }) as? Repo.Link.Track)?.id
                    val song = if (id != null) Song(id, t.title, t.artist, t.cover.ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }, t.durationMs / 1000)
                    else if (t.title.isNotBlank()) runCatching {
                        Repo.searchOne("${t.title} ${t.artist}".trim(), org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS).songs.firstOrNull()
                    }.getOrNull() else null
                    progress(++done)
                    song
                }
            }
        }.awaitAll().filterNotNull()
    }

    /** Imports every playlist of a file. "liked" lists go to favorites. Returns a summary. */
    suspend fun import(ctx: Context, uri: Uri, progress: (String) -> Unit = {}): String {
        val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
        val doc = parse(bytes)
        var lists = 0; var count = 0; var missed = 0
        for (p in doc.playlists) {
            val songs = songs(p.tracks) { progress("${p.name}: $it/${p.tracks.size}") }
            missed += p.tracks.size - songs.size; count += songs.size
            if (p.kind == "liked") songs.reversed().forEach { if (!LocalStore.isFavorite(it.id)) LocalStore.toggleFavorite(it) }
            else { Brain.createPlaylist(p.name, songs.distinctBy { it.id }); lists++ }
        }
        return "Imported $count songs" + (if (lists > 0) " into $lists playlist" + (if (lists > 1) "s" else "") else "") + (if (missed > 0) " · $missed not found" else "")
    }

    /** A YouTube / YouTube Music playlist or album link becomes a local playlist. */
    suspend fun importLink(link: String): LocalPlaylist {
        val l = Repo.parseLink(link) as? Repo.Link.List ?: error("That's not a playlist or album link")
        val page = Repo.album(l.url)
        require(page.songs.isNotEmpty()) { "That playlist is empty" }
        return Brain.createPlaylist(page.title, page.songs)
    }
}

/** "Search by a line of the lyrics": Genius' lyric search; the songs then play from YouTube. */
object LyricSearch {
    private val json = Json { ignoreUnknownKeys = true }

    data class Hit(val title: String, val artist: String, val snippet: String, val thumb: String)

    suspend fun search(line: String): List<Hit> = withContext(Dispatchers.IO) {
        val url = "https://genius.com/api/search/lyric?per_page=12&q=" + java.net.URLEncoder.encode(line, "UTF-8")
        val req = okhttp3.Request.Builder().url(url).header("User-Agent", Http.USER_AGENT).build()
        Http.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Genius answered ${res.code}")
            val root = json.parseToJsonElement(res.body.string()).jsonObject
            val hits = root["response"]?.jsonObject?.get("sections")?.let { it as? kotlinx.serialization.json.JsonArray }
                ?.flatMap { (it.jsonObject["hits"] as? kotlinx.serialization.json.JsonArray).orEmpty() }.orEmpty()
            hits.mapNotNull { h ->
                val o = h.jsonObject
                val r = o["result"]?.jsonObject ?: return@mapNotNull null
                fun s(obj: JsonObject?, k: String) = (obj?.get(k) as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val snippet = (o["highlights"] as? kotlinx.serialization.json.JsonArray)?.firstOrNull()?.jsonObject?.let { s(it, "value") }.orEmpty()
                Hit(s(r, "title"), s(r, "primary_artist_names").ifBlank { s(r["primary_artist"]?.jsonObject, "name") }, snippet, s(r, "song_art_image_thumbnail_url"))
            }.filter { it.title.isNotBlank() }
        }
    }

    /** Finds each hit on YouTube Music (first song result). */
    suspend fun toSongs(hits: List<Hit>): List<Pair<Hit, Song>> = coroutineScope {
        hits.map { h ->
            async(Dispatchers.IO) {
                runCatching {
                    Repo.searchOne("${h.title} ${h.artist}", org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS).songs.firstOrNull()
                }.getOrNull()?.let { h to it }
            }
        }.awaitAll().filterNotNull()
    }
}
