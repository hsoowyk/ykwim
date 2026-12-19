package com.ykwim.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Album
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.components.rememberMotion
import com.ykwim.ui.components.pageBackground
import androidx.compose.animation.animateContentSize
import com.ykwim.ui.screens.AlbumScreen
import com.ykwim.ui.screens.HomeScreen
import com.ykwim.ui.screens.LibraryScreen
import com.ykwim.ui.screens.MiniPlayer
import com.ykwim.ui.screens.PlayerScreen
import com.ykwim.ui.screens.QueueSheet
import com.ykwim.ui.screens.SearchScreen
import com.ykwim.ui.screens.SongListKind
import com.ykwim.ui.screens.SongListScreen
import com.ykwim.ui.theme.Yk

/**
 * The three tabs (design v2). Search is no tab any more: the pill at the top of every tab opens it.
 * [saved] is the number kept in settings (older versions stored 0 Home, 1 Library, 2 Search, 3 Explore).
 */
enum class Tab(val label: String, val icon: ImageVector, val saved: Int) {
    Home("Home", YkIcons.home, 0), Explore("Explore", YkIcons.explore, 3), Library("Library", YkIcons.library, 1);
    companion object { fun fromSaved(n: Int) = entries.firstOrNull { it.saved == n } ?: Home }
}

/** A pushed page on top of a tab. Tiny hand-rolled back stack: no navigation library needed. */
sealed interface Page {
    data class AlbumPage(val album: Album) : Page
    data class List(val kind: SongListKind) : Page
    data object Settings : Page
    data object Login : Page
    data object DiscordLogin : Page
    data object Playlists : Page
    data class ArtistP(val artist: com.ykwim.data.Artist) : Page
    data class LocalList(val id: String) : Page
    data object Stats : Page
    data object Logs : Page
    data object Blocked : Page
    data class Smart(val kind: com.ykwim.ui.screens.SmartList) : Page
    data object Plugins : Page
    data object Search : Page
    /** A feature screen from [RouteScreen] (ui/Routes.kt). */
    data class Route(val name: String, val arg: String = "") : Page
}

/** Links shared into the app (YouTube / YouTube Music URLs) waiting to be opened. */
object Links { val pending = kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }

