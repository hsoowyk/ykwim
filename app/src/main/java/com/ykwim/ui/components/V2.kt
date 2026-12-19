package com.ykwim.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Song
import com.ykwim.ui.theme.Cal
import com.ykwim.ui.theme.Display
import com.ykwim.ui.theme.Yk

/*
 * Design v2 building blocks. Sizes are the mockup's (466 px phone) scaled to ~400 dp.
 */

/** The page backdrop: deep red that holds at the top and sinks into [com.ykwim.ui.theme.YkColors.bg]. */
fun Modifier.pageBackground(): Modifier = composed {
    val c = Yk.colors
    drawWithCache {
        val brush = Brush.verticalGradient(0f to c.bgTop, 0.18f to c.bgTop, 1f to c.bg)
        onDrawBehind { drawRect(brush) }
    }
}

/** Fades the start and end of a row of content (for marquee text). Offscreen layer, so only the text is masked. */
fun Modifier.fadeEdges(start: Dp = 0.dp, end: Dp = 24.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = size.width
        if (w <= 0f) return@drawWithContent
        val s = (start.toPx() / w).coerceIn(0f, 0.5f)
        val e = (end.toPx() / w).coerceIn(0f, 0.5f)
        drawRect(
            Brush.horizontalGradient(0f to (if (s > 0f) Color.Transparent else Color.Black), s to Color.Black, 1f - e to Color.Black, 1f to (if (e > 0f) Color.Transparent else Color.Black)),
            blendMode = BlendMode.DstIn,
        )
    }

/** Text that scrolls by itself when it doesn't fit, with soft faded edges (titles, artist names). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarqueeText(text: String, size: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Bold, color: Color = Yk.colors.text, family: androidx.compose.ui.text.font.FontFamily? = null, enabled: Boolean = true) {
    if (!enabled || !com.ykwim.data.Prefs.marquee.value) { Txt(text, size, weight, color, modifier, family = family); return }
    Box(modifier.fadeEdges(start = 8.dp, end = 28.dp)) {
        Txt(text, size, weight, color, Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1800, repeatDelayMillis = 2400, velocity = 32.dp), family = family)
    }
}

/** Section heading: lowercase word and a thick white bar that runs to the edge. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, more: String? = null, onMore: (() -> Unit)? = null) {
    val c = Yk.colors
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(text.lowercase(), size = 26.sp, weight = FontWeight.Bold, family = Display)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(7.dp)).background(c.text))
        if (more != null && onMore != null) {
            Spacer(Modifier.width(10.dp))
            Txt(more, size = 12.sp, weight = FontWeight.SemiBold, color = c.textSoft, modifier = Modifier.press(onClick = onMore))
        }
    }
}

/** Small tag on rows: FLAC, HI-RES, E. */
@Composable
fun Badge(text: String) {
    Txt(text, size = 9.sp, weight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f), letterSpacing = 0.4.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 4.dp, vertical = 1.dp))
}

/**
 * The everyday list row: 44 dp cover, title in Cal Sans, artist below. Long-press or ⋯ opens the
 * song menu. [index] shows a rank number in front (charts, albums).
 */
@Composable
fun SongRow(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, highlight: Boolean = false, index: Int? = null, sub: String? = null, menu: Boolean = true, hPad: Dp = 20.dp, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = Yk.colors
    Row(
        modifier.fillMaxWidth().height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .press(scaleTo = 0.97f, onLongClick = { com.ykwim.ui.screens.SongMenu.open(song) }, onClick = onClick)
            .padding(horizontal = hPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Txt(index.toString(), size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.width(26.dp))
        }
        Cover(song.thumb, RoundedCornerShape(12.dp), 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(song.title, size = 15.sp, weight = FontWeight.Normal, family = Cal, color = if (highlight) Color(0xFFFF9A80) else c.text, modifier = Modifier.weight(1f, fill = false))
                if (song.explicit == true) { Spacer(Modifier.width(6.dp)); Badge("E") }
            }
            Txt(sub ?: song.artist, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
        }
        trailing()
        if (menu) Box(Modifier.size(36.dp).press { com.ykwim.ui.screens.SongMenu.open(song) }, contentAlignment = Alignment.Center) {
            Icon(YkIcons.more, c.muted, size = 18.dp, contentDescription = "Song options")
        }
    }
}

/**
 * The big Home card: the song's own colours run from the cover into black, Cal Sans title,
 * artist and album. Used only on short Home shelves.
 */
