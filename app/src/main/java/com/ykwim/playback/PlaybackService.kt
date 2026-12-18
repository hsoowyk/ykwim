package com.ykwim.playback

import coil3.request.allowHardware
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
import androidx.media3.session.LibraryResult
import androidx.media3.session.SessionError
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ykwim.data.Http
import com.ykwim.data.LocalStore
import com.ykwim.data.Prefs
import androidx.media3.common.PlaybackParameters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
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
                // Plugin streams may need headers (the User-Agent of the client that asked for them).
                spec.withUri(Uri.parse(s.url)).let { d -> if (s.headers.isEmpty()) d else d.withAdditionalHeaders(s.headers) }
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
class PlaybackService : androidx.media3.session.MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val searches = java.util.concurrent.ConcurrentHashMap<String, List<MediaItem>>()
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
                .setAudioProcessors(arrayOf(Normalizer, Effects, AudioLevels))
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

        // What the decoder really receives, once it starts on the current song (with gapless,
        // the next song's format arrives early: that one waits for its own onTracksChanged).
        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioInputFormatChanged(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                format: androidx.media3.common.Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
            ) {
                if (eventTime.windowIndex != eventTime.currentWindowIndex) return
                NowFormat.info.value = NowFormat.merge(NowFormat.info.value, AudioInfo.of(format))
            }
        })

        player.addListener(object : Player.Listener {
            private var bufferingSince = 0L
            override fun onAudioSessionIdChanged(audioSessionId: Int) { Eq.attach(audioSessionId) }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                // The badge follows the audio track actually selected for the current song. The
                // old code read player.audioFormat here, which can still be the previous song's
                // decoder input (or null) at this moment, so a FLAC song could stay "Opus".
                NowFormat.info.value = NowFormat.selected(tracks)
            }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) smartShuffle(player)
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                saveQueueSoon()
                com.ykwim.plugins.Plugins.emit("queue.change", mapOf("size" to player.mediaItemCount, "index" to player.currentMediaItemIndex))
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                widget(player, cover = false)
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
                if (io && src != null) {
                    if (Repo.retry(id) && retries++ < 4) {
                        val pos = player.currentPosition
                        com.ykwim.util.Log.i("play", "Retrying $id at ${pos / 1000}s with another source")
                        player.seekTo(player.currentMediaItemIndex, pos); player.prepare(); player.play()
                        return
                    }
                }
                // Nothing worked: move on.
                retries = 0
                Repo.resetAttempts(id)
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
                AbLoop.clear(); segments = emptyList(); NowFormat.info.value = NowFormat.selected(player.currentTracks)
                mediaItem?.mediaId?.let { id ->
                    if (Prefs.sponsorBlock.value) scope.launch { val seg = SponsorBlock.segments(id); if (player.currentMediaItem?.mediaId == id) { segments = seg; if (seg.isNotEmpty()) com.ykwim.util.Log.i("sponsor", "${seg.size} parts without music in $id") } }
                }
                prefetchNext(player)
                widget(player, cover = true)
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
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val prev = player.getMediaItemAt((player.currentMediaItemIndex - 1).coerceAtLeast(0)).toSong()
                    val albumEnded = SleepTimer.endOfAlbum.value && SongRules.albumKey(prev).let { it == null || it != SongRules.albumKey(mediaItem.toSong()) }
                    if (SleepTimer.songsLeft.value > 0) SleepTimer.songsLeft.value -= 1
                    val stop = SleepTimer.endOfTrack.value || albumEnded || (SleepTimer.songsLeft.value == 0 && sleepBySongs)
                    sleepBySongs = SleepTimer.songsLeft.value > 0
                    if (stop) { player.pause(); SleepTimer.cancel(); sleepBySongs = false }
                }
                if (PlaybackPrefs.dataSaver.value.not()) prefetchMore(player)
            }
        })

        // Settings take effect live.
        scope.launch { Prefs.skipSilence.state.collect { player.skipSilenceEnabled = it } }
        scope.launch { SleepTimer.songsLeft.collect { if (it > 0) sleepBySongs = true } }
        scope.launch {
            PlaybackPrefs.audioFocus.state.collect { focus ->
                player.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), focus)
            }
        }
        scope.launch { PlaybackPrefs.pauseOnUnplug.state.collect { player.setHandleAudioBecomingNoisy(it) } }
        scope.launch { PlaybackPrefs.shuffleMode.state.drop(1).collect { if (player.shuffleModeEnabled) smartShuffle(player) } }
        scope.launch {
            combine(PlaybackPrefs.shakeToExtend.state, SleepTimer.endsAt) { a, b -> a && b > 0 }.distinctUntilChanged()
                .collect { PlaybackRules.watchShake(this@PlaybackService, it) }
        }
        // Once a minute: bedtime, and "pause when the volume hits zero".
        scope.launch {
            while (true) {
                if (player.isPlaying && PlaybackRules.checkBedtime()) com.ykwim.util.Log.i("sleep", "Bedtime timer started")
                delay(60_000)
            }
        }
        scope.launch {
            val am = getSystemService(android.media.AudioManager::class.java)
            while (true) {
                delay(1000)
                if (PlaybackPrefs.pauseAtZero.value && player.isPlaying && am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0) {
                    player.pause(); com.ykwim.util.Log.i("play", "Volume at zero: paused")
                }
            }
        }
        DeviceWatch.start(this, player)
        scope.launch {
            combine(Prefs.speed.state, Prefs.pitch.state, Prefs.soundMode.state, Prefs.pitchFollows.state) { a, b, c, d -> listOf(a, b, c, d) }
                .collect { applySongSettings(player, player.currentMediaItem?.mediaId, seek = false) }
        }
        scope.launch { combine(Prefs.eqOn.state, Prefs.bassBoost.state) { a, b -> a to b }.collect { Eq.apply() } }
        scope.launch { LocalStore.favorites.collect { updateLikeButton() } }
        // Saved queue: position checkpoint every 10 s while playing.
        scope.launch { while (true) { delay(10_000); if (player.isPlaying) saveQueueNow() } }
        scope.launch {
            SleepTimer.endsAt.collectLatest { end ->
                if (end <= 0) { sleepVol = 1f; return@collectLatest }
                // The volume fades out over the last 15 s, then playback pauses.
                delay(end - 15_000 - System.currentTimeMillis())
                while (System.currentTimeMillis() < end) { sleepVol = ((end - System.currentTimeMillis()) / 15_000f).coerceIn(0f, 1f); mix(player); delay(100) }
                player.pause(); sleepVol = 1f; SleepTimer.cancel()
            }
        }
        // Volume mixer + position watchers (A-B loop, SponsorBlock), 20× a second.
        scope.launch {
            while (true) {
                if (player.isPlaying) {
                    listenedMs += 50
                    val pos = player.currentPosition
                    val endAt = player.currentMediaItem?.mediaId?.let { com.ykwim.data.Brain.memory(it)?.endMs } ?: 0
                    if (AbLoop.on && pos >= AbLoop.b.value) player.seekTo(AbLoop.a.value)
                    else if (endAt > 0 && pos >= endAt && !AbLoop.on) { if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.pause() }
                    else segments.firstOrNull { pos >= it.first && pos < it.last - 400 }?.let { seg ->
                        com.ykwim.util.Log.i("sponsor", "Skipping ${(seg.last - seg.first) / 1000}s without music")
                        if (player.duration in 1..seg.last + 1000) { if (player.hasNextMediaItem()) player.seekToNextMediaItem() } else player.seekTo(seg.last)
                    }
                }
                mix(player)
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
        // Fade on play and pause, for every way of pressing them (app, notification, headset).
        val fading = object : androidx.media3.common.ForwardingPlayer(player) {
            override fun play() {
                if (!Prefs.fadePause.value || player.isPlaying) { fadeVol = 1f; super.play(); return }
                fadeVol = 0f; mix(player); super.play(); ramp(player, 1f, 350)
            }
            override fun pause() {
                if (!Prefs.fadePause.value || !player.isPlaying) { super.pause(); return }
                ramp(player, 0f, 250) { super.pause(); fadeVol = 1f }
            }
        }
        NowWidget.player = fading
        session = MediaLibrarySession.Builder(this, fading, object : MediaLibrarySession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(
                            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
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
                            Repo.like(song, on)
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

                // A single song picked in Android Auto: play on through the list it came from.
                override fun onSetMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val one = mediaItems.singleOrNull()
                    val list = one?.let { o -> searches.values.firstOrNull { l -> l.any { it.mediaId == o.mediaId } } ?: AutoLibrary.siblings(o.mediaId) }
                    if (one != null && list != null && controller.packageName != packageName) {
                        val i = list.indexOfFirst { it.mediaId == one.mediaId }.coerceAtLeast(0)
                        return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(list.map { it.playable() }, i, startPositionMs))
                    }
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(mediaItems.map { it.playable() }, startIndex, startPositionMs))
                }

                override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
                    Futures.immediateFuture(LibraryResult.ofItem(AutoLibrary.root(), params))

                override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                    val all = AutoLibrary.children(parentId)
                    val from = (page * pageSize).coerceAtMost(all.size)
                    return Futures.immediateFuture(LibraryResult.ofItemList(all.subList(from, (from + pageSize).coerceAtMost(all.size)), params))
                }

                override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
                    Futures.immediateFuture(AutoLibrary.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))

                override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
                    scope.launch {
                        val songs = runCatching { Repo.search(query).let { it.songs + it.videos } }.getOrDefault(emptyList())
                        searches[query] = songs.map(AutoLibrary::song)
                        session.notifySearchResultChanged(browser, query, songs.size, params)
                    }
                    return Futures.immediateFuture(LibraryResult.ofVoid())
                }

                override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                    val all = searches[query].orEmpty()
                    val from = (page * pageSize).coerceAtMost(all.size)
                    return Futures.immediateFuture(LibraryResult.ofItemList(all.subList(from, (from + pageSize).coerceAtMost(all.size)), params))
                }
            })
            .setSessionActivity(open)
            .setMediaButtonPreferences(listOf(likeButton()))
            .build()
    }

    // ── Volume: song fades × play/pause fade × sleep timer × alarm ──
    @Volatile private var fadeVol = 1f
    @Volatile private var alarmVol = 1f
    private var rampJob: kotlinx.coroutines.Job? = null
    private fun mix(player: ExoPlayer) {
        val fade = Prefs.fadeSec.value * 1000
        var v = 1f
        if (fade > 0 && player.isPlaying) {
            val pos = player.currentPosition
            val dur = player.duration
            if (pos < fade) v = (pos / fade).coerceIn(0f, 1f)
            if (dur > 0 && dur - pos < fade && player.hasNextMediaItem()) v = minOf(v, ((dur - pos) / fade).coerceIn(0f, 1f))
            v = v * v * (3 - 2 * v) // smoothstep
        }
        player.volume = (0.04f + 0.96f * v) * sleepVol * fadeVol * alarmVol
    }
    private fun ramp(player: ExoPlayer, to: Float, ms: Long, then: () -> Unit = {}) {
        rampJob?.cancel()
        rampJob = scope.launch {
            val from = fadeVol; val start = System.currentTimeMillis()
            while (true) {
                val t = ((System.currentTimeMillis() - start) / ms.toFloat()).coerceIn(0f, 1f)
                fadeVol = from + (to - from) * t; mix(player)
                if (t >= 1f) break
                delay(16)
            }
            then()
        }
    }

    // ── SponsorBlock segments of the current song ──
    @Volatile private var segments: List<LongRange> = emptyList()

    /** Keeps the home-screen widget in step: text and button now, the cover once it loads. */
    private fun widget(player: ExoPlayer, cover: Boolean) {
        val item = player.currentMediaItem
        val md = item?.mediaMetadata
        NowWidget.update(this, md?.title?.toString(), md?.artist?.toString(), player.isPlaying || player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        val url = md?.artworkUri?.toString() ?: return
        if (!cover) return
        NowWidget.update(this, md.title?.toString(), md.artist?.toString(), player.playWhenReady, cover = null)
        scope.launch {
            val r = coil3.SingletonImageLoader.get(this@PlaybackService).execute(
                coil3.request.ImageRequest.Builder(this@PlaybackService).data(url).size(192).allowHardware(false).build()
            )
            val bmp = (r as? coil3.request.SuccessResult)?.image?.let { (it as? coil3.BitmapImage)?.bitmap }
            if (player.currentMediaItem?.mediaId == item.mediaId) NowWidget.update(this@PlaybackService, md.title?.toString(), md.artist?.toString(), player.playWhenReady, cover = bmp)
        }
    }

    /** The next song's stream is resolved ahead of time, so it starts instantly. */
    private fun prefetchNext(player: ExoPlayer) {
        val i = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return
        val id = player.getMediaItemAt(i).mediaId
        scope.launch(Dispatchers.IO) { delay(1500); runCatching { Repo.resolveStream(id) } }
    }

    /** meofishes smart shuffle: the same artist doesn't play twice in a row when it can be avoided. */
    private fun smartShuffle(player: ExoPlayer) {
        val n = player.mediaItemCount
        if (n < 3) return
        val songs = (0 until n).map { player.getMediaItemAt(it).toSong() }
        val brain = com.ykwim.data.Brain.data.value
        val info = ShuffleModes.Info(
            artistOf = { com.ykwim.data.Smart.artistKey(songs[it]) },
            albumOf = { SongRules.albumKey(songs[it]) },
            lastPlayed = { brain.stats[songs[it].id]?.last ?: 0L },
            weight = { i ->
                val id = songs[i].id
                var w = 1f
                if (LocalStore.isFavorite(id)) w += 2f
                w += (brain.ratings[id] ?: 0) * 0.6f
                w - (brain.stats[id]?.skips ?: 0).coerceAtMost(5) * 0.15f
            },
        )
        val order = ShuffleModes.order(n, player.currentMediaItemIndex, PlaybackPrefs.shuffleMode.value, info, smart = Prefs.smartShuffle.value)
        player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(order, System.nanoTime()))
    }

    private var sleepBySongs = false

    /** "Keep N songs ahead": warms the stream URLs of the next few songs (Wi-Fi only unless allowed). */
    private fun prefetchMore(player: ExoPlayer) {
        val ahead = PlaybackPrefs.precacheNext.value
        if (ahead <= 1) return
        if (!PlaybackPrefs.precacheOnMobile.value && Conn.metered(this)) return
        var i = player.currentMediaItemIndex
        val ids = mutableListOf<String>()
        repeat(ahead) {
            i = player.currentTimeline.getNextWindowIndex(i, player.repeatMode.takeIf { it != Player.REPEAT_MODE_ONE } ?: Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) return@repeat
            ids += player.getMediaItemAt(i).mediaId
        }
        scope.launch(Dispatchers.IO) { delay(3000); ids.drop(1).forEach { runCatching { Repo.resolveStream(it) } } }
    }

    // ── Alarm ──
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Alarm.ACTION) wakeUp()
        return super.onStartCommand(intent, flags, startId)
    }

    private fun wakeUp() {
        val p = player ?: return
        com.ykwim.util.Log.i("alarm", "Alarm ringing")
        // Foreground right away; the media notification takes over once music plays.
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("alarm", "Alarm", android.app.NotificationManager.IMPORTANCE_LOW))
        val note = androidx.core.app.NotificationCompat.Builder(this, "alarm").setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
            .setContentTitle("Good morning ☀").setContentText("ykwim is waking you up").build()
        runCatching { startForeground(4242, note) }
        if (p.mediaItemCount == 0) {
            val mix = com.ykwim.data.Brain.surprise(30).ifEmpty { LocalStore.favorites.value.shuffled() }
            if (mix.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); Alarm.rearm(this); return }
            p.setMediaItems(mix.map { it.toMediaItem().playable() })
        }
        p.prepare()
        alarmVol = 0.02f
        p.play()
        scope.launch {
            for (i in 1..60) { delay(1000); alarmVol = (i / 60f).coerceAtLeast(0.02f) }
            alarmVol = 1f
        }
        scope.launch { delay(5000); nm.cancel(4242) }
        Alarm.rearm(this)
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
    private fun applySongSettings(player: ExoPlayer, id: String?, seek: Boolean = true) {
        val m = id?.let { com.ykwim.data.Brain.memory(it) }
        var speed = m?.speed ?: Prefs.speed.value
        var pitch = if (Prefs.pitchFollows.value) speed else m?.pitch ?: Prefs.pitch.value
        // Sound modes: nightcore is faster and higher, slowed is slower and lower (like a record).
        when (Prefs.soundMode.value) { 1 -> { speed *= 1.2f; pitch *= 1.2f }; 2 -> { speed *= 0.85f; pitch *= 0.85f } }
        player.playbackParameters = PlaybackParameters(speed.coerceIn(0.25f, 4f), pitch.coerceIn(0.25f, 4f))
        id ?: return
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        NowWidget.player = null
        NowWidget.update(this, player?.currentMediaItem?.mediaMetadata?.title?.toString(), player?.currentMediaItem?.mediaMetadata?.artist?.toString(), false)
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
