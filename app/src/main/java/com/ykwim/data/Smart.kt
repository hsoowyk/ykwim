package com.ykwim.data

import kotlin.random.Random

/** meofishes' song matching and smart shuffle. */
object Smart {
    private val junk = Regex("""(?i)\s*[(\[](official|video|audio|lyrics?|letra|hd|4k|remaster(ed)?|visuali[sz]er|mv|clip)[^)\]]*[)\]]""")
    private val nonWord = Regex("""[^\p{L}\p{N}]+""")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Identifies a song across uploads: normalized title + first artist. */
    fun key(s: Song): String = cache.getOrPut(s.id) {
        val title = junk.replace(s.title, "")
        var artist = s.artist
        for (sep in listOf(",", "&", " feat", " ft.", " x ", " e ")) {
            val i = artist.lowercase().indexOf(sep)
            if (i > 0) artist = artist.substring(0, i)
        }
        artist = artist.trim().removeSuffix(" - Topic")
        fun n(x: String) = nonWord.replace(x.lowercase(), " ").trim()
        n(title) + "|" + n(artist)
    }

    fun artistKey(s: Song) = key(s).substringAfter('|')

    /**
     * Shuffles so the same artist does not play twice in a row when it can be avoided: each
     * step picks a random artist (weighted by songs left) other than the last, but must take
     * the biggest one when it would otherwise be left with neighbours.
     */
    fun <T> shuffle(items: List<T>, artistOf: (T) -> String): List<T> {
        val groups = LinkedHashMap<String, ArrayDeque<T>>()
        items.shuffled().forEach { groups.getOrPut(artistOf(it)) { ArrayDeque() }.addLast(it) }
        val out = ArrayList<T>(items.size)
        var last: String? = null
        for (i in items.indices) {
            val left = items.size - i
            val biggest = groups.maxBy { it.value.size }.key
            val pick = if (biggest != last && groups[biggest]!!.size * 2 > left) biggest else {
                val total = groups.entries.filter { it.key != last }.sumOf { it.value.size }
                if (total == 0) last!! else {
                    var r = Random.nextInt(total)
                    groups.entries.first { e -> e.key != last && run { r -= e.value.size; r < 0 } }.key
                }
            }
            val g = groups[pick]!!
            out += g.removeFirst()
            if (g.isEmpty()) groups.remove(pick)
            last = pick
        }
        return out
    }

    fun shuffle(songs: List<Song>): List<Song> = shuffle(songs, ::artistKey)

    private val variant = Regex("""(?i)\b(best part|sped ?up|slowed|reverb|nightcore|8d|bass ?boost(ed)?|1 ?hour|10 ?hours?|loop|lyrics?|letra|karaoke|instrumental|cover|tiktok|mashup|reaction|tutorial|but it.s)\b""")

    /**
     * Drops re-uploads and variants of the seed ("creep but it's the best part", "creep sped up",
     * covers), repeats, and anything already-known as the same song.
     */
    fun withoutReuploads(seed: Song, list: List<Song>): List<Song> {
        val seedTitle = key(seed).substringBefore('|')
        val seen = HashSet<String>().apply { add(key(seed)) }
        return list.filter { s ->
            if (s.id == seed.id) return@filter false
            val k = key(s)
            if (!seen.add(k)) return@filter false
            val title = k.substringBefore('|')
            val sameSong = seedTitle.length >= 3 && (title.contains(seedTitle) || seedTitle.contains(title) && title.length >= 3)
            // A different version of the seed, or a junk upload ("1 hour", "sped up"…), is out.
            !(sameSong) && !(variant.containsMatchIn(s.title) && !variant.containsMatchIn(seed.title))
        }
    }
}
