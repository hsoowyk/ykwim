package com.ykwim.plugins

import android.content.Context
import com.ykwim.data.Album
import com.ykwim.data.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/** A section of plugin results for Search / Home. */
data class PluginSection(val pluginId: String, val title: String, val songs: List<Song>, val albums: List<Album>)

/** A track as plugins see it (meofishes' Track). */
@Serializable
data class PTrack(
    val id: String = "",
    val source: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0,
    val cover: String = "",
    val streamUrl: String = "",
    val isrc: String = "",
    val videoId: String = "",
    val extra: Map<String, String> = emptyMap(),
    /** ykwim: "song" or "video" (music first: videos are shown apart). */
    val kind: String = "",
) {
    fun json(): JsonObject = buildJsonObject {
        put("id", id); put("source", source); put("title", title); put("artist", artist); put("album", album)
        put("durationMs", durationMs); put("cover", cover); put("streamUrl", streamUrl); put("isrc", isrc); put("videoId", videoId)
        if (kind.isNotEmpty()) put("kind", kind)
        put("extra", JsonObject(extra.mapValues { JsonPrimitive(it.value) }))
    }

    companion object {
        /** Lenient: numbers as strings, durationSec, thumbnail/artwork aliases. */
        fun from(e: JsonElement?, source: String): PTrack? {
            val o = e as? JsonObject ?: return null
            val dur = o["durationMs"].text().toDoubleOrNull()?.toLong()
                ?: o["durationSec"].text().toDoubleOrNull()?.let { (it * 1000).toLong() }
                ?: o["duration"].text().toDoubleOrNull()?.let { (it * 1000).toLong() } ?: 0
            val stream = o["streamUrl"].text().ifEmpty { o["url"].text() }
            val t = PTrack(
                id = o["id"].text().ifEmpty { stream },
                source = source,
                title = o["title"].text().ifEmpty { o["name"].text() },
                artist = o["artist"].text().ifEmpty { o["artists"].arr()?.joinToString(", ") { a -> a["name"]?.text() ?: a.text() } ?: "" },
                album = o["album"].text(),
                durationMs = dur,
                cover = o["cover"].text().ifEmpty { o["thumbnail"].text() }.ifEmpty { o["artwork"].text() },
                streamUrl = stream,
                isrc = o["isrc"].text(),
                videoId = o["videoId"].text(),
                extra = (o["extra"] as? JsonObject)?.mapValues { it.value.text() }.orEmpty() +
                    (o["explicit"]?.text()?.takeIf { it == "true" || it == "false" }?.let { mapOf("explicit" to it) } ?: emptyMap()),
                kind = o["kind"].text(),
            )
            return if (t.title.isBlank()) null else t
        }
    }
}

/** A playlist/album a plugin returns (meofishes' Collection). */
data class PCollection(val id: String, val source: String, val kind: String, val title: String, val subtitle: String, val cover: String, val raw: JsonObject) {
    companion object {
        fun from(e: JsonElement?, source: String): PCollection? {
            val o = e as? JsonObject ?: return null
            val id = o["id"].text().ifEmpty { return null }
            val count = o["count"].text()
            return PCollection(
                id, source, o["kind"].text().ifEmpty { "playlist" }, o["title"].text().ifEmpty { o["name"].text() },
                o["subtitle"].text().ifEmpty { if (count.isNotEmpty()) "$count songs" else "" }, o["cover"].text(), o,
            )
        }
    }
}

/** What search/home/recommend/open return. */
data class PResult(
    val title: String, val tracks: List<PTrack>, val collections: List<PCollection>,
    val artists: List<PArtist> = emptyList(),
    /** ykwim: shelves (home, artist pages, "All" search). */
    val sections: List<PResult> = emptyList(),
    /** ykwim: paging token for the next page. */
    val next: String = "",
) {
    companion object {
        val EMPTY = PResult("", emptyList(), emptyList())
        fun from(e: JsonElement?, source: String): PResult {
            val base = from0(e, source)
            val secs = e["sections"].arr()?.map { from0(it, source) }.orEmpty()
            return base.copy(artists = e["artists"].arr()?.mapNotNull { PArtist.from(it, source) }.orEmpty(), sections = secs, next = e["next"].text())
        }
        private fun from0(e: JsonElement?, source: String): PResult {
            val tracks = when (e) {
                is JsonArray -> e
                is JsonObject -> e["tracks"].arr() ?: e["items"].arr()
                else -> null
            }?.mapNotNull { PTrack.from(it, source) }.orEmpty()
            val cols = listOf("collections", "albums", "playlists").flatMap { k -> e[k].arr().orEmpty() }.mapNotNull { PCollection.from(it, source) }
            return PResult(e["title"].text(), tracks, cols, e["artists"].arr()?.mapNotNull { PArtist.from(it, source) }.orEmpty())
        }
    }
}

/** A stream: a URL, maybe a web page that still needs extracting. */
data class PStream(val url: String, val page: Boolean, val headers: Map<String, String> = emptyMap(), val source: String = "", val expiresAt: Long = 0) {
    companion object {
        /** A string URL, or { url, headers, page, source, expiresAt }. */
        fun from(e: JsonElement?): PStream? = when (e) {
            is JsonPrimitive -> e.text().takeIf { it.isNotEmpty() }?.let { PStream(it, Match.looksLikePage(it)) }
            is JsonObject -> e["url"].text().takeIf { it.isNotEmpty() }?.let { u ->
                PStream(u, e["page"].text() == "true", (e["headers"] as? JsonObject)?.mapValues { it.value.text() }.orEmpty(),
                    e["source"].text(), e["expiresAt"].text().toLongOrNull() ?: 0)
            }
            else -> null
        }
    }
}

