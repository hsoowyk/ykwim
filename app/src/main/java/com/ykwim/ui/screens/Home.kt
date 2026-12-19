package com.ykwim.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.LocalStore
import com.ykwim.data.Song
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.SectionTitle
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import java.util.Calendar

/** Home shelves the user can hide (Settings → Home). */
val HomeShelves = listOf(
    "explore" to "Explore card", "quick" to "Just like you", "again" to "One more time", "capsule" to "Time capsule", "repeat" to "On repeat",
    "forgotten" to "You used to love these", "stylish" to "Stylish like you", "refine" to "Refine your taste", "cultured" to "Get cultured (charts)",
)

@Composable
fun HomeScreen(bottomPad: androidx.compose.ui.unit.Dp, currentId: String?, onSettings: () -> Unit, onOpenAlbum: (com.ykwim.data.Album) -> Unit, onOpenArtist: (com.ykwim.data.Artist) -> Unit, onSearch: () -> Unit = {}) {
    val c = Yk.colors
    val hiddenCsv by com.ykwim.data.Prefs.homeHidden.state.collectAsState()
    val hidden = remember(hiddenCsv) { hiddenCsv.split(',').filter { it.isNotBlank() }.toSet() }
    fun shown(key: String) = key !in hidden
    val history by LocalStore.history.collectAsState()
    val feed by com.ykwim.data.Feed.home.collectAsState()
    val me by com.ykwim.data.Account.me.collectAsState()
    val cookie by com.ykwim.data.Account.cookie.collectAsState()
    val plugs by com.ykwim.plugins.Plugins.plugins.collectAsState()
    val hasSource = remember(plugs) { com.ykwim.plugins.Plugins.hasSource() }
    androidx.compose.runtime.LaunchedEffect(cookie, plugs) { com.ykwim.data.Feed.refresh() }
    val brain by com.ykwim.data.Brain.data.collectAsState()
    val capsule = remember(brain.log.size / 20) { com.ykwim.data.Brain.timeCapsule() }
    val onRepeat = remember(brain.stats.size, brain.log.size / 10) { com.ykwim.data.Brain.mostPlayed(12) }
    val forgotten = remember(brain.stats.size) { com.ykwim.data.Brain.forgotten(6) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            com.ykwim.ui.components.TopBar("Search songs, artists, lyrics…", onSearch) {
                com.ykwim.ui.components.CircleButton(com.ykwim.ui.components.YkIcons.people, "Listen together") { com.ykwim.ui.Nav.open("together") }
                com.ykwim.ui.components.CircleButton(com.ykwim.ui.components.YkIcons.settings, "Settings", onClick = onSettings)
            }
        }
        item {
            val name = com.ykwim.data.Prefs.name.state.collectAsState().value.ifBlank { me?.name?.substringBefore(' ').orEmpty() }
            val (line, rest) = Greeting.text
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 22.dp, top = 6.dp, bottom = 4.dp), horizontalAlignment = Alignment.End) {
                Txt(if (name.isBlank()) rest.trimEnd(',', ' ') else line, size = 24.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Display)
                if (name.isNotBlank()) Txt(name.lowercase() + rest, size = 28.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Expanded)
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    com.ykwim.ui.components.Chip("Surprise me", on = true, icon = com.ykwim.ui.components.YkIcons.sparkle) {
                        // A random seed from what you love, radio does the rest (mood dial applies).
                        val pool = (LocalStore.favorites.value + com.ykwim.data.Brain.mostPlayed(30) + history).filter(com.ykwim.data.Brain::allowed)
                        pool.randomOrNull()?.let { PlayerConnection.radio(it) }
                    }
                }
                items(Moods) { m -> com.ykwim.ui.components.Chip(m) { SearchState.pending = "$m music".lowercase(); onSearch() } }
            }
        }
        val jump = history.distinctBy { it.id }.take(6)
        if (jump.size >= 2) item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                jump.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { s -> JumpTile(s, Modifier.weight(1f)) { PlayerConnection.play(jump, jump.indexOf(s)) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (!hasSource && (plugs.isNotEmpty() || com.ykwim.plugins.Plugins.isReady)) item {
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = 0.14f)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Txt("No music source yet", size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = c.accent)
                Txt("Songs come from plugins. Install a source plugin (like YouTube Music) to search and play.", size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft, maxLines = 4)
                Txt("Set up plugins", size = 14.sp, weight = FontWeight.Bold, color = c.onAccent,
                    modifier = Modifier.clip(CircleShape).background(c.accent).press { com.ykwim.data.Prefs.setupDone.set(false) }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        val quick = feed.justLikeYou.ifEmpty { history.take(12) }
        if (shown("quick") && quick.isNotEmpty()) {
            item { SectionTitle("Just like you") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(quick, key = { _, s -> s.id }) { i, s -> SmallCard(s) { PlayerConnection.play(quick, i) } }
                }
            }
        }
        val again = feed.oneMoreTime.filterIsInstance<com.ykwim.data.FeedItem.S>().map { it.song }.ifEmpty { history.take(8) }
        if (shown("again") && again.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("One more time") }
            itemsIndexed(again.take(3), key = { _, s -> "h" + s.id }) { i, s ->
                com.ykwim.ui.components.BigSongCard(s, { PlayerConnection.play(again, i) }, Modifier.padding(horizontal = 20.dp), highlight = s.id == currentId)
            }
        }
        // On-device shelves from the listening brain.
        if (shown("capsule") && capsule.second.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("⏳ " + capsule.first) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(capsule.second, key = { _, s -> "c" + s.id }) { i, s -> SmallCard(s) { PlayerConnection.play(capsule.second, i) } }
                }
            }
        }
        if (shown("repeat") && onRepeat.size >= 4) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("On repeat") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(onRepeat, key = { _, s -> "r" + s.id }) { i, s -> SmallCard(s) { PlayerConnection.play(onRepeat, i) } }
                }
            }
        }
        if (shown("forgotten") && forgotten.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("You used to love these") }
            itemsIndexed(forgotten, key = { _, s -> "f" + s.id }) { i, s ->
                com.ykwim.ui.components.SongRow(s, { PlayerConnection.play(forgotten, i) }, highlight = s.id == currentId)
            }
        }
        val againOther = feed.oneMoreTime.filter { it !is com.ykwim.data.FeedItem.S }
        if (againOther.isNotEmpty()) item { FeedRow(againOther, onOpenAlbum, onOpenArtist) }
        if (shown("stylish") && feed.stylish.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("Stylish like you") }
            item { FeedRow(feed.stylish.map { com.ykwim.data.FeedItem.R(it) }, onOpenAlbum, onOpenArtist) }
        }
        if (shown("refine") && feed.refine.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("Refine your taste") }
            feed.refine.take(6).forEach { shelf ->
                item { Txt(shelf.title, size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp)) }
                item { FeedRow(shelf.items, onOpenAlbum, onOpenArtist) }
            }
        }
        if (shown("cultured") && feed.cultured.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("Get cultured") }
            item { FeedRow(feed.cultured, onOpenAlbum, onOpenArtist) }
        }
        if (feed.loading && quick.isEmpty()) item { Txt("Warming up your feed…", size = 15.sp, color = c.muted, modifier = Modifier.padding(20.dp)) }
        if (!feed.loading && feed.error != null && quick.isEmpty()) item { EmptyNote("Feed didn't load", feed.error ?: "") }
    }
}

