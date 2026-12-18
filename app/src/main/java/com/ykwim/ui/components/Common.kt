package com.ykwim.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import com.ykwim.data.Song
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk

/** Squishy press: the element shrinks with a springy overshoot and gives a tiny haptic tick. */
fun Modifier.press(enabled: Boolean = true, scaleTo: Float = 0.92f, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    val view = LocalView.current
    // Collect interactions directly: no recomposition on press, only the layer redraws.
    LaunchedEffect(source, scaleTo) {
        source.interactions.collect { i ->
            val to = when (i) { is PressInteraction.Press -> scaleTo; else -> 1f }
            launch { scale.animateTo(to, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow)) }
        }
    }
    this
        .graphicsLayer { val v = scale.value; scaleX = v; scaleY = v }
        .combinedClickable(
            interactionSource = source, indication = null, enabled = enabled,
            onLongClick = onLongClick?.let { l -> { if (com.ykwim.data.Prefs.haptics.value) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); l() } },
            hapticFeedbackEnabled = false,
        ) {
            if (com.ykwim.data.Prefs.haptics.value) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            Sounds.tick()
            onClick()
        }
}

@Composable
fun Txt(
    text: String,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Bold,
    color: Color = Yk.colors.text,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    family: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    // Big text (titles, headings) is set in the display face, the rest in the body face.
    val fam = family ?: if (size.value >= 19f) com.ykwim.ui.theme.Display else Nunito
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = fam, letterSpacing = if (letterSpacing == TextUnit.Unspecified && fam === com.ykwim.ui.theme.Display) (-0.02f * size.value).sp else letterSpacing),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Cover(url: String, shape: Shape, size: Dp, modifier: Modifier = Modifier) {
    val c = Yk.colors
    Box(modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(c.accent, c.surfaceHigh)))) {
        if (url.isNotBlank()) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Txt(text, size = 19.sp, weight = FontWeight.Black, modifier = modifier.padding(horizontal = 20.dp))
}

/**
 * Blurred cover. Android 12+: a small decode (128 px) through a real GPU blur, smooth at any
 * size. Older phones: a tiny decode stretched with bilinear filtering (no offscreen pass).
 */
@Composable
fun BlurImage(url: String, modifier: Modifier = Modifier, alpha: Float = 1f, px: Int = 20) {
    val ctx = LocalPlatformContext.current
    val real = android.os.Build.VERSION.SDK_INT >= 31
    val size = if (real) 128 else maxOf(px, 32)
    val req = remember(url, size) {
        ImageRequest.Builder(ctx).data(url).size(size).precision(Precision.EXACT).memoryCacheKey("$url#blur$size").build()
    }
    AsyncImage(
        req, null,
        if (real) modifier.blur(18.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle) else modifier,
        contentScale = ContentScale.Crop, alpha = alpha, filterQuality = if (real) FilterQuality.Medium else FilterQuality.Low,
    )
}

/** A song shown as a banner: blurred cover glow behind, round cover, title and artist. */
@Composable
fun SongBanner(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, highlight: Boolean = false, menu: Boolean = true, trailing: @Composable () -> Unit = {}) {
    val c = Yk.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface)
            .press(scaleTo = 0.96f, onLongClick = { com.ykwim.ui.screens.SongMenu.open(song) }, onClick = onClick)
    ) {
        if (song.thumb.isNotBlank()) BlurImage(song.thumb, Modifier.matchParentSize(), alpha = if (highlight) 0.75f else 0.5f)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(c.bg.copy(alpha = .3f), c.bg.copy(alpha = .82f)))))
        Row(Modifier.matchParentSize().padding(start = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(song.thumb, Shapes.song, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(song.title, size = 15.sp, weight = FontWeight.ExtraBold, color = if (highlight) c.accent else c.text)
                Txt(song.artist, size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft)
            }
            trailing()
            if (menu) Box(Modifier.size(36.dp).press { com.ykwim.ui.screens.SongMenu.open(song) }, contentAlignment = Alignment.Center) {
                Icon(YkIcons.more, Yk.colors.muted, size = 18.dp, contentDescription = "Song options")
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Yk.colors
    Box(
        modifier.clip(RoundedCornerShape(22.dp)).background(c.surface).press(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
    ) { Txt(text, size = 14.sp, weight = FontWeight.ExtraBold, color = c.textSoft) }
}

@Composable
fun EmptyNote(title: String, body: String, modifier: Modifier = Modifier) {
    val c = Yk.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(24.dp)).background(c.surface).padding(20.dp)
    ) {
        Txt(title, size = 17.sp, weight = FontWeight.Black)
        Spacer(Modifier.height(4.dp))
        Txt(body, size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 4)
    }
}
