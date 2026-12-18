package com.ykwim.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ykwim.data.Song

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album.takeIf { it.isNotBlank() })
            .setArtworkUri(thumb.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setExtras(Bundle().apply {
                putLong("dur", durationSec)
                explicit?.let { putInt("explicit", if (it) 1 else 0) }
            })
            .build()
    )
    .build()

fun MediaItem.toSong(): Song = Song(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    thumb = mediaMetadata.artworkUri?.toString().orEmpty(),
    durationSec = mediaMetadata.extras?.getLong("dur") ?: 0,
    album = mediaMetadata.albumTitle?.toString().orEmpty(),
    explicit = mediaMetadata.extras?.getInt("explicit", -1)?.takeIf { it >= 0 }?.let { it == 1 },
)
