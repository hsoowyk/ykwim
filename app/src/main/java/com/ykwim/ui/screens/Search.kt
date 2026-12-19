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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Album
import com.ykwim.data.Repo
import com.ykwim.data.SearchResults
import com.ykwim.data.Song
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SectionTitle
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.SongRow
import com.ykwim.ui.components.BigSongCard
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch

/** Kept across tab switches so coming back to Search shows the last results. */
object SearchState {
    var query by mutableStateOf("")
    var submitted by mutableStateOf("")
    var results by mutableStateOf<SearchResults?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var lyrics by mutableStateOf<List<Pair<com.ykwim.data.LyricSearch.Hit, com.ykwim.data.Song>>?>(null)
    var lyricsError by mutableStateOf<String?>(null)
    var filter by mutableStateOf(0)
    var plugins by mutableStateOf<List<com.ykwim.plugins.PluginSection>>(emptyList())
    var page by mutableStateOf<Repo.Page?>(null)
    var pageKey by mutableStateOf("")
    var more by mutableStateOf(false)
    /** A search to run as soon as the screen opens (mood chips on Home). */
    var pending: String? = null
}

private val FILTERS = listOf(
    "All" to "",
    "Songs" to Repo.F_SONGS,
    "Videos" to Repo.F_VIDEOS,
    "Albums" to Repo.F_ALBUMS,
    "Artists" to Repo.F_ARTISTS,
    "Playlists" to Repo.F_PLAYLISTS,
    "By a lyric line" to LYRICS,
)
private const val LYRICS = "lyrics"

