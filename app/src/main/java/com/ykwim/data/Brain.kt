package com.ykwim.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

@Serializable data class Stat(val plays: Int = 0, val skips: Int = 0, val ms: Long = 0, val first: Long = 0, val last: Long = 0)
@Serializable data class PlayEvent(val id: String, val at: Long, val ms: Long, val skipped: Boolean = false)
@Serializable data class SongMemory(
    val speed: Float? = null, val pitch: Float? = null, val startMs: Long = 0,
    /** "Always end here": move on at this point (0 = off). */
    val endMs: Long = 0,
    /** "Skip intro": start where the singing starts (synced lyrics or SponsorBlock). */
    val skipIntro: Boolean = false,
)
@Serializable data class LocalPlaylist(val id: String, val name: String, val songs: List<Song> = emptyList(), val created: Long = 0)
@Serializable data class SavedQueue(val songs: List<Song>, val index: Int, val positionMs: Long)

@Serializable
data class BrainData(
    val stats: Map<String, Stat> = emptyMap(),
    val songs: Map<String, Song> = emptyMap(),
    val log: List<PlayEvent> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
    val memory: Map<String, SongMemory> = emptyMap(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val queue: SavedQueue? = null,
    /** 1–5 stars by song id. */
    val ratings: Map<String, Int> = emptyMap(),
    val searches: List<String> = emptyList(),
)

/** A day/week summary, shareable as a "receipt". */
data class Receipt(
    val label: String, val minutes: Long, val plays: Int, val skips: Int,
    val topSongs: List<Pair<Song, Int>>, val topArtists: List<Pair<String, Int>>, val newSongs: Int, val mood: String,
)

/**
 * ykwim's on-device listening brain. Everything stays on the phone.
 * It powers skip-aware radio, "why this song?" chips, the mood dial, the time capsule,
 * per-song memory, local playlists, the saved queue and listening receipts.
 * One JSON file, written on a background thread a moment after the last change.
 */
@OptIn(FlowPreview::class)
object Brain {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var file: File
    private val _data = MutableStateFlow(BrainData())
    val data: StateFlow<BrainData> = _data

    /** Why a song was added to the queue by radio (in memory only). */
    val why = ConcurrentHashMap<String, String>()

    fun init(context: Context) {
        file = File(context.filesDir, "brain.json")
        _data.value = runCatching { json.decodeFromString<BrainData>(file.readText()) }.getOrDefault(BrainData())
        io.launch {
            _data.drop(1).debounce(1500).collect { d ->
                runCatching {
                    val tmp = File(file.parentFile, "brain.tmp")
                    tmp.writeText(json.encodeToString(BrainData.serializer(), d))
                    tmp.renameTo(file)
                }.onFailure { com.ykwim.util.Log.w("brain", "save failed", it) }
            }
        }
    }

    private fun edit(f: (BrainData) -> BrainData) = _data.update(f)
    private fun key(artist: String) = artist.lowercase().trim()

    // ── Listening ────────────────────────────────────────────────────────────

    /** Called when a song stops being the current one. */
    fun record(song: Song, listenedMs: Long, durationMs: Long, userSkipped: Boolean) {
        if (listenedMs < 3000 && !userSkipped) return
        val skipped = userSkipped && listenedMs < minOf(30_000L, (durationMs * 0.5).toLong().coerceAtLeast(10_000L))
        val now = System.currentTimeMillis()
        edit { d ->
            val s = d.stats[song.id] ?: Stat(first = now)
            val ns = if (skipped) s.copy(skips = s.skips + 1, last = now, ms = s.ms + listenedMs)
            else s.copy(plays = s.plays + 1, last = now, ms = s.ms + listenedMs, first = if (s.first == 0L) now else s.first)
            d.copy(
                stats = d.stats + (song.id to ns),
                songs = d.songs + (song.id to song),
                log = (d.log + PlayEvent(song.id, now, listenedMs, skipped)).takeLast(6000),
            )
        }
        com.ykwim.util.Log.d("brain", (if (skipped) "skip " else "play ") + "${song.title} · ${listenedMs / 1000}s")
    }

    fun stat(id: String): Stat? = _data.value.stats[id]

    /** Adds another app's history (Metrolist import): counts add up, nothing is replaced. */
    fun merge(other: BrainData) = edit { d ->
        val stats = d.stats.toMutableMap()
        other.stats.forEach { (id, s) ->
            val o = stats[id]
            stats[id] = if (o == null) s else Stat(o.plays + s.plays, o.skips + s.skips, o.ms + s.ms,
                listOf(o.first, s.first).filter { it > 0 }.minOrNull() ?: 0, maxOf(o.last, s.last))
        }
        d.copy(
            stats = stats,
            songs = other.songs + d.songs,
            log = (d.log + other.log).distinctBy { it.id to it.at }.sortedBy { it.at }.takeLast(6000),
            playlists = d.playlists + other.playlists.filter { p -> d.playlists.none { it.name == p.name && it.songs.size == p.songs.size } },
            searches = (d.searches + other.searches).distinct().take(20),
        )
    }

    // ── Hide / block ─────────────────────────────────────────────────────────

    fun isHidden(id: String) = id in _data.value.hidden
    fun isBlocked(artist: String) = key(artist) in _data.value.blocked
    fun hide(song: Song, on: Boolean = true) = edit { it.copy(hidden = if (on) it.hidden + song.id else it.hidden - song.id, songs = it.songs + (song.id to song)) }
    fun block(artist: String, on: Boolean = true) = edit { it.copy(blocked = if (on) it.blocked + key(artist) else it.blocked - key(artist)) }

    /** Songs the user never wants to hear from radio, shuffle or mixes. */
    private var hiddenKeyCache: Pair<Set<String>, Set<String>>? = null
    private fun hiddenKeys(d: BrainData): Set<String> {
        hiddenKeyCache?.takeIf { it.first === d.hidden }?.let { return it.second }
        val keys = d.hidden.mapNotNull { d.songs[it]?.let(Smart::key) }.toSet()
        hiddenKeyCache = d.hidden to keys
        return keys
    }

    /** Extra radio/mix rules from playback features (snoozed songs, content filters). */
    @Volatile var extraRule: (Song) -> Boolean = { true }
    /** False for songs played for someone else ("Don't count for my taste"). */
    @Volatile var countsForTaste: (String) -> Boolean = { true }

    fun allowed(s: Song): Boolean {
        if (!extraRule(s)) return false
        val d = _data.value
        if (s.id in d.hidden) return false
        // The same song uploaded elsewhere is hidden too.
        if (d.hidden.isNotEmpty() && Smart.key(s) in hiddenKeys(d)) return false
        if (d.blocked.isNotEmpty() && s.artist.split(',', '&', '·').any { key(it) in d.blocked }) return false
        val st = d.stats[s.id] ?: return true
        // Skip-aware: skipped at least twice and more often than finished → leave it out.
        return !(st.skips >= 2 && st.skips > st.plays)
    }

    // ── Mood dial + radio ────────────────────────────────────────────────────

    /**
     * Orders radio candidates by the mood dial (0 = comfort, 1 = adventure) and remembers
     * a short human reason for each pick.
     */
    fun pickForRadio(seed: Song?, candidates: List<Song>, take: Int): List<Song> {
        val d = _data.value
        val mood = Prefs.mood.value.coerceIn(0f, 1f)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val favs = LocalStore.favorites.value.map { it.id }.toSet()
        val likedArtists = (LocalStore.favorites.value.map { key(it.artist) } + topArtists(30).map { key(it.first) }).toSet()
        val scored = candidates.filter(::allowed).map { s ->
            val st = d.stats[s.id]
            val familiar = when {
                s.id in favs -> 1f
                st == null -> 0f
                else -> (st.plays / 8f).coerceAtMost(1f)
            }
            val score = familiar * (1 - mood) + (1 - familiar) * mood + Random.nextFloat() * 0.25f
            val reason = when {
                s.id in favs -> "In your favorites"
                st == null && key(s.artist) in likedArtists -> "New from an artist you like"
                st == null -> "You've never heard this"
                playedAtHour(s.id, hour) -> "You play this around now"
                st.plays >= 5 -> "On repeat lately (${st.plays}×)"
                seed != null && s.artist.equals(seed.artist, true) -> "More ${seed.artist}"
                seed != null -> "Similar to ${seed.title}"
                else -> "Picked for you"
            }
            Triple(s, score, reason)
        }.sortedByDescending { it.second }.take(take)
        scored.forEach { (s, _, r) -> why[s.id] = r }
        return scored.map { it.first }
    }

    private fun playedAtHour(id: String, hour: Int): Boolean {
        val cal = Calendar.getInstance()
        return _data.value.log.asReversed().asSequence().take(1500).filter { it.id == id && !it.skipped }.count {
            cal.timeInMillis = it.at; kotlin.math.abs(cal.get(Calendar.HOUR_OF_DAY) - hour) <= 1
        } >= 3
    }

    fun moodLabel(m: Float = Prefs.mood.value) = when {
        m < 0.2f -> "Comfort"
        m < 0.4f -> "Cozy"
        m < 0.6f -> "Balanced"
        m < 0.8f -> "Curious"
        else -> "Adventure"
    }

    // ── Home shelves ─────────────────────────────────────────────────────────

    /** Songs played around this week in an earlier year (or month, if the history is young). */
    fun timeCapsule(): Pair<String, List<Song>> {
        val d = _data.value
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        fun window(back: Long) = d.log.filter { !it.skipped && it.at in (now - back - 4 * day)..(now - back + 3 * day) }
            .groupingBy { it.id }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { d.songs[it.key] }.filter(::allowed)
        for ((back, label) in listOf(365 * day to "This week, a year ago", 180 * day to "Half a year ago", 30 * day to "A month ago")) {
            val w = window(back)
            if (w.size >= 3) return label to w.take(15)
        }
        return "" to emptyList()
    }

    fun mostPlayed(n: Int = 20): List<Song> = _data.value.let { d ->
        d.stats.entries.filter { it.value.plays > 0 && countsForTaste(it.key) }.sortedByDescending { it.value.plays }.mapNotNull { d.songs[it.key] }.filter(::allowed).take(n)
    }

    /** Liked or played a lot before, but not touched in a month. */
    fun forgotten(n: Int = 12): List<Song> {
        val d = _data.value
        val cutoff = System.currentTimeMillis() - 30 * 86_400_000L
        return d.stats.entries.filter { it.value.plays >= 3 && it.value.last < cutoff && countsForTaste(it.key) }
            .sortedByDescending { it.value.plays }.mapNotNull { d.songs[it.key] }.filter(::allowed).take(n)
    }

    fun topArtists(n: Int): List<Pair<String, Int>> {
        val d = _data.value
        return d.stats.entries.filter { countsForTaste(it.key) }.mapNotNull { e -> d.songs[e.key]?.let { it.artist to e.value.plays } }
            .filter { it.first.isNotBlank() }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
    }

    // ── Receipts ─────────────────────────────────────────────────────────────

    fun receipt(days: Int): Receipt {
        val d = _data.value
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val start = cal.timeInMillis - (days - 1) * 86_400_000L
        val events = if (days <= 0) d.log else d.log.filter { it.at >= start }
        val played = events.filter { !it.skipped }
        val counts = played.groupingBy { it.id }.eachCount()
        val top = counts.entries.sortedByDescending { it.value }.mapNotNull { e -> d.songs[e.key]?.let { it to e.value } }.take(5)
        val artists = played.mapNotNull { d.songs[it.id]?.artist }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(3).map { it.key to it.value }
        val fresh = counts.keys.count { (d.stats[it]?.first ?: 0) >= start }
        val skipRate = if (events.isEmpty()) 0f else events.count { it.skipped } / events.size.toFloat()
        val novelty = if (counts.isEmpty()) 0f else fresh / counts.size.toFloat()
        val mood = when {
            events.isEmpty() -> "Quiet"
            skipRate > 0.45f -> "Restless"
            novelty > 0.5f -> "Exploring"
            top.firstOrNull()?.second ?: 0 >= 5 -> "Obsessed"
            else -> "In the groove"
        }
        return Receipt(
            label = when (days) { 1 -> "Today"; 7 -> "This week"; 30 -> "This month"; else -> "All time" },
            minutes = events.sumOf { it.ms } / 60000, plays = played.size, skips = events.size - played.size,
            topSongs = top, topArtists = artists, newSongs = fresh, mood = mood,
        )
    }

    // ── Per-song memory ──────────────────────────────────────────────────────

    fun memory(id: String): SongMemory? = _data.value.memory[id]
    fun remember(id: String, m: SongMemory?) = edit { if (m == null) it.copy(memory = it.memory - id) else it.copy(memory = it.memory + (id to m)) }

    // ── Local playlists ──────────────────────────────────────────────────────

    fun createPlaylist(name: String, first: List<Song> = emptyList()): LocalPlaylist {
        val p = LocalPlaylist("lp" + System.currentTimeMillis().toString(36), name.ifBlank { "New playlist" }, first, System.currentTimeMillis())
        edit { it.copy(playlists = listOf(p) + it.playlists) }
        return p
    }
    fun addToPlaylist(id: String, songs: List<Song>) = editPlaylist(id) { p -> p.copy(songs = p.songs + songs.filter { s -> p.songs.none { it.id == s.id } }) }
    fun removeFromPlaylist(id: String, songId: String) = editPlaylist(id) { p -> p.copy(songs = p.songs.filterNot { it.id == songId }) }
    fun movePlaylistSong(id: String, from: Int, to: Int) = editPlaylist(id) { p ->
        val l = p.songs.toMutableList(); if (from in l.indices && to in l.indices) l.add(to, l.removeAt(from)); p.copy(songs = l)
    }
    fun renamePlaylist(id: String, name: String) = editPlaylist(id) { it.copy(name = name) }
    fun deletePlaylist(id: String) = edit { d -> d.copy(playlists = d.playlists.filterNot { it.id == id }) }
    fun restorePlaylist(p: LocalPlaylist) = edit { d -> if (d.playlists.any { it.id == p.id }) d else d.copy(playlists = d.playlists + p) }
    /** Replaces the saved order ("Shuffle order", "Sort by"). */
    fun reorderPlaylist(id: String, songs: List<Song>) = editPlaylist(id) { it.copy(songs = songs) }
    private fun editPlaylist(id: String, f: (LocalPlaylist) -> LocalPlaylist) {
        edit { d -> d.copy(playlists = d.playlists.map { if (it.id == id) f(it) else it }) }
        _data.value.playlists.firstOrNull { it.id == id }?.let { com.ykwim.plugins.Plugins.emit("playlist.change", mapOf("id" to it.id, "name" to it.name, "size" to it.songs.size)) }
    }

    /** Removes repeated songs (same id, or the same song from another upload); returns how many. */
    fun dedupePlaylist(id: String): Int {
        var n = 0
        editPlaylist(id) { p ->
            val seen = HashSet<String>()
            val keep = p.songs.filter { s -> seen.add(s.id) and seen.add(Smart.key(s)) }
            n = p.songs.size - keep.size
            p.copy(songs = keep)
        }
        return n
    }

    /** A new playlist with the songs of several, without repeats. */
    fun mergePlaylists(name: String, ids: List<String>): LocalPlaylist {
        val seen = HashSet<String>()
        val all = ids.mapNotNull { id -> _data.value.playlists.firstOrNull { it.id == id } }
            .flatMap { it.songs }.filter { s -> seen.add(s.id) and seen.add(Smart.key(s)) }
        return createPlaylist(name, all)
    }

    // ── Ratings & smart lists (meofishes) ────────────────────────────────────

    fun rating(id: String): Int = _data.value.ratings[id] ?: 0
    fun rate(song: Song, stars: Int) {
        edit { d -> d.copy(ratings = if (stars <= 0) d.ratings - song.id else d.ratings + (song.id to stars.coerceAtMost(5)), songs = d.songs + (song.id to song)) }
        com.ykwim.plugins.Plugins.emit("track.rate", mapOf("track" to song, "stars" to stars))
    }

    fun bestRated(): List<Song> = _data.value.let { d ->
        d.ratings.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { d.stats[it.key]?.plays ?: 0 })
            .mapNotNull { d.songs[it.key] }
    }

    fun oftenSkipped(): List<Song> = _data.value.let { d ->
        d.stats.entries.filter { it.value.skips >= 2 && it.value.skips > it.value.plays }
            .sortedByDescending { it.value.skips }.mapNotNull { d.songs[it.key] }
    }

    fun hiddenSongs(): List<Song> = _data.value.let { d -> d.hidden.mapNotNull { d.songs[it] } }

    /**
     * Surprise me: liked, most played, best rated and forgotten songs, without what you played
     * in the last two days, shuffled so the same artist doesn't play twice in a row.
     */
    fun surprise(n: Int = 40): List<Song> {
        val d = _data.value
        val recent = System.currentTimeMillis() - 2 * 86_400_000L
        val played = d.log.filter { it.at > recent }.map { it.id }.toSet()
        val pool = (LocalStore.favorites.value.shuffled().take(25) + mostPlayed(25) + bestRated().take(25) + forgotten(20))
            .distinctBy { it.id }.filter { it.id !in played && allowed(it) }
        return Smart.shuffle(pool).take(n)
    }

    // ── Recent searches ──────────────────────────────────────────────────────

    fun addSearch(q: String) {
        val t = q.trim().takeIf { it.isNotEmpty() } ?: return
        edit { d -> d.copy(searches = (listOf(t) + d.searches.filterNot { it.equals(t, true) }).take(20)) }
    }
    fun clearSearches() = edit { it.copy(searches = emptyList()) }

    // ── Saved queue ──────────────────────────────────────────────────────────

    fun saveQueue(q: SavedQueue?) { if (_data.value.queue != q) edit { it.copy(queue = q) } }

    // ── Backup ───────────────────────────────────────────────────────────────

    fun export(): String = json.encodeToString(BrainData.serializer(), _data.value)
    fun import(text: String) { runCatching { json.decodeFromString<BrainData>(text) }.getOrNull()?.let { _data.value = it } }
}
