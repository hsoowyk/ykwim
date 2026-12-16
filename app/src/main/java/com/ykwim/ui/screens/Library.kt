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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.LocalStore
import com.ykwim.data.Song
import com.ykwim.playback.AudioCache
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SongListKind(val title: String) { Favorites("Favorites"), Cached("Cached"), Downloads("Downloads") }

@Composable
fun LibraryScreen(bottomPad: Dp, onOpenList: (SongListKind) -> Unit) {
    val c = Yk.colors
    val favorites by LocalStore.favorites.collectAsState()
    val cached = rememberCached()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Txt("Library", size = 30.sp, weight = FontWeight.Black, modifier = Modifier.padding(start = 4.dp))
        Group("YouTube")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(YkIcons.thumbUp, "Liked songs", "Sign-in next build", false, Modifier.weight(1f)) {}
            Tile(YkIcons.playlist, "Your playlists", "Sign-in next build", false, Modifier.weight(1f)) {}
        }
        Tile(YkIcons.cache, "Cached", "${cached.size} songs ready offline-ish", true, Modifier.fillMaxWidth()) { onOpenList(SongListKind.Cached) }
        Group("ykwim")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(YkIcons.heartFilled, "Favorites", "${favorites.size} songs", true, Modifier.weight(1f), accent = true) { onOpenList(SongListKind.Favorites) }
            val dl by com.ykwim.playback.Downloads.done.collectAsState()
            Tile(YkIcons.download, "Downloads", "${dl.size} songs offline", true, Modifier.weight(1f)) { onOpenList(SongListKind.Downloads) }
        }
    }
}

@Composable
private fun Group(text: String) {
    Txt(text.uppercase(), size = 12.sp, weight = FontWeight.Black, color = Yk.colors.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}

@Composable
private fun Tile(icon: ImageVector, title: String, sub: String, enabled: Boolean, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val c = Yk.colors
    val bg = if (accent) Brush.linearGradient(listOf(c.accent.copy(alpha = 0.35f), c.surface)) else Brush.linearGradient(listOf(c.surface, c.surface))
    Column(
        modifier.height(110.dp).clip(RoundedCornerShape(24.dp)).background(bg)
            .press(enabled = enabled, onClick = onClick).padding(16.dp)
    ) {
        Icon(icon, if (enabled) c.accent else c.muted, size = 26.dp)
        Spacer(Modifier.weight(1f))
        Txt(title, size = 16.sp, weight = FontWeight.Black, color = if (enabled) c.text else c.muted)
        Txt(sub, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
    }
}

/** Songs whose audio already sits in the cache; we know their metadata from history and favorites. */
@Composable
fun rememberCached(): List<Song> {
    val ctx = LocalContext.current
    val history by LocalStore.history.collectAsState()
    val favorites by LocalStore.favorites.collectAsState()
    val state = produceState(emptyList<Song>(), history, favorites) {
        value = withContext(Dispatchers.IO) {
            val keys = runCatching { AudioCache.get(ctx).keys }.getOrDefault(emptySet())
            (history + favorites).distinctBy { it.id }.filter { it.id in keys }
        }
    }
    return state.value
}

@Composable
fun SongListScreen(kind: SongListKind, bottomPad: Dp, currentId: String?, onBack: () -> Unit) {
    val c = Yk.colors
    val favorites by LocalStore.favorites.collectAsState()
    val cached = rememberCached()
    val downloads by com.ykwim.playback.Downloads.done.collectAsState()
    val songs = when (kind) { SongListKind.Favorites -> favorites; SongListKind.Cached -> cached; SongListKind.Downloads -> downloads }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).press(onClick = onBack), contentAlignment = Alignment.Center) { Icon(YkIcons.back, c.text, contentDescription = "Back") }
                Txt(kind.title, size = 26.sp, weight = FontWeight.Black, modifier = Modifier.weight(1f))
                if (songs.isNotEmpty()) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.accent).press { PlayerConnection.play(songs.shuffled()) }, contentAlignment = Alignment.Center) {
                        Icon(YkIcons.play, c.onAccent, size = 24.dp, contentDescription = "Shuffle play")
                    }
                }
            }
        }
        if (songs.isEmpty()) item {
            Column(Modifier.padding(top = 8.dp)) {
                EmptyNote("Empty for now", when (kind) {
                    SongListKind.Favorites -> "Tap ^ then the heart in the player to keep a song here."
                    SongListKind.Cached -> "Songs you play get cached automatically."
                    SongListKind.Downloads -> "Download from the player's ⋮ menu or an album page."
                })
            }
        }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            SongBanner(s, { PlayerConnection.play(songs, i) }, highlight = s.id == currentId) {
                if (kind == SongListKind.Downloads) Box(Modifier.size(40.dp).press { com.ykwim.playback.Downloads.remove(s) }, contentAlignment = Alignment.Center) {
                    Icon(YkIcons.close, c.muted, size = 16.dp, contentDescription = "Remove download")
                }
            }
        }
    }
}
