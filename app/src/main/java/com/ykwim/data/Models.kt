package com.ykwim.data

import kotlinx.serialization.Serializable

@Serializable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val thumb: String,
    val durationSec: Long = 0,
    /** Album title when the source says it ("" = unknown). */
    val album: String = "",
    /** true/false when the source sends an explicit flag, null when it doesn't. */
    val explicit: Boolean? = null,
)

data class Album(val url: String, val title: String, val subtitle: String, val thumb: String, val isAlbum: Boolean)
data class Artist(val url: String, val name: String, val thumb: String)
data class Video(val song: Song)

data class SearchResults(
    val artists: List<Artist> = emptyList(),
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Album> = emptyList(),
    val videos: List<Song> = emptyList(),
) {
    val isEmpty get() = artists.isEmpty() && songs.isEmpty() && albums.isEmpty() && playlists.isEmpty() && videos.isEmpty()
}

data class ArtistPage(
    val name: String, val avatar: String, val banner: String, val description: String, val subscribers: Long,
    val top: List<Song>, val albums: List<Album>, val singles: List<Album>,
)

data class AlbumPage(val title: String, val subtitle: String, val thumb: String, val description: String, val songs: List<Song>)

fun Long.formatTime(): String {
    val s = coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
