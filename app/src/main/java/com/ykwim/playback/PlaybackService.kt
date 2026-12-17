package com.ykwim.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import android.os.Bundle
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ykwim.data.Http
import com.ykwim.data.LocalStore
import com.ykwim.data.Prefs
import androidx.media3.common.PlaybackParameters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import com.ykwim.data.Repo
import com.ykwim.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
object AudioCache {
    @Volatile private var cache: SimpleCache? = null
    @Volatile private var downloads: SimpleCache? = null
    @Volatile private var db: StandaloneDatabaseProvider? = null
    private fun db(context: Context) = db ?: synchronized(this) { db ?: StandaloneDatabaseProvider(context.applicationContext).also { db = it } }

    /** Songs streamed recently, evicted least-recently-used. */
    fun get(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "audio"),
            LeastRecentlyUsedCacheEvictor((Prefs.cacheGb.value * 1024 * 1024 * 1024).toLong()),
            db(context),
        ).also { cache = it }
    }

    /** Songs the user downloaded on purpose: never evicted. */
    fun downloads(context: Context): SimpleCache = downloads ?: synchronized(this) {
        downloads ?: SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), db(context)).also { downloads = it }
    }

    /** Network → stream cache, resolving ykwim://song/<id> to a real audio URL. */
    fun streamFactory(context: Context): CacheDataSource.Factory {
        val upstream = ResolvingDataSource.Factory(OkHttpDataSource.Factory(Http.client)) { spec ->
            if (spec.uri.scheme == "ykwim") {
                val s = Repo.resolveStream(spec.uri.lastPathSegment!!)
                // Android/iOS client URLs expect the same User-Agent that asked for them.
                spec.withUri(Uri.parse(s.url)).let { d -> s.userAgent?.let { d.withAdditionalHeaders(mapOf("User-Agent" to it)) } ?: d }
            } else spec
        }
        return CacheDataSource.Factory()
            .setCache(get(context))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** What the player reads from: downloads first (read-only), then the stream cache. */
    fun playerFactory(context: Context): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(downloads(context))
        .setUpstreamDataSourceFactory(streamFactory(context))
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var player: ExoPlayer? = null
    @Volatile private var sleepVol = 1f
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val dataSource = AudioCache.playerFactory(this)

        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(Normalizer, AudioLevels))
                .build()
        }

        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            private var bufferingSince = 0L
            override fun onAudioSessionIdChanged(audioSessionId: Int) { Eq.attach(audioSessionId) }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                saveQueueSoon()
                com.ykwim.plugins.Plugins.emit("queue.change", mapOf("size" to player.mediaItemCount, "index" to player.currentMediaItemIndex))
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (player.playbackState == Player.STATE_READY) com.ykwim.plugins.Plugins.emit(if (isPlaying) "playback.resume" else "playback.pause", mapOf("track" to player.currentMediaItem?.toSong(), "positionMs" to player.currentPosition))
            }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                // A user seek to the next song ("skip") arrives here before the transition.
                if (reason == Player.DISCONTINUITY_REASON_SEEK && oldPosition.mediaItemIndex != newPosition.mediaItemIndex) userSkip = true
            }
            override fun onPlaybackStateChanged(state: Int) {
                val now = System.currentTimeMillis()
                when (state) {
                    Player.STATE_BUFFERING -> bufferingSince = now
                    Player.STATE_READY -> if (bufferingSince > 0) {
                        val ms = now - bufferingSince
                        if (ms > 2500) com.ykwim.util.Log.w("play", "Stalled ${ms} ms buffering ${player.currentMediaItem?.mediaId} at ${player.currentPosition / 1000}s")
                        else com.ykwim.util.Log.d("play", "Ready after ${ms} ms")
                        bufferingSince = 0
                    }
                    Player.STATE_ENDED -> com.ykwim.util.Log.i("play", "Queue ended")
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val item = player.currentMediaItem
                val id = item?.mediaId
                com.ykwim.util.Log.e("play", "Player error ${error.errorCodeName} on $id (${item?.mediaMetadata?.title})", error)
                if (id == null) return
                // Stream broke (expired URL, 403, network): retry the same spot with the next source.
                val src = Repo.sourceOf(id)
                val io = error.errorCode in 2000..2999
                if (io && src != null && src != "plugin") {
                    com.ykwim.data.Streams.markFailed(id, src)
                    Repo.invalidate(id)
                    if (!com.ykwim.data.Streams.exhausted(id) && retries++ < 4) {
                        val pos = player.currentPosition
                        com.ykwim.util.Log.i("play", "Retrying $id at ${pos / 1000}s with another source")
                        player.seekTo(player.currentMediaItemIndex, pos); player.prepare(); player.play()
                        return
                    }
                }
                // Nothing worked: move on.
                retries = 0
                com.ykwim.data.Streams.reset(id)
                com.ykwim.util.Log.w("play", "Giving up on $id, skipping")
                if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.prepare(); player.play() }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Close out the song that just stopped being current.
                lastItem?.let { prev ->
                    com.ykwim.plugins.Plugins.emit("track.end", mapOf("track" to prev.toSong(), "positionMs" to listenedMs))
                    if (!Prefs.privateSession.value) com.ykwim.data.Brain.record(prev.toSong(), listenedMs, lastDurationMs, userSkip && reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
                }
                lastItem = mediaItem; listenedMs = 0; userSkip = false; retries = 0
                lastDurationMs = mediaItem?.mediaMetadata?.extras?.getLong("dur")?.times(1000) ?: 0
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && RepeatN.left.value > 0) {
                    RepeatN.left.value -= 1
                    if (RepeatN.left.value == 0) player.repeatMode = Player.REPEAT_MODE_OFF
                }
                saveQueueSoon()
                mediaItem ?: return
                applySongSettings(player, mediaItem.mediaId)
                updateLikeButton()
                if (!Prefs.privateSession.value) com.ykwim.plugins.Plugins.emit("track.start", mapOf("track" to mediaItem.toSong()))
                com.ykwim.util.Log.i("play", "▶ ${mediaItem.mediaMetadata.title} — ${mediaItem.mediaMetadata.artist} [${mediaItem.mediaId}] (${listOf("repeat", "auto", "seek", "playlist")[reason.coerceIn(0, 3)]})")
                if (!Prefs.privateSession.value) LocalStore.addToHistory(mediaItem.toSong())
                if (Prefs.autoRadio.value && player.mediaItemCount - player.currentMediaItemIndex <= 2) extendRadio(player, mediaItem.mediaId)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && SleepTimer.endOfTrack.value) {
                    player.pause(); SleepTimer.cancel()
                }
            }
        })

        // Settings take effect live.
        scope.launch { Prefs.skipSilence.state.collect { player.skipSilenceEnabled = it } }
        scope.launch {
            combine(Prefs.speed.state, Prefs.pitch.state) { s, p -> s to p }
                .collect { player.currentMediaItem?.mediaId?.let { id -> applySongSettings(player, id, seek = false) } ?: run { player.playbackParameters = PlaybackParameters(Prefs.speed.value, Prefs.pitch.value) } }
        }
        scope.launch { combine(Prefs.eqOn.state, Prefs.bassBoost.state) { a, b -> a to b }.collect { Eq.apply() } }
        scope.launch { LocalStore.favorites.collect { updateLikeButton() } }
        // Saved queue: position checkpoint every 10 s while playing.
        scope.launch { while (true) { delay(10_000); if (player.isPlaying) saveQueueNow() } }
        scope.launch {
            SleepTimer.endsAt.collectLatest { end ->
                if (end <= 0) return@collectLatest
                delay(end - System.currentTimeMillis())
                // Fade out over 8 s instead of cutting the song off.
                for (i in 20 downTo 0) { sleepVol = i / 20f; delay(400) }
                player.pause(); sleepVol = 1f; SleepTimer.cancel()
            }
        }
        // Volume mixer: song fade in/out × sleep-timer fade.
        scope.launch {
            while (true) {
                val fade = Prefs.fadeSec.value * 1000
                var v = 1f
                if (fade > 0 && player.isPlaying) {
                    val pos = player.currentPosition
                    val dur = player.duration
                    if (pos < fade) v = (pos / fade).coerceIn(0f, 1f)
                    if (dur > 0 && dur - pos < fade && player.hasNextMediaItem()) v = minOf(v, ((dur - pos) / fade).coerceIn(0f, 1f))
                    v = v * v * (3 - 2 * v) // smoothstep
                }
                player.volume = (0.04f + 0.96f * v) * sleepVol
                if (player.isPlaying) listenedMs += 50
                delay(50)
            }
        }
        scope.launch { com.ykwim.playback.Discord.follow(player) }
        this.player = player
        restoreQueue(player)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setMediaButtonPreferences(listOf(likeButton()))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(
                            MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                                .add(SessionCommand(CMD_LIKE, Bundle.EMPTY))
                                .add(SessionCommand(CMD_REAPPLY, Bundle.EMPTY))
                                .build()
                        )
                        .build()

                override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        CMD_LIKE -> player.currentMediaItem?.let { item ->
                            val song = item.toSong()
                            LocalStore.toggleFavorite(song)
                            val on = LocalStore.isFavorite(song.id)
                            if (com.ykwim.data.Account.cookie.value != null) scope.launch(Dispatchers.IO) { runCatching { com.ykwim.data.InnerTube.like(song.id, on) } }
                        }
                        CMD_REAPPLY -> player.currentMediaItem?.let { applySongSettings(player, it.mediaId, seek = false) }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.map { it.playable() }.toMutableList())
            })
            .build()
    }

    /** Keeps the music going: when the queue runs low, append songs related to the current one. */
    private fun extendRadio(player: ExoPlayer, id: String) = scope.launch {
        val present = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
        val seed = player.currentMediaItem?.toSong()
        val candidates = Repo.related(id).filter { it.id !in present }
        // Skip-aware + mood dial: the brain drops hidden/blocked/always-skipped songs and orders the rest.
        val more = if (Prefs.skipAware.value) com.ykwim.data.Brain.pickForRadio(seed, candidates, 10) else candidates.take(10)
        if (more.isNotEmpty()) player.addMediaItems(more.map { it.toMediaItem().playable() })
    }

    // ── Listening tracker ──
    private var lastItem: MediaItem? = null
    @Volatile private var listenedMs = 0L
    private var lastDurationMs = 0L
    private var userSkip = false
    private var retries = 0

    /** Per-song memory: speed, pitch and "start at" follow the song; otherwise global settings. */
    private fun applySongSettings(player: ExoPlayer, id: String, seek: Boolean = true) {
        val m = com.ykwim.data.Brain.memory(id)
        player.playbackParameters = PlaybackParameters(m?.speed ?: Prefs.speed.value, m?.pitch ?: Prefs.pitch.value)
        if (seek && m != null && m.startMs > 0 && player.currentPosition < m.startMs) player.seekTo(m.startMs)
    }

    // ── Saved queue ──
    private var saveJob: kotlinx.coroutines.Job? = null
    private fun saveQueueSoon() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(1200); saveQueueNow() }
    }
    private fun saveQueueNow() {
        val p = player ?: return
        if (!Prefs.restoreQueue.value) return
        val songs = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).toSong() }
        com.ykwim.data.Brain.saveQueue(if (songs.isEmpty()) null else com.ykwim.data.SavedQueue(songs.take(500), p.currentMediaItemIndex, p.currentPosition))
    }
    private fun restoreQueue(p: ExoPlayer) {
        if (!Prefs.restoreQueue.value) return
        val q = com.ykwim.data.Brain.data.value.queue ?: return
        if (q.songs.isEmpty()) return
        p.setMediaItems(q.songs.map { it.toMediaItem().playable() }, q.index.coerceIn(0, q.songs.lastIndex), q.positionMs)
        p.prepare()
        lastItem = p.currentMediaItem
        com.ykwim.util.Log.i("play", "Restored queue: ${q.songs.size} songs at #${q.index}")
    }

    // ── Notification like button ──
    private fun likeButton(): CommandButton {
        val liked = player?.currentMediaItem?.mediaId?.let { LocalStore.isFavorite(it) } == true
        return CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(if (liked) "Unlike" else "Like")
            .setSessionCommand(SessionCommand(CMD_LIKE, Bundle.EMPTY))
            .build()
    }
    private fun updateLikeButton() { session?.setMediaButtonPreferences(listOf(likeButton())) }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        saveQueueNow()
        Eq.release()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

const val CMD_LIKE = "ykwim.like"
const val CMD_REAPPLY = "ykwim.reapply"

/** Restores the playable URI that is stripped when items cross from controller to session. */
fun MediaItem.playable(): MediaItem =
    buildUpon().setUri("ykwim://song/$mediaId").setCustomCacheKey(mediaId).build()