@Composable
fun AppRoot() {
    val setupDone by com.ykwim.data.Prefs.setupDone.state.collectAsState()
    if (!setupDone) { com.ykwim.ui.screens.SetupScreen { }; return }
    val c = Yk.colors
    val ui by PlayerConnection.ui.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.fromSaved(com.ykwim.data.Prefs.startTab.value)) }
    val stack = remember { mutableStateListOf<Page>() }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    // The music clock only ticks while a screen that draws with it is open.
    val motion = rememberMotion(ui.playing, visible = playerOpen || lyricsOpen)
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var soundOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.current?.id) { com.ykwim.lyrics.Lyrics.load(ui.current) }
    val ctx = LocalContext.current

    LaunchedEffect(ui.error) { ui.error?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(ui.current == null) { if (ui.current == null) { playerOpen = false; queueOpen = false; lyricsOpen = false; moreOpen = false; soundOpen = false } }

    // Shared / opened links.
    val link by Links.pending.collectAsState()
    LaunchedEffect(link) {
        val raw = link ?: return@LaunchedEffect
        Links.pending.value = null
        // Listen Together invite (Metrolist / SimpMusic / meofishes / ykwim).
        if (raw.contains("metrolist.cc/listen") || raw.contains("code=") && !raw.contains("youtu")) {
            com.ykwim.playback.Together.join(raw)
            Toast.makeText(ctx, "Asking to join the room…", Toast.LENGTH_SHORT).show()
            if (ui.current != null) { playerOpen = true; moreOpen = true }
            return@LaunchedEffect
        }
        when (val l = com.ykwim.data.Repo.parseLink(raw)) {
            is com.ykwim.data.Repo.Link.Track -> com.ykwim.data.Repo.song(l.id)?.let { PlayerConnection.radio(it); playerOpen = true }
                ?: Toast.makeText(ctx, "Couldn't open that link", Toast.LENGTH_SHORT).show()
            is com.ykwim.data.Repo.Link.List -> { playerOpen = false; stack.add(Page.AlbumPage(Album(l.url, "", "", "", false))) }
            is com.ykwim.data.Repo.Link.Channel -> { playerOpen = false; stack.add(Page.ArtistP(com.ykwim.data.Artist(l.url, "", ""))) }
            null -> when (val o = runCatching { com.ykwim.data.Repo.openLink(raw) }.getOrNull()) {
                is com.ykwim.data.Song -> { PlayerConnection.radio(o); playerOpen = true }
                is Album -> { playerOpen = false; stack.add(Page.AlbumPage(o)) }
                is com.ykwim.data.Artist -> { playerOpen = false; stack.add(Page.ArtistP(o)) }
                else -> Toast.makeText(ctx, "No plugin understands that link", Toast.LENGTH_SHORT).show()
            }
        }
    }
    // Navigation requests from outside the composition (song menu, deep links, plugins).
    LaunchedEffect(Unit) {
        for (cmd in Nav.cmds) when (cmd) {
            is Nav.Cmd.Open -> { playerOpen = false; lyricsOpen = false; queueOpen = false; moreOpen = false; soundOpen = false; com.ykwim.ui.screens.SongMenu.close(); stack.add(cmd.page) }
            Nav.Cmd.Back -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            Nav.Cmd.Player -> if (ui.current != null) playerOpen = true
            Nav.Cmd.Lyrics -> if (ui.current != null) { playerOpen = true; lyricsOpen = true }
        }
    }
    var crashed by remember { mutableStateOf(com.ykwim.util.Log.crashes().isNotEmpty()) }
    val menuSong = com.ykwim.ui.screens.SongMenu.song

    BackHandler(menuSong != null || queueOpen || moreOpen || soundOpen || lyricsOpen || playerOpen || stack.isNotEmpty() || tab != Tab.Home) {
        when {
            menuSong != null -> com.ykwim.ui.screens.SongMenu.close()
            queueOpen -> queueOpen = false
            soundOpen -> soundOpen = false
            moreOpen -> moreOpen = false
            lyricsOpen -> lyricsOpen = false
            playerOpen -> playerOpen = false
            stack.isNotEmpty() -> stack.removeAt(stack.lastIndex)
            else -> tab = Tab.Home
        }
    }

    val bottomPad = if (ui.current != null) 170.dp else 96.dp
    val currentId = ui.current?.id

    Box(Modifier.fillMaxSize().background(c.bg).pageBackground()) {
        val top = stack.lastOrNull()
        AnimatedContent(
            targetState = top ?: tab,
            // Tabs cross-fade; pushed pages use the look's transition.
            transitionSpec = { if (initialState is Tab && targetState is Tab) fadeIn(tween(180)) togetherWith fadeOut(tween(120)) else pageTransition(com.ykwim.plugins.Looks.ani) },
            label = "page",
        ) { target ->
            when (target) {
                Tab.Home -> HomeScreen(bottomPad, currentId, { stack.add(Page.Settings) }, { stack.add(Page.AlbumPage(it)) }, { stack.add(Page.ArtistP(it)) }, onSearch = { stack.add(Page.Search) })
                Tab.Library -> LibraryScreen(bottomPad, { stack.add(Page.List(it)) }, onLogin = { stack.add(Page.Login) }, onPlaylists = { stack.add(Page.Playlists) },
                    onLocal = { stack.add(Page.LocalList(it)) }, onStats = { stack.add(Page.Stats) }, onSmart = { stack.add(Page.Smart(it)) }, onSettings = { stack.add(Page.Settings) })
                Page.Search -> SearchScreen(bottomPad, currentId, { stack.add(Page.AlbumPage(it)) }, { stack.add(Page.ArtistP(it)) }) { stack.removeAt(stack.lastIndex) }
                Tab.Explore -> com.ykwim.ui.screens.ExploreScreen("", RouteCtx(bottomPad, currentId, { tab = Tab.Home }, { stack.add(it) }), root = true, onSearch = { stack.add(Page.Search) })
                is Page.AlbumPage -> AlbumScreen(target.album, bottomPad, currentId) { stack.removeAt(stack.lastIndex) }
                is Page.List -> SongListScreen(target.kind, bottomPad, currentId) { stack.removeAt(stack.lastIndex) }
                is Page.ArtistP -> com.ykwim.ui.screens.ArtistScreen(target.artist, bottomPad, { stack.removeAt(stack.lastIndex) }) { stack.add(Page.AlbumPage(it)) }
                Page.DiscordLogin -> com.ykwim.ui.screens.DiscordLoginScreen { stack.removeAt(stack.lastIndex) }
                Page.Login -> com.ykwim.ui.screens.LoginScreen { stack.removeAt(stack.lastIndex) }
                Page.Playlists -> com.ykwim.ui.screens.PlaylistsScreen(bottomPad, { stack.removeAt(stack.lastIndex) }) { stack.add(Page.AlbumPage(it)) }
                Page.Settings -> com.ykwim.ui.screens.SettingsScreen(bottomPad, onLogin = { stack.add(Page.Login) }, onDiscord = { stack.add(Page.DiscordLogin) },
                    onPlugins = { stack.add(Page.Plugins) }, onLogs = { stack.add(Page.Logs) }, onBlocked = { stack.add(Page.Blocked) }, onStats = { stack.add(Page.Stats) }, onHome = { stack.clear(); tab = Tab.Home }) { stack.removeAt(stack.lastIndex) }
                is Page.LocalList -> com.ykwim.ui.screens.LocalPlaylistScreen(target.id, bottomPad, currentId) { stack.removeAt(stack.lastIndex) }
                Page.Stats -> com.ykwim.ui.screens.StatsScreen(bottomPad) { stack.removeAt(stack.lastIndex) }
                Page.Logs -> com.ykwim.ui.screens.LogsScreen(bottomPad) { stack.removeAt(stack.lastIndex) }
                Page.Plugins -> com.ykwim.ui.screens.PluginsScreen(bottomPad) { stack.removeAt(stack.lastIndex) }
                Page.Blocked -> com.ykwim.ui.screens.BlockedScreen(bottomPad) { stack.removeAt(stack.lastIndex) }
                is Page.Route -> RouteScreen(target.name, target.arg, RouteCtx(bottomPad, currentId, { stack.removeAt(stack.lastIndex) }, { stack.add(it) }))
                is Page.Smart -> com.ykwim.ui.screens.SmartListScreen(target.kind, bottomPad, currentId, { stack.removeAt(stack.lastIndex) }) { id -> stack.removeAt(stack.lastIndex); stack.add(Page.LocalList(id)) }
            }
        }

        // Soft fade so content melts under the floating mini player and nav bar.
        if (top !is Page.Login && top !is Page.DiscordLogin) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottomPad).background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0f), c.bg.copy(alpha = 0.9f)))))

        val immersive = top is Page.Login || top is Page.DiscordLogin
        if (!immersive) Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 4.dp)) {
            AnimatedVisibility(ui.current != null && !playerOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                MiniPlayer(ui, onOpen = { playerOpen = true }, modifier = Modifier.padding(bottom = 8.dp))
            }
            // In Settings the bar turns into the five categories.
            if (top == Page.Settings) SettingsBar() else NavBar(tab) { t -> if (t == tab) stack.clear() else { stack.clear(); tab = t } }
        }

        AnimatedVisibility(
            playerOpen,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it },
            exit = slideOutVertically(tween(260)) { it },
        ) {
            PlayerScreen(ui, motion, onClose = { playerOpen = false }, onOpenMore = { moreOpen = true }, onOpenLyrics = { lyricsOpen = true }, onOpenQueue = { queueOpen = true }, onOpenSound = { soundOpen = true })
        }
        AnimatedVisibility(
            lyricsOpen,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(),
        ) {
            com.ykwim.ui.screens.LyricsScreen(ui, motion) { lyricsOpen = false }
        }
        AnimatedVisibility(moreOpen, enter = fadeIn(tween(160)) + slideInVertically { it / 3 }, exit = fadeOut(tween(160)) + slideOutVertically { it / 3 }) {
            com.ykwim.ui.screens.MoreSheet(ui, onClose = { moreOpen = false }, onQueue = { moreOpen = false; queueOpen = true })
        }
        AnimatedVisibility(soundOpen, enter = fadeIn(tween(160)) + slideInVertically { it / 3 }, exit = fadeOut(tween(160)) + slideOutVertically { it / 3 }) {
            com.ykwim.ui.screens.SoundSheet { soundOpen = false }
        }
        AnimatedVisibility(
            queueOpen,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(),
        ) {
            QueueSheet(ui) { queueOpen = false }
        }
        AnimatedVisibility(menuSong != null, enter = fadeIn(tween(140)) + slideInVertically { it / 3 }, exit = fadeOut(tween(140)) + slideOutVertically { it / 3 }) {
            com.ykwim.ui.screens.SongMenuSheet(onArtist = { a -> playerOpen = false; lyricsOpen = false; queueOpen = false; moreOpen = false; stack.add(Page.ArtistP(a)) })
        }
        // A crash happened last time: say so once, offer the logs.
        if (crashed && !immersive) Row(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(12.dp).fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(c.surfaceHigh).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("ykwim crashed last time. Sorry!", size = 13.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.accent).press { crashed = false; stack.add(Page.Logs) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Txt("See why", size = 12.sp, weight = FontWeight.Black, color = c.onAccent)
            }
            Box(Modifier.size(40.dp).press { crashed = false; com.ykwim.util.Log.dismissCrashes() }, contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.muted, size = 16.dp) }
        }
    }
}

