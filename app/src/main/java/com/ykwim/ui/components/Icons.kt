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

private fun icon(vararg paths: String, fill: Boolean = false, width: Float = 1.8f): ImageVector =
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
    val translate = icon("M4 5h9M8.5 3v2M11 5c-.6 3.4-3 6.4-6.5 8.2M6.5 8.5c1.2 2.2 3.2 3.8 5.5 4.8", "M13 21l4-9 4 9M14.4 18h5.2")
    val home = icon("M4 11l8-7 8 7v9H4z")
    val library = icon("M5 4v16M10 4v16M15 5l4 15")
    val search = icon("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14z", "M20 20l-4-4")
    val explore = icon("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M15 9l-2 5-4 1 2-5z")
    val cast = icon("M3 18a3 3 0 0 1 3 3M3 14a7 7 0 0 1 7 7M3 10a11 11 0 0 1 11 11M3 6V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-3")
    val mic = icon("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3")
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
    val palette = icon("M12 3.5a8.5 8.5 0 1 0 0 17c1.2 0 1.8-.8 1.8-1.7 0-1.2-1-1.5-1-2.6 0-1 .8-1.7 1.8-1.7h2.2a3.7 3.7 0 0 0 3.7-3.7C20.5 6.6 16.7 3.5 12 3.5z", "M7.5 11.5h.01M10 7.5h.01M14.5 7.5h.01", width = 2.4f)
    val tune = icon("M4 7h9M17 7h3M4 17h3M11 17h9", "M15 5v4M9 15v4")
    val wave = icon("M3 12h2M7 8v8M11 5v14M15 9v6M19 11v2")
    val storage = icon("M5 6.5C5 5 8 4 12 4s7 1 7 2.5v11c0 1.5-3 2.5-7 2.5s-7-1-7-2.5z", "M5 6.5c0 1.5 3 2.5 7 2.5s7-1 7-2.5")
    val person = icon("M12 4.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z", "M5 20c.8-3.5 3.6-5.5 7-5.5s6.2 2 7 5.5")
    val moon = icon("M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z")
    val speed = icon("M4.5 17a8 8 0 1 1 15 0", "M12 13l4-4.5")
    val people = icon("M9 5a3 3 0 1 0 0 6a3 3 0 1 0 0-6z", "M3 19c.6-3 3-4.8 6-4.8s5.4 1.8 6 4.8", "M16 5.3a3 3 0 0 1 0 5.4M18 14.5c1.6.6 2.7 2.2 3 4.5")
    val queue = icon("M4 6h12M4 11h12M4 16h7", "M15 14v6l5-3z")
    val share = icon("M12 4v11", "M8 8l4-4 4 4", "M5 13v5.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V13")
    val check = icon("M5 12.5l4.5 4.5L19 7.5", width = 2.6f)
    val plus = icon("M12 5v14M5 12h14")
    val minus = icon("M5 12h14")
    val shuffle = icon("M4 7h3.5c2 0 3.2 1 4.3 2.6l2.4 4.8c1.1 1.6 2.3 2.6 4.3 2.6H20", "M4 17h3.5c1.4 0 2.4-.5 3.2-1.3M13.3 8.3C14.1 7.5 15.1 7 16.5 7H20", "M17.5 4.5L20 7l-2.5 2.5M17.5 14.5L20 17l-2.5 2.5")
    val repeat = icon("M5 11V9.5A2.5 2.5 0 0 1 7.5 7H19", "M16 4l3 3-3 3", "M19 13v1.5a2.5 2.5 0 0 1-2.5 2.5H5", "M8 20l-3-3 3-3")
    val radio = icon("M12 10.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z", "M8.5 15.5a5 5 0 0 1 0-7M15.5 8.5a5 5 0 0 1 0 7", "M5.6 18.4a9 9 0 0 1 0-12.8M18.4 5.6a9 9 0 0 1 0 12.8")
    val hide = icon("M3 3l18 18", "M10.6 6.1A9.8 9.8 0 0 1 12 6c5 0 8.5 4.5 9.5 6-.5.8-1.6 2.2-3.1 3.5M6.6 7.6C4.6 8.9 3.2 10.8 2.5 12c1 1.5 4.5 6 9.5 6 1.6 0 3-.5 4.3-1.1", "M9.9 9.9a3 3 0 0 0 4.2 4.2")
    val block = icon("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z", "M6 6l12 12")
    val sparkle = icon("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16l.7 1.8 1.8.7-1.8.7L19 21l-.7-1.8-1.8-.7 1.8-.7z")
    val clock = icon("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z", "M12 7.5V12l3 2")
    val receipt = icon("M6 3.5h12v17l-2-1.3-2 1.3-2-1.3-2 1.3-2-1.3-2 1.3z", "M9 8h6M9 11.5h6M9 15h3.5")
    val bug = icon("M9 8.5a3 3 0 0 1 6 0", "M7.5 10h9v4.5a4.5 4.5 0 0 1-9 0z", "M12 10v9M4 12h3.5M16.5 12H20M5 7l2.5 2M19 7l-2.5 2M5 18.5l2.8-1.8M19 18.5l-2.8-1.8")
    val playlistAdd = icon("M4 6h11M4 11h11M4 16h6", "M17 13v7M13.5 16.5h7")
    val artist = icon("M12 4a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z", "M5 20c.8-3.5 3.6-5.5 7-5.5s6.2 2 7 5.5")
    val pin = icon("M9 4h6l-1 5 3 3v1.5H7V12l3-3z", "M12 13.5V20")
    // plugins
    val plugin = icon("M9 3v5M15 3v5", "M6 8h12v3a6 6 0 0 1-12 0z", "M12 17v4")
    val link = icon("M10 14a4.5 4.5 0 0 0 6.4 0l3-3a4.5 4.5 0 0 0-6.4-6.4l-1 1", "M14 10a4.5 4.5 0 0 0-6.4 0l-3 3a4.5 4.5 0 0 0 6.4 6.4l1-1")
    val file = icon("M6 3.5h8l4.5 4.5v12.5H6z", "M14 3.5V8h4.5")
    val trash = icon("M4.5 7h15", "M9.5 7V4.5h5V7", "M6.5 7l1 13h9l1-13", "M10.5 11v5.5M13.5 11v5.5")
    val log = icon("M5 4.5h14v15H5z", "M8.5 9h7M8.5 12h7M8.5 15h4")
    val store = icon("M4 9.5l1.5-5h13l1.5 5", "M4 9.5h16v1a2.7 2.7 0 0 1-5.3 0 2.7 2.7 0 0 1-5.4 0 2.7 2.7 0 0 1-5.3 0z", "M5.5 13v6.5h13V13")
}

