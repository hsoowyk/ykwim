package com.ykwim.lyrics

import com.ykwim.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.Locale

/** Lyric translation (Google Translate's public endpoint), one request per song, kept in memory. */
object Translate {
    private val _lines = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Original line → translated line, for the current song. */
    val lines: StateFlow<Map<String, String>> = _lines
    private var key = ""
    private val cache = object : LinkedHashMap<String, Map<String, String>>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Map<String, String>>) = size > 20
    }

    fun target(): String = com.ykwim.data.Prefs.translateTo.value.ifBlank { Locale.getDefault().language.ifBlank { "en" } }

    fun clear() { key = ""; _lines.value = emptyMap() }

    suspend fun load(songId: String, texts: List<String>) {
        val tl = target()
        val k = "$songId:$tl"
        if (k == key) return
        key = k
        cache[k]?.let { _lines.value = it; return }
        _lines.value = emptyMap()
        val src = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (src.isEmpty()) return
        val out = HashMap<String, String>()
        withContext(Dispatchers.IO) {
            // Batches under ~4000 characters; one line per row so the rows map back 1:1.
            val batches = mutableListOf<MutableList<String>>(mutableListOf())
            var len = 0
            src.forEach { s -> if (len + s.length > 3800 && batches.last().isNotEmpty()) { batches += mutableListOf<String>(); len = 0 }; batches.last() += s; len += s.length + 1 }
            for (b in batches) runCatching {
                val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
                    .addQueryParameter("client", "gtx").addQueryParameter("sl", "auto").addQueryParameter("tl", tl).addQueryParameter("dt", "t")
                    .addQueryParameter("q", b.joinToString("\n")).build()
                val body = Http.client.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }
                val root = Json.parseToJsonElement(body) as JsonArray
                if ((root.getOrNull(2) as? JsonPrimitive)?.contentOrNull == tl) return@runCatching // already in that language
                val joined = (root[0] as JsonArray).joinToString("") { seg -> ((seg as JsonArray)[0] as? JsonPrimitive)?.contentOrNull.orEmpty() }
                val rows = joined.split('\n')
                if (rows.size == b.size) b.forEachIndexed { i, s -> rows[i].trim().takeIf { it.isNotEmpty() && !it.equals(s, true) }?.let { out[s] = it } }
            }.onFailure { com.ykwim.util.Log.w("lyrics", "Translate failed: ${it.message}") }
        }
        if (key != k) return
        cache[k] = out
        _lines.value = out
    }
}
