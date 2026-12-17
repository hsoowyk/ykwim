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

data class PlayerUi(
    val current: Song? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val queue: List<Song> = emptyList(),
    val index: Int = 0,
    val durationMs: Long = 0,
    val error: String? = null,
)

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
                    _ui.value = _ui.value.copy(error = "Couldn't play this one. Skipping…")
                    if (c.hasNextMediaItem()) { c.seekToNextMediaItem(); c.prepare(); c.play() }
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
        )
    }

    val positionMs: Long get() = controller?.currentPosition ?: 0
    val isPlaying: Boolean get() = controller?.isPlaying == true

    fun play(songs: List<Song>, start: Int = 0) {
        val c = controller ?: return
        c.setMediaItems(songs.map { it.toMediaItem() }, start, 0)
        c.prepare()
        c.play()
    }

    fun playNext(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(listOf(song))
        c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.isPlaying) c.pause() else c.play()
    }

    fun setPlaying(on: Boolean) { controller?.let { if (on) it.play() else it.pause() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun skipTo(index: Int) { controller?.seekToDefaultPosition(index) }
    fun move(from: Int, to: Int) { controller?.moveMediaItem(from, to) }
    fun remove(index: Int) { controller?.removeMediaItem(index) }
}
