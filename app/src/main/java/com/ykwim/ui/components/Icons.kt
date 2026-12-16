package com.ykwim.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun icon(vararg paths: String, fill: Boolean = false, width: Float = 2.2f): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        paths.forEach {
            addPath(
                pathData = addPathNodes(it),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = if (fill) null else SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun dot(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

object YkIcons {
    val home = icon("M4 11l8-6.5 8 6.5v8.5a1.5 1.5 0 0 1-1.5 1.5h-3.5v-6h-6v6H5.5A1.5 1.5 0 0 1 4 19.5z")
    val library = icon("M3.5 7.5A1.5 1.5 0 0 1 5 6h4.5l2 2.5H19a1.5 1.5 0 0 1 1.5 1.5v8.5A1.5 1.5 0 0 1 19 20H5a1.5 1.5 0 0 1-1.5-1.5z")
    val search = icon("M11 4.5a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M16 16l4.5 4.5", width = 2.4f)
    val play = icon("M8 5v14l11-7z", fill = true)
    val pause = icon("M7 5h3.6v14H7zM13.4 5H17v14h-3.6z", fill = true)
    val prev = icon("M18 6v12l-9-6zM5 6h2.6v12H5z", fill = true)
    val next = icon("M6 6v12l9-6zM16.4 6H19v12h-2.6z", fill = true)
    val more = icon(dot(12f, 5.5f, 2f), dot(12f, 12f, 2f), dot(12f, 18.5f, 2f), fill = true)
    val heart = icon("M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.3a4.3 4.3 0 0 1 7.5 2.5C19.5 15.4 12 20 12 20z")
    val heartFilled = icon("M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.3a4.3 4.3 0 0 1 7.5 2.5C19.5 15.4 12 20 12 20z", fill = true)
    val lyrics = icon("M5 5h14v10H10l-4 4v-4H5z", "M8.5 9h7M8.5 12h4")
    val up = icon("M6 15l6-6 6 6", width = 2.6f)
    val down = icon("M6 9l6 6 6-6", width = 2.6f)
    val back = icon("M15 5l-7 7 7 7", width = 2.4f)
    val settings = icon("M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z", "M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1", width = 2f)
    val thumbUp = icon("M7 10v10H4V10zM7 10l4-7a2 2 0 0 1 2.6 2.3L13 9h5.5a2 2 0 0 1 2 2.4l-1.4 7A2 2 0 0 1 17.1 20H7")
    val playlist = icon("M4 6h11M4 11h11M4 16h7", "M17 13v7l4-2.5")
    val cache = icon("M5 6c0-1.7 3.1-3 7-3s7 1.3 7 3-3.1 3-7 3-7-1.3-7-3z", "M5 6v12c0 1.7 3.1 3 7 3s7-1.3 7-3V6", "M5 12c0 1.7 3.1 3 7 3s7-1.3 7-3")
    val download = icon("M8 17V5l7-1.5", "M5.5 14.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z", "M18 9v10M14.5 15.5L18 19l3.5-3.5")
    val note = icon("M9 18V6l10-2v12", "M6.5 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z", "M16.5 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    val youtube = icon("M7 5.5h10a4 4 0 0 1 4 4v5a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4v-5a4 4 0 0 1 4-4z", "M10 9.5v5l4.5-2.5z")
    val drag = icon(dot(9f, 6f, 1.7f), dot(15f, 6f, 1.7f), dot(9f, 12f, 1.7f), dot(15f, 12f, 1.7f), dot(9f, 18f, 1.7f), dot(15f, 18f, 1.7f), fill = true)
    val close = icon("M6 6l12 12M18 6L6 18", width = 2.4f)
    val playNext = icon("M4 7h10M4 12h10M4 17h6", "M16 14v6l5-3z")
}

@Composable
fun Icon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, contentDescription: String? = null) {
    Image(
        painter = rememberVectorPainter(icon),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