/**
 * Bottom bar (design v2): a dark pill; the open tab is a lighter pill with its icon and name,
 * the others are icons only. Tapping the open tab again goes back to its top.
 */
@Composable
private fun NavBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val c = Yk.colors
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50))
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEach { t ->
            val on = t == selected
            if (on) Row(
                Modifier.height(46.dp).clip(RoundedCornerShape(50)).background(c.text.copy(alpha = 0.18f)).press(scaleTo = 0.94f) { onSelect(t) }
                    .padding(start = 12.dp, end = 18.dp).animateContentSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, c.text, size = 24.dp, contentDescription = t.label)
                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                Txt(t.label, size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
            } else Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(50)).press(scaleTo = 0.88f) { onSelect(t) }, contentAlignment = Alignment.Center) {
                Icon(t.icon, c.text.copy(alpha = 0.8f), size = 24.dp, contentDescription = t.label)
            }
        }
    }
}


/** The bottom bar while Settings is open: one pill per category, the open one with its name. */
@Composable
private fun SettingsBar() {
    val c = Yk.colors
    val sel = com.ykwim.ui.screens.SettingsNav.cat
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50))
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
    ) {
        com.ykwim.ui.screens.SettingsCat.entries.forEachIndexed { i, k ->
            if (i == sel) Row(
                Modifier.height(46.dp).clip(RoundedCornerShape(50)).background(c.text.copy(alpha = 0.18f)).padding(start = 10.dp, end = 14.dp).animateContentSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(k.icon, c.text, size = 22.dp, contentDescription = k.label)
                androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                Txt(k.label, size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
            } else Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(50)).press(scaleTo = 0.88f) { com.ykwim.ui.screens.SettingsNav.cat = i }, contentAlignment = Alignment.Center) {
                Icon(k.icon, c.text.copy(alpha = 0.8f), size = 22.dp, contentDescription = k.label)
            }
        }
    }
}

