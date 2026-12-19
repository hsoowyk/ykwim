package com.ykwim.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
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
    /** Top of the page gradient (pages fade from this into [bg]). */
    val bgTop: Color = bg,
    /** Solid card behind rows, settings and chips. */
    val card: Color = surface,
    /** The full player's backdrop. */
    val playerBg: Color = bg,
)

/** Brand orange and its pressed tone (design v2). */
val Brand = Color(0xFFE55838)
val BrandDeep = Color(0xFFE03E1A)

/** Design v2: deep red pages, black cards, orange brand. */
val DarkColors = YkColors(
    bg = Color(0xFF310001), surface = Color(0xFF1A0000), surfaceHigh = Color(0xFF45191A),
    text = Color(0xFFFFFFFF), textSoft = Color(0xFFE8D7D5), muted = Color(0xFFB59C9A),
    accent = Brand, accent2 = BrandDeep, onAccent = Color(0xFFFFFFFF), dark = true,
    bgTop = Color(0xFF450002), card = Color(0xFF000000), playerBg = Color(0xFF310001),
)

val LightColors = YkColors(
    bg = Color(0xFFFFF7F7), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFF6E6E8),
    text = Color(0xFF2A2124), textSoft = Color(0xFF4A3D41), muted = Color(0xFF75666B),
    accent = Color(0xFFD9461F), accent2 = Color(0xFFE88A70), onAccent = Color(0xFFFFFFFF), dark = false,
    bgTop = Color(0xFFFFE9E4), card = Color(0xFFFFFFFF),
)

val LocalColors = staticCompositionLocalOf { DarkColors }

object Yk {
    val colors: YkColors @Composable get() = LocalColors.current
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(w: FontWeight, real: Int) = Font(R.font.inter, w, variationSettings = FontVariation.Settings(FontVariation.weight(real)))
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun brico(w: FontWeight, real: Int) = Font(R.font.bricolage, w, variationSettings = FontVariation.Settings(FontVariation.weight(real)))

/**
 * Body text: Inter. The app's code asks for heavy weights (it was drawn with Nunito); the design
 * wants Inter at 400–600, so each requested weight maps to a lighter real one here.
 */
val Body = FontFamily(
    inter(FontWeight.Normal, 400), inter(FontWeight.Medium, 500), inter(FontWeight.SemiBold, 500),
    inter(FontWeight.Bold, 540), inter(FontWeight.ExtraBold, 600), inter(FontWeight.Black, 640),
)
/** Headings: Bricolage Grotesque. */
val Display = FontFamily(
    brico(FontWeight.Normal, 500), brico(FontWeight.Medium, 560), brico(FontWeight.SemiBold, 620),
    brico(FontWeight.Bold, 700), brico(FontWeight.ExtraBold, 760), brico(FontWeight.Black, 800),
)
/** Old name, kept so every screen picks up the new body face. */
val Nunito = Body
val Condensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))
/** Rows, nav labels, small titles: Cal Sans (one weight). */
val Cal = FontFamily(Font(R.font.cal_sans, FontWeight.Normal))
/** Wide display words (the name in the greeting, big labels): Special Gothic Expanded One. */
val Expanded = FontFamily(Font(R.font.special_gothic, FontWeight.Normal))

/** The shape language: every kind of thing has its own silhouette. */
object Shapes {
    private val squircle = RoundedCornerShape(14.dp)
    val song: androidx.compose.ui.graphics.Shape get() = if (com.ykwim.data.Prefs.squareCovers.value) squircle else CircleShape
    val album = RoundedCornerShape(1.dp)
    val playlist = RoundedCornerShape(12.dp)
    val video = RoundedCornerShape(8.dp)
    val artist = RoundedCornerShape(topStartPercent = 0, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 50)
}

/** Accent swatches: (dark-theme tone, light-theme tone, secondary). */
val Accents = listOf(
    Triple(Brand, Color(0xFFD9461F), BrandDeep), // ykwim orange
    Triple(Color(0xFFFF8F8F), Color(0xFFD9566A), Color(0xFFFFB38A)), // pastel red
    Triple(Color(0xFFFFB38A), Color(0xFFD06A2E), Color(0xFFFFD6A5)), // peach
    Triple(Color(0xFFC9A7FF), Color(0xFF7D4FD0), Color(0xFFFFB3E6)), // lilac
    Triple(Color(0xFF8EC9FF), Color(0xFF2F7FB8), Color(0xFFB8F2E6)), // sky
    Triple(Color(0xFF8FE3C0), Color(0xFF2F9A4A), Color(0xFFE8F5A5)), // mint
    Triple(Color(0xFFFFE08A), Color(0xFFB08800), Color(0xFFFFB38A)), // butter
)

