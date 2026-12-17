package com.ykwim.data

import com.ykwim.plugins.Cap
import com.ykwim.plugins.PResult
import com.ykwim.plugins.Plugins
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Something shown in a feed row. */
sealed interface FeedItem {
    data class S(val song: Song) : FeedItem
    data class A(val album: Album) : FeedItem
    data class R(val artist: Artist) : FeedItem
}

data class Shelf(val title: String, val items: List<FeedItem>)

/** Home feed from the plugins' `home`, arranged into ykwim's sections. */
object Feed {
    data class Home(
        val justLikeYou: List<Song> = emptyList(),
        val oneMoreTime: List<FeedItem> = emptyList(),
        val stylish: List<Artist> = emptyList(),
        val refine: List<Shelf> = emptyList(),
        val cultured: List<FeedItem> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val _home = MutableStateFlow(Home())
    val home: StateFlow<Home> = _home

    suspend fun refresh() {
        _home.value = _home.value.copy(loading = true, error = null)
        runCatching {
            coroutineScope {
                launchMe()
                val results = Plugins.providers(Cap.HOME).map { p -> async { Plugins.homeOf(p) } }.awaitAll().filterNotNull()
                val shelves = results.flatMap { r -> (listOf(r) + r.sections).mapNotNull(::shelf) }
                if (shelves.isEmpty() && !Plugins.hasSource()) error("No source plugin yet — Settings → Plugins")
                arrange(shelves.filter { !it.title.contains("chart", true) && !it.title.contains("top ", true) }, shelves.filter { it.title.contains("chart", true) || it.title.contains("top ", true) })
            }
        }.onSuccess { _home.value = it }
            .onFailure { _home.value = _home.value.copy(loading = false, error = it.message ?: "Couldn't load your feed") }
    }

    private suspend fun launchMe() { if (Account.signedIn) runCatching { Account.refreshMe() } }

    private fun shelf(r: PResult): Shelf? {
        val items = r.tracks.map { FeedItem.S(Repo.song(it)) } + r.collections.map { FeedItem.A(Repo.album(it)) } + r.artists.map { FeedItem.R(Repo.artist(it)) }
        return if (items.isEmpty()) null else Shelf(r.title, items)
    }

    private fun arrange(shelves: List<Shelf>, charts: List<Shelf>): Home {
        val used = mutableSetOf<Shelf>()
        fun take(vararg words: String) = shelves.firstOrNull { s -> s !in used && words.any { s.title.contains(it, ignoreCase = true) } }?.also { used += it }

        val quick = take("quick picks", "for you", "recommended") ?: shelves.firstOrNull { it !in used && it.items.count { i -> i is FeedItem.S } >= 4 }?.also { used += it }
        val again = take("listen again", "keep listening", "forgotten favorites")
        val artistsShelves = shelves.filter { it !in used && it.items.count { i -> i is FeedItem.R } * 2 >= it.items.size }
        used += artistsShelves
        val stylish = (artistsShelves.flatMap { it.items } + shelves.flatMap { it.items })
            .filterIsInstance<FeedItem.R>().map { it.artist }.distinctBy { it.url }.take(14)
        return Home(
            justLikeYou = quick?.items?.filterIsInstance<FeedItem.S>()?.map { it.song }.orEmpty().take(20),
            oneMoreTime = again?.items.orEmpty().take(12),
            stylish = stylish,
            refine = shelves.filter { it !in used && it.title.isNotBlank() },
            cultured = charts.flatMap { it.items }.distinctBy {
                when (it) { is FeedItem.S -> it.song.id; is FeedItem.A -> it.album.url; is FeedItem.R -> it.artist.url }
            }.take(24),
        )
    }
}
