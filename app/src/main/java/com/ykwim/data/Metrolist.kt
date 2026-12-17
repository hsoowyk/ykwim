package com.ykwim.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Imports a Metrolist (or InnerTune / OuterTune) backup: liked songs, play history, play counts,
 * playlists and searches. The backup is a zip with the Room database `song.db`; a bare .db works too.
 * Everything is merged into what ykwim already has.
 */
object Metrolist {
    data class Result(val songs: Int, val liked: Int, val plays: Int, val playlists: Int)

    suspend fun import(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "metrolist-import").apply { deleteRecursively(); mkdirs() }
        try {
            val raw = File(dir, "backup")
            context.contentResolver.openInputStream(uri)?.use { i -> raw.outputStream().use { i.copyTo(it) } } ?: error("could not open the file")
            val db = File(dir, "song.db")
            val isZip = raw.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
            if (isZip) {
                ZipInputStream(raw.inputStream()).use { z ->
                    generateSequence { z.nextEntry }.forEach { e ->
                        val name = e.name.substringAfterLast('/')
                        if (name == "song.db" || name == "song.db-wal" || name == "song.db-shm") File(dir, name).outputStream().use { z.copyTo(it) }
                    }
                }
                require(db.isFile) { "No song.db in this backup — is it a Metrolist backup?" }
            } else raw.renameTo(db)
            SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use { read(it) }
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun read(db: SQLiteDatabase): Result {
        fun tables() = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        val tables = tables()
        require("song" in tables) { "This database has no songs table" }
        fun Cursor.s(col: String) = getColumnIndex(col).takeIf { it >= 0 }?.let { if (isNull(it)) null else getString(it) }
        fun Cursor.l(col: String) = getColumnIndex(col).takeIf { it >= 0 }?.let { if (isNull(it)) null else getLong(it) }

        // Artists of each song, in order.
        val artists = HashMap<String, String>()
        if ("song_artist_map" in tables && "artist" in tables) {
            db.rawQuery("SELECT m.songId, a.name FROM song_artist_map m JOIN artist a ON a.id = m.artistId ORDER BY m.songId, m.position", null).use { c ->
                while (c.moveToNext()) { val id = c.getString(0); val n = c.getString(1) ?: continue; artists[id] = artists[id]?.let { "$it, $n" } ?: n }
            }
        }
        val songs = LinkedHashMap<String, Song>()
        val liked = mutableListOf<Pair<Long, Song>>()
        db.rawQuery("SELECT * FROM song", null).use { c ->
            while (c.moveToNext()) {
                val id = c.s("id") ?: continue
                val title = c.s("title") ?: continue
                val thumb = Repo.upscale(c.s("thumbnailUrl").orEmpty())
                val song = Song(id, title, artists[id] ?: c.s("artistName").orEmpty(), thumb, c.l("duration")?.coerceAtLeast(0) ?: 0)
                songs[id] = song
                if ((c.l("liked") ?: 0L) == 1L) liked += (c.l("likedDate") ?: 0L) to song
            }
        }
        // Play history → events, counts and listening time.
        val log = mutableListOf<PlayEvent>()
        val stats = HashMap<String, Stat>()
        if ("event" in tables) {
            db.rawQuery("SELECT songId, timestamp, playTime FROM event ORDER BY timestamp", null).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    if (id !in songs) continue
                    val at = c.getLong(1); val ms = c.getLong(2)
                    log += PlayEvent(id, at, ms)
                    val s = stats[id] ?: Stat(first = at)
                    stats[id] = s.copy(plays = s.plays + 1, ms = s.ms + ms, last = maxOf(s.last, at))
                }
            }
        }
        // Playlists (local ones and saved YouTube Music playlists alike).
        val playlists = mutableListOf<LocalPlaylist>()
        if ("playlist" in tables && "playlist_song_map" in tables) {
            val names = db.rawQuery("SELECT * FROM playlist", null).use { c -> buildList { while (c.moveToNext()) add((c.s("id") ?: continue) to (c.s("name") ?: "Playlist")) } }
            names.forEachIndexed { i, (pid, name) ->
                val list = db.rawQuery("SELECT songId FROM playlist_song_map WHERE playlistId = ? ORDER BY position", arrayOf(pid)).use { c ->
                    buildList { while (c.moveToNext()) songs[c.getString(0)]?.let { add(it) } }
                }
                if (list.isNotEmpty()) playlists += LocalPlaylist("mt" + pid.hashCode().toUInt().toString(36), name, list, System.currentTimeMillis() - i)
            }
        }
        val searches = if ("search_history" in tables) db.rawQuery("SELECT query FROM search_history ORDER BY id DESC LIMIT 20", null).use { c ->
            buildList { while (c.moveToNext()) c.getString(0)?.let { add(it) } }
        } else emptyList()

        val played = songs.values.filter { it.id in stats }
        Brain.merge(BrainData(stats = stats, songs = played.associateBy { it.id } + liked.associate { it.second.id to it.second }, log = log, playlists = playlists, searches = searches))
        val recent = log.asReversed().asSequence().mapNotNull { songs[it.id] }.distinctBy { it.id }.take(40).toList()
        LocalStore.merge(recent, liked.sortedByDescending { it.first }.map { it.second })
        return Result(songs.size, liked.size, log.size, playlists.size)
    }
}
