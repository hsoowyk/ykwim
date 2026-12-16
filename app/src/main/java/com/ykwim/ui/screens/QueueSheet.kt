package com.ykwim.ui.screens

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
    val rowPx = with(LocalDensity.current) { 70.dp.toPx() }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var sheetDrag by remember { mutableFloatStateOf(0f) }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { if (ui.index > 0) list.scrollToItem(ui.index) }

    Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = 0.55f)).windowInsetsPadding(WindowInsets.statusBars)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 72.dp)
                .graphicsLayer { translationY = sheetDrag }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(c.surface)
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
            ) { Icon(YkIcons.down, c.muted, size = 28.dp, contentDescription = "Close queue") }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
                Txt("Queue", size = 26.sp, weight = FontWeight.Black, modifier = Modifier.weight(1f))
                Txt("${ui.queue.size} songs", size = 13.sp, weight = FontWeight.ExtraBold, color = c.muted)
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                itemsIndexed(ui.queue, key = { i, s -> "$i-${s.id}" }) { i, song ->
                    val isCurrent = i == ui.index
                    val isDragged = i == dragging
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(70.dp)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragOffset else 0f
                                val s = if (isDragged) 1.03f else 1f
                                scaleX = s; scaleY = s
                            }
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isCurrent || isDragged) c.accent.copy(alpha = 0.12f) else c.surface)
                            .press(scaleTo = 0.97f) { PlayerConnection.skipTo(i) }
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(song.thumb, Shapes.song, 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(song.title, size = 15.sp, weight = FontWeight.ExtraBold, color = if (isCurrent) c.accent else c.text)
                            Txt(song.artist, size = 13.sp, weight = FontWeight.SemiBold, color = c.muted)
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
                        ) { Icon(YkIcons.drag, c.muted, size = 20.dp, contentDescription = "Hold to reorder") }
                    }
                }
            }
        }
    }
}
