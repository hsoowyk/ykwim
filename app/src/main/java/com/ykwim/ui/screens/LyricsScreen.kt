package com.ykwim.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ykwim.data.Prefs
import com.ykwim.lyrics.LyricLine
import com.ykwim.lyrics.Lyrics
import com.ykwim.lyrics.LyricsDoc
import com.ykwim.lyrics.LyricsState
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.PlayerUi
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Motion
import com.ykwim.ui.components.ReactiveBackground
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.components.rememberCoverTint
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** Index of the line being sung at [pos], or -1 before the first line. */
fun LyricsDoc.lineAt(pos: Long): Int {
    if (!synced) return -1
    var idx = -1
    for (i in lines.indices) if (lines[i].start <= pos) idx = i else break
    return idx
}

@Composable
fun rememberPosition(): Long {
    var pos by remember { mutableLongStateOf(PlayerConnection.positionMs) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { pos = PlayerConnection.positionMs } }
    return pos
}

@Composable
fun LyricsScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit) {
    val c = Yk.colors
    val song = ui.current ?: return
    val tint by rememberCoverTint(song.thumb)
    val state by Lyrics.state.collectAsState()
    val offset by Lyrics.offset.collectAsState()
    val pos = rememberPosition() + offset
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle by animateFloatAsState(dragY, label = "drag")

    Box(
        Modifier.fillMaxSize().graphicsLayer { translationY = settle.coerceAtLeast(0f) }.background(c.bg)
    ) {
        ReactiveBackground(tint, motion, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onDragEnd = { if (dragY > 160) onClose(); dragY = 0f }) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(song.thumb, Shapes.song, 44.dp, Modifier.graphicsLayer { rotationZ = motion.rotation })
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, size = 15.sp, weight = FontWeight.Black)
                    val src = (state as? LyricsState.Ready)?.doc?.source
                    Txt(listOfNotNull(song.artist, src?.let { "via $it" }).joinToString(" · "), size = 12.sp, weight = FontWeight.SemiBold, color = c.textSoft)
                }
                Box(Modifier.size(44.dp).press(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(YkIcons.down, c.text, size = 26.dp, contentDescription = "Close lyrics")
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val s = state) {
                    LyricsState.Idle, LyricsState.Loading -> Txt("Finding the words…", size = 18.sp, weight = FontWeight.Black, color = c.textSoft, modifier = Modifier.align(Alignment.Center))
                    LyricsState.NotFound -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("No lyrics found", size = 20.sp, weight = FontWeight.Black)
                        Txt("Instrumental? Or the internet is shy.", size = 14.sp, color = c.textSoft)
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.clip(CircleShape).background(c.surface).press { scope.launch { Lyrics.refetch(song) } }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                            Txt("Try again", size = 14.sp, weight = FontWeight.ExtraBold)
                        }
                    }
                    is LyricsState.Ready -> LyricsBody(s.doc, pos)
                }
            }
            // Offset nudges and refetch.
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("−0.5s") { Lyrics.nudge(-500) }
                Txt(if (offset == 0L) "in sync" else "%+.1fs".format(offset / 1000f), size = 13.sp, weight = FontWeight.Black, color = c.textSoft, modifier = Modifier.padding(horizontal = 4.dp))
                Chip("+0.5s") { Lyrics.nudge(500) }
                Spacer(Modifier.weight(1f))
                Chip("Search again") { scope.launch { Lyrics.refetch(song) } }
            }
        }
    }
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    val c = Yk.colors
    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(c.surface.copy(alpha = 0.7f)).press(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Txt(text, size = 13.sp, weight = FontWeight.ExtraBold)
    }
}

@Composable
private fun LyricsBody(doc: LyricsDoc, pos: Long) {
    val list = rememberLazyListState()
    val active = doc.lineAt(pos)
    LaunchedEffect(active) {
        if (active >= 0) list.animateScrollToItem(active, scrollOffset = -(list.layoutInfo.viewportSize.height * 0.28f).toInt())
    }
    LazyColumn(state = list, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 300.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        itemsIndexed(doc.lines) { i, line ->
            Line(line, i == active, i < active, doc.synced, pos)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(line: LyricLine, active: Boolean, past: Boolean, synced: Boolean, pos: Long) {
    val c = Yk.colors
    val size = Prefs.lyricsSize.state.collectAsState().value
    val stretch = Prefs.lyricsStretch.state.collectAsState().value
    val scale by animateFloatAsState(if (active) 1f else 0.94f, tween(350), label = "scale")
    val color by animateColorAsState(
        when { !synced -> c.text; active -> c.text; past -> c.text.copy(alpha = 0.35f); else -> c.text.copy(alpha = 0.5f) },
        tween(350), label = "color",
    )
    val mod = Modifier.fillMaxWidth()
        .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
        .let { if (synced) it.press(scaleTo = 0.97f) { PlayerConnection.seekTo((line.start).coerceAtLeast(0)) } else it }
    val base = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = (size * 1.2f).sp)
    if (active && line.words.isNotEmpty()) {
        FlowRow(mod) {
            line.words.forEach { w ->
                val p = ((pos - w.start).toFloat() / (w.end - w.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                // The sung syllable stretches out and settles back as it ends.
                val bump = if (stretch && pos in w.start..w.end) sin(p * PI).toFloat() else 0f
                val fill = Brush.horizontalGradient(
                    0f to c.accent, (p - 0.04f).coerceAtLeast(0f) to c.accent,
                    (p + 0.04f).coerceAtMost(1f) to c.text.copy(alpha = 0.45f), 1f to c.text.copy(alpha = 0.45f),
                )
                BasicText(
                    w.text,
                    style = base.copy(
                        brush = if (p >= 1f) Brush.horizontalGradient(listOf(c.text, c.text)) else fill,
                        letterSpacing = (0.07f * bump).em,
                    ),
                    modifier = Modifier.graphicsLayer { translationY = -bump * 3.dp.toPx() },
                )
            }
        }
    } else {
        BasicText(line.text, style = base.copy(color = if (active && synced) c.accent else color), modifier = mod)
    }
}

/** For the mini player: the line being sung right now. */
@Composable
fun liveLyric(): String? {
    val state by Lyrics.state.collectAsState()
    val doc = (state as? LyricsState.Ready)?.doc ?: return null
    if (!doc.synced) return null
    val offset by Lyrics.offset.collectAsState()
    val i = doc.lineAt(rememberPosition() + offset)
    return doc.lines.getOrNull(i)?.text
}