@Composable
fun BigSongCard(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val c = Yk.colors
    val tint by rememberCoverTint(song.thumb)
    val from by animateColorAsState(lerp(tint.primary, Color.Black, 0.25f), label = "card")
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().height(80.dp).clip(shape)
            .background(Brush.horizontalGradient(listOf(from, lerp(from, Color.Black, 0.65f), Color.Black)))
            .then(if (highlight) Modifier.border(1.dp, c.accent.copy(alpha = 0.6f), shape) else Modifier)
            .press(scaleTo = 0.97f, onLongClick = { com.ykwim.ui.screens.SongMenu.open(song) }, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.thumb, RoundedCornerShape(12.dp), 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Txt(song.title, size = 19.sp, weight = FontWeight.Normal, family = Cal)
            Txt(song.artist, size = 14.sp, weight = FontWeight.Normal, family = Cal, color = c.text.copy(alpha = 0.95f))
            if (song.album.isNotBlank()) Txt(song.album, size = 12.sp, weight = FontWeight.Normal, family = Cal, color = c.text.copy(alpha = 0.72f))
        }
        Box(Modifier.size(36.dp).press { com.ykwim.ui.screens.SongMenu.open(song) }, contentAlignment = Alignment.Center) {
            Icon(YkIcons.more, c.text.copy(alpha = 0.8f), size = 18.dp, contentDescription = "Song options")
        }
    }
}

/** Round, see-through top-bar button. */
@Composable
fun CircleButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, size: Dp = 40.dp, tint: Color = Yk.colors.text, dot: Boolean = false, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).press(scaleTo = 0.88f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, tint.copy(alpha = 0.9f), size = size * 0.52f, contentDescription = description)
        if (dot) Box(Modifier.align(Alignment.TopEnd).offset((-6).dp, 6.dp).size(7.dp).clip(CircleShape).background(Yk.colors.accent))
    }
}

/** The top bar on every tab: a search pill that opens Search, then a few round buttons. */
@Composable
fun TopBar(hint: String, onSearch: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    val c = Yk.colors
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).press(scaleTo = 0.98f, onClick = onSearch).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(YkIcons.search, c.text.copy(alpha = 0.7f), size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Txt(hint, size = 13.sp, weight = FontWeight.Medium, color = c.text.copy(alpha = 0.5f))
        }
        actions()
    }
}

/** A chip: brand-filled when [on], see-through black otherwise. */
@Composable
fun Chip(text: String, on: Boolean = false, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = Yk.colors
    val bg by animateColorAsState(if (on) c.accent else Color.Black.copy(alpha = 0.4f), label = "chip")
    Row(modifier.clip(CircleShape).background(bg).press(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, c.text, size = 15.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, size = 13.sp, weight = FontWeight.Bold, color = if (on) c.onAccent else c.text.copy(alpha = 0.9f))
    }
}

/** Tabs drawn as pills (Explore, Library filters): the chosen one is white. */
@Composable
fun PillTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = Yk.colors
    androidx.compose.foundation.lazy.LazyRow(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(labels.size) { i ->
            val on = i == selected
            val bg by animateColorAsState(if (on) Color.White else Color.Black.copy(alpha = 0.4f), label = "ptab")
            Txt(labels[i], size = 13.sp, weight = FontWeight.Bold, color = if (on) Color(0xFF2A0002) else c.text,
                modifier = Modifier.clip(CircleShape).background(bg).press { onSelect(i) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

/** Design v2 switch: brand when on; black with a grey ring when off. */
@Composable
fun Switch(on: Boolean, modifier: Modifier = Modifier) {
    val c = Yk.colors
    val x by animateDpAsState(if (on) 22.dp else 0.dp, label = "sw")
    val bg by animateColorAsState(if (on) c.accent else Color.Black, label = "swbg")
    val knob by animateColorAsState(if (on) Color.White else Color(0xFF777777), label = "swk")
    Box(modifier.size(52.dp, 30.dp).clip(CircleShape).background(bg).then(if (on) Modifier else Modifier.border(1.5.dp, Color(0xFF555555), CircleShape)).padding(3.dp)) {
        Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(knob))
    }
}

/** Black settings card: title, description, and a control on the right or below. */
@Composable
fun CardRow(title: String, desc: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, outer: Dp = 0.dp, right: (@Composable () -> Unit)? = null, below: (@Composable () -> Unit)? = null) {
    val c = Yk.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = outer).clip(RoundedCornerShape(10.dp)).background(c.card)
            .then(if (onClick != null) Modifier.press(scaleTo = 0.98f, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(title, size = 15.sp, weight = FontWeight.Bold, maxLines = 2)
                if (!desc.isNullOrBlank()) Txt(desc, size = 12.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.75f), maxLines = 4, modifier = Modifier.padding(top = 2.dp))
            }
            if (right != null) { Spacer(Modifier.width(10.dp)); right() }
        }
        if (below != null) { Spacer(Modifier.height(10.dp)); below() }
    }
}

/** Bottom sheet look (design v2): near-black, thin grey edge, round top corners. */
fun Modifier.sheetSurface(): Modifier = this
    .padding(horizontal = 8.dp)
    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
    .background(Color(0xFF0B0505))
    .border(2.dp, Color(0xFF2C2C2C), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))

/** Dim layer behind sheets. */
val Scrim = Color(0x9E140000)
