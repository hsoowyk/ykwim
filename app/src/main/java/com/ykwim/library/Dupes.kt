package com.ykwim.library

import com.ykwim.data.Song

/**
 * "Is this the same song?" across uploads and sources: same title and main artist (without
 * "(Official Video)", "feat. …", " - Topic"…) and, when both are known, about the same length.
 * Live, acoustic, remix and sped-up versions stay different songs.
 */
object Dupes {
    private val bracket = Regex("""\s*[(\[]([^)\]]*)[)\]]""")
    private val noise = Regex("""(?i)\b(official|video|audio|lyrics?|letra|hd|4k|hq|remaster(ed)?|visuali[sz]er|mv|clip|explicit|clean|feat\.?|ft\.?|featuring|prod\.?|from|original)\b""")
    private val keep = Regex("""(?i)\b(live|ao vivo|en vivo|acoustic|ac[uú]stico|remix|mix|edit|sped ?up|slowed|nightcore|instrumental|karaoke|cover|demo|version|versão|unplugged)\b""")
    private val dashTail = Regex("""(?i)\s+-\s+(.*\b(remaster(ed)?|official|video|audio|lyrics?)\b.*)$""")
    private val nonWord = Regex("""[^\p{L}\p{N}]+""")

    /** Normalized title: noise brackets and "- Remastered 2011" tails dropped, version words kept. */
    fun titleKey(title: String): String {
        var t = dashTail.replace(title, "")
        t = bracket.replace(t) { m -> val inside = m.groupValues[1]; if (keep.containsMatchIn(inside) || !noise.containsMatchIn(inside)) " " + inside else "" }
        t = Regex("""(?i)\s+(feat\.?|ft\.?|featuring)\s+.*$""").replace(t, "")
        return nonWord.replace(Values.norm(t), " ").trim()
    }

    /** The first credited artist, normalized. */
    fun artistKey(artist: String): String {
        val first = Values.artists(artist).firstOrNull() ?: artist
        return nonWord.replace(Values.norm(first.removeSuffix(" - Topic").removeSuffix(" VEVO").removeSuffix("VEVO")), " ").trim()
    }

    fun key(title: String, artist: String) = titleKey(title) + "|" + artistKey(artist)
    fun key(s: Song) = key(s.title, s.artist)

    /** Lengths in seconds; 0 = unknown, which never rules a match out. */
    fun closeDurations(a: Long, b: Long): Boolean {
        if (a <= 0 || b <= 0) return true
        return kotlin.math.abs(a - b) <= maxOf(4L, (maxOf(a, b) * 0.05).toLong())
    }

    fun same(a: Song, b: Song): Boolean = a.id == b.id || (key(a) == key(b) && closeDurations(a.durationSec, b.durationSec))

    /** A song found in several places (sources, playlists…). [copies] holds every version with where it came from. */
    data class Merged(val song: Song, val copies: List<Pair<String, Song>>) {
        val sources: List<String> get() = copies.map { it.first }.distinct()
    }

    /**
     * Joins result lists from several sources ("Everywhere"). The order follows each song's best
     * rank in any list; the first source listed wins the shown copy.
     */
    fun merge(lists: List<Pair<String, List<Song>>>): List<Merged> {
        class Acc(val song: Song, val rank: Int, val order: Int) { val copies = ArrayList<Pair<String, Song>>() }
        val groups = ArrayList<Acc>()
        val byKey = HashMap<String, MutableList<Acc>>()
        var order = 0
        // Walk rank by rank so a song's best rank decides where it lands.
        val maxLen = lists.maxOfOrNull { it.second.size } ?: 0
        for (rank in 0 until maxLen) for ((source, songs) in lists) {
            val s = songs.getOrNull(rank) ?: continue
            val k = key(s)
            val hit = byKey[k]?.firstOrNull { same(it.song, s) } ?: groups.firstOrNull { it.song.id == s.id }
            if (hit != null) { if (hit.copies.none { it.second.id == s.id && it.first == source }) hit.copies += source to s; continue }
            val acc = Acc(s, rank, order++).also { it.copies += source to s }
            groups += acc
            byKey.getOrPut(k) { ArrayList() } += acc
        }
        return groups.sortedWith(compareBy({ it.rank }, { it.order })).map { Merged(it.song, it.copies) }
    }

    /** Groups of different songs (different ids) that are the same song. Only groups of 2 or more. */
    fun groups(songs: List<Song>): List<List<Song>> {
        val distinct = songs.distinctBy { it.id }
        val byKey = distinct.groupBy { key(it) }
        val out = ArrayList<List<Song>>()
        for ((_, list) in byKey) {
            if (list.size < 2) continue
            // Split by length: same title and artist but 3:10 vs 6:40 are different cuts.
            val left = list.toMutableList()
            while (left.isNotEmpty()) {
                val first = left.removeAt(0)
                val g = mutableListOf(first)
                left.removeAll { s -> (g.any { closeDurations(it.durationSec, s.durationSec) }).also { if (it) g += s } }
                if (g.size >= 2) out += g
            }
        }
        return out
    }

    /**
     * How well a search result matches a wanted title/artist (CSV import): 0..1.
     * Title words weigh more than the artist; a very different length costs.
     */
    fun similarity(wantTitle: String, wantArtist: String, s: Song, wantSec: Long = 0): Double {
        val t = Fuzzy.score(titleKey(wantTitle), titleKey(s.title)).coerceAtMost(1.0)
        if (t == 0.0) return 0.0
        val a = if (wantArtist.isBlank()) 0.7 else Fuzzy.score(artistKey(wantArtist), Values.norm(s.artist)).coerceAtMost(1.0)
        val d = if (closeDurations(wantSec, s.durationSec)) 1.0 else 0.6
        return (t * 0.65 + a * 0.35) * d
    }
}