/** An artist a plugin returns (ykwim). */
data class PArtist(val id: String, val source: String, val name: String, val cover: String) {
    companion object {
        fun from(e: JsonElement?, source: String): PArtist? {
            val o = e as? JsonObject ?: return null
            val id = o["id"].text().ifEmpty { return null }
            return PArtist(id, source, o["name"].text().ifEmpty { o["title"].text() }, o["cover"].text().ifEmpty { o["thumbnail"].text() })
        }
    }
}

/** The song a lyrics/artwork request is about. */
data class LQuery(val title: String, val artist: String, val album: String, val durationMs: Long, val isrc: String, val videoId: String, val track: PTrack) {
    fun json(): JsonObject = buildJsonObject {
        put("title", title); put("artist", artist); put("album", album); put("durationMs", durationMs)
        put("isrc", isrc); put("videoId", videoId); put("track", track.json())
    }
    /** Variables for declarative lyrics/artwork templates. */
    fun vars(): Map<String, JsonElement> = mapOf(
        "title" to JsonPrimitive(title), "artist" to JsonPrimitive(artist), "album" to JsonPrimitive(album),
        "durationMs" to JsonPrimitive(durationMs), "durationSec" to JsonPrimitive(durationMs / 1000),
        "isrc" to JsonPrimitive(isrc), "videoId" to JsonPrimitive(videoId),
        "cleanTitle" to JsonPrimitive(Match.cleanTitle(title)), "primaryArtist" to JsonPrimitive(Match.primaryArtist(artist)),
        "track" to track.json(),
    )
}

/**
 * Side table of plugin tracks: Song only has id/title/artist/thumb/duration, so the rest
 * (stream URL, album, extra…) lives here, keyed by the Song id "p:<plugin>:<track>".
 * Persisted (bounded) so a restored queue can still resolve.
 */
object Tracks {
    private const val MAX = 3000
    private val map = object : LinkedHashMap<String, PTrack>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PTrack>?) = size > MAX
    }
    private var file: File? = null
    @Volatile private var dirty = false

    fun init(context: Context) {
        file = File(context.filesDir, "plugins/tracks.json")
        runCatching {
            val f = file!!
            if (f.exists()) {
                val list = Manifest.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(PTrack.serializer()), f.readText())
                synchronized(map) { list.forEach { map[songId(it)] = it } }
            }
        }.onFailure { com.ykwim.util.Log.w("plugin", "tracks.json unreadable", it) }
    }

    private val safeId = Regex("^[A-Za-z0-9._-]{1,80}$")

    /** "p:<plugin>:<track>"; odd track ids (URLs…) are hashed so the id stays file-name safe. */
    fun songId(t: PTrack): String {
        val tid = if (safeId.matches(t.id)) t.id
        else "h" + java.security.MessageDigest.getInstance("SHA-1").digest(t.id.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
        return "p:${t.source}:$tid"
    }

    /** Plugin track → Song. Tracks that are plain YouTube videos become YouTube songs. */
    fun toSong(t: PTrack): Song {
        val yt = t.videoId.isNotEmpty() && (t.streamUrl.isEmpty() || Match.youtubeId(t.streamUrl) == t.videoId)
        val id = if (yt) t.videoId else songId(t)
        if (!yt) { synchronized(map) { map[id] = t }; dirty = true }
        return Song(id = id, title = t.title, artist = t.artist, thumb = t.cover, durationSec = t.durationMs / 1000,
            album = t.album, explicit = t.extra["explicit"]?.toBooleanStrictOrNull())
    }

    fun get(songId: String): PTrack? = synchronized(map) { map[songId] }

    /** Split "p:<plugin>:<track>". */
    fun parse(songId: String): Pair<String, String>? {
        if (!songId.startsWith("p:")) return null
        val rest = songId.substring(2)
        val i = rest.indexOf(':')
        return if (i <= 0) null else rest.substring(0, i) to rest.substring(i + 1)
    }

    /** The PTrack for any Song (YouTube songs too), for events, lyrics and artwork. */
    fun of(song: Song): PTrack {
        get(song.id)?.let { return it }
        parse(song.id)?.let { (pid, tid) ->
            return PTrack(id = tid, source = pid, title = song.title, artist = song.artist, durationMs = song.durationSec * 1000, cover = song.thumb)
        }
        return PTrack(
            id = song.id, source = "youtube", title = song.title, artist = song.artist.removeSuffix(" - Topic"),
            durationMs = song.durationSec * 1000, cover = song.thumb, videoId = song.id,
            streamUrl = "https://www.youtube.com/watch?v=${song.id}",
        )
    }

    fun toJson(song: Song): JsonObject = of(song).json()

    fun save() {
        if (!dirty) return
        dirty = false
        val list = synchronized(map) { map.values.toList() }
        runCatching {
            val f = file ?: return
            val tmp = File(f.parentFile, "tracks.json.tmp")
            tmp.writeText(Manifest.json.encodeToString(kotlinx.serialization.builtins.ListSerializer(PTrack.serializer()), list))
            tmp.renameTo(f)
        }
    }
}
