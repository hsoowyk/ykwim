package com.ykwim.ui.screens

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.LocalStore
import kotlinx.coroutines.launch
import com.ykwim.data.formatTime
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.PlayerUi
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Motion
import com.ykwim.ui.components.ReactiveBackground
import com.ykwim.ui.components.SnakeWaves
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.components.rememberCoverTint
import com.ykwim.ui.theme.Condensed
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp

@Composable
fun PlayerScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit, onOpenMore: () -> Unit, onOpenLyrics: () -> Unit, onOpenQueue: () -> Unit = onOpenMore, onOpenSound: () -> Unit = onOpenMore) {
    // Player style: 0 = classic (the original), 1 = vinyl, 2 = cover disc (design v2, the default).
    when (PlayerStyle.pref.state.collectAsState().value) {
        1 -> return DiscPlayerScreen(ui, motion, onClose, onOpenMore, onOpenLyrics, onOpenQueue)
        2 -> return CoverDiscPlayerScreen(ui, motion, onClose, onOpenMore, onOpenLyrics, onOpenQueue, onOpenSound)
    }
    val c = Yk.colors
    val song = ui.current ?: return
    val tint by rememberCoverTint(song.thumb)
    val density = LocalDensity.current
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle by animateFloatAsState(dragY, spring(dampingRatio = 0.8f), label = "drag")

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = settle.coerceAtLeast(0f) }
            .background(c.bg)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 180 * density.density) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                ) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
            }
    ) {
        if (com.ykwim.data.Prefs.reactiveBg.state.collectAsState().value) ReactiveBackground(tint, motion, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val coverSize = minOf(maxWidth * 0.66f, maxHeight * 0.34f)
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(this@BoxWithConstraints.maxHeight * 0.1f))
                Cover(
                    song.thumb, Shapes.song, coverSize,
                    Modifier.padding(start = 24.dp).graphicsLayer { rotationZ = motion.rotation },
                )
                Spacer(Modifier.height(32.dp))
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Txt(song.title, size = 28.sp, weight = FontWeight.Black, maxLines = 2)
                    Txt(song.artist, size = 17.sp, weight = FontWeight.Bold, color = c.textSoft)
                }
                Spacer(Modifier.weight(1f))
                ControlsPanel(ui, motion, tint.primary, onOpenMore, onOpenLyrics)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ControlsPanel(ui: PlayerUi, motion: Motion, glow: Color, onOpenMore: () -> Unit, onOpenLyrics: () -> Unit) {
    val c = Yk.colors
    val context = LocalContext.current
    val view = LocalView.current
    val song = ui.current ?: return
    val durMs = ui.durationMs.coerceAtLeast(1)

    // Position sampled 4x a second: enough for the clock text and to wake the canvas when
    // seeking while paused. The bar itself reads the live position in the draw phase.
    val clock = com.ykwim.ui.components.rememberClock(periodMs = 250)
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFrac by remember { mutableFloatStateOf(0f) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showLabels by remember { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val favorites by LocalStore.favorites.collectAsState()
    val liked = favorites.any { it.id == song.id }

    fun touch() { lastTouch = System.currentTimeMillis() }
    LaunchedEffect(lastTouch, scrubbing) {
        showLabels = true
        if (!scrubbing) { kotlinx.coroutines.delay((com.ykwim.data.Prefs.labelsHideSec.value * 1000).toLong()); showLabels = false }
    }
    val labelAlpha = animateFloatAsState(if (showLabels) 1f else 0f, tween(500), label = "labels")
    /** Draw-phase only: never call from composition. */
    fun frac(): Float {
        clock.ms // subscribe so a paused seek still redraws
        return if (scrubbing) scrubFrac else (PlayerConnection.positionMs.toFloat() / durMs).coerceIn(0f, 1f)
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp, 14.dp, 44.dp, 44.dp))
                .background(c.surface.copy(alpha = 0.55f))
                .border(1.dp, c.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp, 14.dp, 44.dp, 44.dp))
        ) {
            // Seek area: braided waves, I-beam pin, auto-hiding time labels.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(Unit) {
                        detectTapGestures { o -> touch(); PlayerConnection.seekTo((o.x / widthPx * durMs).toLong()) }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> scrubbing = true; scrubFrac = (o.x / widthPx).coerceIn(0f, 1f); touch() },
                            onDragEnd = { PlayerConnection.seekTo((scrubFrac * durMs).toLong()); scrubbing = false; touch() },
                            onDragCancel = { scrubbing = false },
                        ) { change, _ ->
                            scrubFrac = (change.position.x / widthPx).coerceIn(0f, 1f)
                            touch()
                        }
                    }
            ) {
                SnakeWaves(
                    motion, progress = { frac() },
                    played = listOf(c.accent, c.accent2, c.text),
                    rest = c.text.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxSize(),
                )
                ElapsedLabel(clock, { if (scrubbing) (scrubFrac * durMs).toLong() else null }, { labelAlpha.value }, Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
                TimeLabel((ui.durationMs / 1000).formatTime(), { labelAlpha.value }, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                // Quality badge (meofishes): HQ / Lossless, with codec and bitrate while the labels show.
                val fmt by com.ykwim.playback.NowFormat.info.collectAsState()
                fmt?.let { f ->
                    Txt(listOfNotNull(f.badge, f.detail).joinToString(" · "), size = 11.sp, weight = FontWeight.Black, color = c.textSoft,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp).graphicsLayer { alpha = labelAlpha.value })
                }
                val pinAnim = animateFloatAsState(if (scrubbing) 1f else 0f, tween(if (scrubbing) 140 else 600), label = "pin")
                Canvas(Modifier.fillMaxSize()) {
                    motion.phase // follow the waves while playing
                    val pinAlpha = pinAnim.value
                    val x = frac() * size.width
                    // Always on: a barely-there glow that marks where the song is.
                    val r = 34.dp.toPx()
                    drawCircle(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.16f), glow.copy(alpha = 0f)), center = Offset(x, size.height / 2), radius = r),
                        radius = r, center = Offset(x, size.height / 2),
                    )
                    if (pinAlpha > 0.01f) {
                        val half = size.height * 0.3f
                        val top = size.height / 2 - half
                        val bottom = size.height / 2 + half
                        val cap = 5.dp.toPx()
                        val sw = 2.5.dp.toPx()
                        drawLine(glow.copy(alpha = 0.5f * pinAlpha), Offset(x, top), Offset(x, bottom), strokeWidth = sw * 3)
                        drawLine(c.text.copy(alpha = pinAlpha), Offset(x, top), Offset(x, bottom), strokeWidth = sw)
                        drawLine(c.text.copy(alpha = pinAlpha), Offset(x - cap, top), Offset(x + cap, top), strokeWidth = sw)
                        drawLine(c.text.copy(alpha = pinAlpha), Offset(x - cap, bottom), Offset(x + cap, bottom), strokeWidth = sw)
                    }
                }
            }
            // Control pill.
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(42.dp))
                    .background(c.surfaceHigh.copy(alpha = 0.9f))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    val rot by animateFloatAsState(if (menuOpen) 180f else 0f, spring(0.5f, Spring.StiffnessMediumLow), label = "chev")
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (menuOpen) c.accent.copy(alpha = 0.18f) else Color.Transparent)
                            .press { menuOpen = !menuOpen; touch() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(YkIcons.up, if (menuOpen) c.accent else c.text, Modifier.graphicsLayer { rotationZ = rot }, contentDescription = "Like and lyrics") }
                }
                Row(
                    Modifier.height(68.dp).clip(RoundedCornerShape(34.dp)).background(c.surface)
                        .border(1.5.dp, c.text.copy(alpha = 0.14f), RoundedCornerShape(34.dp)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(YkIcons.prev, c.text, 44.dp, "Previous") { PlayerConnection.previous(); touch() }
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(c.accent).press(scaleTo = 0.86f) {
                            com.ykwim.ui.components.Sounds.pop(); PlayerConnection.toggle(); touch()
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (ui.playing) YkIcons.pause else YkIcons.play, c.onAccent, size = 28.dp, contentDescription = if (ui.playing) "Pause" else "Play") }
                    RoundButton(YkIcons.next, c.text, 44.dp, "Next") { PlayerConnection.next(); touch() }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    RoundButton(YkIcons.more, c.text, 44.dp, "More options") { onOpenMore(); touch() }
                }
            }
        }
        // The ^ pop-up menu with like and lyrics.
        val pop by animateFloatAsState(if (menuOpen) 1f else 0f, spring(0.5f, Spring.StiffnessMediumLow), label = "pop")
        if (pop > 0.01f) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 92.dp)
                    .graphicsLayer {
                        alpha = pop.coerceIn(0f, 1f); scaleX = 0.4f + 0.6f * pop; scaleY = 0.4f + 0.6f * pop
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .width(48.dp).clip(RoundedCornerShape(24.dp)).background(c.surface)
                    .border(1.5.dp, c.text.copy(alpha = 0.14f), RoundedCornerShape(24.dp)).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RoundButton(if (liked) YkIcons.heartFilled else YkIcons.heart, if (liked) c.accent else c.text, 44.dp, "Like") {
                    LocalStore.toggleFavorite(song)
                    if (com.ykwim.data.Account.signedIn) {
                        val on = LocalStore.isFavorite(song.id)
                        com.ykwim.data.Repo.like(song, on)
                    }
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    if (LocalStore.isFavorite(song.id)) com.ykwim.ui.components.Sounds.chime()
                    touch()
                }
                RoundButton(YkIcons.lyrics, c.text, 44.dp, "Lyrics") {
                    menuOpen = false; onOpenLyrics()
                }
            }
        }
        // Time bubble above the pin, only while dragging.
        if (scrubbing) {
            Box(
                Modifier
                    .offset { IntOffset((16.dp.toPx() + scrubFrac * widthPx - 26.dp.toPx()).roundToInt(), (-40).dp.roundToPx()) }
                    .clip(RoundedCornerShape(10.dp)).background(c.text).padding(horizontal = 10.dp, vertical = 3.dp)
            ) { Txt((scrubFrac * durMs / 1000).toLong().formatTime(), size = 20.sp, weight = FontWeight.SemiBold, color = c.bg, family = Condensed) }
        }
    }
}

