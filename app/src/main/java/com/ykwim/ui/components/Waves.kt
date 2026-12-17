package com.ykwim.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

private val AMPS = floatArrayOf(0.20f, 0.17f, 0.14f)
private val OFFS = floatArrayOf(0f, 2.1f, 4.2f)
private val WIDTHS = floatArrayOf(2.8f, 2.5f, 2.2f)
private const val TAU = 2f * PI.toFloat()

/**
 * Braided seek bar: three strands that undulate in place like a snake.
 * Nothing slides sideways; each point moves and the shape travels along the line.
 * Played part uses [played] colors, the rest [rest]. Ends fade softly.
 *
 * Cheap by construction: x positions, envelope, brushes and strokes are built once per size
 * (drawWithCache); each frame only evaluates two sines per point and strokes three paths.
 * The end fade is baked into the brushes, so there is no offscreen layer or blend pass.
 */
@Composable
fun SnakeWaves(
    motion: Motion,
    progress: () -> Float,
    played: List<Color>,
    rest: Color,
    modifier: Modifier = Modifier,
) {
    val paths = remember { Array(3) { Path() } }
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val mid = size.height / 2
            val step = 4f * density
            val n = (w / step).toInt() + 2
            val xs = FloatArray(n) { (it * step).coerceAtMost(w) }
            val env = FloatArray(n) { sin(PI.toFloat() * xs[it] / w).coerceAtLeast(0f).pow(0.7f) }
            val k1 = TAU / (w * 0.42f)
            val k2 = TAU / (w * 0.42f * 0.47f)
            fun fade(col: Color) = Brush.horizontalGradient(
                0f to col.copy(alpha = 0f), 0.12f to col, 0.88f to col, 1f to col.copy(alpha = 0f), startX = 0f, endX = w,
            )
            val playedBrush = Array(3) { fade(played[it % played.size]) }
            val restBrush = Array(3) { fade(rest.copy(alpha = rest.alpha * (1f - it * 0.18f))) }
            val strokes = Array(3) { Stroke(width = WIDTHS[it] * density, cap = StrokeCap.Round) }
            onDrawBehind {
                val ph = motion.phase
                val p = progress().coerceIn(0f, 1f) * w
                for (s in 0 until 3) {
                    val path = paths[s]
                    path.rewind()
                    val a = size.height * AMPS[s] * (0.75f + 0.25f * sin(ph * 0.9f + OFFS[s]))
                    val o = OFFS[s]
                    val p1 = -ph * 2.4f + o
                    val p2 = ph * 1.7f + o * 1.6f
                    for (i in 0 until n) {
                        val x = xs[i]
                        val y = mid + env[i] * a * (sin(k1 * x + p1) + 0.35f * sin(k2 * x + p2))
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    if (p > 0f) clipRect(right = p) { drawPath(path, playedBrush[s], style = strokes[s]) }
                    if (p < w) clipRect(left = p) { drawPath(path, restBrush[s], style = strokes[s]) }
                }
            }
        }
    )
}
