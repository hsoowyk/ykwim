package com.ykwim.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ykwim.R

@Immutable
data class YkColors(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textSoft: Color,
    val muted: Color,
    val accent: Color,
    val accent2: Color,
    val onAccent: Color,
    val dark: Boolean,
)

val DarkColors = YkColors(
    bg = Color(0xFF141113), surface = Color(0xFF231E20), surfaceHigh = Color(0xFF342D30),
    text = Color(0xFFF8F2F3), textSoft = Color(0xFFD9CED1), muted = Color(0xFFB9AEB1),
    accent = Color(0xFFFF9AA2), accent2 = Color(0xFFFFC2B4), onAccent = Color(0xFF141113), dark = true,
)

val LightColors = YkColors(
    bg = Color(0xFFFFF7F7), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFF6E6E8),
    text = Color(0xFF2A2124), textSoft = Color(0xFF4A3D41), muted = Color(0xFF75666B),
    accent = Color(0xFFD9566A), accent2 = Color(0xFFE88A70), onAccent = Color(0xFFFFFFFF), dark = false,
)

val LocalColors = staticCompositionLocalOf { DarkColors }

object Yk {
    val colors: YkColors @Composable get() = LocalColors.current
}

val Nunito = FontFamily(
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
    Font(R.font.nunito_black, FontWeight.Black),
)
val Condensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

/** The shape language: every kind of thing has its own silhouette. */
object Shapes {
    val song = CircleShape
    val album = RoundedCornerShape(1.dp)
    val playlist = RoundedCornerShape(12.dp)
    val video = RoundedCornerShape(8.dp)
    val artist = RoundedCornerShape(topStartPercent = 0, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 50)
}

/** Accent swatches: (dark-theme tone, light-theme tone, secondary). */
val Accents = listOf(
    Triple(Color(0xFFFF9AA2), Color(0xFFD9566A), Color(0xFFFFC2B4)), // pastel red
    Triple(Color(0xFFFFB38A), Color(0xFFD06A2E), Color(0xFFFFD6A5)), // peach
    Triple(Color(0xFFC8A2FF), Color(0xFF7D4FD0), Color(0xFFFFB3E6)), // lilac
    Triple(Color(0xFF8FD3FF), Color(0xFF2F7FB8), Color(0xFFB8F2E6)), // sky
    Triple(Color(0xFF9BE7A8), Color(0xFF2F9A4A), Color(0xFFE8F5A5)), // mint
    Triple(Color(0xFFFFE08A), Color(0xFFB08800), Color(0xFFFFB38A)), // butter
)

@Composable
fun YkTheme(content: @Composable () -> Unit) {
    val mode by com.ykwim.data.Prefs.theme.state.collectAsState()
    val accentIx by com.ykwim.data.Prefs.accent.state.collectAsState()
    val pure by com.ykwim.data.Prefs.pureBlack.state.collectAsState()
    val dark = when (mode) { 1 -> true; 2 -> false; else -> isSystemInDarkTheme() }
    val (ad, al, a2) = Accents[accentIx.coerceIn(0, Accents.lastIndex)]
    val base = if (dark) DarkColors else LightColors
    var colors = base.copy(accent = if (dark) ad else al, accent2 = a2)
    if (dark && pure) colors = colors.copy(bg = Color.Black, surface = Color(0xFF151214), surfaceHigh = Color(0xFF241F21))
    CompositionLocalProvider(LocalColors provides colors, content = content)
}
