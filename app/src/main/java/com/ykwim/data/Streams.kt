package com.ykwim.data

import com.ykwim.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap

/**
 * Where a song's audio comes from, with fallbacks — the same idea as yt-dlp's client list,
 * without shipping Python:
 *  1. NewPipe Extractor (web client, deciphers signatures).
 *  2. InnerTube player as ANDROID_VR, IOS, ANDROID_MUSIC (signed in when possible) and the
 *     TV embedded player. These return plain audio URLs, so nothing needs deciphering.
 * A source that failed for a song (at resolve time or while streaming) is skipped next time.
 */
object Streams {
    class Stream(val url: String, val source: String, val userAgent: String?, val expiresAt: Long)

    private class Client(val key: String, val name: String, val id: String, val version: String, val ua: String, val host: String, val extra: Map<String, Any> = emptyMap(), val signed: Boolean = false)

    private val CLIENTS = listOf(
        Client("android_vr", "ANDROID_VR", "28", "1.65.10",
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            "https://www.youtube.com", mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12L")),
        Client("ios", "IOS", "5", "20.10.4",
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "https://www.youtube.com", mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82")),
        Client("android_music", "ANDROID_MUSIC", "21", "7.27.52",
            "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 11) gzip",
            "https://music.youtube.com", mapOf("androidSdkVersion" to 30, "osName" to "Android", "osVersion" to "11"), signed = true),
        Client("tv_embed", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "85", "2.0", "Mozilla/5.0 (PlayStation; PlayStation 4/12.00) AppleWebKit/605.1.15 (KHTML, like Gecko)",
            "https://www.youtube.com"),
    )

    val ORDER = listOf("newpipe") + CLIENTS.map { it.key }

    private val failed = ConcurrentHashMap<String, MutableSet<String>>()
    private val json = Json { ignoreUnknownKeys = true }

    /** The last source that failed for [id] should not be tried again for a while. */
    fun markFailed(id: String, source: String) {
        failed.getOrPut(id) { ConcurrentHashMap.newKeySet() }.add(source)
        Log.w("stream", "$id: $source failed, will try ${ORDER.firstOrNull { it !in failed[id]!! } ?: "nothing else"} next")
    }
    fun exhausted(id: String) = ORDER.all { it in failed[id].orEmpty() }
    fun reset(id: String) { failed.remove(id) }

    /** Tries each source in order. [newpipe] is the existing NewPipe path. */
    fun resolve(id: String, newpipe: () -> Stream?): Stream {
        val skip = failed[id].orEmpty()
        val reasons = mutableListOf<String>()
        for (key in ORDER) {
            if (key in skip) continue
            val t0 = System.currentTimeMillis()
            val r = runCatching {
                if (key == "newpipe") newpipe() else innertube(id, CLIENTS.first { it.key == key })
            }
            r.getOrNull()?.let {
                Log.i("stream", "$id via $key · ${System.currentTimeMillis() - t0} ms")
                return it
            }
            val why = r.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message?.take(120)}" } ?: "no audio"
            reasons += "$key → $why"
            Log.w("stream", "$id: $key failed ($why)")
            failed.getOrPut(id) { ConcurrentHashMap.newKeySet() }.add(key)
        }
        // Everything failed: forget the failures so a later retry starts fresh.
        failed.remove(id)
        error("No source could play $id:\n" + reasons.joinToString("\n"))
    }

    private fun innertube(id: String, c: Client): Stream? {
        val cookie = if (c.signed) Account.cookie.value else null
        val client = buildMap<String, Any> {
            put("clientName", c.name); put("clientVersion", c.version); put("hl", "en"); put("gl", java.util.Locale.getDefault().country.ifBlank { "US" })
            InnerTube.visitor()?.let { put("visitorData", it) }
            putAll(c.extra)
        }
        val ctx = buildMap<String, Any> {
            put("client", client)
            if (c.key == "tv_embed") put("thirdParty", mapOf("embedUrl" to "https://www.youtube.com/"))
        }
        val body = toJson(mapOf("context" to ctx, "videoId" to id, "contentCheckOk" to true, "racyCheckOk" to true))
        val req = Request.Builder()
            .url("${c.host}/youtubei/v1/player?prettyPrint=false")
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("User-Agent", c.ua)
            .header("X-YouTube-Client-Name", c.id).header("X-YouTube-Client-Version", c.version)
            .header("Origin", c.host)
            .apply {
                InnerTube.visitor()?.let { header("X-Goog-Visitor-Id", it) }
                if (cookie != null) { header("Cookie", cookie); InnerTube.authHeader(cookie, c.host)?.let { header("Authorization", it) } }
            }
            .build()
        val root = Http.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            json.parseToJsonElement(res.body.string()).jsonObject
        }
        val status = root["playabilityStatus"]?.jsonObject
        val ok = status?.get("status")?.jsonPrimitive?.contentOrNull
        if (ok != "OK") error("$ok: ${status?.get("reason")?.jsonPrimitive?.contentOrNull.orEmpty()}")
        val sd = root["streamingData"]?.jsonObject ?: error("no streamingData")
        val audio = (sd["adaptiveFormats"] as? JsonArray).orEmpty().map { it.jsonObject }
            .filter { it["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("audio") && it["url"] != null }
        val best = audio.maxWithOrNull(compareBy<JsonObject>(
            { it["bitrate"]?.jsonPrimitive?.longOrNull ?: 0 },
            { if (it["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().contains("opus")) 1 else 0 },
        )) ?: return null
        val expires = sd["expiresInSeconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 18000
        Log.d("stream", "$id ${c.key}: ${best["mimeType"]?.jsonPrimitive?.contentOrNull?.substringBefore(';')} ${(best["bitrate"]?.jsonPrimitive?.longOrNull ?: 0) / 1000} kbps")
        return Stream(best["url"]!!.jsonPrimitive.content, c.key, c.ua, System.currentTimeMillis() + (expires - 300) * 1000)
    }

    private fun toJson(v: Any?): String = when (v) {
        null -> "null"
        is String -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        is Number, is Boolean -> v.toString()
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, x) -> toJson(k.toString()) + ":" + toJson(x) }
        is List<*> -> v.joinToString(",", "[", "]") { toJson(it) }
        else -> toJson(v.toString())
    }
}