object PlayerStyle { val pref = com.ykwim.data.Prefs.pref("playerStyle", 2) }

@Composable
fun DiscPlayerScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit, onOpenMore: () -> Unit, onOpenLyrics: () -> Unit, onOpenQueue: () -> Unit = onOpenMore) {
    val c = Yk.colors
    val song = ui.current ?: return
    val tint by rememberCoverTint(song.thumb)
    val density = LocalDensity.current
    val context = LocalContext.current
    val view = LocalView.current
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle by animateFloatAsState(dragY, spring(dampingRatio = 0.8f), label = "drag")
    val favorites by LocalStore.favorites.collectAsState()
    val liked = favorites.any { it.id == song.id }
    val brain by com.ykwim.data.Brain.data.collectAsState()
    val reactive by com.ykwim.data.Prefs.reactiveBg.state.collectAsState()

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = settle.coerceAtLeast(0f) }
            .background(lerp(c.bg, tint.primary, 0.12f))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 180 * density.density) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                ) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
            }
    ) {
        // The design's glow: three soft lights taken from the cover.
        Canvas(Modifier.fillMaxSize()) {
            val glows = listOf(Triple(tint.primary, Offset(0.2f, 0.15f), 0.55f), Triple(tint.secondary, Offset(0.85f, 0.4f), 0.4f), Triple(tint.tertiary, Offset(0.4f, 0.9f), 0.45f))
            glows.forEach { (col, at, r) ->
                val center = Offset(size.width * at.x, size.height * at.y)
                val rad = size.maxDimension * r
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.5f), col.copy(alpha = 0f)), center, rad), rad, center)
            }
        }
        if (reactive) ReactiveBackground(tint, motion, Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f })
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val disc = minOf(maxWidth - 90.dp, maxHeight * 0.36f)
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(YkIcons.down, c.text, 48.dp, "Minimize", onClose)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("PLAYING FROM", size = 11.sp, weight = FontWeight.Normal, color = c.textSoft, letterSpacing = 1.sp)
                        Txt(playingFrom(song), size = 13.sp, weight = FontWeight.ExtraBold)
                    }
                    RoundButton(YkIcons.more, c.text, 48.dp, "More", onOpenMore)
                }
                // Disc: grooves, the cover as the label, a spindle hole.
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(disc).graphicsLayer { rotationZ = motion.rotation; shadowElevation = 40f; shape = CircleShape; clip = true }
                            .background(Color(0xFF141014)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val step = 2.dp.toPx()
                            var r = size.minDimension / 2
                            var i = 0
                            while (r > size.minDimension * 0.2f) { if (i % 2 == 0) drawCircle(Color(0xFF1D181C), r); else drawCircle(Color(0xFF141014), r); r -= step; i++ }
                        }
                        Cover(song.thumb, CircleShape, disc * 0.4f)
                        Box(Modifier.size(disc * 0.03f).clip(CircleShape).background(Color(0xFF160F12)))
                    }
                }
                // Title + like
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(song.title, size = 24.sp, weight = FontWeight.Bold, maxLines = 2)
                        Txt(song.artist, size = 15.sp, weight = FontWeight.Normal, color = c.textSoft)
                    }
                    RoundButton(if (liked) YkIcons.heartFilled else YkIcons.heart, if (liked) c.accent else c.text, 48.dp, if (liked) "Liked" else "Like") {
                        LocalStore.toggleFavorite(song)
                        if (com.ykwim.data.Account.signedIn) com.ykwim.data.Repo.like(song, LocalStore.isFavorite(song.id))
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        if (LocalStore.isFavorite(song.id)) com.ykwim.ui.components.Sounds.chime()
                    }
                }
                // Facts
                val fmt by com.ykwim.playback.NowFormat.info.collectAsState()
                val plays = brain.stats[song.id]?.plays ?: 0
                val speed by com.ykwim.data.Prefs.speed.state.collectAsState()
                val tags = listOfNotNull(
                    song.album.takeIf { it.isNotBlank() },
                    fmt?.let { "${it.codec}" + if (it.kbps > 0) " ${it.kbps}k" else "" },
                    if (speed != 1f) "%.2gx".format(speed) else null,
                    if (plays > 0) "played $plays×" else "first listen",
                    brain.ratings[song.id]?.let { "★".repeat(it) },
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { t ->
                        Txt(t, size = 12.sp, weight = FontWeight.Medium, modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Seek(ui, tint.primary)
                // Transport
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(YkIcons.shuffle, if (ui.shuffle) c.accent else c.text, 48.dp, "Shuffle") { PlayerConnection.setShuffle(!ui.shuffle) }
                    RoundButton(YkIcons.prev, c.text, 48.dp, "Previous") { PlayerConnection.previous() }
                    Box(
                        Modifier.size(76.dp).clip(CircleShape).background(c.text).press(scaleTo = 0.88f) { com.ykwim.ui.components.Sounds.pop(); PlayerConnection.toggle() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (ui.playing) YkIcons.pause else YkIcons.play, lerp(c.bg, tint.primary, 0.1f), size = 30.dp, contentDescription = if (ui.playing) "Pause" else "Play") }
                    RoundButton(YkIcons.next, c.text, 48.dp, "Next") { PlayerConnection.next() }
                    val left by com.ykwim.playback.RepeatN.left.collectAsState()
                    Box(contentAlignment = Alignment.TopEnd) {
                        RoundButton(YkIcons.repeat, if (ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF) c.accent else c.text, 48.dp, "Repeat") { PlayerConnection.cycleRepeat() }
                        val badge = if (left > 0) "×$left" else if (ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) "1" else null
                        if (badge != null) Txt(badge, size = 10.sp, weight = FontWeight.Black, color = c.accent, modifier = Modifier.padding(top = 6.dp, end = 4.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                // Shortcuts
                val sleeping by com.ykwim.playback.SleepTimer.endsAt.collectAsState()
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundButton(YkIcons.lyrics, c.text, 48.dp, "Lyrics", onOpenLyrics)
                    RoundButton(YkIcons.sparkle, c.text, 48.dp, "Mood and modes", onOpenMore)
                    RoundButton(YkIcons.moon, if (sleeping > 0 || com.ykwim.playback.SleepTimer.active) c.accent else c.text, 48.dp, "Sleep timer", onOpenMore)
                    RoundButton(YkIcons.cast, c.text, 48.dp, "Output") { openOutputSwitcher(context) }
                    RoundButton(YkIcons.queue, c.text, 48.dp, "Queue", onOpenQueue)
                }
                // Lyric line
                val line = liveLyric()
                if (line != null) Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.28f)).press(scaleTo = 0.98f, onClick = onOpenLyrics).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Txt("LYRICS", size = 11.sp, weight = FontWeight.ExtraBold, color = c.textSoft, letterSpacing = 1.sp)
                    Txt(line, size = 18.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, maxLines = 2)
                }
            }
        }
    }
}

