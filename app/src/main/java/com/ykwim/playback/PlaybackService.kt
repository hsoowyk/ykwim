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
            if (spec.uri.scheme == "ykwim") spec.withUri(Uri.parse(Repo.resolveBlocking(spec.uri.lastPathSegment!!)))
            else spec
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
                com.ykwim.util.Log.e("play", "Player error ${error.errorCodeName} on ${player.currentMediaItem?.mediaId}", error)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem ?: return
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
            combine(Prefs.speed.state, Prefs.pitch.state) { s, p -> PlaybackParameters(s, p) }
                .collect { player.playbackParameters = it }
        }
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
                delay(50)
            }
        }
        scope.launch { com.ykwim.playback.Discord.follow(player) }
        this.player = player

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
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
        val more = Repo.related(id).filter { it.id !in present }.take(10)
        if (more.isNotEmpty()) player.addMediaItems(more.map { it.toMediaItem().playable() })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

/** Restores the playable URI that is stripped when items cross from controller to session. */
fun MediaItem.playable(): MediaItem =
    buildUpon().setUri("ykwim://song/$mediaId").setCustomCacheKey(mediaId).build()
