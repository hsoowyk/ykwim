package com.ykwim.ui.screens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ykwim.data.Album
import com.ykwim.data.AlbumPage
import com.ykwim.data.Repo
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk

@Composable
fun AlbumScreen(album: Album, bottomPad: Dp, currentId: String?, onBack: () -> Unit) {
    val c = Yk.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val page by produceState<Result<AlbumPage>?>(null, album.url) { value = runCatching { if (album.url.startsWith("p:")) com.ykwim.plugins.Plugins.open(album.url) ?: error("Plugin couldn't open this") else Repo.album(album.url) } }
    var showDesc by remember { mutableStateOf(false) }
    val p = page?.getOrNull()
    val songs = p?.songs.orEmpty()
    val thumb = p?.thumb?.takeIf { it.isNotBlank() } ?: album.thumb

    Box(Modifier.fillMaxSize()) {
        // Design v2: the cover's own colour washes down from the top (no blur pass needed).
        val tint by com.ykwim.ui.components.rememberCoverTint(thumb)
        Box(Modifier.fillMaxWidth().height(420.dp).background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(tint.primary, androidx.compose.ui.graphics.Color.Black, 0.35f).copy(alpha = 0.9f), c.bg.copy(alpha = 0f)))))
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", Modifier.padding(vertical = 10.dp), onClick = onBack)
            }
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Cover(thumb, RoundedCornerShape(14.dp), 220.dp, Modifier.graphicsLayer { shadowElevation = 30f; shape = RoundedCornerShape(14.dp) })
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.press(enabled = !p?.description.isNullOrBlank()) { showDesc = !showDesc }) {
                        Txt(p?.title ?: album.title, size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                        if (!p?.description.isNullOrBlank()) Icon(YkIcons.down, c.muted, size = 22.dp, modifier = Modifier.rotate(if (showDesc) 180f else 0f))
                    }
                    Txt(p?.subtitle ?: album.subtitle, size = 14.sp, weight = FontWeight.SemiBold, color = c.muted)
                    if (showDesc && p != null) {
                        Txt(p.description, size = 14.sp, weight = FontWeight.SemiBold, color = c.textSoft, maxLines = 30, modifier = Modifier.padding(top = 10.dp).animateContentSize())
                    }
                    Spacer(Modifier.height(16.dp))
                    if (songs.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(58.dp).clip(CircleShape).background(c.accent).press { PlayerConnection.play(songs) }, contentAlignment = Alignment.Center) {
                                Icon(YkIcons.play, c.onAccent, size = 28.dp, contentDescription = "Play")
                            }
                            Box(Modifier.height(58.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black).press { PlayerConnection.play(songs.shuffled()) }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                                Txt("Shuffle", size = 15.sp, weight = FontWeight.ExtraBold)
                            }
                            Box(Modifier.size(58.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black).press {
                                com.ykwim.playback.Downloads.add(songs)
                                android.widget.Toast.makeText(ctx, "Downloading ${songs.size} songs", android.widget.Toast.LENGTH_SHORT).show()
                            }, contentAlignment = Alignment.Center) { Icon(YkIcons.download, c.text, size = 24.dp, contentDescription = "Download all") }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            when {
                page == null -> item { Txt("Loading…", color = c.muted, modifier = Modifier.padding(8.dp)) }
                page!!.isFailure -> item { EmptyNote("Couldn't load this", page!!.exceptionOrNull()?.message ?: "Try again later.") }
                else -> itemsIndexed(songs, key = { i, s -> "$i${s.id}" }) { i, s ->
                    com.ykwim.ui.components.SongRow(s, { PlayerConnection.play(songs, i) }, highlight = s.id == currentId, index = if (album.isAlbum) i + 1 else null, hPad = 4.dp)
                }
            }
        }
    }
}
