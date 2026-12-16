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

    fun start(minutes: Int) { _endOfTrack.value = false; _endsAt.value = System.currentTimeMillis() + minutes * 60_000L }
    fun atEndOfTrack() { _endsAt.value = 0; _endOfTrack.value = true }
    fun cancel() { _endsAt.value = 0; _endOfTrack.value = false }
    val active get() = _endsAt.value > 0 || _endOfTrack.value
}
