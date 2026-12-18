package com.ykwim.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Sleep timer state. The service watches it and pauses playback when it fires. */
object SleepTimer {
    /** Epoch millis when playback stops, or 0 when off. */
    private val _endsAt = MutableStateFlow(0L)
    val endsAt: StateFlow<Long> = _endsAt
    /** Stop at the end of the current track instead of at a time. */
    private val _endOfTrack = MutableStateFlow(false)
    val endOfTrack: StateFlow<Boolean> = _endOfTrack
    /** Songs left to play before stopping (0 = off). The current one counts as the first. */
    val songsLeft = MutableStateFlow(0)
    /** Stop when the album the current song belongs to ends. */
    val endOfAlbum = MutableStateFlow(false)

    fun start(minutes: Int) { clear(); _endsAt.value = System.currentTimeMillis() + minutes * 60_000L }
    fun atEndOfTrack() { clear(); _endOfTrack.value = true }
    fun afterSongs(n: Int) { clear(); songsLeft.value = n }
    fun atEndOfAlbum() { clear(); endOfAlbum.value = true }
    /** "Shake to add 5 min" / snooze: pushes a running timer back. */
    fun extend(minutes: Int) { if (_endsAt.value > 0) _endsAt.value += minutes * 60_000L else if (active) start(minutes) }
    fun cancel() = clear()
    private fun clear() { _endsAt.value = 0; _endOfTrack.value = false; songsLeft.value = 0; endOfAlbum.value = false }
    val active get() = _endsAt.value > 0 || _endOfTrack.value || songsLeft.value > 0 || endOfAlbum.value
}
