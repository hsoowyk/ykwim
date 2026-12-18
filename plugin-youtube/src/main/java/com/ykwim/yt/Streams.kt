package com.ykwim.yt

import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Where a song's audio comes from, like yt-dlp's client list. ANDROID_VR answers fastest with
 * plain URLs, so it goes first; each retry after a broken stream ([attempt]) starts one step
 * further down the list.
 */
class Streams(private val host: Host, private val music: Music) {
    private class Client(val key: String, val name: String, val id: String, val version: String, val ua: String, val origin: String, val extra: Map<String, Any> = emptyMap(), val signed: Boolean = false)

    private val clients = listOf(
        Client("android_vr", "ANDROID_VR", "28", "1.65.10",
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            "https://www.youtube.com", mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12L")),
        Client("ios", "IOS", "5", "20.10.4",
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "https://www.youtube.com", mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82")),
        Client("android_music", "ANDROID_MUSIC", "21", "7.27.52",
            "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 11) gzip",
            "https://music.youtube.com", mapOf("androidSdkVersion" to 30, "osName" to "Android", "osVersion" to "11"), signed = true),
        Client("tv_embed", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "85", "2.0",
            "Mozilla/5.0 (PlayStation; PlayStation 4/12.00) AppleWebKit/605.1.15 (KHTML, like Gecko)", "https://www.youtube.com"),
    )
    private val order: List<String> get() {
        val base = clients.map { it.key }.toMutableList()
        base.add(1, "newpipe")
        val first = host.setting("client")
        if (first.isNotEmpty() && first in base) { base.remove(first); base.add(0, first) }
        return base
    }

    /** What the app asked for on this call: "high" | "normal" | "low", and "auto" | "opus" | "aac". */
    @Volatile private var want = "high"
    @Volatile private var codec = "auto"

    fun resolve(videoId: String, attempt: Int, quality: String = "", codec: String = ""): JSONObject {
        want = quality.ifEmpty { host.setting("quality").ifEmpty { "high" } }
        this.codec = codec.ifEmpty { "auto" }
        val keys = order
        val reasons = mutableListOf<String>()
        for (i in keys.indices) {
            val key = keys[(attempt + i) % keys.size]
            val t0 = System.currentTimeMillis()
            val r = runCatching { if (key == "newpipe") newpipe(videoId) else innertube(videoId, clients.first { it.key == key }) }
            r.getOrNull()?.let { host.log("I:$videoId via $key · ${System.currentTimeMillis() - t0} ms"); return it }
            val why = r.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message?.take(100)}" } ?: "no audio"
            reasons += "$key → $why"
            host.log("W:$videoId: $key failed ($why)")
        }
        error("No way to play $videoId: " + reasons.joinToString("; "))
    }

    /** Picks by quality: the best, the smallest, or the one nearest 128 kb/s; the codec asked for wins ties. */
    private fun <T> pick(list: List<T>, kbps: (T) -> Long, isOpus: (T) -> Boolean): T? {
        val pref = when (codec) { "opus" -> list.filter(isOpus); "aac" -> list.filterNot(isOpus); else -> list }.ifEmpty { list }
        val cmp = compareBy<T>({ kbps(it) }, { if (isOpus(it)) 1 else 0 })
        return when (want) {
            "low" -> pref.minWithOrNull(cmp)
            "normal" -> pref.minByOrNull { kotlin.math.abs(kbps(it) - 128) }
            else -> pref.maxWithOrNull(cmp)
        }
    }

    private fun innertube(id: String, c: Client): JSONObject? {
        music.boot()
        val cookie = host.cookie.takeIf { c.signed && it.contains("SAPISID") }
        val client = obj("clientName" to c.name, "clientVersion" to c.version, "hl" to host.lang, "gl" to host.country, "visitorData" to music.visitorData)
        c.extra.forEach { (k, v) -> client.put(k, v) }
        val ctx = obj("client" to client)
        if (c.key == "tv_embed") ctx.put("thirdParty", obj("embedUrl" to "https://www.youtube.com/"))
        val body = obj("context" to ctx, "videoId" to id, "contentCheckOk" to true, "racyCheckOk" to true)
        val headers = buildMap {
            put("User-Agent", c.ua); put("X-YouTube-Client-Name", c.id); put("X-YouTube-Client-Version", c.version); put("Origin", c.origin)
            music.visitorData?.let { put("X-Goog-Visitor-Id", it) }
            if (cookie != null) { put("Cookie", cookie); music.authHeader(cookie, c.origin)?.let { put("Authorization", it) } }
        }
        val res = Net.post("${c.origin}/youtubei/v1/player?prettyPrint=false", body.toString(), headers)
        if (res.code !in 200..299) error("HTTP ${res.code}")
        val root = JSONObject(res.body)
        val status = root.optJSONObject("playabilityStatus")
        val ok = status?.str("status")
        if (ok != "OK") error("$ok: ${status?.str("reason").orEmpty()}")
        val sd = root.optJSONObject("streamingData") ?: error("no streamingData")
        val fmts = sd.optJSONArray("adaptiveFormats") ?: return null
        val audio = (0 until fmts.length()).mapNotNull { fmts.optJSONObject(it) }
            .filter { it.str("mimeType").startsWith("audio") && it.has("url") }
        val best = pick(audio, { it.optLong("bitrate") / 1000 }, { it.str("mimeType").contains("opus") }) ?: return null
        val expires = sd.str("expiresInSeconds").toLongOrNull() ?: 18000
        return obj("url" to best.str("url"), "headers" to obj("User-Agent" to c.ua), "source" to c.key,
            "expiresAt" to System.currentTimeMillis() + (expires - 300) * 1000,
            "format" to best.str("mimeType").substringBefore(';'), "bitrate" to best.optLong("bitrate"))
    }

    private fun newpipe(id: String): JSONObject? {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
        val list = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
        val best = pick(list, { it.averageBitrate.toLong() }, { it.format == MediaFormat.WEBMA_OPUS }) ?: return null
        return obj("url" to best.content, "source" to "newpipe", "expiresAt" to System.currentTimeMillis() + 4 * 3600_000L,
            "format" to (best.format?.mimeType ?: ""), "bitrate" to best.averageBitrate * 1000L)
    }
}
