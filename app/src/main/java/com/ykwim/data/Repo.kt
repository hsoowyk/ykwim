package com.ykwim.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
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

    private class Resolved(val url: String, val related: List<Song>, val expiresAt: Long)
    private val resolved = ConcurrentHashMap<String, Resolved>()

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

    /** Called from the player's loading thread: returns a playable audio URL for a video id. */
    fun resolveBlocking(id: String): String {
        resolved[id]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return it.url }
        val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id")
        val best = pickAudio(info.audioStreams) ?: error("No playable audio for $id")
        val related = info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toSong() }
        resolved[id] = Resolved(best.content, related, System.currentTimeMillis() + 4 * 60 * 60 * 1000L)
        return best.content
    }

    suspend fun related(id: String): List<Song> = withContext(Dispatchers.IO) {
        resolved[id]?.related ?: runCatching {
            resolveBlocking(id)
            resolved[id]?.related.orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun pickAudio(streams: List<AudioStream>): AudioStream? =
        streams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .sortedWith(
                compareByDescending<AudioStream> { it.averageBitrate }
                    .thenByDescending { it.format == MediaFormat.WEBMA_OPUS }
            )
            .firstOrNull()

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
