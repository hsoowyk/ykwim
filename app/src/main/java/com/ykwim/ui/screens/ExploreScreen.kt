package com.ykwim.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Discover
import com.ykwim.data.ExplorePage
import com.ykwim.data.ExploreSection
import com.ykwim.data.FeedItem
import com.ykwim.data.Mood
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.Nav
import com.ykwim.ui.Page
import com.ykwim.ui.RouteCtx
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.SectionTitle
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk

/** Explore: moods & genres, charts by country, new releases. [ctx]'s arg is an explore id ("" = top). */
@Composable
fun ExploreScreen(id: String, ctx: RouteCtx, root: Boolean = false, onSearch: () -> Unit = {}) {
    val c = Yk.colors
    var country by rememberSaveable(id) { mutableStateOf("") }
    var page by remember(id) { mutableStateOf<ExplorePage?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, country) {
        failed = false
        val p = Discover.page(id, country)
        if (p == null) failed = true else page = p
    }
    val p = page
    // Root Explore: pill tabs over the same page (for you = everything).
    var tab by rememberSaveable { mutableStateOf(0) }
    val shown = remember(p, tab) {
        val all = p?.sections.orEmpty()
        when (tab) {
            1 -> all.filter { it.chart }
            2 -> all.filter { !it.chart && it.moods.isEmpty() && (it.title.contains("new", true) || it.title.contains("release", true) || it.title.contains("lançamento", true)) }
            3 -> all.filter { it.moods.isNotEmpty() }
            else -> all
        }.ifEmpty { all }
    }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(bottom = ctx.bottomPad),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            if (root) androidx.compose.foundation.layout.Column {
                com.ykwim.ui.components.TopBar("Search songs, artists, lyrics…", onSearch)
                com.ykwim.ui.components.PillTabs(listOf("for you", "charts", "new", "moods"), tab, Modifier.padding(top = 2.dp, bottom = 6.dp)) { tab = it }
            }
            else Box(Modifier.padding(horizontal = 16.dp)) { Header(p?.title ?: if (id.isEmpty()) "Explore" else "…", ctx.back) }
        }
        if (p == null) {
            item {
                if (failed) EmptyNote("Nothing to explore", if (!Discover.available()) "No plugin with Explore is turned on. YouTube Music 1.1+ has it." else "The plugin didn't answer. Try again in a bit.")
                else Txt("Loading…", size = 15.sp, color = c.muted, modifier = Modifier.padding(20.dp))
            }
            return@LazyColumn
        }
        if (p.countries.size > 1 && (id.isEmpty() || id.startsWith("chart:"))) item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                ChipRow(p.countries.map { (code, name) -> name to (code == p.country) }) { i ->
                    val code = p.countries[i].first
                    if (id.startsWith("chart:")) Nav.open("explore", "chart:$code") else country = code
                }
            }
        }
        (if (root && id.isEmpty()) shown else p.sections).forEach { s -> section(s, ctx) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(s: ExploreSection, ctx: RouteCtx) {
    item {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionTitle(s.title) }
            if (s.more.isNotEmpty()) Txt("See all", size = 13.sp, weight = FontWeight.Bold, color = Yk.colors.accent,
                modifier = Modifier.press { Nav.open("explore", s.more) }.padding(8.dp))
        }
    }
    when {
        s.moods.isNotEmpty() -> item { MoodGrid(s.moods) }
        s.songs.isNotEmpty() && (s.chart || s.kind == "tracks") -> {
            val shown = if (s.more.isNotEmpty()) s.songs.take(5) else s.songs
            itemsIndexed(shown, key = { i, x -> s.title + i + x.id }) { i, song ->
                Row(Modifier.padding(start = if (s.chart) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (s.chart) androidx.compose.foundation.layout.Column(Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("${i + 1}", size = 18.sp, weight = FontWeight.ExtraBold, family = com.ykwim.ui.theme.Display)
                        val t = s.trend[song.id]
                        if (t != null) Txt(when (t) { "up" -> "▲"; "down" -> "▼"; "new" -> "NEW"; else -> "—" }, size = 8.sp, weight = FontWeight.Bold,
                            color = when (t) { "up" -> Color(0xFF7DFFB0); "down" -> Color(0xFFFF8F8F); "new" -> Color(0xFFFFD36B); else -> Yk.colors.muted })
                    }
                    com.ykwim.ui.components.SongRow(song, { PlayerConnection.play(s.songs, i) }, Modifier.weight(1f), highlight = song.id == ctx.currentId)
                }
            }
        }
        else -> item {
            val items = s.songs.map { FeedItem.S(it) } + s.albums.map { FeedItem.A(it) } + s.artists.map { FeedItem.R(it) }
            FeedRow(items, { ctx.push(Page.AlbumPage(it)) }, { ctx.push(Page.ArtistP(it)) })
        }
    }
}

@Composable
private fun MoodGrid(moods: List<Mood>) {
    // Two rows that scroll sideways together, like the tiles in YouTube Music.
    val rows = moods.chunked((moods.size + 1) / 2)
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(rows.firstOrNull()?.size ?: 0) { i ->
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { r -> r.getOrNull(i)?.let { MoodTile(it) } }
            }
        }
    }
}

@Composable
private fun MoodTile(m: Mood) {
    val col = m.color?.let { Color(it) } ?: Yk.colors.accent
    Box(
        Modifier.width(150.dp).height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(col, col.copy(alpha = 0.55f))))
            .press { Nav.open("explore", m.id) }.padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Txt(m.title, size = 14.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 2) }
}

/** Entry card for Home and the empty Search box. */
@Composable
fun ExploreEntry(modifier: Modifier = Modifier) {
    if (!Discover.available()) return
    val c = Yk.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.35f), c.accent2.copy(alpha = 0.25f))))
        .press { Nav.open("explore") }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Txt("Explore", size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
            Txt("Moods, genres, charts and new releases", size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft)
        }
        Spacer(Modifier.width(8.dp))
        Txt("→", size = 22.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, color = c.accent)
    }
}
