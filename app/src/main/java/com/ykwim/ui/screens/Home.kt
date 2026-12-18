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
fun HomeScreen(bottomPad: androidx.compose.ui.unit.Dp, currentId: String?, onSettings: () -> Unit, onOpenAlbum: (com.ykwim.data.Album) -> Unit, onOpenArtist: (com.ykwim.data.Artist) -> Unit) {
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
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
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
            Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(greeting + (com.ykwim.data.Prefs.name.state.collectAsState().value.ifBlank { me?.name?.substringBefore(' ').orEmpty() }.takeIf { it.isNotBlank() }?.let { ",\n$it" } ?: ""), size = 30.sp, weight = FontWeight.Black, color = c.accent, maxLines = 2)
                    Txt("what are we feeling today?", size = 15.sp, weight = FontWeight.SemiBold, color = c.muted)
                }
                Box(
                    Modifier.padding(end = 8.dp).height(46.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)).press {
                        // Surprise me: a random seed from what you love, radio does the rest (mood dial applies).
                        val pool = (LocalStore.favorites.value + com.ykwim.data.Brain.mostPlayed(30) + history).filter(com.ykwim.data.Brain::allowed)
                        pool.randomOrNull()?.let { PlayerConnection.radio(it) }
                    }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { com.ykwim.ui.components.Icon(com.ykwim.ui.components.YkIcons.sparkle, c.accent, size = 22.dp, contentDescription = "Surprise me") }
                Box(Modifier.size(46.dp).clip(CircleShape).background(c.surface).press(onClick = onSettings), contentAlignment = Alignment.Center) {
                    com.ykwim.ui.components.Icon(com.ykwim.ui.components.YkIcons.settings, c.textSoft, size = 22.dp, contentDescription = "Settings")
                }
            }
        }
        if (!hasSource && (plugs.isNotEmpty() || com.ykwim.plugins.Plugins.isReady)) item {
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.accent.copy(alpha = 0.14f)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Txt("No music source yet", size = 18.sp, weight = FontWeight.Black, color = c.accent)
                Txt("Songs come from plugins. Install a source plugin (like YouTube Music) to search and play.", size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft, maxLines = 4)
                Txt("Set up plugins", size = 14.sp, weight = FontWeight.Black, color = c.onAccent,
                    modifier = Modifier.clip(CircleShape).background(c.accent).press { com.ykwim.data.Prefs.setupDone.set(false) }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        if (shown("explore")) item { ExploreEntry(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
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
            itemsIndexed(again.take(6), key = { _, s -> "h" + s.id }) { i, s ->
                SongBanner(s, { PlayerConnection.play(again, i) }, Modifier.padding(horizontal = 16.dp), highlight = s.id == currentId)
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
                SongBanner(s, { PlayerConnection.play(forgotten, i) }, Modifier.padding(horizontal = 16.dp), highlight = s.id == currentId)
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
                item { Txt(shelf.title, size = 14.sp, weight = FontWeight.ExtraBold, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp)) }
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
    Column(Modifier.width(112.dp).press(onClick = onClick)) {
        Cover(s.thumb, Shapes.song, 112.dp)
        Spacer(Modifier.height(6.dp))
        Txt(s.title, size = 13.sp, weight = FontWeight.ExtraBold)
        Txt(s.artist, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
    }
}
