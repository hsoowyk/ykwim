package com.ykwim.ui.screens

import androidx.compose.foundation.background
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

@Composable
fun HomeScreen(bottomPad: androidx.compose.ui.unit.Dp, currentId: String?, onSettings: () -> Unit) {
    val c = Yk.colors
    val history by LocalStore.history.collectAsState()
    val favorites by LocalStore.favorites.collectAsState()
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(greeting, size = 30.sp, weight = FontWeight.Black, color = c.accent)
                    Txt("what are we feeling today?", size = 15.sp, weight = FontWeight.SemiBold, color = c.muted)
                }
                Box(Modifier.size(46.dp).clip(CircleShape).background(c.surface).press(onClick = onSettings), contentAlignment = Alignment.Center) {
                    com.ykwim.ui.components.Icon(com.ykwim.ui.components.YkIcons.settings, c.textSoft, size = 22.dp, contentDescription = "Settings")
                }
            }
        }
        if (history.isEmpty() && favorites.isEmpty()) {
            item {
                EmptyNote("Nothing here yet", "Search for something you love. Your home fills up as you listen — the full YouTube feed arrives once sign-in lands.")
            }
        }
        if (history.isNotEmpty()) {
            item { SectionTitle("Just like you") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(history.take(12), key = { _, s -> s.id }) { i, s -> SmallCard(s) { PlayerConnection.play(history.take(12), i) } }
                }
            }
            item { Spacer(Modifier.height(6.dp)); SectionTitle("One more time") }
            itemsIndexed(history.take(8), key = { _, s -> "h" + s.id }) { i, s ->
                SongBanner(s, { PlayerConnection.play(history, i) }, Modifier.padding(horizontal = 16.dp), highlight = s.id == currentId)
            }
        }
        if (favorites.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionTitle("Your favorites") }
            itemsIndexed(favorites.take(6), key = { _, s -> "f" + s.id }) { i, s ->
                SongBanner(s, { PlayerConnection.play(favorites, i) }, Modifier.padding(horizontal = 16.dp), highlight = s.id == currentId)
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
