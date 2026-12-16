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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Mini player with a `=` handle: drag down → small, drag up → expanded,
 * drag far up (or tap) → full-screen player. Hidden when nothing is playing.
 */
@Composable
fun MiniPlayer(ui: PlayerUi, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Yk.colors
    val song = ui.current ?: return
    var expanded by rememberSaveable { mutableStateOf(true) }
    var drag by remember { mutableFloatStateOf(0f) }
    val d = LocalDensity.current.density
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .graphicsLayer { translationY = (drag / 3f).coerceIn(-40f * d, 20f * d) }
            .clip(shape)
            .background(c.surface.copy(alpha = 0.96f))
            .border(1.dp, c.accent.copy(alpha = 0.18f), shape)
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = {
                    when {
                        drag < -150 * d -> onOpen()
                        drag < -20 * d -> expanded = true
                        drag > 20 * d -> expanded = false
                    }
                    drag = 0f
                }) { _, amount -> drag += amount }
            }
            .press(scaleTo = 0.98f, onClick = onOpen)
            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 400f))
            .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 10.dp)
    ) {
        Column(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp)) {
            repeat(2) {
                Box(Modifier.padding(vertical = 1.5.dp).width(26.dp).height(3.dp).clip(CircleShape).background(c.muted.copy(alpha = 0.5f)))
            }
        }
        if (expanded) {
            Row(Modifier.fillMaxWidth().height(72.dp).padding(bottom = 8.dp)) {
                Cover(song.thumb, Shapes.album, 72.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceHigh)) {
                    if (song.thumb.isNotBlank()) {
                        AsyncImage(song.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().blur(20.dp).graphicsLayer { alpha = 0.7f })
                    }
                    Box(Modifier.matchParentSize().background(c.bg.copy(alpha = 0.35f)))
                    Txt(
                        liveLyric() ?: song.title, size = 16.sp, weight = FontWeight.Black, color = c.accent, maxLines = 2,
                        modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(song.title, size = 14.sp, weight = FontWeight.ExtraBold)
                Txt(song.artist, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).press(scaleTo = 0.85f) { PlayerConnection.toggle() }, contentAlignment = Alignment.Center) {
                Icon(if (ui.playing) YkIcons.pause else YkIcons.play, c.accent, size = 26.dp, contentDescription = if (ui.playing) "Pause" else "Play")
            }
        }
    }
}
