package com.ykwim.playback

import android.content.Context
import com.ykwim.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable data class Bookmark(val id: String, val song: Song, val positionMs: Long, val at: Long, val note: String = "")
@Serializable data class Snooze(val song: Song, val until: Long)
@Serializable data class AlbumRef(val url: String, val title: String, val thumb: String = "")
/** A headphone or Bluetooth device that starts the music when it connects. */
@Serializable data class DeviceRule(val key: String, val name: String, val autoplay: Boolean = true)
/** A download waiting, running, paused or failed. */
@Serializable data class DlJob(val song: Song, val quality: String = "high", val state: Int = DL_QUEUED, val error: String = "", val smart: Boolean = false, val added: Long = 0)
/** What we know about a finished download. */
@Serializable data class DlMeta(val quality: String = "high", val bytes: Long = 0, val smart: Boolean = false, val at: Long = 0)

const val DL_QUEUED = 0
const val DL_RUNNING = 1
const val DL_PAUSED = 2
const val DL_FAILED = 3

@Serializable
data class PlaybackData(
    val queues: List<QueueSnap> = emptyList(),
    val currentQueue: String = "",
    val bookmarks: List<Bookmark> = emptyList(),
    val snoozed: Map<String, Snooze> = emptyMap(),
    val notTaste: Map<String, Song> = emptyMap(),
    /** Songs known to belong to an album page (learned when one is opened). */
    val albums: Map<String, AlbumRef> = emptyMap(),
    val devices: List<DeviceRule> = emptyList(),
    /** Local playlist ids kept downloaded ("Keep in sync"). */
    val syncLists: List<String> = emptyList(),
    val dlJobs: List<DlJob> = emptyList(),
    val dlMeta: Map<String, DlMeta> = emptyMap(),
)

/**
 * The playback features' own file (queues, bookmarks, snoozes, download queue…), written on a
 * background thread a moment after the last change, like the brain.
 */
@OptIn(FlowPreview::class)
object PlaybackStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null
    private val _data = MutableStateFlow(PlaybackData())
    val data: StateFlow<PlaybackData> = _data

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "playback.json")
        file = f
        _data.value = runCatching { json.decodeFromString<PlaybackData>(f.readText()) }.getOrDefault(PlaybackData())
        io.launch {
            _data.drop(1).debounce(1200).collect { d ->
                runCatching {
                    val tmp = File(f.parentFile, "playback.tmp")
                    tmp.writeText(json.encodeToString(PlaybackData.serializer(), d))
                    tmp.renameTo(f)
                }.onFailure { com.ykwim.util.Log.w("playback", "save failed", it) }
            }
        }
    }

    fun edit(f: (PlaybackData) -> PlaybackData) = _data.update(f)
    val value get() = _data.value
}