@Composable
fun SearchScreen(bottomPad: Dp, currentId: String?, onOpenAlbum: (Album) -> Unit, onOpenArtist: (com.ykwim.data.Artist) -> Unit, onBack: () -> Unit) {
    val c = Yk.colors
    val s = SearchState
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val searches = com.ykwim.data.Brain.data.collectAsState().value.searches

    fun submit(q: String) {
        val query = q.trim()
        if (query.isEmpty()) return
        // A pasted YouTube / YouTube Music link opens directly.
        if (query.startsWith("http") && (Repo.parseLink(query) != null || query.contains("metrolist.cc/listen"))) { com.ykwim.ui.Links.pending.value = query; s.query = ""; focus.clearFocus(); return }
        s.query = query; s.submitted = query; s.loading = true; s.error = null; suggestions = emptyList()
        com.ykwim.data.Brain.addSearch(query)
        focus.clearFocus()
        s.plugins = emptyList()
        scope.launch { s.plugins = com.ykwim.plugins.Plugins.search(query) }
        scope.launch {
            runCatching { Repo.search(query) }
                .onSuccess { s.results = it }
                .onFailure { s.error = it.message ?: "Something went wrong" }
            s.loading = false
        }
    }

    LaunchedEffect(s.query) {
        if (s.query.isBlank() || s.query == s.submitted) { suggestions = emptyList(); return@LaunchedEffect }
        delay(220)
        suggestions = runCatching { Repo.suggestions(s.query) }.getOrDefault(emptyList()).take(6)
    }
    // Opened from the top pill: straight to typing (or run what Home asked for).
    LaunchedEffect(Unit) { val p = s.pending; s.pending = null; if (p != null) submit(p) else runCatching { requester.requestFocus() } }
    // Category view: full, paged results for one filter.
    LaunchedEffect(s.submitted, s.filter) {
        val key = s.submitted + "|" + s.filter
        if (s.filter == 0 || s.submitted.isBlank() || s.pageKey == key) return@LaunchedEffect
        s.page = null; s.pageKey = key
        if (FILTERS[s.filter].second == LYRICS) {
            // meofishes: Genius' lyric search finds the song, YouTube Music plays it.
            s.lyrics = null; s.lyricsError = null
            runCatching { com.ykwim.data.LyricSearch.toSongs(com.ykwim.data.LyricSearch.search(s.submitted)) }
                .onSuccess { s.lyrics = it }.onFailure { s.lyricsError = it.message ?: "Lyric search failed" }
            return@LaunchedEffect
        }
        s.page = runCatching { Repo.searchOne(s.submitted, FILTERS[s.filter].second) }.getOrNull()
    }
    fun loadMore() {
        val p = s.page ?: return
        val next = p.next ?: return
        if (s.more) return
        s.more = true
        val key = s.pageKey
        scope.launch {
            runCatching { Repo.searchOne(s.submitted, FILTERS[s.filter].second, next) }.onSuccess { n ->
                if (s.pageKey == key) s.page = Repo.Page(p.songs + n.songs, p.albums + n.albums, p.artists + n.artists, n.next)
            }
            s.more = false
        }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = onBack)
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(YkIcons.search, c.text.copy(alpha = 0.7f), size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (s.query.isEmpty()) Txt("Songs, artists, albums, a lyric…", size = 14.sp, weight = FontWeight.Medium, color = c.text.copy(alpha = 0.5f))
                BasicTextField(
                    value = s.query, onValueChange = { s.query = it }, singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Nunito),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit(s.query) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester),
                )
            }
            if (s.query.isNotEmpty()) {
                Box(Modifier.size(36.dp).press { s.query = ""; requester.requestFocus() }, contentAlignment = Alignment.Center) {
                    Icon(YkIcons.close, c.muted, size = 18.dp, contentDescription = "Clear")
                }
            }
        }
        }
        val r = s.results
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                suggestions.isNotEmpty() -> items(suggestions) { q -> TextRow(q, YkIcons.search) { submit(q) } }
                s.query.isEmpty() || (r == null && !s.loading) -> {
                    val history = searches
                    item { ExploreEntry(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                    if (history.isEmpty()) item { EmptyNote("Find your next obsession", "Type anything — a song, a mood, that one lyric stuck in your head (then pick \"By a lyric line\").") }
                    else {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionTitle("Recent", Modifier.weight(1f))
                                Box(Modifier.padding(end = 16.dp).press { com.ykwim.data.Brain.clearSearches() }) { Txt("Clear", size = 13.sp, weight = FontWeight.Bold, color = c.muted) }
                            }
                        }
                        items(history) { q -> TextRow(q, YkIcons.note) { submit(q) } }
                    }
                }
                s.loading -> item { Txt("Looking…", size = 15.sp, color = c.muted, modifier = Modifier.padding(20.dp)) }
                s.error != null -> item { EmptyNote("Hmm, that didn't work", s.error!!) }
                r != null && r.isEmpty -> item { EmptyNote("Nothing found", "Try different words?") }
                r != null -> {
                    item {
                        UnderTabs(FILTERS.map { it.first }, s.filter) { s.filter = it }
                    }
                    if (s.filter == 0) {
                        results(r, currentId, onOpenAlbum, onOpenArtist)
                        // Sections from enabled source plugins (Deezer, Subsonic, radio…).
                        s.plugins.forEach { sec ->
                            if (sec.songs.isNotEmpty()) {
                                item { SectionTitle(sec.title) }
                                itemsIndexed(sec.songs.take(8), key = { i, x -> "p${sec.pluginId}$i" + x.id }) { i, x ->
                                    SongRow(x, { PlayerConnection.play(sec.songs, i) }, highlight = x.id == currentId)
                                }
                            }
                            albumRow(if (sec.songs.isEmpty()) sec.title else "${sec.title} · albums", sec.albums, Shapes.playlist, onOpenAlbum)
                        }
                    }
                    else if (FILTERS[s.filter].second == LYRICS) {
                        val l = s.lyrics
                        when {
                            s.lyricsError != null -> item { EmptyNote("Lyric search didn't answer", s.lyricsError!!) }
                            l == null -> item { Txt("Reading lyrics…", size = 15.sp, color = c.muted, modifier = Modifier.padding(20.dp)) }
                            l.isEmpty() -> item { EmptyNote("No song has that line", "Try a few more words, as you remember them.") }
                            else -> itemsIndexed(l, key = { i, x -> "ly$i" + x.second.id }) { i, (hit, song) ->
                                Column {
                                    SongRow(song, { PlayerConnection.play(l.map { it.second }, i) }, highlight = song.id == currentId)
                                    if (hit.snippet.isNotBlank()) Txt("“" + hit.snippet.replace('\n', ' ').take(120) + "”", size = 13.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = Color(0xFFFFCBBD), maxLines = 2, modifier = Modifier.padding(start = 76.dp, end = 20.dp, bottom = 6.dp))
                                }
                            }
                        }
                    }
                    else {
                        val p = s.page
                        if (p == null) item { Txt("Looking…", size = 15.sp, color = c.muted, modifier = Modifier.padding(20.dp)) }
                        else {
                            if (p.songs.isEmpty() && p.albums.isEmpty() && p.artists.isEmpty()) item { EmptyNote("Nothing here", "Try another filter.") }
                            itemsIndexed(p.songs, key = { i, x -> "fs$i" + x.id }) { i, x ->
                                SongRow(x, { PlayerConnection.play(p.songs, i) }, highlight = x.id == currentId)
                            }
                            itemsIndexed(p.artists, key = { i, a -> "fa$i" + a.url }) { _, a ->
                                Row(Modifier.fillMaxWidth().height(64.dp).press(scaleTo = 0.97f) { onOpenArtist(a) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Cover(a.thumb, CircleShape, 48.dp); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) { Txt(a.name, size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal); Txt("Artist", size = 12.sp, weight = FontWeight.Normal, color = c.muted) }
                                }
                            }
                            itemsIndexed(p.albums, key = { i, a -> "fl$i" + a.url }) { _, a ->
                                Row(Modifier.fillMaxWidth().height(68.dp).press(scaleTo = 0.97f) { onOpenAlbum(a) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Cover(a.thumb, RoundedCornerShape(12.dp), 52.dp); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) { Txt(a.title, size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal); Txt(a.subtitle, size = 12.sp, weight = FontWeight.Normal, color = c.muted) }
                                }
                            }
                            if (p.next != null) item {
                                LaunchedEffect(p) { loadMore() } // reaching the end loads the next page
                                Txt(if (s.more) "Loading more…" else "", size = 13.sp, color = c.muted, modifier = Modifier.padding(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.results(r: SearchResults, currentId: String?, onOpenAlbum: (Album) -> Unit, onArtist: (com.ykwim.data.Artist) -> Unit) {
    val top = r.songs.firstOrNull()
    if (top != null) {
        item { SectionTitle("Top result") }
        item { BigSongCard(top, { PlayerConnection.play(r.songs, 0) }, Modifier.padding(horizontal = 20.dp), highlight = top.id == currentId) }
    }
    if (r.artists.isNotEmpty()) {
        item { SectionTitle("Artists") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(r.artists) { a ->
                    Column(Modifier.width(96.dp).press { onArtist(a) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(a.thumb, CircleShape, 96.dp)
                        Spacer(Modifier.height(6.dp))
                        Txt(a.name, size = 14.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                    }
                }
            }
        }
    }
    if (r.songs.size > 1) {
        item { SectionTitle("Songs") }
        itemsIndexed(r.songs.drop(1).take(8), key = { _, s -> "s" + s.id }) { i, s ->
            SongRow(s, { PlayerConnection.play(r.songs, i + 1) }, highlight = s.id == currentId)
        }
    }
    albumRow("Albums", r.albums, Shapes.album, onOpenAlbum)
    albumRow("Playlists", r.playlists, Shapes.playlist, onOpenAlbum)
    if (r.videos.isNotEmpty()) {
        item { SectionTitle("Videos") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(r.videos) { v -> VideoCard(v) { PlayerConnection.play(listOf(v)) } }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumRow(title: String, list: List<Album>, shape: androidx.compose.ui.graphics.Shape, onOpen: (Album) -> Unit) {
    if (list.isEmpty()) return
    item { SectionTitle(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list) { a ->
                val c = Yk.colors
                Column(Modifier.width(132.dp).press { onOpen(a) }) {
                    Cover(a.thumb, RoundedCornerShape(14.dp), 132.dp)
                    Spacer(Modifier.height(6.dp))
                    Txt(a.title, size = 14.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                    Txt(a.subtitle, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
                }
            }
        }
    }
}

@Composable
private fun VideoCard(v: Song, onClick: () -> Unit) {
    val c = Yk.colors
    Column(Modifier.width(200.dp).press(onClick = onClick)) {
        Box(Modifier.width(200.dp).height(112.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
            if (v.thumb.isNotBlank()) coil3.compose.AsyncImage(v.thumb, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(6.dp))
        Txt(v.title, size = 14.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
        Txt(v.artist, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
    }
}

@Composable
private fun TextRow(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val c = Yk.colors
    Row(Modifier.fillMaxWidth().press(scaleTo = 0.97f, onClick = onClick).padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, c.muted, size = 18.dp)
        Spacer(Modifier.width(14.dp))
        Txt(text, size = 16.sp, weight = FontWeight.Bold, color = c.textSoft)
    }
}

/** Text tabs with a short brand underline under the chosen one. */
@Composable
private fun UnderTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Yk.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        items(labels.size) { i ->
            val on = i == selected
            Column(Modifier.press { onSelect(i) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(labels[i], size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = if (on) c.text else c.muted)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(18.dp).height(3.dp).clip(CircleShape).background(if (on) com.ykwim.ui.theme.Brand else Color.Transparent))
            }
        }
    }
}
