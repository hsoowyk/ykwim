package com.ykwim.library

import android.content.Context
import com.ykwim.data.Brain
import com.ykwim.data.LocalPlaylist
import com.ykwim.data.LocalStore
import com.ykwim.data.Song
import com.ykwim.playback.Downloads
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

/** A smart list the user built from rules ("New smart list"). */
@Serializable data class SmartRules(val id: String, val name: String, val rules: RuleSet, val created: Long = 0)
/** A deleted playlist, kept 30 days ("Recently deleted"). */
@Serializable data class Deleted(val list: LocalPlaylist, val at: Long)
/** Things we learned about songs that aren't in [Song]: genre, year, language… (from plugins and tags). */
@Serializable data class Extra(
    val genres: List<String> = emptyList(), val year: Int? = null, val language: String? = null,
    val bpm: Double? = null, val key: String? = null, val album: String? = null, val albumArtist: String? = null,
    val composers: List<String> = emptyList(), val moods: List<String> = emptyList(), val tags: List<String> = emptyList(),
)

@Serializable
data class LibraryData(
    val smart: List<SmartRules> = emptyList(),
    val deleted: List<Deleted> = emptyList(),
    /** Playlist folders: folder name → local playlist ids. */
    val folders: Map<String, List<String>> = emptyMap(),
    val extra: Map<String, Extra> = emptyMap(),
    /** When a song first entered the library (liked, added to a playlist, downloaded). */
    val added: Map<String, Long> = emptyMap(),
)

/**
 * The library seen as one list of songs with facts (Brain + favorites + playlists + downloads),
 * for rule-based smart lists, "In my library" search, duplicates and library views.
 */
@OptIn(FlowPreview::class)
object Library {
    private const val DAY = 86_400_000L
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null
    private val _data = MutableStateFlow(LibraryData())
    val data: StateFlow<LibraryData> = _data

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "library.json")
        file = f
        _data.value = runCatching { json.decodeFromString<LibraryData>(f.readText()) }.getOrDefault(LibraryData())
        // Recently deleted keeps 30 days.
        val cutoff = System.currentTimeMillis() - 30 * DAY
        edit { d -> d.copy(deleted = d.deleted.filter { it.at > cutoff }) }
        io.launch {
            _data.drop(1).debounce(1200).collect { d ->
                runCatching {
                    val tmp = File(f.parentFile, "library.tmp")
                    tmp.writeText(json.encodeToString(LibraryData.serializer(), d))
                    tmp.renameTo(f)
                }
            }
        }
    }

    fun edit(f: (LibraryData) -> LibraryData) = _data.update(f)

    /** Every song the library knows: favorites, playlists, downloads and everything played. */
    fun songs(): List<Song> {
        val b = Brain.data.value
        val out = LinkedHashMap<String, Song>()
        LocalStore.favorites.value.forEach { out[it.id] = it }
        b.playlists.forEach { p -> p.songs.forEach { out.putIfAbsent(it.id, it) } }
        Downloads.done.value.forEach { out.putIfAbsent(it.id, it) }
        b.songs.values.forEach { out.putIfAbsent(it.id, it) }
        return out.values.toList()
    }

    fun facts(s: Song): Facts {
        val b = Brain.data.value
        val st = b.stats[s.id]
        val x = _data.value.extra[s.id]
        val src = com.ykwim.plugins.Tracks.parse(s.id)?.first
        return Facts(
            id = s.id, title = s.title, artist = s.artist,
            album = x?.album ?: s.album.ifBlank { com.ykwim.playback.SongRules.albumOf(s.id)?.title },
            albumArtist = x?.albumArtist,
            genres = x?.genres.orEmpty(), composers = x?.composers.orEmpty(), moods = x?.moods.orEmpty(), tags = x?.tags.orEmpty(),
            year = x?.year, plays = st?.plays ?: 0, skips = st?.skips ?: 0, rating = b.ratings[s.id],
            bpm = x?.bpm, key = x?.key, addedAt = _data.value.added[s.id] ?: st?.first?.takeIf { it > 0 },
            lastPlayed = st?.last?.takeIf { it > 0 }, firstPlayed = st?.first?.takeIf { it > 0 },
            source = src ?: "youtube-music", sourceName = src?.let { com.ykwim.plugins.Plugins.find0(it)?.name } ?: "YouTube Music",
            language = x?.language ?: Language.guess(s.title),
            durationSec = s.durationSec.takeIf { it > 0 },
            downloaded = Downloads.isDownloaded(s.id), favorite = LocalStore.isFavorite(s.id),
        )
    }

    fun allFacts(): Pair<List<Facts>, Map<String, Song>> {
        val list = songs()
        return list.map(::facts) to list.associateBy { it.id }
    }

    /** Runs a rule set over the library. */
    fun run(set: RuleSet): List<Song> {
        val (facts, byId) = allFacts()
        return Rules.apply(set, facts, System.currentTimeMillis()).mapNotNull { byId[it.id] }
    }

    /** "In my library" search with typos and operators (`artist:` `year:` `-live`…). */
    fun search(q: String, limit: Int = 50): List<Song> {
        val pq = QueryParser.parse(q)
        if (pq.isEmpty) return emptyList()
        val (facts, byId) = allFacts()
        return LibrarySearch.search(pq, facts, System.currentTimeMillis()).take(limit).mapNotNull { byId[it.id] }
    }

    /** Remote results checked against the query's operators (what can't be checked passes). */
    fun postFilter(q: String, songs: List<Song>): List<Song> {
        val pq = QueryParser.parse(q)
        if (!pq.hasOperators) return songs
        val keep = LibrarySearch.postFilter(pq, songs.map(::facts), System.currentTimeMillis()).map { it.id }.toSet()
        return songs.filter { it.id in keep }
    }

    fun duplicates(): List<List<Song>> = Dupes.groups(songs())

    // ── Smart lists ──
    fun saveSmart(s: SmartRules) = edit { d -> d.copy(smart = listOf(s) + d.smart.filterNot { it.id == s.id }) }
    fun deleteSmart(id: String) = edit { d -> d.copy(smart = d.smart.filterNot { it.id == id }) }

    // ── Recently deleted ──
    fun deletePlaylist(id: String) {
        val p = Brain.data.value.playlists.firstOrNull { it.id == id } ?: return
        edit { d -> d.copy(deleted = listOf(Deleted(p, System.currentTimeMillis())) + d.deleted) }
        Brain.deletePlaylist(id)
    }
    fun restorePlaylist(id: String) {
        val del = _data.value.deleted.firstOrNull { it.list.id == id } ?: return
        Brain.restorePlaylist(del.list)
        edit { d -> d.copy(deleted = d.deleted.filterNot { it.list.id == id }) }
    }

    fun noteAdded(songs: List<Song>) {
        val now = System.currentTimeMillis()
        edit { d -> d.copy(added = d.added + songs.filter { it.id !in d.added }.associate { it.id to now }) }
    }

    fun learn(id: String, x: Extra) = edit { d -> d.copy(extra = d.extra + (id to x)) }
}
