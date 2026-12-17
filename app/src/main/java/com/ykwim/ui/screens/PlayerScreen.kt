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

@Composable
fun PlayerScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit, onOpenMore: () -> Unit, onOpenLyrics: () -> Unit) {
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
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { com.ykwim.data.InnerTube.like(song.id, on) } }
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
