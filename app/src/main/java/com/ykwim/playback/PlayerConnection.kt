package com.ykwim.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ykwim.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class PlayerUi(
    val current: Song? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val queue: List<Song> = emptyList(),
    val index: Int = 0,
    val durationMs: Long = 0,
    val error: String? = null,
    val shuffle: Boolean = false,
    /** Player.REPEAT_MODE_OFF / ONE / ALL. */
    val repeat: Int = Player.REPEAT_MODE_OFF,
)

/** "Repeat this song N more times" — shared between UI and service (same process). */
object RepeatN {
    val left = MutableStateFlow(0)
}

/** UI-side handle on the playback service. */
object PlayerConnection {
    private var controller: MediaController? = null
    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    fun connect(context: Context) {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh()
                override fun onPlayerError(error: PlaybackException) {
                    com.ykwim.util.Log.e("play", "Playback failed on ${c.currentMediaItem?.mediaId} (${c.currentMediaItem?.mediaMetadata?.title}): ${error.errorCodeName}", error)
                    // The service retries with other sources and skips only if all fail.
                    _ui.value = _ui.value.copy(error = "Hiccup with this one — trying another way…")
                }
            })
            refresh()
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        controller?.release()
        controller = null
    }

    private fun refresh() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
        val current = c.currentMediaItem?.toSong()
        val dur = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: ((current?.durationSec ?: 0) * 1000)
        _ui.value = PlayerUi(
            current = current,
            playing = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING),
            buffering = c.playbackState == Player.STATE_BUFFERING,
            queue = queue,
            index = c.currentMediaItemIndex,
            durationMs = dur,
            error = _ui.value.error.takeIf { c.playbackState == Player.STATE_IDLE },
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
        )
    }

    val positionMs: Long get() = controller?.currentPosition ?: 0
    val isPlaying: Boolean get() = controller?.isPlaying == true

    fun play(songs: List<Song>, start: Int = 0, positionMs: Long = 0) {
        val c = controller ?: return
        if (PlaybackPrefs.multiQueue.value) stashQueue(songs)
        c.setMediaItems(songs.map { it.toMediaItem() }, start, positionMs)
        c.prepare()
        c.play()
    }

    fun playNext(song: Song) = playNext(listOf(song))

    // Where the last "Play next" ended, so several in a row keep their order.
    private var nextEnd: Int? = null
    private var nextAnchor: String? = null

    fun playNext(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(songs)
        val cur = c.currentMediaItemIndex
        if (nextAnchor != c.currentMediaItem?.mediaId) nextEnd = null
        val at = if (PlaybackPrefs.insertInOrder.value) QueueBook.nextSlot(cur, nextEnd, c.mediaItemCount) else cur + 1
        c.addMediaItems(at, songs.map { it.toMediaItem() })
        nextEnd = at + songs.size; nextAnchor = c.currentMediaItem?.mediaId
    }

    /** "Play after this album": after the run of songs from the current album. */
    fun playAfterAlbum(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(songs)
        val keys = (0 until c.mediaItemCount).map { SongRules.albumKey(c.getMediaItemAt(it).toSong()) }
        c.addMediaItems(QueueBook.afterRun(keys, c.currentMediaItemIndex), songs.map { it.toMediaItem() })
    }

    // ── Several queues ──

    /** Saves what's playing to the queue book before something new replaces it. */
    fun stashQueue(incoming: List<Song> = emptyList()) {
        val c = controller ?: return
        if (c.mediaItemCount < 2) return
        val songs = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
        if (incoming.isNotEmpty() && QueueBook.sameOrder(songs, incoming)) return
        val d = PlaybackStore.value
        val id = QueueBook.findSame(d.queues, songs)?.id ?: ("q" + System.currentTimeMillis().toString(36))
        val snap = QueueSnap(id, QueueBook.name(songs) { SongRules.albumOf(it.id)?.title ?: it.album.ifBlank { null } }, songs.take(500),
            c.currentMediaItemIndex, c.currentPosition, c.shuffleModeEnabled, c.repeatMode, System.currentTimeMillis())
        PlaybackStore.edit { it.copy(queues = QueueBook.put(it.queues, snap)) }
    }

    /** Swaps to a saved queue (the current one is saved first). */
    fun restoreQueue(id: String) {
        val c = controller ?: return
        val q = PlaybackStore.value.queues.firstOrNull { it.id == id } ?: return
        stashQueue()
        c.setMediaItems(q.songs.map { it.toMediaItem() }, q.index.coerceIn(0, (q.songs.size - 1).coerceAtLeast(0)), q.positionMs)
        c.shuffleModeEnabled = q.shuffle
        c.repeatMode = q.repeat
        c.prepare(); c.play()
        PlaybackStore.edit { it.copy(queues = QueueBook.remove(it.queues, id)) }
    }

    /** "Move to top" for several selected queue rows. */
    fun moveToTop(selected: Set<Int>) {
        val c = controller ?: return
        val target = QueueBook.moveToTop(c.mediaItemCount, c.currentMediaItemIndex, selected)
        QueueBook.planMoves(target).forEach { (f, t) -> c.moveMediaItem(f, t) }
    }

    fun removeMany(indexes: Set<Int>) {
        val c = controller ?: return
        indexes.sortedDescending().forEach { if (it != c.currentMediaItemIndex) c.removeMediaItem(it) }
    }

    fun addToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(songs)
        c.addMediaItems(songs.map { it.toMediaItem() })
    }

    /** Start a radio from one song: it plays now, related songs follow (filtered by the brain). */
    fun radio(song: Song) {
        play(listOf(song))
        com.ykwim.data.Brain.why[song.id] = "Radio seed"
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            val more = com.ykwim.data.Brain.pickForRadio(song, com.ykwim.data.Repo.related(song.id), 20)
            val c = controller ?: return@launch
            if (c.currentMediaItem?.mediaId == song.id) c.addMediaItems(more.map { it.toMediaItem() })
        }
    }

    fun setShuffle(on: Boolean) { controller?.shuffleModeEnabled = on }

    /** Off → All → One → Off. Clears any "repeat N times". */
    fun cycleRepeat() {
        val c = controller ?: return
        RepeatN.left.value = 0
        c.repeatMode = when (c.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
    }

    /** Play the current song [times] more times, then carry on with the queue. */
    fun repeatTimes(times: Int) {
        val c = controller ?: return
        RepeatN.left.value = times
        c.repeatMode = if (times > 0) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /** Settings that should follow the current song (per-song memory) are re-applied by the service. */
    fun sendCommand(action: String) {
        controller?.sendCustomCommand(androidx.media3.session.SessionCommand(action, android.os.Bundle.EMPTY), android.os.Bundle.EMPTY)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.isPlaying) c.pause() else c.play()
    }

    fun setPlaying(on: Boolean) { controller?.let { if (on) it.play() else it.pause() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(ms: Long) { controller?.seekTo(ms); Together.onLocalSeek(ms); com.ykwim.plugins.Plugins.emit("playback.seek", mapOf("positionMs" to ms)) }
    fun skipTo(index: Int) { controller?.seekToDefaultPosition(index) }
    fun move(from: Int, to: Int) { controller?.moveMediaItem(from, to) }
    fun remove(index: Int) { controller?.removeMediaItem(index) }
}
