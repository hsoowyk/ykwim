package com.ykwim.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.ykwim.data.Prefs
import com.ykwim.playback.AudioLevels
import com.ykwim.playback.PlayerConnection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.min

/**
 * One shared animation clock for everything that moves with the music.
 * [speed] eases toward 1 while playing and toward 0 when paused, so waves, cover and
 * background slow down gradually instead of freezing.
 *
 * Values are only ever read in the draw phase (graphicsLayer / Canvas), so ticking them
 * redraws a few layers and never recomposes anything.
 */
@Stable
class Motion {
    var speed by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)
    var rotation by mutableFloatStateOf(0f)
    var bass by mutableFloatStateOf(0f)
    var treble by mutableFloatStateOf(0f)
}

/**
 * [visible]: something that draws with the clock is on screen. When false the loop sleeps
 * completely (no frames requested, audio analysis switched off), which is what keeps the
 * CPU idle while browsing with music playing.
 */
@Composable
fun rememberMotion(playing: Boolean, visible: Boolean = true): Motion {
    val motion = remember { Motion() }
    val target by rememberUpdatedState(if (playing) 1f else 0f)
    val shown by rememberUpdatedState(visible)
    LaunchedEffect(Unit) {
        var last = 0L
        try {
            while (true) {
                val idle = target == 0f && motion.speed < 0.002f
                if (idle || !shown) {
                    if (idle) motion.speed = 0f
                    AudioLevels.wanted = false
                    last = 0L
                    snapshotFlow { shown && (target > 0f || motion.speed >= 0.002f) }.first { it }
                }
                AudioLevels.wanted = true
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                    last = now
                    motion.speed += (target - motion.speed) * min(1f, dt * 1.6f)
                    motion.phase += dt * motion.speed
                    if (Prefs.spin.value) motion.rotation = (motion.rotation + dt * motion.speed * 360f / Prefs.spinSeconds.value.coerceAtLeast(2f)) % 360f
                    motion.bass += (AudioLevels.bass * motion.speed - motion.bass) * min(1f, dt * 14f)
                    motion.treble += (AudioLevels.treble * motion.speed - motion.treble) * min(1f, dt * 18f)
                }
            }
        } finally {
            AudioLevels.wanted = false
        }
    }
    return motion
}

/** Playback position for things that only need to change a few times a second. */
@Stable
class PositionClock { var ms by mutableLongStateOf(PlayerConnection.positionMs) }

/**
 * [frames] = true: follows the display refresh while playing (karaoke fill).
 * Otherwise samples every [periodMs]. Readers should consume [PositionClock.ms] in the draw
 * phase or through derivedStateOf so the frame rate never turns into recompositions.
 */
@Composable
fun rememberClock(frames: Boolean = false, periodMs: Long = 100): PositionClock {
    val clock = remember { PositionClock() }
    LaunchedEffect(frames, periodMs) {
        while (true) {
            clock.ms = PlayerConnection.positionMs
            if (frames && PlayerConnection.isPlaying) withFrameNanos { } else delay(periodMs)
        }
    }
    return clock
}
