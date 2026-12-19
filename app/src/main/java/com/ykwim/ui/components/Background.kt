package com.ykwim.ui.components

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class CoverTint(val primary: Color, val secondary: Color, val tertiary: Color)

/** Primary, secondary and tertiary colors pulled from the cover art. */
@Composable
fun rememberCoverTint(url: String?): State<CoverTint> {
    val c = Yk.colors
    val fallback = CoverTint(c.accent, c.accent2, Color(0xFF6B2D5C))
    val context = LocalContext.current
    return produceState(url?.let { TintCache[it] } ?: fallback, url) {
        if (url.isNullOrBlank()) { value = fallback; return@produceState }
        TintCache[url]?.let { value = it; return@produceState }
        val result = SingletonImageLoader.get(context).execute(
            ImageRequest.Builder(context).data(url).allowHardware(false).size(96).build()
        )
        val bmp: Bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@produceState
        val p = withContext(Dispatchers.Default) { Palette.from(bmp).maximumColorCount(12).generate() }
        fun sw(vararg s: Palette.Swatch?) = s.firstOrNull { it != null }?.rgb?.let { Color(it) }
        val primary = sw(p.dominantSwatch, p.vibrantSwatch) ?: fallback.primary
        value = CoverTint(
            primary = primary,
            secondary = sw(p.lightVibrantSwatch, p.vibrantSwatch, p.lightMutedSwatch) ?: fallback.secondary,
            tertiary = sw(p.darkVibrantSwatch, p.darkMutedSwatch, p.mutedSwatch) ?: fallback.tertiary,
        ).also { TintCache[url] = it }
    }
}

/** Cover colours already worked out, by cover URL (lists reuse them instead of decoding again). */
private object TintCache {
    private val map = object : LinkedHashMap<String, CoverTint>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CoverTint>?) = size > 160
    }
    @Synchronized operator fun get(url: String): CoverTint? = map[url]
    @Synchronized operator fun set(url: String, t: CoverTint) { map[url] = t }
}

/**
 * Two blurred color fields that fight each other:
 * color 1 (primary + tertiary) pushes down from the top with the bass,
 * color 2 (primary + secondary) pushes up from the bottom with the treble.
 */
@Composable
fun ReactiveBackground(tint: CoverTint, motion: Motion, modifier: Modifier = Modifier) {
    val bg = Yk.colors.bg
    val top by animateColorAsState(lerp(tint.primary, tint.tertiary, 0.5f), tween(900), label = "top")
    val bottom by animateColorAsState(lerp(tint.primary, tint.secondary, 0.5f), tween(900), label = "bottom")
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            // Shaders are built only when the size or the (slowly animating) colors change.
            val topBrush = Brush.radialGradient(listOf(top.copy(alpha = 0.85f), top.copy(alpha = 0f)), center = Offset(w / 2, 0f), radius = h * 0.55f)
            val bottomBrush = Brush.radialGradient(listOf(bottom.copy(alpha = 0.6f), bottom.copy(alpha = 0f)), center = Offset(w / 2, h * 1.05f), radius = h * 0.45f)
            val veil = Brush.verticalGradient(0f to bg.copy(alpha = 0.1f), 0.6f to bg.copy(alpha = 0.6f), 1f to bg.copy(alpha = 0.25f))
            onDrawBehind {
                val b = motion.bass
                val t = motion.treble
                scale(scaleX = 1.5f, scaleY = 0.75f + 0.55f * b, pivot = Offset(w / 2, 0f)) {
                    drawCircle(topBrush, radius = h * 0.55f, center = Offset(w / 2, 0f))
                }
                translate(top = -h * 0.12f * t) {
                    scale(scaleX = 1.4f + 0.1f * t, scaleY = 0.8f, pivot = Offset(w / 2, h)) {
                        drawCircle(bottomBrush, radius = h * 0.45f, center = Offset(w / 2, h * 1.05f))
                    }
                }
                drawRect(veil)
            }
        }
    )
}