/** A row mixing songs, albums, playlists and artists, each in its own shape. */
@Composable
fun FeedRow(items: List<com.ykwim.data.FeedItem>, onOpenAlbum: (com.ykwim.data.Album) -> Unit, onOpenArtist: (com.ykwim.data.Artist) -> Unit) {
    val c = Yk.colors
    val songs = items.filterIsInstance<com.ykwim.data.FeedItem.S>().map { it.song }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items) { it ->
            when (it) {
                is com.ykwim.data.FeedItem.S -> SmallCard(it.song) { PlayerConnection.play(songs, songs.indexOf(it.song).coerceAtLeast(0)) }
                is com.ykwim.data.FeedItem.A -> Column(Modifier.width(132.dp).press { onOpenAlbum(it.album) }) {
                    Cover(it.album.thumb, if (it.album.isAlbum) Shapes.album else Shapes.playlist, 132.dp)
                    Spacer(Modifier.height(6.dp))
                    Txt(it.album.title, size = 13.sp, weight = FontWeight.ExtraBold)
                    Txt(it.album.subtitle, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
                }
                is com.ykwim.data.FeedItem.R -> Column(Modifier.width(112.dp).press { onOpenArtist(it.artist) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Cover(it.artist.thumb, Shapes.artist, 112.dp)
                    Spacer(Modifier.height(6.dp))
                    Txt(it.artist.name, size = 13.sp, weight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun SmallCard(s: Song, onClick: () -> Unit) {
    val c = Yk.colors
    Column(Modifier.width(120.dp).press(onLongClick = { SongMenu.open(s) }, onClick = onClick)) {
        Cover(s.thumb, RoundedCornerShape(14.dp), 120.dp)
        Spacer(Modifier.height(7.dp))
        Txt(s.title, size = 14.sp, weight = FontWeight.Bold)
        Txt(s.artist, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
    }
}

/** "Jump back in": half-width dark tile, square cover flush left, title beside it. */
@Composable
private fun JumpTile(s: Song, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))
            .press(scaleTo = 0.96f, onLongClick = { SongMenu.open(s) }, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(s.thumb, androidx.compose.ui.graphics.RectangleShape, 48.dp)
        Spacer(Modifier.width(10.dp))
        Txt(s.title, size = 13.sp, weight = FontWeight.Bold, maxLines = 2, modifier = Modifier.padding(end = 8.dp))
    }
}

private val Moods = listOf("Relax", "Energize", "Focus", "Workout", "Party", "Sleep")

/** The greeting, picked once per app start (the user's own list, plus a rare one). */
private object Greeting {
    /** First line, then what follows the name. */
    val text: Pair<String, String> by lazy {
        val r = kotlin.random.Random
        if (r.nextInt(40) == 0) return@lazy "you again?" to " good."
        val part = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "morning"; in 12..17 -> "afternoon"; in 18..22 -> "evening"; else -> "night" }
        listOf("welcome back," to "", "just vibing," to "?", "good $part," to "", "raving," to "?", "cooling off," to "?", "relaxing," to "?").random(r)
    }
}
