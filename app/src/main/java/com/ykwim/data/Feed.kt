package com.ykwim.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Home feed arranged into ykwim's sections. */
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
                val me = async { if (Account.signedIn) InnerTube.accountName() else null }
                val homeShelves = async { InnerTube.home() }
                val charts = async { runCatching { InnerTube.charts() }.getOrDefault(emptyList()) }
                me.await()?.let { Account.setMe(it) }
                arrange(homeShelves.await(), charts.await())
            }
        }.onSuccess { _home.value = it }
            .onFailure { _home.value = _home.value.copy(loading = false, error = it.message ?: "Couldn't load your feed") }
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
