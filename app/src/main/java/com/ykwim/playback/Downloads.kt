package com.ykwim.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import com.ykwim.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Offline downloads: one song at a time into the never-evicted download cache. */
@OptIn(UnstableApi::class)
object Downloads {
    private lateinit var app: Context
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Song>(Channel.UNLIMITED)

    private val _done = MutableStateFlow<List<Song>>(emptyList())
    val done: StateFlow<List<Song>> = _done
    /** id → progress 0..1 for songs waiting or in flight. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress

    fun init(context: Context) {
        app = context.applicationContext
        _done.value = app.getSharedPreferences("ykwim", Context.MODE_PRIVATE).getString("downloads", null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(Song.serializer()), it) }.getOrNull() }.orEmpty()
        scope.launch { for (song in queue) fetch(song) }
    }

    fun isDownloaded(id: String) = _done.value.any { it.id == id }

    fun add(songs: List<Song>) {
        songs.filter { !isDownloaded(it.id) && it.id !in _progress.value }.forEach {
            _progress.value = _progress.value + (it.id to 0f)
            queue.trySend(it)
        }
    }

    fun remove(song: Song) = scope.launch {
        runCatching { AudioCache.downloads(app).removeResource(song.id) }
        save(_done.value.filterNot { it.id == song.id })
    }

    private fun fetch(song: Song) {
        val source = CacheDataSource.Factory()
            .setCache(AudioCache.downloads(app))
            .setUpstreamDataSourceFactory(AudioCache.streamFactory(app))
            .createDataSource()
        val spec = DataSpec.Builder().setUri(Uri.parse("ykwim://song/${song.id}")).setKey(song.id).build()
        val ok = runCatching {
            CacheWriter(source, spec, null) { length, cached, _ ->
                if (length > 0) _progress.value = _progress.value + (song.id to cached.toFloat() / length)
            }.cache()
        }.isSuccess
        _progress.value = _progress.value - song.id
        if (ok) save(listOf(song) + _done.value.filterNot { it.id == song.id })
    }

    private fun save(list: List<Song>) {
        _done.value = list
        app.getSharedPreferences("ykwim", Context.MODE_PRIVATE).edit()
            .putString("downloads", json.encodeToString(ListSerializer(Song.serializer()), list)).apply()
    }
}
