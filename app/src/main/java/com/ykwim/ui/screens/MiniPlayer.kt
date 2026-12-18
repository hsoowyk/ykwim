package com.ykwim.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
 * Mini player (design: one rounded row): a spinning disc with the cover, the title over the
 * live lyric line, play/pause and next. Drag up or tap → full player.
 */
@Composable
fun MiniPlayer(ui: PlayerUi, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Yk.colors
    val song = ui.current ?: return
    var drag by remember { mutableFloatStateOf(0f) }
    val d = LocalDensity.current.density
    val shape = RoundedCornerShape(18.dp)
    val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "disc")
    val angle by spin.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(8000, easing = androidx.compose.animation.core.LinearEasing)), label = "a")
    var frozen by remember { mutableFloatStateOf(0f) }
    if (!ui.playing) frozen = angle

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .graphicsLayer { translationY = (drag / 3f).coerceIn(-40f * d, 20f * d) }
            .clip(shape)
            .background(c.surfaceHigh)
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (drag < -60 * d) onOpen(); drag = 0f }) { _, amount -> drag += amount }
            }
            .press(scaleTo = 0.98f, onClick = onOpen)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).graphicsLayer { rotationZ = if (ui.playing) angle else frozen }.clip(CircleShape).background(c.bg), contentAlignment = Alignment.Center) {
            Cover(song.thumb, CircleShape, 44.dp)
            Box(Modifier.size(7.dp).clip(CircleShape).background(c.surfaceHigh))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Txt(song.title, size = 13.sp, weight = FontWeight.ExtraBold)
            val line = liveLyric()
            Txt(if (line != null) "\u201C$line\u201D" else song.artist, size = 12.sp, weight = FontWeight.Normal, color = if (line != null) c.accent else c.muted)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).press(scaleTo = 0.85f) { PlayerConnection.toggle() }, contentAlignment = Alignment.Center) {
            Icon(if (ui.playing) YkIcons.pause else YkIcons.play, c.text, size = 22.dp, contentDescription = if (ui.playing) "Pause" else "Play")
        }
        Box(Modifier.size(44.dp).clip(CircleShape).press(scaleTo = 0.85f) { PlayerConnection.next() }, contentAlignment = Alignment.Center) {
            Icon(YkIcons.next, c.text, size = 22.dp, contentDescription = "Next")
        }
    }
}
