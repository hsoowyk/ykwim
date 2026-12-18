package com.ykwim.data

import com.ykwim.plugins.Cap
import com.ykwim.plugins.PArtist
import com.ykwim.plugins.PCollection
import com.ykwim.plugins.PResult
import com.ykwim.plugins.PTrack
import com.ykwim.plugins.Plugins
import com.ykwim.plugins.Tracks
import com.ykwim.plugins.arr
import com.ykwim.plugins.get
import com.ykwim.plugins.text
import com.ykwim.plugins.toJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Where music comes from: plugins, and only plugins. The app ships no source of its own —
 * YouTube Music (NewPipe Extractor + InnerTube) is a plugin installed from a repository on
 * first run. This keeps the screens' simple API on top of the plugin host.
 *
 * Ids: songs from YouTube keep their bare video id (what Listen Together, Metrolist backups and
 * links use); other plugins' songs are "p:<plugin>:<id>". Albums/artists from a plugin with
 * "youtube": true keep their URL; others are "p:<plugin>:<id>".
 */
object Repo {
    /** A stream ready for the player. */
    class Stream(val url: String, val source: String, val headers: Map<String, String>, val expiresAt: Long)

    private val resolved = ConcurrentHashMap<String, Stream>()
    private val attempts = ConcurrentHashMap<String, Int>()
    private val relatedCache = ConcurrentHashMap<String, List<Song>>()

    private fun o(vararg kv: Pair<String, Any?>) = toJson(kv.toMap()) as JsonObject

    /** The plugin that answers search first (the main source). */
    private fun primary() = Plugins.providers(Cap.SEARCH).firstOrNull()

    // ── conversions ──

    fun song(t: PTrack): Song = Tracks.toSong(t)

    fun album(c: PCollection): Album {
        val bare = Plugins.find0(c.source)?.manifest?.youtube == true && c.id.startsWith("http")
        if (!bare) Plugins.remember(c)
        return Album(if (bare) c.id else "p:${c.source}:${c.id}", c.title, c.subtitle, upscale(c.cover), c.kind == "album")
    }

    fun artist(a: PArtist): Artist {
        val bare = Plugins.find0(a.source)?.manifest?.youtube == true && a.id.startsWith("http")
        return Artist(if (bare) a.id else "p:${a.source}:${a.id}", a.name, upscale(a.cover))
    }

    private fun splitSongs(r: PResult): Pair<List<Song>, List<Song>> {
        val (videos, songs) = r.tracks.partition { it.kind == "video" }
        return songs.map(::song) to videos.map(::song)
    }

    // ── search ──

    suspend fun suggestions(query: String): List<String> =
        Plugins.first(Cap.SUGGEST, "suggest", o("query" to query))?.second?.let { e ->
            (e.arr() ?: e["suggestions"].arr()).orEmpty().map { it.text() }.filter { it.isNotBlank() }
        }.orEmpty().take(6)

    /** "All" results from the main source, music first (songs before videos). */
    suspend fun search(query: String): SearchResults {
        val p = primary() ?: error("No source plugin is enabled — open Settings → Plugins")
        val r = Plugins.searchOn(p.id, query, "", "") ?: return SearchResults()
        val all = listOf(r) + r.sections
        val tracks = all.flatMap { it.tracks }.distinctBy { it.id }
        val cols = all.flatMap { it.collections }.distinctBy { it.id }
        val (videos, songs) = tracks.partition { it.kind == "video" }
        return SearchResults(
            artists = all.flatMap { it.artists }.distinctBy { it.id }.map(::artist).take(10),
            songs = songs.map(::song).take(8),
            albums = cols.filter { it.kind == "album" }.map(::album).take(10),
            playlists = cols.filter { it.kind != "album" }.map(::album).take(10),
            videos = videos.map(::song).take(10),
        )
    }

    /** One search category with paging, for the filter chips. */
    class Page(val songs: List<Song>, val albums: List<Album>, val artists: List<Artist>, val next: String?)

    const val F_SONGS = "songs"; const val F_VIDEOS = "videos"; const val F_ALBUMS = "albums"
    const val F_ARTISTS = "artists"; const val F_PLAYLISTS = "playlists"

