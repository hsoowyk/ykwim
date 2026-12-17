package com.ykwim.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ykwim.data.Brain
import com.ykwim.data.LocalStore
import com.ykwim.data.Song

/**
 * The browse tree Android Auto (and other media browsers) see: liked songs, recently played,
 * on repeat, your Home picks and local playlists. Search goes to the source plugins.
 */
object AutoLibrary {
    const val ROOT = "root"
    private const val LIKED = "liked"; private const val RECENT = "recent"; private const val REPEAT = "repeat"
    private const val PICKS = "picks"; private const val PLAYLISTS = "playlists"; private const val PL = "pl:"

    fun root(): MediaItem = folder(ROOT, "ykwim", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    fun children(parent: String): List<MediaItem> = when {
        parent == ROOT -> listOf(
            folder(LIKED, "Liked songs", MediaMetadata.MEDIA_TYPE_PLAYLIST),
            folder(RECENT, "Recently played", MediaMetadata.MEDIA_TYPE_PLAYLIST),
            folder(REPEAT, "On repeat", MediaMetadata.MEDIA_TYPE_PLAYLIST),
            folder(PICKS, "Just like you", MediaMetadata.MEDIA_TYPE_PLAYLIST),
            folder(PLAYLISTS, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        )
        parent == LIKED -> LocalStore.favorites.value.map(::song)
        parent == RECENT -> LocalStore.history.value.map(::song)
        parent == REPEAT -> Brain.mostPlayed(30).map(::song)
        parent == PICKS -> com.ykwim.data.Feed.home.value.justLikeYou.ifEmpty { LocalStore.history.value }.map(::song)
        parent == PLAYLISTS -> Brain.data.value.playlists.map { folder(PL + it.id, it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, it.songs.firstOrNull()?.thumb) }
        parent.startsWith(PL) -> Brain.data.value.playlists.firstOrNull { it.id == parent.removePrefix(PL) }?.songs.orEmpty().map(::song)
        else -> emptyList()
    }

    /** The songs of the list a song was picked from, so the car plays on through it. */
    fun siblings(songId: String, lists: List<String> = listOf(LIKED, RECENT, REPEAT, PICKS)): List<MediaItem>? =
        lists.asSequence().map { children(it) }.firstOrNull { l -> l.any { it.mediaId == songId } }

    fun item(id: String): MediaItem? = when (id) {
        ROOT -> root()
        else -> (Brain.data.value.songs[id] ?: LocalStore.favorites.value.firstOrNull { it.id == id })?.let(::song)
    }

    fun song(s: Song): MediaItem = s.toMediaItem().buildUpon()
        .setMediaMetadata(
            s.toMediaItem().mediaMetadata.buildUpon().setIsPlayable(true).setIsBrowsable(false).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()
        ).build()

    private fun folder(id: String, title: String, type: Int, art: String? = null) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(type)
                .setArtworkUri(art?.takeIf { it.isNotBlank() }?.let(Uri::parse)).setExtras(Bundle()).build()
        ).build()
}
