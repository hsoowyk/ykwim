package com.ykwim.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import coil3.compose.AsyncImage
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.PlayerUi
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk

/**
 * Mini player (design v2): a pill in the song's colours with a thin brand ring. Spinning cover,
 * title over the live lyric line, play in a brand circle, next, and a 2 dp progress line.
 * Tap or drag up → full player; swipe sideways → next / previous song.
 */
@Composable
fun MiniPlayer(ui: PlayerUi, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Yk.colors
    val song = ui.current ?: return
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val d = LocalDensity.current.density
    val shape = RoundedCornerShape(20.dp)
    val tint by com.ykwim.ui.components.rememberCoverTint(song.thumb)
    val from by androidx.compose.animation.animateColorAsState(androidx.compose.ui.graphics.lerp(tint.primary, androidx.compose.ui.graphics.Color.Black, 0.3f), label = "mini")
    // The disc turns only while music plays, and eases to a stop on pause.
    val angle = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(ui.playing) {
        if (ui.playing) while (true) {
            angle.animateTo(angle.value + 360f, androidx.compose.animation.core.tween(12000, easing = androidx.compose.animation.core.LinearEasing))
            angle.snapTo(angle.value % 360f)
        } else angle.animateTo(angle.value + 18f, androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val clock = com.ykwim.ui.components.rememberClock(periodMs = 500)
    val dur = ui.durationMs.coerceAtLeast(1)
    val brand = c.accent

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .graphicsLayer { translationY = (dragY / 3f).coerceIn(-40f * d, 20f * d); translationX = dragX / 2.5f; alpha = 1f - (kotlin.math.abs(dragX) / (600f * d)).coerceIn(0f, 0.5f) }
            .height(58.dp)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(from, androidx.compose.ui.graphics.lerp(from, androidx.compose.ui.graphics.Color.Black, 0.6f), androidx.compose.ui.graphics.Color.Black)))
            .border(1.dp, brand.copy(alpha = 0.4f), shape)
            .drawBehind {
                val f = (clock.ms.toFloat() / dur).coerceIn(0f, 1f)
                drawRect(brand, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 2 * d), size = androidx.compose.ui.geometry.Size(size.width * f, 2 * d))
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (dragY < -60 * d) onOpen(); dragY = 0f }, onDragCancel = { dragY = 0f }) { _, amount -> dragY += amount }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (dragX < -90 * d) PlayerConnection.next() else if (dragX > 90 * d) PlayerConnection.previous(); dragX = 0f },
                    onDragCancel = { dragX = 0f },
                ) { _, amount -> dragX += amount }
            }
            .press(scaleTo = 0.98f, onClick = onOpen)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).graphicsLayer { rotationZ = angle.value }.clip(CircleShape), contentAlignment = Alignment.Center) {
            Cover(song.thumb, CircleShape, 40.dp)
            Box(Modifier.size(7.dp).clip(CircleShape).background(c.playerBg))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            com.ykwim.ui.components.MarqueeText(song.title, 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
            val line = liveLyric()
            Txt(if (line != null) "\u266A $line" else song.artist, size = 12.sp, weight = FontWeight.Normal, color = if (line != null) androidx.compose.ui.graphics.Color(0xFFFFCBBD) else c.text.copy(alpha = 0.7f))
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(brand).press(scaleTo = 0.85f) { PlayerConnection.toggle() }, contentAlignment = Alignment.Center) {
            Icon(if (ui.playing) YkIcons.pause else YkIcons.play, c.onAccent, size = 18.dp, contentDescription = if (ui.playing) "Pause" else "Play")
        }
        Box(Modifier.size(40.dp).clip(CircleShape).press(scaleTo = 0.85f) { PlayerConnection.next() }, contentAlignment = Alignment.Center) {
            Icon(YkIcons.next, c.text, size = 20.dp, contentDescription = "Next")
        }
    }
}
