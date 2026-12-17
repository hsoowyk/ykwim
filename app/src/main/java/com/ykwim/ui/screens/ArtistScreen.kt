package com.ykwim.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ykwim.data.Album
import com.ykwim.data.Artist
import com.ykwim.data.ArtistPage
import com.ykwim.data.Repo
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SectionTitle
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk

@Composable
fun ArtistScreen(artist: Artist, bottomPad: Dp, onBack: () -> Unit, onOpenAlbum: (Album) -> Unit) {
    val c = Yk.colors
    val page by produceState<Result<ArtistPage>?>(null, artist.url) { value = runCatching { Repo.artist(artist) } }
    val p = page?.getOrNull()
    var bio by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(300.dp)) {
                val banner = p?.banner?.ifBlank { null } ?: p?.avatar ?: artist.thumb
                if (banner.isNotBlank()) {
                    if (p?.banner.isNullOrBlank()) com.ykwim.ui.components.BlurImage(banner, Modifier.fillMaxWidth().height(220.dp), px = 14)
                    else AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(220.dp))
                }
                Box(Modifier.fillMaxWidth().height(220.dp).background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0.2f), c.bg.copy(alpha = 0.1f), c.bg))))
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(8.dp).size(44.dp).clip(CircleShape).background(c.bg.copy(alpha = 0.5f)).press(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(YkIcons.back, c.text, contentDescription = "Back")
                }
                // The artist picture overlaps the banner.
                Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
                    Cover(p?.avatar ?: artist.thumb, Shapes.artist, 120.dp, Modifier.border(4.dp, c.bg, Shapes.artist))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                        Txt(p?.name ?: artist.name, size = 28.sp, weight = FontWeight.Black, maxLines = 2)
                        if ((p?.subscribers ?: -1) > 0) Txt(compact(p!!.subscribers) + " subscribers", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted)
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val top = p?.top.orEmpty()
                Box(Modifier.size(54.dp).clip(CircleShape).background(if (top.isEmpty()) c.surface else c.accent).press(enabled = top.isNotEmpty()) { PlayerConnection.play(top) }, contentAlignment = Alignment.Center) {
                    Icon(YkIcons.play, c.onAccent, size = 26.dp, contentDescription = "Play")
                }
                Box(Modifier.height(54.dp).clip(CircleShape).background(c.surface).press(enabled = top.isNotEmpty()) { PlayerConnection.play(top.shuffled()) }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Txt("Shuffle", size = 15.sp, weight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.weight(1f))
                if (!p?.description.isNullOrBlank()) Box(Modifier.size(46.dp).clip(CircleShape).background(c.surface).press { bio = !bio }, contentAlignment = Alignment.Center) {
                    Column(Modifier.rotate(if (bio) 180f else 0f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(YkIcons.down, c.text, size = 18.dp, contentDescription = "About")
                        Icon(YkIcons.down, c.text, size = 18.dp, modifier = Modifier.offset(y = (-10).dp))
                    }
                }
            }
        }
        if (bio && p != null) item {
            Txt(p.description, size = 14.sp, weight = FontWeight.SemiBold, color = c.textSoft, maxLines = 40, modifier = Modifier.padding(horizontal = 20.dp).animateContentSize())
        }
        when {
            page == null -> item { Txt("Loading…", color = c.muted, modifier = Modifier.padding(20.dp)) }
            page!!.isFailure -> item { EmptyNote("Couldn't load this artist", page!!.exceptionOrNull()?.message ?: "Try again later.") }
            p != null -> {
                if (p.top.isNotEmpty()) {
                    item { SectionTitle("Trending") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(p.top) { i, s ->
                                Column(Modifier.width(120.dp).press { PlayerConnection.play(p.top, i) }) {
                                    Cover(s.thumb, Shapes.song, 120.dp)
                                    Spacer(Modifier.height(6.dp))
                                    Txt(s.title, size = 13.sp, weight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
                releases("Singles", p.singles, Shapes.album, onOpenAlbum)
                releases("Albums", p.albums, Shapes.album, onOpenAlbum)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.releases(title: String, list: List<Album>, shape: Shape, onOpen: (Album) -> Unit) {
    if (list.isEmpty()) return
    item { SectionTitle(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list) { a ->
                Column(Modifier.width(132.dp).press { onOpen(a) }) {
                    Cover(a.thumb, shape, 132.dp)
                    Spacer(Modifier.height(6.dp))
                    Txt(a.title, size = 13.sp, weight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

private fun compact(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000f).replace(".0M", "M")
    n >= 1_000 -> "%.1fK".format(n / 1_000f).replace(".0K", "K")
    else -> n.toString()
}
