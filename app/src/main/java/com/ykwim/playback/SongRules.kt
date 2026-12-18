package com.ykwim.playback

import com.ykwim.data.AlbumPage
import com.ykwim.data.Brain
import com.ykwim.data.Smart
import com.ykwim.data.Song

/**
 * Per-song choices from the song menu that live outside the brain: "Snooze for 30 days",
 * "Don't count for my taste", bookmarks, and which album a song belongs to.
 */
object SongRules {
    private const val DAY = 86_400_000L

    /** Hooks the rules into the brain's radio/mix filter and taste. Called once at start. */
    fun install() {
        val now = System.currentTimeMillis()
        PlaybackStore.edit { d -> d.copy(snoozed = d.snoozed.filterValues { it.until > now }) }
        Brain.extraRule = { s -> !isSnoozed(s.id) }
        Brain.countsForTaste = { id -> id !in PlaybackStore.value.notTaste }
    }

    // ── Snooze ──
    fun isSnoozed(id: String) = (PlaybackStore.value.snoozed[id]?.until ?: 0) > System.currentTimeMillis()
    fun snooze(song: Song, days: Int = 30) = PlaybackStore.edit { it.copy(snoozed = it.snoozed + (song.id to Snooze(song, System.currentTimeMillis() + days * DAY))) }
    fun unsnooze(id: String) = PlaybackStore.edit { it.copy(snoozed = it.snoozed - id) }
    fun snoozedDays(id: String): Int = PlaybackStore.value.snoozed[id]?.let { ((it.until - System.currentTimeMillis()) / DAY).toInt() + 1 } ?: 0

    // ── Taste ──
    fun countsForTaste(id: String) = id !in PlaybackStore.value.notTaste
    fun setCounts(song: Song, counts: Boolean) = PlaybackStore.edit {
        it.copy(notTaste = if (counts) it.notTaste - song.id else it.notTaste + (song.id to song))
    }

    // ── Bookmarks ──
    fun bookmark(song: Song, positionMs: Long, note: String = ""): Bookmark {
        val b = Bookmark("b" + System.currentTimeMillis().toString(36), song, positionMs, System.currentTimeMillis(), note)
        PlaybackStore.edit { it.copy(bookmarks = listOf(b) + it.bookmarks) }
        return b
    }
    fun removeBookmark(id: String) = PlaybackStore.edit { d -> d.copy(bookmarks = d.bookmarks.filterNot { it.id == id }) }
    fun bookmarksOf(id: String) = PlaybackStore.value.bookmarks.filter { it.song.id == id }

    // ── Albums ──

    /** Remembers the songs of an album page (not playlists) so the song menu can find "this album". */
    fun learnAlbum(url: String, page: AlbumPage) {
        val isAlbum = url.contains("OLAK5uy") || url.contains("MPRE") ||
            com.ykwim.plugins.Plugins.collection(url)?.kind == "album"
        if (!isAlbum || page.songs.isEmpty()) return
        val ref = AlbumRef(url, page.title, page.thumb)
        PlaybackStore.edit { d ->
            val merged = d.albums + page.songs.associate { it.id to ref }
            d.copy(albums = if (merged.size > 4000) merged.entries.toList().takeLast(3000).associate { it.key to it.value } else merged)
        }
    }

    fun albumOf(id: String): AlbumRef? = PlaybackStore.value.albums[id]

    /** Songs share this key when they come from the same album; null when we can't tell. */
    fun albumKey(s: Song): String? =
        albumOf(s.id)?.url ?: s.album.takeIf { it.isNotBlank() }?.let { "t:" + it.lowercase().trim() + "|" + Smart.artistKey(s) }
}