/** Page change, shaped by `ani` plugins (meofishes' -meo-transition). */
private fun pageTransition(a: com.ykwim.plugins.Looks.Ani): androidx.compose.animation.ContentTransform {
    val speed = a.speed.coerceIn(0.2f, 4f)
    val d = (a.durationMs / speed).toInt().coerceIn(0, 2000)
    val ease = a.easing?.let { androidx.compose.animation.core.CubicBezierEasing(it[0], it[1], it[2], it[3]) } ?: androidx.compose.animation.core.FastOutSlowInEasing
    fun <T> t(ms: Int = d) = tween<T>(ms, easing = ease)
    return when (a.transition) {
        "none" -> androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
        "fade" -> fadeIn(t()) togetherWith fadeOut(t(d / 2))
        "zoom", "scale" -> (fadeIn(t()) + androidx.compose.animation.scaleIn(t(), initialScale = 0.92f)) togetherWith (fadeOut(t(d / 2)) + androidx.compose.animation.scaleOut(t(d / 2), targetScale = 1.04f))
        "slide-left", "slide-horizontal", "push" -> (fadeIn(t()) + androidx.compose.animation.slideInHorizontally(t()) { it / 6 }) togetherWith fadeOut(t(d / 2))
        else -> (fadeIn(t((d * 0.8f).toInt())) + slideInVertically(t()) { it / 24 }) togetherWith fadeOut(t((d * 0.55f).toInt()))
    }
}
