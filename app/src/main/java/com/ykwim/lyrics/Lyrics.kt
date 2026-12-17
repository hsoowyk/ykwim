package com.ykwim.lyrics

import android.content.Context
import android.util.Base64
import com.ykwim.data.Http
import com.ykwim.data.Prefs
import com.ykwim.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File
import java.util.zip.Inflater
import kotlin.math.abs

sealed interface LyricsState {
    data object Idle : LyricsState
    data object Loading : LyricsState
    data object NotFound : LyricsState
    data class Ready(val doc: LyricsDoc) : LyricsState
}

/**
 * Lyrics come from plugins (fnt + lyrics), asked in parallel in Plugin priority order: the
 * first with word sync wins, otherwise the first with line sync, otherwise plain text.
 */
object Lyrics {

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val state: StateFlow<LyricsState> = _state
    private var currentId: String? = null
    private lateinit var dir: File

    /** Per-song offset the user nudged, in ms. */
    private val _offset = MutableStateFlow(0L)
    val offset: StateFlow<Long> = _offset

    fun init(context: Context) { dir = File(context.filesDir, "lyrics").apply { mkdirs() } }

    fun nudge(deltaMs: Long) {
        _offset.value += deltaMs
        currentId?.let { File(dir, "$it.off").writeText(_offset.value.toString()) }
    }

    suspend fun load(song: Song?) {
        if (song == null) { currentId = null; _state.value = LyricsState.Idle; return }
        if (song.id == currentId && _state.value !is LyricsState.NotFound) return
        currentId = song.id
        _offset.value = runCatching { File(dir, "${song.id}.off").readText().toLong() }.getOrDefault(0L)
        val cached = File(dir, "${song.id}.json")
        if (cached.exists()) {
            runCatching { json.decodeFromString(LyricsDoc.serializer(), cached.readText()) }.getOrNull()?.let {
                _state.value = LyricsState.Ready(it); return
            }
        }
        _state.value = LyricsState.Loading
        val doc = withContext(Dispatchers.IO) { fetch(song) }
        if (currentId != song.id) return
        _state.value = if (doc != null) {
            runCatching { cached.writeText(json.encodeToString(LyricsDoc.serializer(), doc)) }
            com.ykwim.plugins.Plugins.emit("lyrics.found", mapOf("track" to song, "provider" to doc.source, "sync" to if (doc.wordSynced) "word" else if (doc.synced) "line" else "none"))
            LyricsState.Ready(doc)
        } else LyricsState.NotFound
    }

    /** Throw away the cached pick and search again. */
    suspend fun refetch(song: Song) {
        File(dir, "${song.id}.json").delete(); currentId = null; load(song)
    }

    private suspend fun fetch(song: Song): LyricsDoc? = coroutineScope {
        val jobs = com.ykwim.plugins.Plugins.lyricSources().map { it.first }.map { key ->
            key to async {
                val t0 = System.currentTimeMillis()
                val r = withTimeoutOrNull(9000) {
                    runCatching {
                        com.ykwim.plugins.Plugins.lyrics(key, song)
                    }.onFailure { com.ykwim.util.Log.w("lyrics", "$key failed", it) }.getOrNull()
                }
                com.ykwim.util.Log.d("lyrics", "$key → " + (r?.let { "${it.lines.size} lines" + (if (it.wordSynced) ", word-synced" else if (it.synced) ", line-synced" else ", plain") } ?: "nothing") + " · ${System.currentTimeMillis() - t0} ms")
                r
            }
        }
        if (jobs.isEmpty()) return@coroutineScope null
        // Return as soon as any source has word-synced lyrics.
        val pending = jobs.map { it.second }.toMutableList()
        while (pending.isNotEmpty()) {
            val (done, doc) = select { pending.forEach { d -> d.onAwait { d to it } } }
            pending.remove(done)
            if (doc?.wordSynced == true) { pending.forEach { it.cancel() }; return@coroutineScope doc }
        }
        // Otherwise the richest result, ties going to the higher-priority source.
        jobs.mapNotNull { it.second.await() }.maxByOrNull { it.rank }
    }

    private val junk = Regex("""\s*[(\[](official|lyric|lyrics|audio|video|visualizer|music video|mv|hd|4k|explicit|clean|remaster|prod)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    fun cleanTitle(t: String) = t.replace(junk, "").replace(Regex("""\s*\|.*$"""), "").trim()
    fun cleanArtist(a: String) = a.removeSuffix(" - Topic").split(",", " & ", " x ", " feat", " ft.").first().trim()
}