/** meofishes' bundled themes as full palettes; 0 = ykwim's own (theme mode + accent). */
val Palettes: List<Pair<String, YkColors?>> = listOf(
    "ykwim" to null,
    "Fishalike" to YkColors(Color(0xFF1B0B0F), Color(0xFF2F151B), Color(0xFF4A222A), Color(0xFFFBE9EC), Color(0xFFD9AEB4), Color(0xFF9F747B), Color(0xFFD9737A), Color(0xFFF0A3A0), Color(0xFF1B0B0F), true),
    "Abyss" to YkColors(Color(0xFF050C14), Color(0xFF0B1A29), Color(0xFF173250), Color(0xFFE6F6FB), Color(0xFF9CC3D1), Color(0xFF5F8799), Color(0xFF3FB6D9), Color(0xFF7FE0E8), Color(0xFF050C14), true),
    "Sakura Paper" to YkColors(Color(0xFFFBF3F1), Color(0xFFF7EBE9), Color(0xFFECCCCE), Color(0xFF3A1E24), Color(0xFF6E4950), Color(0xFFA07F84), Color(0xFFC9505E), Color(0xFFE08A7A), Color(0xFFFFFFFF), false),
    "Ink" to YkColors(Color(0xFF000000), Color(0xFF0B0B0B), Color(0xFF1E1E1E), Color(0xFFF2F2F2), Color(0xFFA8A8A8), Color(0xFF6A6A6A), Color(0xFFE98AA6), Color(0xFFF2B8C8), Color(0xFF000000), true),
    "Moss" to YkColors(Color(0xFF090F0B), Color(0xFF132018), Color(0xFF233728), Color(0xFFEEF3E8), Color(0xFFB4C4AB), Color(0xFF75876C), Color(0xFF7FB069), Color(0xFFC9D98A), Color(0xFF090F0B), true),
    "Daylight" to YkColors(Color(0xFFF7F7F8), Color(0xFFFFFFFF), Color(0xFFE2E2E6), Color(0xFF1C1C1E), Color(0xFF55555C), Color(0xFF8E8E96), Color(0xFFE8604C), Color(0xFFF0A040), Color(0xFFFFFFFF), false),
)

@Composable
fun YkTheme(content: @Composable () -> Unit) {
    val mode by com.ykwim.data.Prefs.theme.state.collectAsState()
    val accentIx by com.ykwim.data.Prefs.accent.state.collectAsState()
    val pure by com.ykwim.data.Prefs.pureBlack.state.collectAsState()
    val paletteIx by com.ykwim.data.Prefs.palette.state.collectAsState()
    val you by com.ykwim.data.Prefs.materialYou.state.collectAsState()
    val scale by com.ykwim.data.Prefs.uiScale.state.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val dark = when (mode) { 1 -> true; 2 -> false; else -> isSystemInDarkTheme() }
    val colors = Palettes.getOrNull(paletteIx)?.second?.takeIf { paletteIx != 0 } ?: run {
        val dyn = if (you && android.os.Build.VERSION.SDK_INT >= 31) dynamicColors(ctx, dark) else null
        val (ad, al, a2) = Accents[accentIx.coerceIn(0, Accents.lastIndex)]
        var c = dyn ?: (if (dark) DarkColors else LightColors).copy(accent = if (dark) ad else al, accent2 = a2)
        // AMOLED: true black behind everything, surfaces just lifted off it.
        if (dark && pure) c = c.copy(bg = Color.Black, bgTop = lerp(Color.Black, c.bgTop, 0.35f), playerBg = Color.Black, surface = lerp(Color.Black, c.surface, 0.55f), surfaceHigh = lerp(Color.Black, c.surfaceHigh, 0.7f))
        c
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scaled = remember(density, scale) { androidx.compose.ui.unit.Density(density.density * scale.coerceIn(0.7f, 1.3f), density.fontScale) }
    CompositionLocalProvider(LocalColors provides colors, androidx.compose.ui.platform.LocalDensity provides scaled, content = content)
}

/**
 * Material You: the whole palette from the wallpaper's tonal palettes (Material 3 roles —
 * neutral for backgrounds and text, primary for the accent, tertiary for the second accent).
 */
@androidx.annotation.RequiresApi(31)
private fun dynamicColors(ctx: android.content.Context, dark: Boolean): YkColors {
    fun c(id: Int) = Color(ctx.getColor(id))
    return if (dark) YkColors(
        bg = c(android.R.color.system_neutral1_900), surface = c(android.R.color.system_neutral2_800), surfaceHigh = c(android.R.color.system_neutral2_700),
        text = c(android.R.color.system_neutral1_50), textSoft = c(android.R.color.system_neutral1_100), muted = c(android.R.color.system_neutral2_200),
        accent = c(android.R.color.system_accent1_200), accent2 = c(android.R.color.system_accent3_200), onAccent = c(android.R.color.system_accent1_800), dark = true,
    ) else YkColors(
        bg = c(android.R.color.system_neutral1_10), surface = c(android.R.color.system_neutral2_50), surfaceHigh = c(android.R.color.system_neutral2_100),
        text = c(android.R.color.system_neutral1_900), textSoft = c(android.R.color.system_neutral1_800), muted = c(android.R.color.system_neutral2_600),
        accent = c(android.R.color.system_accent1_600), accent2 = c(android.R.color.system_accent3_500), onAccent = c(android.R.color.system_accent1_0), dark = false,
    )
}
