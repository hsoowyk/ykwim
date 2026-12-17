package com.ykwim.plugins

import com.ykwim.data.Song
import com.ykwim.lyrics.LyricsDoc

/** Plugin host. Runtimes land here; until then no plugin answers. */
object Plugins {
    @Suppress("UNUSED_PARAMETER")
    suspend fun lyrics(key: String, song: Song): LyricsDoc? = null
}
