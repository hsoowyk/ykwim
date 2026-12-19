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
            // Design v2: the artist's photo, big, sinking into the page; the name in lowercase on top.
            Box(Modifier.fillMaxWidth().height(360.dp)) {
                val photo = p?.avatar?.ifBlank { null } ?: p?.banner?.ifBlank { null } ?: artist.thumb
                if (photo.isNotBlank()) AsyncImage(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0.15f), 0.55f to c.bg.copy(alpha = 0.25f), 1f to c.bg)))
                com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(12.dp), onClick = onBack)
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Txt((p?.name ?: artist.name).lowercase(), size = 44.sp, weight = FontWeight.ExtraBold, family = com.ykwim.ui.theme.Display, maxLines = 2)
                    if ((p?.subscribers ?: -1) > 0) Txt(compact(p!!.subscribers) + " subscribers", size = 13.sp, weight = FontWeight.Normal, color = c.textSoft)
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val top = p?.top.orEmpty()
                Box(Modifier.size(54.dp).clip(CircleShape).background(if (top.isEmpty()) androidx.compose.ui.graphics.Color.Black else c.accent).press(enabled = top.isNotEmpty()) { PlayerConnection.play(top) }, contentAlignment = Alignment.Center) {
                    Icon(YkIcons.play, c.onAccent, size = 26.dp, contentDescription = "Play")
                }
                Box(Modifier.height(54.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black).press(enabled = top.isNotEmpty()) { PlayerConnection.play(top.shuffled()) }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Txt("Shuffle", size = 15.sp, weight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.weight(1f))
                if (!p?.description.isNullOrBlank()) Box(Modifier.size(46.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black).press { bio = !bio }, contentAlignment = Alignment.Center) {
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
                    item { SectionTitle("Popular") }
                    itemsIndexed(p.top.take(8)) { i, s ->
                        com.ykwim.ui.components.SongRow(s, { PlayerConnection.play(p.top, i) }, index = i + 1, sub = s.album.ifBlank { null } ?: s.artist)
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
