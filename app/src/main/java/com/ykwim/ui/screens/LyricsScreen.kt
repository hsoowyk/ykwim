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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import com.ykwim.ui.components.rememberClock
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
import androidx.compose.ui.graphics.toArgb
import kotlin.math.sin

/** Index of the line being sung at [pos], or -1 before the first line. */
fun LyricsDoc.lineAt(pos: Long): Int {
    if (!synced) return -1
    var idx = -1
    for (i in lines.indices) if (lines[i].start <= pos) idx = i else break
    return idx
}

@Composable
fun LyricsScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit) {
    val c = Yk.colors
    val song = ui.current ?: return
    val tint by rememberCoverTint(song.thumb)
    val state by Lyrics.state.collectAsState()
    val offset by Lyrics.offset.collectAsState()
    // Frame-accurate position, but only read in the draw phase / via derivedStateOf.
    val clock = rememberClock(frames = true)
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle by animateFloatAsState(dragY, label = "drag")

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tOn = Prefs.translate.state.collectAsState().value
    LaunchedEffect(state, tOn) {
        val d = (state as? LyricsState.Ready)?.doc
        if (tOn && d != null) com.ykwim.lyrics.Translate.load(song.id, d.lines.map { it.text }) else com.ykwim.lyrics.Translate.clear()
    }
    // Design v2: the player's plain dark page, words big and white, the song's name at the bottom.
    Box(
        Modifier.fillMaxSize().graphicsLayer { translationY = settle.coerceAtLeast(0f) }.background(c.playerBg)
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(
                Modifier.fillMaxWidth().height(48.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onDragEnd = { if (dragY > 160) onClose(); dragY = 0f }) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
                    },
            ) {
                Box(Modifier.align(Alignment.Center).size(72.dp, 5.dp).clip(CircleShape).background(c.text.copy(alpha = 0.75f)).press(scaleTo = 1f, onClick = onClose))
                Row(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
                    Box(Modifier.size(40.dp).press { Prefs.translate.set(!tOn) }, contentAlignment = Alignment.Center) {
                        Icon(YkIcons.translate, if (tOn) c.accent else c.text.copy(alpha = 0.8f), size = 20.dp, contentDescription = "Translate lyrics")
                    }
                    Box(Modifier.size(40.dp).press {
                        val doc = (state as? LyricsState.Ready)?.doc
                        val line = doc?.let { d -> d.lines.getOrNull(d.lineAt(clock.ms + offset).coerceAtLeast(0))?.text } ?: song.title
                        scope.launch { runCatching { shareLyricCard(ctx, line, song, c.accent.toArgb(), c.accent2.toArgb()) } }
                    }, contentAlignment = Alignment.Center) {
                        Icon(YkIcons.share, c.text.copy(alpha = 0.8f), size = 20.dp, contentDescription = "Share as a card")
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val s = state) {
                    LyricsState.Idle, LyricsState.Loading -> Txt("Finding the words…", size = 20.sp, weight = FontWeight.Bold, color = c.text.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.Center))
                    LyricsState.NotFound -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("no lyrics found", size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                        Txt("Instrumental? Or the internet is shy.", size = 14.sp, weight = FontWeight.Normal, color = c.textSoft)
                        Spacer(Modifier.height(14.dp))
                        com.ykwim.ui.components.Chip("Try again", on = true) { scope.launch { Lyrics.refetch(song) } }
                    }
                    is LyricsState.Ready -> LyricsBody(s.doc) { clock.ms + offset }
                }
            }
            // Where the words came from, then the song, then sync nudges.
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                val src = (state as? LyricsState.Ready)?.doc?.source
                if (src != null) Txt("Fetched from $src", size = 11.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 6.dp))
                com.ykwim.ui.components.MarqueeText(song.title, 26.sp, Modifier.fillMaxWidth(), weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(song.artist, size = 17.sp, weight = FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (song.album.isNotBlank()) Txt(song.album, size = 15.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.8f), modifier = Modifier.weight(0.8f, fill = false))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                com.ykwim.ui.components.Chip("−0.5s") { Lyrics.nudge(-500) }
                Txt(if (offset == 0L) "in sync" else "%+.1fs".format(offset / 1000f), size = 12.sp, weight = FontWeight.SemiBold, color = c.textSoft, modifier = Modifier.padding(horizontal = 4.dp))
                com.ykwim.ui.components.Chip("+0.5s") { Lyrics.nudge(500) }
                Spacer(Modifier.weight(1f))
                com.ykwim.ui.components.Chip("Search again") { scope.launch { Lyrics.refetch(song) } }
            }
        }
    }
}

