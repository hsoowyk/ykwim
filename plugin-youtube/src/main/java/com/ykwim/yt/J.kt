package com.ykwim.yt

import org.json.JSONArray
import org.json.JSONObject

/** Tiny org.json helpers (org.json is part of Android, so the plugin doesn't ship a JSON library). */
fun obj(vararg kv: Pair<String, Any?>): JSONObject = JSONObject().apply { kv.forEach { (k, v) -> if (v != null) put(k, wrap(v)) } }
fun arr(list: Iterable<Any?>): JSONArray = JSONArray().apply { list.forEach { put(wrap(it)) } }

private fun wrap(v: Any?): Any? = when (v) {
    null -> JSONObject.NULL
    is JSONObject, is JSONArray, is String, is Number, is Boolean -> v
    is Map<*, *> -> JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), wrap(x)) } }
    is Iterable<*> -> arr(v)
    else -> v.toString()
}

fun JSONObject.str(k: String): String = optString(k, "").let { if (it == "null") "" else it }

/** Walks a JSON tree. */
fun walk(e: Any?, f: (String, JSONObject) -> Boolean) {
    when (e) {
        is JSONObject -> for (k in e.keys()) { val v = e.opt(k); if (v is JSONObject && f(k, v)) continue; walk(v, f) }
        is JSONArray -> for (i in 0 until e.length()) walk(e.opt(i), f)
    }
}

/** All values under [key] anywhere in the tree (not descending into matches). */
fun findAll(root: Any?, key: String): List<Any> {
    val out = mutableListOf<Any>()
    fun go(e: Any?) {
        when (e) {
            is JSONObject -> for (k in e.keys()) { val v = e.opt(k); if (k == key && v != null) out += v else go(v) }
            is JSONArray -> for (i in 0 until e.length()) go(e.opt(i))
        }
    }
    go(root)
    return out
}

fun find(root: Any?, key: String): List<JSONObject> = findAll(root, key).filterIsInstance<JSONObject>()

/** A YouTube Music track as ykwim's plugin API wants it. */
fun track(videoId: String, title: String, artist: String, cover: String, durationSec: Long, kind: String = "song", album: String = ""): JSONObject =
    obj("id" to videoId, "videoId" to videoId, "title" to title, "artist" to artist, "album" to album.ifEmpty { null },
        "cover" to cover, "durationMs" to durationSec.coerceAtLeast(0) * 1000, "kind" to kind)

/** Google's image server serves any size: ask for a sharp one (banners and lyrics backgrounds need it). */
fun upscale(url: String, size: Int = 720): String = when {
    url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
        url.replace(Regex("=w\\d+-h\\d+[^/]*$"), "=w$size-h$size-l90-rj").replace(Regex("=s\\d+[^/]*$"), "=s$size")
    url.contains("i.ytimg.com/vi/") -> url.replace(Regex("/(default|mqdefault|hqdefault|sddefault)\\.jpg.*$"), "/hqdefault.jpg")
    else -> url
}