    suspend fun searchOne(query: String, filter: String, page: String? = null): Page {
        val p = primary() ?: error("No source plugin is enabled")
        val r = Plugins.searchOn(p.id, query, filter, page.orEmpty()) ?: return Page(emptyList(), emptyList(), emptyList(), null)
        val all = listOf(r) + r.sections
        return Page(
            songs = all.flatMap { it.tracks }.map(::song),
            albums = all.flatMap { it.collections }.map(::album),
            artists = all.flatMap { it.artists }.map(::artist),
            next = r.next.ifEmpty { null },
        )
    }

    // ── collections & artists ──

    private fun owner(url: String): Pair<String, String> =
        Tracks.parse(url) ?: ((Plugins.youtubeProviders().firstOrNull() ?: primary())?.id ?: error("No source plugin is enabled")) to url

    suspend fun album(url: String, page: String? = null): AlbumPage {
        val (pid, id) = owner(url)
        val c = Plugins.collection(url) ?: PCollection(id, pid, "playlist", "", "", "", o("id" to id))
        val e = Plugins.call(pid, "open", o("collection" to c.raw, "page" to page.orEmpty())) ?: error("${Plugins.find0(pid)?.name ?: pid} couldn't open this")
        val r = PResult.from(e, pid)
        return AlbumPage(
            title = r.title.ifEmpty { e["name"].text() }.ifEmpty { c.title },
            subtitle = e["subtitle"].text().ifEmpty { c.subtitle.ifEmpty { "${r.tracks.size} songs" } },
            thumb = upscale(e["cover"].text().ifEmpty { c.cover }),
            description = e["description"].text(),
            songs = r.tracks.map(::song),
        ).also { if (page == null) com.ykwim.playback.SongRules.learnAlbum(url, it) }
    }

    suspend fun artist(a: Artist): ArtistPage {
        val (pid, id) = owner(a.url)
        val e = Plugins.call(pid, "artist", o("artist" to mapOf("id" to id, "name" to a.name, "cover" to a.thumb))) ?: error("This source has no artist pages")
        val r = PResult.from(e, pid)
        val secs = r.sections
        fun sec(vararg words: String) = secs.firstOrNull { s -> words.any { s.title.contains(it, true) } }
        val albums = sec("album")?.collections.orEmpty()
        val singles = sec("single", "ep")?.collections.orEmpty()
        return ArtistPage(
            name = e["name"].text().ifEmpty { a.name },
            avatar = upscale(e["cover"].text().ifEmpty { a.thumb }),
            banner = e["banner"].text(),
            description = e["description"].text(),
            subscribers = e["subscribers"].text().toLongOrNull() ?: -1,
            top = (r.tracks.ifEmpty { secs.flatMap { it.tracks } }).map(::song).take(12),
            albums = (albums.ifEmpty { secs.filter { it !== sec("single", "ep") }.flatMap { it.collections } }).map(::album),
            singles = singles.map(::album),
        )
    }

    /** Best artist match for a name (used by "Go to artist" from a song). */
    suspend fun findArtist(name: String): Artist? {
        val first = name.split(',', '&', '·').first().trim()
        val l = runCatching { searchOne(first, F_ARTISTS).artists }.getOrDefault(emptyList())
        return l.firstOrNull { it.name.equals(first, true) } ?: l.firstOrNull()
    }

    // ── playback ──

    /** Called from the player's loading thread: a playable stream, from the song's plugin. */
    fun resolveStream(id: String): Stream {
        resolved[id]?.takeIf { it.expiresAt == 0L || it.expiresAt > System.currentTimeMillis() + 60_000 }?.let { return it }
        val n = attempts[id] ?: 0
        val s = com.ykwim.util.Log.timed("stream", "Resolve $id") {
            runBlocking { if (id.startsWith("p:")) Plugins.resolve(id, n) else Plugins.resolveYoutube(id, n) }
        } ?: error(if (!Plugins.hasSource()) "No source plugin installed" else "No plugin could play $id")
        val out = Stream(s.url, s.source.ifEmpty { "plugin" }, s.headers, if (s.expiresAt > 0) s.expiresAt else System.currentTimeMillis() + 3_600_000)
        resolved[id] = out
        com.ykwim.util.Log.i("stream", "$id → ${out.source}")
        return out
    }

