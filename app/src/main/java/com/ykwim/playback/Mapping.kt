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
            .setArtworkUri(thumb.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setExtras(Bundle().apply { putLong("dur", durationSec) })
            .build()
    )
    .build()

fun MediaItem.toSong(): Song = Song(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    thumb = mediaMetadata.artworkUri?.toString().orEmpty(),
    durationSec = mediaMetadata.extras?.getLong("dur") ?: 0,
)
