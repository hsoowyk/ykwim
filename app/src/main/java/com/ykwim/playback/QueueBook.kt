package com.ykwim.playback

import com.ykwim.data.Song
import kotlinx.serialization.Serializable

/** One saved queue: its songs, where it was, and how it was playing. */
@Serializable
data class QueueSnap(
    val id: String,
    val name: String = "",
    val songs: List<Song> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    /** Player.REPEAT_MODE_OFF / ONE / ALL. */
    val repeat: Int = 0,
    val updated: Long = 0,
)

/**
 * Pure queue logic (no Android): the book of up to [MAX] queues, and the index math the queue
 * sheet and song menu need. Kept apart so it can be unit tested.
 */
object QueueBook {
    const val MAX = 20

    /** Saves [snap] (replacing the same id), most recent first, at most [MAX]; [keep] is never dropped. */
    fun put(list: List<QueueSnap>, snap: QueueSnap, keep: String? = snap.id): List<QueueSnap> {
        if (snap.songs.isEmpty()) return list.filterNot { it.id == snap.id }
        val out = (listOf(snap) + list.filterNot { it.id == snap.id }).toMutableList()
        while (out.size > MAX) {
            val drop = out.indices.reversed().firstOrNull { out[it].id != keep } ?: break
            out.removeAt(drop)
        }
        return out
    }

    fun remove(list: List<QueueSnap>, id: String) = list.filterNot { it.id == id }

    /** A saved queue holding the same songs (in any order), so tapping "Shuffle" on an album twice doesn't fill the book. */
    fun findSame(list: List<QueueSnap>, songs: List<Song>, except: String? = null): QueueSnap? {
        if (songs.isEmpty()) return null
        val ids = songs.map { it.id }.toSet()
        return list.firstOrNull { it.id != except && it.songs.size == songs.size && it.songs.map { s -> s.id }.toSet() == ids }
    }

    fun sameOrder(a: List<Song>, b: List<Song>) = a.size == b.size && a.indices.all { a[it].id == b[it].id }

    /** A short name: the album most songs come from, the one artist, or the first song. */
    fun name(songs: List<Song>, albumOf: (Song) -> String? = { it.album.ifBlank { null } }): String {
        if (songs.isEmpty()) return "Empty queue"
        val albums = songs.mapNotNull(albumOf).groupingBy { it }.eachCount().maxByOrNull { it.value }
        if (albums != null && albums.value * 10 >= songs.size * 6) return albums.key
        val artists = songs.map { it.artist.substringBefore(',').trim() }.distinct()
        if (artists.size == 1 && artists[0].isNotBlank() && songs.size > 1) return artists[0]
        return if (songs.size == 1) songs[0].title else "${songs[0].title} + ${songs.size - 1} more"
    }

    // ── Index math ──────────────────────────────────────────────────────────

    /**
     * The moves (from, to) that turn order 0..n-1 into [target] when applied one by one, as the
     * player's moveMediaItem expects.
     */
    fun planMoves(target: List<Int>): List<Pair<Int, Int>> {
        val work = target.indices.toMutableList()
        val moves = mutableListOf<Pair<Int, Int>>()
        for (p in target.indices) {
            val i = work.indexOf(target[p])
            if (i != p) { moves += i to p; work.add(p, work.removeAt(i)) }
        }
        return moves
    }

    /** "Move to top": the selected songs go right after the current one, keeping their order. */
    fun moveToTop(n: Int, current: Int, selected: Set<Int>): List<Int> {
        val sel = selected.filter { it in 0 until n && it != current }.sorted()
        val rest = (0 until n).filter { it !in sel }
        val at = rest.indexOf(current) + 1
        return rest.take(at) + sel + rest.drop(at)
    }

    /** Where a "Play next" goes so several in a row keep the order they were added in. */
    fun nextSlot(current: Int, lastEnd: Int?, size: Int): Int =
        if (lastEnd != null && lastEnd > current && lastEnd <= size) lastEnd else current + 1

    /**
     * "Play after this album": the slot after the last song of the run of songs around [current]
     * that share its album key. null keys never match.
     */
    fun afterRun(keys: List<String?>, current: Int): Int {
        val k = keys.getOrNull(current) ?: return current + 1
        var end = current
        while (end + 1 < keys.size && keys[end + 1] == k) end++
        return end + 1
    }
}