    fun sourceOf(id: String): String? = resolved[id]?.source

    /** The stream broke: forget it and ask the plugin for its next way (true while there may be one). */
    fun retry(id: String): Boolean {
        resolved.remove(id); Plugins.forgetStream(id)
        val n = (attempts[id] ?: 0) + 1
        attempts[id] = n
        return n < 5
    }

    /** The user's playlists from every source plugin with an account. */
    suspend fun libraryPlaylists(): List<Album> = Plugins.playlists().flatMap { it.albums }

    /** The account's liked songs: the source's "Liked" playlist, when it has one. */
    suspend fun likedSongs(): List<Song> {
        val liked = libraryPlaylists().firstOrNull { a -> a.title.contains("liked", true) || a.title.contains("curtid", true) } ?: return emptyList()
        return album(liked.url).songs
    }

    /** Tell source plugins the user liked/unliked a song (they sync it to the account). */
    fun like(song: Song, on: Boolean) = Plugins.emit(if (on) "track.like" else "track.unlike", mapOf("track" to song, "liked" to on))

    fun resetAttempts(id: String) { attempts.remove(id) }
    fun invalidate(id: String) { resolved.remove(id); Plugins.forgetStream(id) }

    /**
     * Songs to play after [id]: the plugins' recommendations, music only, without re-uploads of
     * the same song ("creep but it's the best part", "sped up", covers of the seed…).
     */
    suspend fun related(id: String, seed: Song? = null): List<Song> {
        relatedCache[id]?.let { return it }
        val s = seed ?: Brain.data.value.songs[id] ?: LocalStore.history.value.firstOrNull { it.id == id } ?: Song(id, "", "", "")
        val raw = Plugins.recommendRaw(s).flatMap { r -> r.tracks.filter { it.kind != "video" }.ifEmpty { r.tracks } }
        val out = Smart.withoutReuploads(s, raw.map(::song))
        if (out.isNotEmpty()) relatedCache[id] = out
        return out
    }

    // ── links ──

    sealed interface Link { data class Track(val id: String) : Link; data class List(val url: String) : Link; data class Channel(val url: String) : Link }

    /** Quick, offline: is this a YouTube / YouTube Music link, and of what. */
    fun parseLink(raw: String): Link? {
        val url = raw.trim()
        val list = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1)
        val v = Regex("(?:[?&]v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)
        return when {
            v != null -> Link.Track(v)
            list != null -> Link.List("https://www.youtube.com/playlist?list=$list")
            url.contains("/browse/MPRE") || url.contains("/browse/VL") -> Link.List(url.replace("music.youtube.com", "www.youtube.com"))
            url.contains("/channel/") || url.contains("/@") -> Link.Channel(url.replace("music.youtube.com", "www.youtube.com"))
            else -> null
        }
    }

    /** Any link a plugin understands (ykwim's `link` capability): a track, a collection or an artist. */
    suspend fun openLink(raw: String): Any? {
        val (p, e) = Plugins.first(Cap.LINK, "link", o("url" to raw)) ?: return null
        PTrack.from(e["track"], p.id)?.let { return song(it) }
        PCollection.from(e["collection"], p.id)?.let { return album(it) }
        PArtist.from(e["artist"], p.id)?.let { return artist(it) }
        return null
    }

    /** Song info for a bare id or plugin id. */
    suspend fun song(id: String): Song? {
        Brain.data.value.songs[id]?.let { return it }
        val t = PTrack(id = id, source = "youtube", videoId = id, streamUrl = "https://www.youtube.com/watch?v=$id")
        val (p, e) = Plugins.first(Cap.TRACK, "track", o("track" to t.json())) ?: return null
        return PTrack.from(e["track"] ?: e, p.id)?.let(::song)
    }

    /** Google's image server serves any size: ask for a sharp one. */
    fun upscale(url: String, size: Int = 720): String = when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            url.replace(Regex("=w\\d+-h\\d+[^/]*$"), "=w$size-h$size-l90-rj").replace(Regex("=s\\d+[^/]*$"), "=s$size")
        url.contains("i.ytimg.com/vi/") -> url.replace(Regex("/(default|mqdefault|hqdefault|sddefault)\\.jpg"), "/hqdefault.jpg")
        else -> url
    }
}
