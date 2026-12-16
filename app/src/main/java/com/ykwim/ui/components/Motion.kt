package com.ykwim.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.ykwim.playback.AudioLevels
import com.ykwim.data.Prefs
import kotlinx.coroutines.flow.first
import kotlin.math.min

/**
 * One shared animation clock for everything that moves with the music.
 * [speed] eases toward 1 while playing and toward 0 when paused, so waves, cover and
 * background slow down gradually instead of freezing.
 */
@Stable
class Motion {
    var speed by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)
    var rotation by mutableFloatStateOf(0f)
    var bass by mutableFloatStateOf(0f)
    var treble by mutableFloatStateOf(0f)
}

@Composable
fun rememberMotion(playing: Boolean): Motion {
    val motion = remember { Motion() }
    val target by rememberUpdatedState(if (playing) 1f else 0f)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            if (target == 0f && motion.speed < 0.002f) {
                motion.speed = 0f
                last = 0L
                snapshotFlow { target }.first { it > 0f }
            }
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
    }
    return motion
}
