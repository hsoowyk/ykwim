package com.ykwim.ui.screens

import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll

enum class SongListKind(val title: String) { Favorites("Favorites"), Cached("Cached"), Downloads("Downloads"), Liked("Liked songs") }

@Composable
fun LibraryScreen(bottomPad: Dp, onOpenList: (SongListKind) -> Unit, onLogin: () -> Unit, onPlaylists: () -> Unit, onLocal: (String) -> Unit = {}, onStats: () -> Unit = {}, onSmart: (SmartList) -> Unit = {}, onSettings: () -> Unit = {}) {
    val signed = com.ykwim.data.Account.cookie.collectAsState().value != null
    val c = Yk.colors
    val favorites by LocalStore.favorites.collectAsState()
    val cached = rememberCached()
    val ctx = LocalContext.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val brain by com.ykwim.data.Brain.data.collectAsState()
    val dl by com.ykwim.playback.Downloads.done.collectAsState()
    val history by LocalStore.history.collectAsState()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
    // The library's own search: filters what you already have, as you type.
    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(YkIcons.search, c.text.copy(alpha = 0.7f), size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Txt("Search your library…", size = 13.sp, weight = FontWeight.Medium, color = c.text.copy(alpha = 0.5f))
                androidx.compose.foundation.text.BasicTextField(
                    query, { query = it.take(80) }, singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                    textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = com.ykwim.ui.theme.Body),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) Box(Modifier.size(32.dp).press { query = "" }, contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.muted, size = 16.dp, contentDescription = "Clear") }
        }
        com.ykwim.ui.components.CircleButton(YkIcons.settings, "Settings", onClick = onSettings)
    }
    if (query.isNotBlank()) { LibrarySearch(query, filter, { filter = it }, favorites, dl, history, brain.playlists, bottomPad, onLocal); return@Column }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Pinned: the two lists people open most.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            PinCard(YkIcons.heartFilled, "Favorites", "${favorites.size}", Brush.linearGradient(listOf(Color(0xFFFF7A5C), Color(0xFF7A0B0B))), Modifier.weight(1f)) { onOpenList(SongListKind.Favorites) }
            PinCard(YkIcons.download, "Downloads", "${dl.size}", Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF0D0D0D))), Modifier.weight(1f)) { onOpenList(SongListKind.Downloads) }
        }
        Group("YouTube")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(YkIcons.thumbUp, "Liked songs", if (signed) "From YouTube Music" else "Tap to sign in", true, Modifier.weight(1f)) { if (signed) onOpenList(SongListKind.Liked) else onLogin() }
            Tile(YkIcons.playlist, "Your playlists", if (signed) "From YouTube Music" else "Tap to sign in", true, Modifier.weight(1f)) { if (signed) onPlaylists() else onLogin() }
        }
        Tile(YkIcons.cache, "Cached", "${cached.size} songs ready offline-ish", true, Modifier.fillMaxWidth()) { onOpenList(SongListKind.Cached) }
        Group("ykwim")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val today = remember(brain.log.size) { com.ykwim.data.Brain.receipt(1) }
            Tile(YkIcons.receipt, "Your listening", if (today.minutes > 0) "${today.minutes} min today · ${today.mood}" else "Stats & receipts", true, Modifier.weight(1f)) { onStats() }
            Tile(YkIcons.sparkle, "Most played", "${brain.stats.count { it.value.plays > 0 }} songs heard", true, Modifier.weight(1f)) {
                com.ykwim.data.Brain.mostPlayed(50).takeIf { it.isNotEmpty() }?.let { PlayerConnection.play(it) }
            }
        }
        // Surprise me (meofishes): liked + most played + best rated + forgotten, minus the last two days.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.55f), Color.Black)))
                .press { com.ykwim.data.Brain.surprise().takeIf { it.isNotEmpty() }?.let { PlayerConnection.play(it) } ?: android.widget.Toast.makeText(ctx, "Like or play a few songs first", android.widget.Toast.LENGTH_SHORT).show() }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(YkIcons.sparkle, c.text, size = 26.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt("Surprise me", size = 17.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                Txt("Favorites, top songs, best rated and forgotten gems — nothing you played lately", size = 12.sp, weight = FontWeight.Normal, color = c.textSoft, maxLines = 2)
            }
        }
        Group("Smart lists")
        val tints = listOf(Color(0xFFE55838), Color(0xFF8F6BFF), Color(0xFF5C5C5C), Color(0xFF28A36B), Color(0xFF2F7BD8), Color(0xFFC9731F))
        SmartList.entries.chunked(2).forEachIndexed { r, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { k, item ->
                    Row(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(c.card).press(scaleTo = 0.96f) { onSmart(item) }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(tints[(r * 2 + k) % tints.size]), contentAlignment = Alignment.Center) { Icon(YkIcons.sparkle, Color.White, size = 16.dp) }
                        Spacer(Modifier.width(10.dp))
                        Txt(item.title, size = 13.sp, weight = FontWeight.Bold, maxLines = 2)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Group("Your playlists")
        PlaylistImport(onLocal)
        var naming by remember { mutableStateOf<String?>(null) }
        if (naming == null) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).press { naming = "" }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(YkIcons.plus, c.accent, size = 22.dp)
            Spacer(Modifier.width(12.dp))
            Txt("New playlist", size = 15.sp, weight = FontWeight.Bold)
        } else Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 16.dp)) {
                if (naming!!.isEmpty()) Txt("Name it", size = 15.sp, weight = FontWeight.Bold, color = c.muted)
                androidx.compose.foundation.text.BasicTextField(
                    naming!!, { naming = it.take(60) }, singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                    textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = com.ykwim.ui.theme.Nunito),
                )
            }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.accent).press { val p = com.ykwim.data.Brain.createPlaylist(naming!!); naming = null; onLocal(p.id) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Txt("Create", size = 13.sp, weight = FontWeight.Bold, color = c.onAccent)
            }
        }
        // Playlists as square tiles, three per row.
        brain.playlists.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { p ->
                    Column(Modifier.weight(1f).press(scaleTo = 0.96f) { onLocal(p.id) }) {
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            com.ykwim.ui.components.Cover(p.songs.firstOrNull()?.thumb.orEmpty(), RoundedCornerShape(14.dp), maxWidth)
                        }
                        Txt(p.name, size = 14.sp, weight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        Txt("Playlist · ${p.songs.size} songs", size = 11.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.65f))
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    }
}

