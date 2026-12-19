package com.ykwim.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ykwim.ui.components.sheetSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.PlayerUi
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import kotlin.math.roundToInt

/** The queue slides over the player; reorder by holding and dragging the 6-dot handle. */
@Composable
fun QueueSheet(ui: PlayerUi, onClose: () -> Unit) {
    val c = Yk.colors
    val rowPx = with(LocalDensity.current) { 58.dp.toPx() }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var sheetDrag by remember { mutableFloatStateOf(0f) }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { if (ui.index > 0) list.scrollToItem(ui.index) }

    Box(Modifier.fillMaxSize().background(com.ykwim.ui.components.Scrim).windowInsetsPadding(WindowInsets.statusBars)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 72.dp)
                .graphicsLayer { translationY = sheetDrag }
                .sheetSurface()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Box(
                Modifier.fillMaxWidth().height(44.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onDragEnd = { if (sheetDrag > 160) onClose(); sheetDrag = 0f }) { _, d ->
                            sheetDrag = (sheetDrag + d).coerceAtLeast(0f)
                        }
                    }
                    .press(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(44.dp, 5.dp).clip(CircleShape).background(Color(0xFF444444))) }
            // Design v2: where it plays from, time left; mode chips at the bottom.
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
                Txt("playing from " + (ui.current?.let { playingFrom(it) } ?: "your queue").lowercase(), size = 24.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.weight(1f))
                val left = ui.queue.drop(ui.index + 1).sumOf { it.durationSec }
                if (left > 0) Txt("${left / 60} min left", size = 12.5.sp, weight = FontWeight.SemiBold, color = c.text.copy(alpha = 0.6f), modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                itemsIndexed(ui.queue, key = { i, s -> "$i-${s.id}" }) { i, song ->
                    val isCurrent = i == ui.index
                    val isDragged = i == dragging
                    if (i == ui.index) Label("Now playing")
                    if (i == ui.index + 1) Label("Up next")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragOffset else 0f
                                val s = if (isDragged) 1.03f else 1f
                                scaleX = s; scaleY = s
                            }
                            .graphicsLayer { alpha = if (i < ui.index && !isDragged) 0.5f else 1f }
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrent || isDragged) Brush.horizontalGradient(listOf(Color(0x2EFF2A2A), Color.Transparent))
                                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            )
                            .press(scaleTo = 0.97f, onLongClick = { SongMenu.open(song) }) { PlayerConnection.skipTo(i) }
                            .padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(song.thumb, if (isCurrent) CircleShape else RoundedCornerShape(12.dp), 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(song.title, size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = if (isCurrent) Color(0xFFFF9A80) else c.text)
                            val why = com.ykwim.data.Brain.why[song.id]
                            if (why != null && i > ui.index) Txt("✦ $why", size = 12.sp, weight = FontWeight.Normal, color = Color(0xFFFFCBBD))
                            else Txt(song.artist, size = 12.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.65f))
                        }
                        Box(
                            Modifier.size(52.dp).pointerInput(i) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragging = i; dragOffset = 0f },
                                    onDragEnd = {
                                        val to = (i + (dragOffset / rowPx).roundToInt()).coerceIn(0, ui.queue.lastIndex)
                                        if (to != i) PlayerConnection.move(i, to)
                                        dragging = -1; dragOffset = 0f
                                    },
                                    onDragCancel = { dragging = -1; dragOffset = 0f },
                                ) { change, amount -> change.consume(); dragOffset += amount.y }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Icon(YkIcons.drag, c.text.copy(alpha = 0.55f), size = 20.dp, contentDescription = "Hold to reorder") }
                    }
                }
            }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val repeatOn = ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF
            val rn by com.ykwim.playback.RepeatN.left.collectAsState()
            androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { com.ykwim.ui.components.Chip("Shuffle", on = ui.shuffle, icon = YkIcons.shuffle) { PlayerConnection.setShuffle(!ui.shuffle) } }
                item {
                    com.ykwim.ui.components.Chip(
                        when { rn > 0 -> "×$rn"; ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE -> "One"; repeatOn -> "All"; else -> "Repeat" },
                        on = repeatOn || rn > 0, icon = YkIcons.repeat,
                    ) { PlayerConnection.cycleRepeat() }
                }
                item {
                    com.ykwim.ui.components.Chip("Save as playlist", icon = YkIcons.playlistAdd) {
                        val name = "Queue · " + java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                        com.ykwim.data.Brain.createPlaylist(name, ui.queue)
                        android.widget.Toast.makeText(ctx, "Saved as \"$name\"", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                item {
                    com.ykwim.ui.components.Chip("Clear up next") { for (k in ui.queue.lastIndex downTo ui.index + 1) PlayerConnection.remove(k) }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Txt(text.uppercase(), size = 11.sp, weight = FontWeight.Bold, color = Yk.colors.text.copy(alpha = 0.55f), letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun ModeButton(icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, label: String, onClick: () -> Unit) {
    val c = Yk.colors
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) c.accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent).press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, if (on) c.accent else c.muted, size = 22.dp, contentDescription = label) }
}
