package com.ykwim.playback

import com.ykwim.data.Smart
import kotlin.math.pow
import kotlin.random.Random

/**
 * Shuffle orders (pure, no Android). Every order starts with the current song, then the rest:
 * - Standard: random, or smart shuffle (no artist twice in a row) when that setting is on.
 * - Fewer repeats: songs you heard lately go to the back, so big playlists feel fresh.
 * - Shuffle albums: albums in random order, each played in its own order.
 * - Favor favorites: liked and well-rated songs tend to come up earlier.
 */
object ShuffleModes {
    val MODES = listOf("Standard", "Fewer repeats", "Shuffle albums", "Favor favorites")
    const val STANDARD = 0; const val FEWER_REPEATS = 1; const val ALBUMS = 2; const val FAVORITES = 3
    private const val DAY = 86_400_000L

    class Info(
        val artistOf: (Int) -> String,
        val albumOf: (Int) -> String? = { null },
        /** Epoch ms of the last real listen, 0 = never. */
        val lastPlayed: (Int) -> Long = { 0L },
        /** 1 = normal; favorites and good ratings weigh more. */
        val weight: (Int) -> Float = { 1f },
    )

    fun order(n: Int, current: Int, mode: Int, info: Info, smart: Boolean = true, rnd: Random = Random.Default): IntArray {
        if (n <= 0) return IntArray(0)
        val cur = current.coerceIn(0, n - 1)
        val rest = (0 until n).filter { it != cur }
        val tail: List<Int> = when (mode) {
            FEWER_REPEATS -> fewerRepeats(rest, info, rnd)
            ALBUMS -> albums(n, cur, info, rnd)
            FAVORITES -> favorites(rest, info, rnd)
            else -> if (smart) Smart.shuffle(rest.shuffled(rnd), info.artistOf) else rest.shuffled(rnd)
        }
        return (listOf(cur) + tail).toIntArray()
    }

    /** Oldest-heard first, with up to three days of jitter so it isn't a fixed order. */
    fun fewerRepeats(items: List<Int>, info: Info, rnd: Random): List<Int> =
        items.map { it to info.lastPlayed(it) + (rnd.nextDouble() * 3 * DAY).toLong() }.sortedBy { it.second }.map { it.first }

    /** The current album carries on first; then the other albums, shuffled, each in order. */
    fun albums(n: Int, cur: Int, info: Info, rnd: Random): List<Int> {
        val groups = LinkedHashMap<String, MutableList<Int>>()
        for (i in 0 until n) groups.getOrPut(info.albumOf(i) ?: "#$i") { mutableListOf() } += i
        val curKey = info.albumOf(cur) ?: "#$cur"
        val first = groups.remove(curKey).orEmpty().filter { it > cur } // the rest of this album, in order
        val before = (info.albumOf(cur)?.let { k -> (0 until n).filter { info.albumOf(it) == k && it < cur } }).orEmpty()
        return first + groups.values.shuffled(rnd).flatten() + before
    }

    /** Weighted random order (Efraimidis–Spirakis): heavier songs tend to come first. */
    fun favorites(items: List<Int>, info: Info, rnd: Random): List<Int> =
        items.map { it to rnd.nextDouble().pow(1.0 / info.weight(it).coerceAtLeast(0.05f)) }.sortedByDescending { it.second }.map { it.first }
}
