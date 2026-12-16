package com.ykwim.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Braided seek bar: three strands that undulate in place like a snake.
 * Nothing slides sideways; each point moves and the shape travels along the line.
 * Played part uses [played] colors, the rest [rest]. Ends fade softly.
 */
@Composable
fun SnakeWaves(
    motion: Motion,
    progress: () -> Float,
    played: List<Color>,
    rest: Color,
    modifier: Modifier = Modifier,
) {
    val paths = remember { List(3) { Path() } }
    val amps = floatArrayOf(0.20f, 0.17f, 0.14f)
    val offs = floatArrayOf(0f, 2.1f, 4.2f)
    val widths = floatArrayOf(2.8f, 2.5f, 2.2f)
    Canvas(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            }
    ) {
        val w = size.width
        val mid = size.height / 2
        val ph = motion.phase
        val lambda = w * 0.42f
        val step = 4f * density
        val p = progress().coerceIn(0f, 1f) * w
        for (s in 0 until 3) {
            val path = paths[s]
            path.reset()
            val a = size.height * amps[s] * (0.75f + 0.25f * sin(ph * 0.9f + offs[s]))
            var x = 0f
            while (x <= w + step) {
                val xx = x.coerceAtMost(w)
                val env = sin(PI.toFloat() * xx / w).coerceAtLeast(0f).pow(0.7f)
                val y = mid + env * (
                    a * sin(2f * PI.toFloat() * xx / lambda - ph * 2.4f + offs[s]) +
                        a * 0.35f * sin(2f * PI.toFloat() * xx / (lambda * 0.47f) + ph * 1.7f + offs[s] * 1.6f)
                    )
                if (x == 0f) path.moveTo(xx, y) else path.lineTo(xx, y)
                x += step
            }
            val stroke = Stroke(width = widths[s] * density, cap = StrokeCap.Round)
            clipRect(right = p) { drawPath(path, played[s % played.size], style = stroke) }
            clipRect(left = p) { drawPath(path, rest.copy(alpha = rest.alpha * (1f - s * 0.18f)), style = stroke) }
        }
    }
}
