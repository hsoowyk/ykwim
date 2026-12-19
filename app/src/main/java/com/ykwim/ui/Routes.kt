package com.ykwim.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.channels.Channel

/**
 * Navigation from anywhere (song menu, notifications, deep links, plugins):
 * `Nav.open(Page.Route("explore"))`, `Nav.open(Page.AlbumPage(album))`, `Nav.back()`.
 */
object Nav {
    sealed interface Cmd { data class Open(val page: Page) : Cmd; data object Back : Cmd; data object Player : Cmd; data object Lyrics : Cmd }
    internal val cmds = Channel<Cmd>(Channel.UNLIMITED)
    fun open(page: Page) { cmds.trySend(Cmd.Open(page)) }
    fun open(route: String, arg: String = "") = open(Page.Route(route, arg))
    fun back() { cmds.trySend(Cmd.Back) }
    fun player() { cmds.trySend(Cmd.Player) }
    fun lyrics() { cmds.trySend(Cmd.Lyrics) }
}

/** What a route screen gets: where the bottom bar starts, the playing song's id, and a way back. */
class RouteCtx(val bottomPad: Dp, val currentId: String?, val back: () -> Unit, val push: (Page) -> Unit)

/**
 * Screens added by features, by name. Put the screen in the feature's own file and add ONE line
 * to the `when`. Names are lowercase words ("explore", "podcasts", "queue-history"); [arg] is
 * whatever the screen needs (an id, a JSON string).
 */
@Composable
fun RouteScreen(name: String, arg: String, ctx: RouteCtx) {
    when (name) {
        "explore" -> com.ykwim.ui.screens.ExploreScreen(arg, ctx)
        "queues" -> com.ykwim.ui.screens.QueuesScreen(ctx)
        "bookmarks" -> com.ykwim.ui.screens.BookmarksScreen(ctx)
        "snoozed" -> com.ykwim.ui.screens.SnoozedScreen(ctx)
        "together" -> com.ykwim.ui.screens.TogetherScreen(ctx)
        "sound-path" -> com.ykwim.ui.screens.SoundPathScreen(ctx)
        else -> com.ykwim.ui.components.EmptyNote("Not here yet", "\"$name\" isn't part of this build.")
    }
}
