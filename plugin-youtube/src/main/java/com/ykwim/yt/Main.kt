package com.ykwim.yt

import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import java.util.function.Consumer

/** What the plugin knows about ykwim: settings (the sign-in cookie among them), language, log. */
class Host(map: Map<String, Any?>) {
    @Suppress("UNCHECKED_CAST")
    private val logger = map["log"] as? Consumer<String>
    @Volatile private var settings: JSONObject = runCatching { JSONObject(map["settings"] as? String ?: "{}") }.getOrDefault(JSONObject())
    val lang = "en"
    val country: String = Locale.getDefault().country.ifBlank { "US" }

    fun setting(k: String) = settings.str(k)
    val cookie get() = setting("cookie")
    fun update(s: JSONObject?) { if (s != null) settings = s }
    fun log(line: String) { runCatching { logger?.accept(line) } }
}

/**
 * Entry point ykwim's dex runtime calls: `Main(host)` once, then `call(method, paramsJson)`.
 * Methods follow meofishes' process protocol plus ykwim's extensions.
 */
class Main(map: Map<String, Any?>) {
    private val host = Host(map)
    private val music = Music(host)
    private val pipe = Pipe()
    private val streams = Streams(host, music)
    private val explore = Explore(host, music)

    init {
        NewPipe.init(PipeDownloader, Localization("en", host.country), ContentCountry(host.country))
        // Warm up the YouTube Music client in the background so the first home/radio is quick.
        Thread({ music.boot() }, "yt-boot").apply { isDaemon = true }.start()
    }

    fun call(method: String, paramsJson: String): String {
        val p = runCatching { JSONObject(paramsJson) }.getOrDefault(JSONObject())
        val out: Any? = when (method) {
            "initialize" -> { host.update(p.optJSONObject("settings")); obj("capabilities" to CAPS, "name" to "YouTube Music") }
            "settings" -> { host.update(p); null }
            "search" -> runCatching { music.search(p.str("query"), p.str("filter"), p.str("page")) }
                .onFailure { host.log("W:search: ${it.message}, trying NewPipe") }.getOrNull()
                ?.takeIf { r -> listOf("tracks", "collections", "artists").any { (r.optJSONArray(it)?.length() ?: 0) > 0 } }
                ?: pipe.search(p.str("query"), p.str("filter"), p.str("page"))
            "suggest" -> arr(pipe.suggest(p.str("query")))
            "home" -> obj("title" to "", "sections" to music.home())
            "recommend" -> recommend(videoId(p.optJSONObject("track")))
            "open" -> open(p.optJSONObject("collection")?.str("id").orEmpty(), p.str("page"))
            "artist" -> p.optJSONObject("artist").let { a ->
                val url = a?.str("id").orEmpty()
                val ch = Regex("(UC[A-Za-z0-9_-]{22})").find(url)?.groupValues?.get(1)
                ch?.let { runCatching { music.artist(it) }.onFailure { e -> host.log("W:artist: ${e.message}") }.getOrNull() }
                    ?: pipe.artist(url, a?.str("name").orEmpty())
            }
            "explore" -> p.str("id").let { id -> if (id.isEmpty()) explore.top(p.str("country")) else explore.page(id) }
            "link" -> p.str("url").let { if (Spotify.isLink(it)) Spotify.link(it) else pipe.link(it) }
            "track" -> obj("track" to pipe.track(videoId(p.optJSONObject("track"))))
            // Tracks that aren't YouTube videos (Spotify links): null, and the app finds them on YouTube by name.
            "resolve" -> runCatching { videoId(p.optJSONObject("track")) }.getOrNull()?.let { streams.resolve(it, p.optInt("attempt", 0), p.str("quality"), p.str("codec")) }
            "playlists" -> arr(music.playlists())
            "account" -> music.account() ?: JSONObject()
            "event" -> { event(p.str("name"), p.optJSONObject("payload")); null }
            "close" -> null
            else -> throw UnsupportedOperationException("unknown method $method")
        }
        return out?.toString() ?: "null"
    }

    private fun videoId(t: JSONObject?): String {
        t ?: error("no track")
        return t.str("videoId").ifEmpty { Regex("(?:[?&]v=|youtu\\.be/)([A-Za-z0-9_-]{11})").find(t.str("streamUrl"))?.groupValues?.get(1).orEmpty() }
            .ifEmpty { t.str("id").takeIf { it.length == 11 }.orEmpty() }
            .ifEmpty { error("not a YouTube track") }
    }

    /** YouTube Music's own radio first; NewPipe's related videos if that fails. */
    private fun recommend(id: String): JSONObject {
        val radio = runCatching { music.radio(id) }.onFailure { host.log("W:radio: ${it.message}") }.getOrDefault(emptyList())
        if (radio.isNotEmpty()) return obj("title" to "Up next", "tracks" to radio)
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
        val related = info.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { s ->
            val v = Regex("v=([A-Za-z0-9_-]{11})").find(s.url)?.groupValues?.get(1) ?: return@mapNotNull null
            track(v, s.name, s.uploaderName.orEmpty().removeSuffix(" - Topic"), upscale(s.thumbnails.maxByOrNull { it.height }?.url.orEmpty()), s.duration)
        }
        return obj("title" to "Related", "tracks" to related)
    }

    /** Public playlists through NewPipe; Liked songs and private ones through the signed-in web API. */
    private fun open(url: String, page: String): JSONObject {
        if (Spotify.isCollection(url)) return Spotify.open(url)
        val list = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1)
        // Mixes and radios (an artist's radio, "Shuffle"): the watch queue, not a playlist page.
        if (list != null && list.startsWith("RD") && page.isEmpty()) runCatching { return music.mix(list) }.onFailure { host.log("W:mix: ${it.message}") }
        val signed = host.cookie.contains("SAPISID")
        if (list != null && signed && (list == "LM" || list.startsWith("PL") && page.isEmpty() && runCatching { return pipe.open(url, page) }.isFailure)) {
            return music.playlist(list)
        }
        return pipe.open(url, page)
    }

    private fun event(name: String, payload: JSONObject?) {
        val t = payload?.optJSONObject("track") ?: return
        when (name) {
            "track.like" -> music.like(videoId(t), true)
            "track.unlike" -> music.like(videoId(t), false)
        }
    }

    companion object {
        private val CAPS = JSONArray(listOf("search", "suggest", "home", "recommend", "open", "artist", "link", "track", "stream", "playlists", "account", "events", "explore"))
    }
}
