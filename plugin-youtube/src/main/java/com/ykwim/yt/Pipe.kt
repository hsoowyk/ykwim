package com.ykwim.yt

import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory as Q

/** Search, playlists, artists and links through NewPipe Extractor. */
class Pipe {
    private val yt get() = ServiceList.YouTube
    private val pool = Executors.newFixedThreadPool(5) { r -> Thread(r, "yt-search").apply { isDaemon = true } }

    private val filters = mapOf(
        "songs" to Q.MUSIC_SONGS, "videos" to Q.MUSIC_VIDEOS, "albums" to Q.MUSIC_ALBUMS,
        "artists" to Q.MUSIC_ARTISTS, "playlists" to Q.MUSIC_PLAYLISTS,
    )

    fun suggest(q: String): List<String> = runCatching { yt.suggestionExtractor.suggestionList(q).take(8) }.getOrDefault(emptyList())

    /** "All": every music category at once, songs before videos. One category: paged. */
    fun search(q: String, filter: String, page: String): JSONObject {
        val f = filters[filter]
        if (f == null) {
            val jobs = listOf("songs", "artists", "albums", "playlists", "videos").associateWith { k ->
                pool.submit(Callable { runCatching { SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(q, listOf(filters[k]!!), "")).relatedItems }.getOrDefault(emptyList()) })
            }
            val out = jobs.mapValues { it.value.get() }
            fun tracks(k: String, n: Int) = out[k]!!.filterIsInstance<StreamInfoItem>().take(n).map { it.toTrack(k == "videos") }
            fun cols(k: String) = out[k]!!.filterIsInstance<PlaylistInfoItem>().take(10).map { it.toCollection(k == "albums") }
            return obj(
                "tracks" to tracks("songs", 8) + tracks("videos", 10),
                "collections" to cols("albums") + cols("playlists"),
                "artists" to out["artists"]!!.filterIsInstance<ChannelInfoItem>().take(10).map { it.toArtist() },
            )
        }
        val handler = yt.searchQHFactory.fromQuery(q, listOf(f), "")
        val (items, next) = if (page.isEmpty()) SearchInfo.getInfo(yt, handler).let { it.relatedItems to it.nextPage }
        else SearchInfo.getMoreItems(yt, handler, decode(page)).let { it.items to it.nextPage }
        return result(items, items, items, video = filter == "videos", albums = filter == "albums").put("next", encode(next))
    }

    private fun result(tracks: List<InfoItem>, cols: List<InfoItem>, artists: List<InfoItem>, video: Boolean, albums: Boolean = false) = obj(
        "tracks" to tracks.filterIsInstance<StreamInfoItem>().map { it.toTrack(video) },
        "collections" to cols.filterIsInstance<PlaylistInfoItem>().map { it.toCollection(albums) },
        "artists" to artists.filterIsInstance<ChannelInfoItem>().map { it.toArtist() },
    )

    fun open(url: String, page: String): JSONObject {
        if (page.isNotEmpty()) {
            val more = PlaylistInfo.getMoreItems(yt, url, decode(page))
            return obj("tracks" to more.items.map { it.toTrack(false) }, "next" to encode(more.nextPage))
        }
        val info = PlaylistInfo.getInfo(yt, url)
        return obj(
            "title" to info.name,
            "subtitle" to listOfNotNull(info.uploaderName?.takeIf { it.isNotBlank() }?.removeSuffix(" - Topic"), if (info.streamCount > 0) "${info.streamCount} songs" else null).joinToString(" · "),
            "cover" to big(info.thumbnails), "description" to info.description?.content.orEmpty(),
            "tracks" to info.relatedItems.map { it.toTrack(false) }, "next" to encode(info.nextPage),
        )
    }

    /** Artist page: channel header plus their songs and releases from music search. */
    fun artist(url: String, name0: String): JSONObject {
        val channel = pool.submit(Callable { runCatching { ChannelInfo.getInfo(yt, url) }.getOrNull() })
        val ch0 = if (name0.isBlank()) channel.get() else null
        val name = name0.ifBlank { ch0?.name.orEmpty() }
        fun items(f: String) = pool.submit(Callable { runCatching { SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(name, listOf(f), "")).relatedItems }.getOrDefault(emptyList()) })
        val songs = items(Q.MUSIC_SONGS); val albums = items(Q.MUSIC_ALBUMS)
        val key = name.lowercase()
        val ch = ch0 ?: channel.get()
        val releases = albums.get().filterIsInstance<PlaylistInfoItem>().filter { it.uploaderName.orEmpty().lowercase().contains(key) }
        return obj(
            "name" to (ch?.name ?: name), "cover" to (ch?.avatars?.let { big(it) }?.ifBlank { null } ?: ""),
            "banner" to (ch?.banners?.maxByOrNull { it.width }?.url.orEmpty()), "description" to ch?.description.orEmpty(),
            "subscribers" to (ch?.subscriberCount ?: -1L),
            "tracks" to songs.get().filterIsInstance<StreamInfoItem>().filter { it.uploaderName.orEmpty().lowercase().contains(key) }.take(12).map { it.toTrack(false) },
            "sections" to listOf(
                obj("title" to "Albums", "collections" to releases.filter { it.streamCount < 0 || it.streamCount > 3 }.map { it.toCollection(true) }),
                obj("title" to "Singles & EPs", "collections" to releases.filter { it.streamCount in 0..3 }.map { it.toCollection(true) }),
            ),
        )
    }

    fun track(videoId: String): JSONObject {
        val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$videoId")
        return track(videoId, info.name, info.uploaderName.orEmpty().removeSuffix(" - Topic"), big(info.thumbnails), info.duration)
    }

    /** What a YouTube / YouTube Music link points at. */
    fun link(raw: String): JSONObject? {
        val url = raw.trim()
        val list = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1)
        val v = Regex("(?:[?&]v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)
        return when {
            v != null -> obj("track" to track(v))
            list != null -> obj("collection" to obj("id" to "https://www.youtube.com/playlist?list=$list", "kind" to "playlist", "title" to ""))
            url.contains("/channel/") || url.contains("/@") -> obj("artist" to obj("id" to url.replace("music.youtube.com", "www.youtube.com"), "name" to ""))
            else -> null
        }
    }

    // ── conversions ──

    private fun id(url: String) = runCatching { YoutubeStreamLinkHandlerFactory.getInstance().getId(url) }.getOrDefault(url)

    private fun StreamInfoItem.toTrack(video: Boolean) =
        track(id(url), name, uploaderName.orEmpty().removeSuffix(" - Topic"), if (video) best(thumbnails) else big(thumbnails), duration, if (video) "video" else "song")

    private fun PlaylistInfoItem.toCollection(album: Boolean) =
        obj("id" to url, "kind" to if (album) "album" else "playlist", "title" to name, "subtitle" to uploaderName.orEmpty().removeSuffix(" - Topic"), "cover" to big(thumbnails))

    private fun ChannelInfoItem.toArtist() = obj("id" to url, "name" to name, "cover" to big(thumbnails))

    private fun best(images: List<Image>) = images.maxByOrNull { it.height }?.url.orEmpty()
    private fun big(images: List<Image>) = upscale(best(images))

    // ── paging tokens ──

    private fun encode(p: Page?): String {
        if (p == null) return ""
        val o = obj("u" to p.url, "i" to p.id, "is" to p.ids, "c" to p.cookies, "b" to p.body?.let { Base64.getEncoder().encodeToString(it) })
        return Base64.getUrlEncoder().withoutPadding().encodeToString(o.toString().toByteArray())
    }

    private fun decode(token: String): Page {
        val o = JSONObject(String(Base64.getUrlDecoder().decode(token)))
        val ids = o.optJSONArray("is")?.let { a -> (0 until a.length()).map { a.getString(it) } }
        val cookies = o.optJSONObject("c")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } }
        val body = o.str("b").ifEmpty { null }?.let { Base64.getDecoder().decode(it) }
        return Page(o.str("u").ifEmpty { null }, o.str("i").ifEmpty { null }, ids, cookies, body)
    }
}