@Composable
fun Icon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, contentDescription: String? = null) {
    // An xtm icon pack may replace it (meofishes icon names).
    val pack = com.ykwim.plugins.Looks.icons
    val o = if (pack.isEmpty()) null else PackNames[icon]?.let { pack[it] }
    val filter = if (o == null || o.tint) ColorFilter.tint(tint) else null
    when {
        o?.bitmap != null -> Image(o.bitmap, contentDescription, modifier.size(size), colorFilter = filter)
        else -> Image(
            painter = rememberVectorPainter(o?.vector ?: icon),
            contentDescription = contentDescription,
            colorFilter = filter,
            modifier = modifier.size(size),
        )
    }
}

/** ykwim icons by their meofishes icon-pack names (identity map: no vector hashing per frame). */
private val PackNames: java.util.IdentityHashMap<ImageVector, String> by lazy {
    java.util.IdentityHashMap<ImageVector, String>().apply {
        with(YkIcons) {
            listOf(
                play to "play", pause to "pause", next to "next", prev to "prev", shuffle to "shuffle", repeat to "repeat",
                lyrics to "lyrics", queue to "queue", home to "home", search to "search", library to "library", plugin to "plugin",
                settings to "settings", plus to "plus", close to "close", note to "note", heartFilled to "heart", heart to "heart-outline",
                back to "back", more to "more", drag to "drag", playlist to "playlist", radio to "radio", trash to "trash", check to "check",
                playNext to "play-next", down to "chevron-down", up to "chevron-up", palette to "theme", share to "export", file to "folder",
            ).forEach { (v, n) -> put(v, n) }
        }
    }
}