/** Wide pinned card at the top of Library (Favorites, Downloads). */
@Composable
private fun PinCard(icon: ImageVector, title: String, count: String, bg: Brush, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(72.dp).clip(RoundedCornerShape(16.dp)).background(bg).press(scaleTo = 0.96f, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Icon(icon, Color.White, size = 22.dp, modifier = Modifier.align(Alignment.TopStart))
        Txt(count, size = 12.sp, weight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.align(Alignment.TopEnd))
        Txt(title, size = 15.sp, weight = FontWeight.Bold, color = Color.White, modifier = Modifier.align(Alignment.BottomStart))
    }
}

/** What matches the library search: songs you keep or played, and your playlists. */
@Composable
private fun LibrarySearch(query: String, filter: Int, onFilter: (Int) -> Unit, favorites: List<Song>, downloads: List<Song>, history: List<Song>, playlists: List<com.ykwim.data.LocalPlaylist>, bottomPad: Dp, onLocal: (String) -> Unit) {
    val q = remember(query) { com.ykwim.library.Values.norm(query) }
    val songs = remember(q, favorites, downloads, history, playlists) {
        (favorites + downloads + playlists.flatMap { it.songs } + history).distinctBy { it.id }
            .filter { com.ykwim.library.Values.norm(it.title + " " + it.artist + " " + it.album).contains(q) }.take(200)
    }
    val lists = remember(q, playlists) { playlists.filter { com.ykwim.library.Values.norm(it.name).contains(q) || it.songs.any { s -> com.ykwim.library.Values.norm(s.title + " " + s.artist).contains(q) } } }
    val currentId = com.ykwim.playback.PlayerConnection.ui.collectAsState().value.current?.id
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
        item { com.ykwim.ui.components.PillTabs(listOf("All", "Songs", "Playlists"), filter, Modifier.padding(bottom = 8.dp), onFilter) }
        if (filter != 1 && lists.isNotEmpty()) items(lists.size) { i ->
            val p = lists[i]
            Row(Modifier.fillMaxWidth().height(60.dp).press(scaleTo = 0.97f) { onLocal(p.id) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                com.ykwim.ui.components.Cover(p.songs.firstOrNull()?.thumb.orEmpty(), RoundedCornerShape(12.dp), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(p.name, size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                    Txt("Playlist · ${p.songs.size} songs", size = 12.sp, weight = FontWeight.Normal, color = Yk.colors.muted)
                }
            }
        }
        if (filter != 2) items(songs.size) { i ->
            com.ykwim.ui.components.SongRow(songs[i], { PlayerConnection.play(songs, i) }, highlight = songs[i].id == currentId)
        }
        if (songs.isEmpty() && lists.isEmpty()) item { EmptyNote("Nothing here", "No song or playlist in your library matches \"$query\".") }
    }
}

@Composable
private fun Group(text: String) {
    // Design v2 section heading: lowercase word and the white bar.
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(text.lowercase(), size = 24.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(7.dp)).background(Yk.colors.text))
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, sub: String, enabled: Boolean, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val c = Yk.colors
    val bg = if (accent) Brush.linearGradient(listOf(c.accent.copy(alpha = 0.5f), Color.Black)) else Brush.linearGradient(listOf(c.card, c.card))
    Row(
        modifier.height(60.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .press(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(c.accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(icon, if (enabled) c.accent else c.muted, size = 18.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 14.sp, weight = FontWeight.Bold, color = if (enabled) c.text else c.muted)
            Txt(sub, size = 11.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.6f))
        }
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
    val liked by produceState<List<Song>?>(null, kind) { if (kind == SongListKind.Liked) value = runCatching { com.ykwim.data.Repo.likedSongs() }.getOrDefault(emptyList()) }
    val songs = when (kind) { SongListKind.Favorites -> favorites; SongListKind.Cached -> cached; SongListKind.Downloads -> downloads; SongListKind.Liked -> liked.orEmpty() }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Header(kind.title, onBack) {
                if (songs.isNotEmpty()) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(c.accent).press { PlayerConnection.play(songs.shuffled()) }, contentAlignment = Alignment.Center) {
                        Icon(YkIcons.shuffle, c.onAccent, size = 22.dp, contentDescription = "Shuffle play")
                    }
                }
            }
        }
        if (songs.isEmpty()) item {
            Column(Modifier.padding(top = 8.dp)) {
                EmptyNote(if (kind == SongListKind.Liked && liked == null) "One sec" else "Empty for now", when (kind) {
                    SongListKind.Favorites -> "Tap ^ then the heart in the player to keep a song here."
                    SongListKind.Cached -> "Songs you play get cached automatically."
                    SongListKind.Downloads -> "Download from the player's ⋮ menu or an album page."
                    SongListKind.Liked -> if (liked == null) "Loading…" else "Nothing liked yet on YouTube Music."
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

@Composable
fun PlaylistsScreen(bottomPad: Dp, onBack: () -> Unit, onOpen: (com.ykwim.data.Album) -> Unit) {
    val c = Yk.colors
    val lists by produceState<Result<List<com.ykwim.data.Album>>?>(null) { value = runCatching { com.ykwim.data.Repo.libraryPlaylists() } }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Header("Your playlists", onBack)
        }
        val r = lists
        when {
            r == null -> item { Txt("Loading…", color = c.muted, modifier = Modifier.padding(8.dp)) }
            r.isFailure -> item { EmptyNote("Couldn't load playlists", r.exceptionOrNull()?.message ?: "") }
            r.getOrThrow().isEmpty() -> item { EmptyNote("No playlists yet", "Make one on YouTube Music and it shows up here.") }
            else -> itemsIndexed(r.getOrThrow()) { _, p ->
                Row(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(12.dp)).press(scaleTo = 0.97f) { onOpen(p) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.ykwim.ui.components.Cover(p.thumb, RoundedCornerShape(12.dp), 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(p.title, size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                        Txt(p.subtitle, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
                    }
                }
            }
        }
    }
}


/** Import: a .mepw / .m3u file or a YouTube playlist link; export everything as .mepw. */
@Composable
private fun PlaylistImport(onLocal: (String) -> Unit) {
    val c = Yk.colors
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var link by remember { mutableStateOf<String?>(null) }
    fun say(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_LONG).show()
    val open = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            busy = "Reading…"
            runCatching { com.ykwim.data.Mepw.import(ctx, uri) { busy = it } }.onSuccess(::say).onFailure { say("Import failed: ${it.message}") }
            busy = null
        }
    }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val text = com.ykwim.data.Mepw.export(com.ykwim.data.Brain.data.value.playlists, LocalStore.favorites.value)
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            }.onSuccess { withContext(Dispatchers.Main) { say("Exported — opens in meofishes too") } }
                .onFailure { withContext(Dispatchers.Main) { say("Export failed: ${it.message}") } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Import file", false) { open.launch(arrayOf("*/*")) }
        Pill("From link", link != null) { link = if (link == null) "" else null }
        Pill("Export all", false) { save.launch("ykwim-playlists.mepw") }
    }
    busy?.let { Txt(it, size = 13.sp, weight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(start = 4.dp)) }
    link?.let { l ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 16.dp)) {
                if (l.isEmpty()) Txt("YouTube / YT Music playlist or album link", size = 14.sp, weight = FontWeight.Bold, color = c.muted)
                androidx.compose.foundation.text.BasicTextField(
                    l, { link = it.trim() }, singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                    textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = com.ykwim.ui.theme.Nunito),
                )
            }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.accent).press {
                scope.launch {
                    busy = "Loading playlist…"
                    runCatching { com.ykwim.data.Mepw.importLink(l) }.onSuccess { link = null; say("Saved ${it.songs.size} songs"); onLocal(it.id) }.onFailure { say(it.message ?: "Couldn't import") }
                    busy = null
                }
            }.padding(horizontal = 14.dp, vertical = 10.dp)) { Txt("Import", size = 13.sp, weight = FontWeight.Bold, color = c.onAccent) }
        }
    }
}