@Composable
private fun LyricsBody(doc: LyricsDoc, pos: () -> Long) {
    val list = rememberLazyListState()
    // Only changes when a new line starts, so the list recomposes once per line.
    val active by remember(doc) { derivedStateOf { doc.lineAt(pos()) } }
    LaunchedEffect(active) {
        if (active >= 0) list.animateScrollToItem(active, scrollOffset = -(list.layoutInfo.viewportSize.height * 0.28f).toInt())
    }
    val dots = Prefs.lyricsDots.state.collectAsState().value && doc.synced
    // Instrumental gaps longer than 5 s get three breathing dots.
    fun lineEnd(l: LyricLine) = l.words.lastOrNull()?.end ?: l.end
    val gapAfter = remember(doc) { BooleanArray(doc.lines.size) { i -> doc.lines.getOrNull(i + 1)?.let { it.start - lineEnd(doc.lines[i]) > 5000 } == true } }
    val introGap = doc.synced && (doc.lines.firstOrNull()?.start ?: 0) > 5000
    val inGap by remember(doc) { derivedStateOf {
        val t = pos(); val a = doc.lineAt(t)
        when { a < 0 -> introGap; gapAfter.getOrElse(a) { false } -> t > lineEnd(doc.lines[a]) + 300; else -> false }
    } }
    LazyColumn(state = list, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 300.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (dots && introGap) item(key = "intro") { Dots(active < 0 && inGap) }
        itemsIndexed(doc.lines) { i, line ->
            Line(line, i == active, i < active, doc.synced, pos)
            if (dots && gapAfter[i] && i == active && inGap) Dots(true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(line: LyricLine, active: Boolean, past: Boolean, synced: Boolean, pos: () -> Long) {
    val c = Yk.colors
    val size = Prefs.lyricsSize.state.collectAsState().value
    val stretch = Prefs.lyricsStretch.state.collectAsState().value
    val center = Prefs.lyricsAlign.state.collectAsState().value == 1
    val roman = Prefs.romanize.state.collectAsState().value
    val latin = remember(line.text, roman) { if (roman > 0 && com.ykwim.lyrics.Romanize.needed(line.text)) com.ykwim.lyrics.Romanize.of(line.text) else null }
    val scale = animateFloatAsState(if (active) 1f else 0.94f, tween(350), label = "scale")
    val color = animateColorAsState(
        when { !synced -> c.text; active -> c.text; past -> c.text.copy(alpha = 0.28f); else -> c.text.copy(alpha = 0.42f) },
        tween(350), label = "color",
    )
    // The lines around the sung one go soft (Android 12+ blurs them on the GPU).
    val soft = animateFloatAsState(if (synced && !active) 1f else 0f, tween(350), label = "soft")
    val mod = Modifier.fillMaxWidth()
        .graphicsLayer {
            val v = scale.value; scaleX = v; scaleY = v; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (center) 0.5f else 0f, 0.5f)
            val r = soft.value * (if (past) 3.5f else 1.5f) * density
            renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && r > 0.5f) androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal) else null
        }
        .let { if (synced) it.press(scaleTo = 0.97f) { PlayerConnection.seekTo((line.start).coerceAtLeast(0)) } else it }
    val base = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = (-0.015f * size).sp,
        textAlign = if (center) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start)
    Column(mod, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        if (roman == 2 && latin != null) {
            BasicText(latin, style = base, color = { color.value })
        } else if (active && line.words.isNotEmpty()) {
            FlowRow(horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start) {
                line.words.forEach { w -> Word(w, base, stretch, pos) }
            }
        } else if (active && synced) {
            BasicText(line.text, style = base, color = { c.text })
        } else {
            // Color animates in the draw phase: no recomposition while fading.
            BasicText(line.text, style = base, color = { color.value })
        }
        if (roman == 1 && latin != null) BasicText(latin, style = base.copy(fontSize = (size * 0.55f).sp, lineHeight = (size * 0.7f).sp, fontWeight = FontWeight.ExtraBold), color = { color.value.copy(alpha = color.value.alpha * 0.8f) })
        val tr = com.ykwim.lyrics.Translate.lines.collectAsState().value[line.text.trim()]
        if (tr != null) BasicText(tr, style = base.copy(fontSize = (size * 0.5f).sp, lineHeight = (size * 0.66f).sp, fontWeight = FontWeight.Bold), color = { color.value.copy(alpha = color.value.alpha * 0.7f) })
    }
}

/**
 * One karaoke syllable. Laid out once; the fill, color and stretch all happen in the draw
 * phase, so the line never recomposes while it is being sung.
 */
@Composable
private fun Word(w: com.ykwim.lyrics.LyricWord, base: TextStyle, stretch: Boolean, pos: () -> Long) {
    val c = Yk.colors
    val len = (w.end - w.start).coerceAtLeast(1).toFloat()
    fun progress() = ((pos() - w.start) / len).coerceIn(0f, 1f)
    Box(
        Modifier.graphicsLayer {
            if (!stretch) return@graphicsLayer
            val t = pos()
            // The sung syllable swells and settles back as it ends.
            val bump = if (t in w.start..w.end) sin(progress() * PI).toFloat() else 0f
            scaleX = 1f + 0.07f * bump; scaleY = 1f + 0.03f * bump
            translationY = -bump * 3.dp.toPx()
        }
    ) {
        BasicText(w.text, style = base, color = { if (progress() >= 1f) c.text else c.text.copy(alpha = 0.45f) })
        BasicText(
            w.text, style = base, color = { c.text },
            modifier = Modifier.drawWithContent {
                val p = progress()
                if (p > 0f && p < 1f) clipRect(right = size.width * p) { this@drawWithContent.drawContent() }
            },
        )
    }
}

/** Three dots breathing in an instrumental gap. */
@Composable
private fun Dots(on: Boolean) {
    val c = Yk.colors
    if (!on) { androidx.compose.foundation.layout.Spacer(Modifier.height(0.dp)); return }
    val t = rememberClock(frames = true)
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in 0..2) Box(
            Modifier.size(12.dp).graphicsLayer {
                val ph = ((t.ms / 900.0) - i * 0.25) * PI
                val v = (0.5 + 0.5 * sin(ph)).toFloat()
                scaleX = 0.7f + 0.5f * v; scaleY = scaleX; alpha = 0.35f + 0.65f * v
            }.clip(CircleShape).background(c.accent)
        )
    }
}

/** For the mini player: the line being sung right now. Recomposes once per line. */
@Composable
fun liveLyric(): String? {
    val state by Lyrics.state.collectAsState()
    val doc = (state as? LyricsState.Ready)?.doc ?: return null
    if (!doc.synced) return null
    val offset by Lyrics.offset.collectAsState()
    val clock = rememberClock(periodMs = 120)
    val i by remember(doc, offset) { derivedStateOf { doc.lineAt(clock.ms + offset) } }
    return doc.lines.getOrNull(i)?.text
}
