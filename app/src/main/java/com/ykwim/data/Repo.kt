package com.ykwim.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory as Q
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.MediaFormat
import java.util.concurrent.ConcurrentHashMap

object Repo {
    private val yt get() = ServiceList.YouTube

    private val resolved = ConcurrentHashMap<String, Streams.Stream>()
    private val relatedCache = ConcurrentHashMap<String, List<Song>>()

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        runCatching { yt.suggestionExtractor.suggestionList(query).take(6) }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): SearchResults = coroutineScope {
        fun items(filter: String) = async(Dispatchers.IO) {
            runCatching {
                SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query, listOf(filter), "")).relatedItems
            }.getOrDefault(emptyList())
        }
        val artists = items(Q.MUSIC_ARTISTS)
        val songs = items(Q.MUSIC_SONGS)
        val albums = items(Q.MUSIC_ALBUMS)
        val playlists = items(Q.MUSIC_PLAYLISTS)
        val videos = items(Q.MUSIC_VIDEOS)
        SearchResults(
            artists = artists.await().filterIsInstance<ChannelInfoItem>().map { it.toArtist() }.take(10),
            songs = songs.await().filterIsInstance<StreamInfoItem>().map { it.toSong() }.take(6),
            albums = albums.await().filterIsInstance<PlaylistInfoItem>().map { it.toAlbum(true) }.take(10),
            playlists = playlists.await().filterIsInstance<PlaylistInfoItem>().map { it.toAlbum(false) }.take(10),
            videos = videos.await().filterIsInstance<StreamInfoItem>().map { it.toSong(video = true) }.take(10),
        )
    }

    suspend fun album(url: String): AlbumPage = withContext(Dispatchers.IO) {
        val info = PlaylistInfo.getInfo(yt, url)
        AlbumPage(
            title = info.name,
            subtitle = listOfNotNull(info.uploaderName?.takeIf { it.isNotBlank() }, "${info.relatedItems.size} songs").joinToString(" · "),
            thumb = bigThumb(info.thumbnails),
            description = info.description?.content.orEmpty(),
            songs = info.relatedItems.map { it.toSong() },
        )
    }

    /** Called from the player's loading thread: a playable audio stream for a video id, with fallbacks. */
    fun resolveStream(id: String): Streams.Stream {
        if (id.startsWith("p:")) {
            val url = kotlinx.coroutines.runBlocking { com.ykwim.plugins.Plugins.resolve(id) } ?: error("plugin could not resolve $id")
            return Streams.Stream(url, "plugin", null, System.currentTimeMillis() + 3_600_000)
        }
        resolved[id]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return it }
        val s = com.ykwim.util.Log.timed("stream", "Resolve $id") { Streams.resolve(id) { newpipe(id) } }
        resolved[id] = s
        return s
    }

    fun resolveBlocking(id: String): String = resolveStream(id).url

    /** Which source the current URL for [id] came from (for retry-with-next-source). */
    fun sourceOf(id: String): String? = resolved[id]?.source
    fun invalidate(id: String) { resolved.remove(id) }

    private fun newpipe(id: String): Streams.Stream? {
        val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id")
        relatedCache[id] = info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toSong() }
        val best = pickAudio(info.audioStreams) ?: run {
            com.ykwim.util.Log.w("stream", "NewPipe: no progressive audio for $id (${info.audioStreams.size} audio streams, ${info.name})")
            return null
        }
        com.ykwim.util.Log.i("stream", "$id → ${best.format?.name ?: "?"} ${best.averageBitrate} kbps · ${info.name}")
        return Streams.Stream(best.content, "newpipe", null, System.currentTimeMillis() + 4 * 60 * 60 * 1000L)
    }

    suspend fun related(id: String): List<Song> = withContext(Dispatchers.IO) {
        relatedCache[id] ?: runCatching {
            // Related songs come from NewPipe's watch page, even if the audio came from elsewhere.
            StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id").relatedItems
                .filterIsInstance<StreamInfoItem>().map { it.toSong() }.also { relatedCache[id] = it }
        }.getOrDefault(emptyList())
    }

    private fun pickAudio(streams: List<AudioStream>): AudioStream? =
        streams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .sortedWith(
                compareByDescending<AudioStream> { it.averageBitrate }
                    .thenByDescending { it.format == MediaFormat.WEBMA_OPUS }
            )
            .firstOrNull()

    /** Artist page: channel header from YouTube plus their songs and releases from music search. */
    suspend fun artist(a: Artist): ArtistPage = coroutineScope {
        val channel = async(Dispatchers.IO) { runCatching { ChannelInfo.getInfo(yt, a.url) }.getOrNull() }
        // Opened from a link we may only know the channel URL: get the name first.
        val ch0 = if (a.name.isBlank()) channel.await() else null
        val name = a.name.ifBlank { ch0?.name.orEmpty() }
        fun items(filter: String) = async(Dispatchers.IO) {
            runCatching { SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(name, listOf(filter), "")).relatedItems }.getOrDefault(emptyList())
        }
        val songs = items(Q.MUSIC_SONGS)
        val albums = items(Q.MUSIC_ALBUMS)
        val key = name.lowercase()
        val mine = { s: String -> s.lowercase().contains(key) }
        val ch = ch0 ?: channel.await()
        val releases = albums.await().filterIsInstance<PlaylistInfoItem>().filter { mine(it.uploaderName.orEmpty()) }
        ArtistPage(
            name = ch?.name ?: a.name,
            avatar = ch?.avatars?.let { bigThumb(it) }?.ifBlank { null } ?: a.thumb,
            banner = ch?.banners?.maxByOrNull { it.width }?.url.orEmpty(),
            description = ch?.description.orEmpty(),
            subscribers = ch?.subscriberCount ?: -1,
            top = songs.await().filterIsInstance<StreamInfoItem>().map { it.toSong() }.filter { mine(it.artist) }.take(10),
            albums = releases.filter { it.streamCount < 0 || it.streamCount > 3 }.map { it.toAlbum(true) },
            singles = releases.filter { it.streamCount in 0..3 }.map { it.toAlbum(true) },
        )
    }

    /** Best artist match for a name (used by "Go to artist" from a song). */
    suspend fun findArtist(name: String): Artist? = withContext(Dispatchers.IO) {
        val first = name.split(',', '&', '·').first().trim()
        runCatching {
            SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(first, listOf(Q.MUSIC_ARTISTS), "")).relatedItems
                .filterIsInstance<ChannelInfoItem>().map { it.toArtist() }
                .let { l -> l.firstOrNull { it.name.equals(first, true) } ?: l.firstOrNull() }
        }.getOrNull()
    }

    /** One search category with paging, for the filter chips. */
    class Page(val songs: List<Song>, val albums: List<Album>, val artists: List<Artist>, val next: org.schabi.newpipe.extractor.Page?)

    suspend fun searchOne(query: String, filter: String, page: org.schabi.newpipe.extractor.Page? = null): Page = withContext(Dispatchers.IO) {
        val handler = yt.searchQHFactory.fromQuery(query, listOf(filter), "")
        val (items, next) = if (page == null) {
            val info = SearchInfo.getInfo(yt, handler); info.relatedItems to info.nextPage
        } else {
            val more = SearchInfo.getMoreItems(yt, handler, page); more.items to more.nextPage
        }
        val video = filter == Q.MUSIC_VIDEOS
        Page(
            songs = items.filterIsInstance<StreamInfoItem>().map { it.toSong(video) },
            albums = items.filterIsInstance<PlaylistInfoItem>().map { it.toAlbum(filter == Q.MUSIC_ALBUMS) },
            artists = items.filterIsInstance<ChannelInfoItem>().map { it.toArtist() },
            next = next,
        )
    }

    /** Parses a YouTube / YouTube Music link into something playable or openable. */
    sealed interface Link { data class Track(val id: String) : Link; data class List(val url: String) : Link; data class Channel(val url: String) : Link }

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

    suspend fun song(id: String): Song? = withContext(Dispatchers.IO) {
        runCatching {
            val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id")
            Song(id, info.name, info.uploaderName.orEmpty().removeSuffix(" - Topic"), bigThumb(info.thumbnails), info.duration)
        }.getOrNull()
    }

    fun idFromUrl(url: String): String =
        runCatching { YoutubeStreamLinkHandlerFactory.getInstance().getId(url) }.getOrDefault(url)

    private fun StreamInfoItem.toSong(video: Boolean = false) = Song(
        id = idFromUrl(url),
        title = name,
        artist = uploaderName.orEmpty().removeSuffix(" - Topic"),
        thumb = if (video) bestThumb(thumbnails) else bigThumb(thumbnails),
        durationSec = duration.coerceAtLeast(0),
    )

    private fun PlaylistInfoItem.toAlbum(isAlbum: Boolean) = Album(
        url = url, title = name,
        subtitle = uploaderName.orEmpty(),
        thumb = bigThumb(thumbnails), isAlbum = isAlbum,
    )

    private fun ChannelInfoItem.toArtist() = Artist(url = url, name = name, thumb = bigThumb(thumbnails))

    private fun bestThumb(images: List<Image>): String = images.maxByOrNull { it.height }?.url.orEmpty()

    /** YouTube Music serves tiny square art; ask Google's image server for a bigger copy. */
    fun bigThumb(images: List<Image>): String = upscale(bestThumb(images))

    fun upscale(url: String): String = when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            url.replace(Regex("=w\\d+-h\\d+[^/]*$"), "=w544-h544-l90-rj")
                .replace(Regex("=s\\d+[^/]*$"), "=s544")
        else -> url
    }
}

@Suppress("unused")
private fun InfoItem.debugName() = "$infoType:$name"