/** Where the queue came from, for the header. */
internal fun playingFrom(song: com.ykwim.data.Song): String {
    com.ykwim.playback.SongRules.albumOf(song.id)?.title?.let { return it }
    com.ykwim.data.Brain.why[song.id]?.let { return it }
    val src = com.ykwim.plugins.Tracks.parse(song.id)?.first?.let { com.ykwim.plugins.Plugins.find0(it)?.name }
    return src ?: "Your queue"
}

/** Android's own "play on" picker (14+), else the Bluetooth settings. */
internal fun openOutputSwitcher(context: android.content.Context) {
    val ok = if (android.os.Build.VERSION.SDK_INT >= 34) runCatching { android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false) else false
    if (!ok) runCatching {
        context.startActivity(android.content.Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui")
            .putExtra("package_name", context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/** Waveform-style seek bar (bars shaped from the song id), times and the quality badge under it. */
@Composable
private fun Seek(ui: PlayerUi, glow: Color) {
    val c = Yk.colors
    val song = ui.current ?: return
    val durMs = ui.durationMs.coerceAtLeast(1)
    val clock = com.ykwim.ui.components.rememberClock(periodMs = 250)
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFrac by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val bars = remember(song.id) {
        val r = kotlin.random.Random(song.id.hashCode())
        List(48) { i -> (0.25f + 0.75f * (0.55f * r.nextFloat() + 0.45f * kotlin.math.abs(kotlin.math.sin(i * 0.37f + r.nextFloat())))) }
    }
    fun frac(): Float { clock.ms; return if (scrubbing) scrubFrac else (PlayerConnection.positionMs.toFloat() / durMs).coerceIn(0f, 1f) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) { detectTapGestures { o -> PlayerConnection.seekTo((o.x / widthPx * durMs).toLong()) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> scrubbing = true; scrubFrac = (o.x / widthPx).coerceIn(0f, 1f) },
                        onDragEnd = { PlayerConnection.seekTo((scrubFrac * durMs).toLong()); scrubbing = false },
                        onDragCancel = { scrubbing = false },
                    ) { ch, _ -> scrubFrac = (ch.position.x / widthPx).coerceIn(0f, 1f) }
                }
        ) {
            val gap = 3.dp.toPx()
            val w = (size.width - gap * (bars.size - 1)) / bars.size
            val f = frac()
            bars.forEachIndexed { i, h ->
                val x = i * (w + gap)
                val bh = size.height * h
                val played = (x + w / 2) / size.width <= f
                drawRoundRect(if (played) c.accent else c.text.copy(alpha = 0.25f), Offset(x, (size.height - bh) / 2), Size(w, bh), CornerRadius(2.dp.toPx()))
            }
            if (scrubbing) drawLine(glow, Offset(f * size.width, 0f), Offset(f * size.width, size.height), strokeWidth = 2.dp.toPx())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val sec by remember { androidx.compose.runtime.derivedStateOf { (if (scrubbing) (scrubFrac * durMs).toLong() else clock.ms) / 1000 } }
            Txt(sec.formatTime(), size = 12.sp, weight = FontWeight.Normal, color = c.textSoft)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val fmt by com.ykwim.playback.NowFormat.info.collectAsState()
                fmt?.let { f ->
                    val lossless = f.lossless
                    val col = if (lossless) Color(0xFFB794FF) else c.accent
                    Row(
                        Modifier.clip(CircleShape).background(col.copy(alpha = 0.22f)).press(scaleTo = 0.95f) { com.ykwim.ui.Nav.open("sound-path") }.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(col))
                        Spacer(Modifier.width(6.dp))
                        Txt(listOfNotNull(f.badge, f.detail.ifBlank { null }).joinToString(" · ").uppercase(), size = 11.sp, weight = FontWeight.ExtraBold, color = lerp(col, Color.White, 0.6f))
                    }
                }
            }
            Txt("-" + ((durMs / 1000) - sec).coerceAtLeast(0).formatTime(), size = 12.sp, weight = FontWeight.Normal, color = c.textSoft)
        }
    }
}

@Composable
private fun ElapsedLabel(clock: com.ykwim.ui.components.PositionClock, override: () -> Long?, alpha: () -> Float, modifier: Modifier) {
    // Recomposes once per second of music, not per sample.
    val sec by remember { androidx.compose.runtime.derivedStateOf { (override() ?: clock.ms) / 1000 } }
    TimeLabel(sec.formatTime(), alpha, modifier)
}

@Composable
private fun TimeLabel(text: String, alpha: () -> Float, modifier: Modifier) {
    val c = Yk.colors
    Box(modifier.graphicsLayer { this.alpha = alpha() }.clip(RoundedCornerShape(8.dp)).background(c.surface.copy(alpha = 0.9f)).padding(horizontal = 6.dp)) {
        Txt(text, size = 18.sp, weight = FontWeight.SemiBold, family = Condensed)
    }
}

@Composable
fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, size: androidx.compose.ui.unit.Dp, label: String, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, tint, contentDescription = label)
    }
}
