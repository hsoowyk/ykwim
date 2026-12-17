package com.ykwim.plugins

import android.graphics.BitmapFactory
import android.util.Xml
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonObject
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * What `ani` and `xtm` plugins change in the interface.
 *
 * **xtm icon packs** (meofishes format): a folder with `<name>.svg` or `<name>.png` per icon,
 * using meofishes' icon names. SVGs made of paths and basic shapes are turned into vectors.
 *
 * **ani** plugins: `animations` points at a JSON file
 * `{ "speed": 1.0, "transition": "fade|slide|zoom|none", "duration": 220, "easing": "name" | [x1,y1,x2,y2] }`
 * — or at a meofishes CSS file, from which `-meo-transition`, `-meo-transition-duration`,
 * `-meo-transition-easing` and `-meo-speed` are read. `easings` names cubic-bezier curves.
 */
object Looks {
    class Icon(val vector: ImageVector?, val bitmap: ImageBitmap?, val tint: Boolean)
    data class Ani(val speed: Float = 1f, val transition: String = "slide", val durationMs: Int = 220, val easing: List<Float>? = null, val from: String = "")

    /** Icon pack in use: meofishes icon name → icon. Snapshot state, so icons recompose. */
    var icons by mutableStateOf<Map<String, Icon>>(emptyMap()); private set
    var ani by mutableStateOf(Ani()); private set

    private var appliedPack = "\u0000"
    private var appliedAni = "\u0000"

    fun apply(enabled: List<Plugin>, iconPack: String) {
        val pack = enabled.firstOrNull { it.id == iconPack && it.manifest.icons.isNotEmpty() }
        val packKey = pack?.let { it.id + it.manifest.version } ?: ""
        if (packKey != appliedPack) {
            appliedPack = packKey
            icons = pack?.let { runCatching { loadIcons(it) }.onFailure { e -> it.log.add('E', "Icon pack: ${e.message}") }.getOrNull() }.orEmpty()
            pack?.log?.add('I', "Icon pack: ${icons.size} icons")
        }
        val anis = enabled.filter { Manifest.T_ANI in it.manifest.kinds && it.manifest.animations.isNotEmpty() }
        val aniKey = anis.joinToString { it.id + it.manifest.version }
        if (aniKey != appliedAni) {
            appliedAni = aniKey
            ani = anis.fold(Ani()) { acc, p -> runCatching { loadAni(p, acc) }.onFailure { e -> p.log.add('E', "Animations: ${e.message}") }.getOrDefault(acc) }
        }
    }

    // ── icons ──

    private fun loadIcons(p: Plugin): Map<String, Icon> {
        val dir = File(p.dir, p.manifest.icons)
        require(dir.canonicalPath.startsWith(p.dir.canonicalPath)) { "icons folder leaves the plugin" }
        val out = HashMap<String, Icon>()
        dir.listFiles().orEmpty().forEach { f ->
            val name = f.nameWithoutExtension
            when (f.extension.lowercase()) {
                "svg" -> runCatching { svg(f.readText()) }.onFailure { p.log.add('W', "${f.name}: ${it.message}") }.getOrNull()?.let { out[name] = Icon(it, null, p.manifest.iconsTint) }
                "png", "webp" -> BitmapFactory.decodeFile(f.path)?.let { out[name] = Icon(null, it.asImageBitmap(), p.manifest.iconsTint) }
            }
        }
        return out
    }

    /** Paths, circles, rects, lines, polylines and polygons; fill/stroke from the element or the root. */
    private fun svg(text: String): ImageVector {
        val x = Xml.newPullParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); setInput(text.reader()) }
        var b: ImageVector.Builder? = null
        val styles = ArrayDeque<Map<String, String>>()
        fun attrs() = (0 until x.attributeCount).associate { x.getAttributeName(it) to x.getAttributeValue(it) } +
            (x.getAttributeValue(null, "style")?.split(';')?.mapNotNull { s -> s.split(':', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }?.toMap().orEmpty())
        fun num(s: String?) = s?.trim()?.removeSuffix("px")?.toFloatOrNull()
        while (x.next() != XmlPullParser.END_DOCUMENT) {
            when (x.eventType) {
                XmlPullParser.START_TAG -> {
                    val a = attrs()
                    val inherited = (styles.lastOrNull() ?: emptyMap()) + a.filterKeys { it in setOf("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-rule") }
                    styles.addLast(inherited)
                    if (x.name == "svg") {
                        val vb = a["viewBox"]?.split(Regex("[ ,]+"))?.mapNotNull { it.toFloatOrNull() }
                        val w = vb?.getOrNull(2) ?: num(a["width"]) ?: 24f
                        val h = vb?.getOrNull(3) ?: num(a["height"]) ?: 24f
                        b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = w, viewportHeight = h)
                        continue
                    }
                    val d = when (x.name) {
                        "path" -> a["d"]
                        "circle" -> { val cx = num(a["cx"]) ?: 0f; val cy = num(a["cy"]) ?: 0f; val r = num(a["r"]) ?: 0f; "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z" }
                        "ellipse" -> { val cx = num(a["cx"]) ?: 0f; val cy = num(a["cy"]) ?: 0f; val rx = num(a["rx"]) ?: 0f; val ry = num(a["ry"]) ?: 0f; "M${cx - rx} ${cy}a$rx $ry 0 1 0 ${2 * rx} 0a$rx $ry 0 1 0 ${-2 * rx} 0z" }
                        "rect" -> { val rx0 = num(a["x"]) ?: 0f; val ry0 = num(a["y"]) ?: 0f; val w = num(a["width"]) ?: 0f; val h = num(a["height"]) ?: 0f; val r = num(a["rx"]) ?: num(a["ry"]) ?: 0f
                            if (r <= 0f) "M$rx0 ${ry0}h${w}v${h}h${-w}z"
                            else "M${rx0 + r} ${ry0}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z" }
                        "line" -> "M${num(a["x1"]) ?: 0f} ${num(a["y1"]) ?: 0f}L${num(a["x2"]) ?: 0f} ${num(a["y2"]) ?: 0f}"
                        "polyline", "polygon" -> a["points"]?.trim()?.split(Regex("[ ,]+"))?.chunked(2)?.filter { it.size == 2 }?.joinToString("L", "M") { "${it[0]} ${it[1]}" }?.let { if (x.name == "polygon") it + "z" else it }
                        else -> null
                    }
                    if (d != null && b != null) {
                        val fill = inherited["fill"] ?: "black"
                        val stroke = inherited["stroke"]
                        b.addPath(
                            pathData = addPathNodes(d),
                            pathFillType = if (inherited["fill-rule"] == "evenodd") androidx.compose.ui.graphics.PathFillType.EvenOdd else androidx.compose.ui.graphics.PathFillType.NonZero,
                            fill = if (fill == "none") null else SolidColor(Color.Black),
                            stroke = if (stroke == null || stroke == "none") null else SolidColor(Color.Black),
                            strokeLineWidth = num(inherited["stroke-width"]) ?: 1f,
                            strokeLineCap = when (inherited["stroke-linecap"]) { "round" -> StrokeCap.Round; "square" -> StrokeCap.Square; else -> StrokeCap.Butt },
                            strokeLineJoin = when (inherited["stroke-linejoin"]) { "round" -> StrokeJoin.Round; "bevel" -> StrokeJoin.Bevel; else -> StrokeJoin.Miter },
                        )
                    }
                }
                XmlPullParser.END_TAG -> styles.removeLastOrNull()
            }
        }
        return (b ?: error("not an SVG")).build()
    }

    // ── animations ──

    private fun loadAni(p: Plugin, base: Ani): Ani {
        val f = File(p.dir, p.manifest.animations)
        require(f.canonicalPath.startsWith(p.dir.canonicalPath)) { "animations file leaves the plugin" }
        val text = f.readText()
        val easings = p.manifest.easings
        fun easing(v: String?): List<Float>? = v?.trim()?.let { e ->
            easings[e]?.takeIf { it.size == 4 }
                ?: Regex("""cubic-bezier\(([^)]*)\)""").find(e)?.groupValues?.get(1)?.split(',')?.mapNotNull { it.trim().toFloatOrNull() }?.takeIf { it.size == 4 }
                ?: when (e) { "linear" -> listOf(0f, 0f, 1f, 1f); "ease" -> listOf(.25f, .1f, .25f, 1f); "ease-in" -> listOf(.42f, 0f, 1f, 1f); "ease-out" -> listOf(0f, 0f, .58f, 1f); "ease-in-out" -> listOf(.42f, 0f, .58f, 1f); else -> null }
        }
        fun ms(v: String?) = v?.trim()?.let { s -> if (s.endsWith("ms")) s.removeSuffix("ms").toFloatOrNull()?.toInt() else s.removeSuffix("s").toFloatOrNull()?.let { (it * 1000).toInt() } }
        return if (text.trimStart().startsWith("{")) {
            val o = Manifest.json.parseToJsonElement(text) as JsonObject
            base.copy(
                speed = o["speed"].text().toFloatOrNull() ?: base.speed,
                transition = o["transition"].text().ifEmpty { base.transition },
                durationMs = o["duration"].text().toFloatOrNull()?.toInt() ?: base.durationMs,
                easing = o["easing"]?.let { e -> e.arr()?.mapNotNull { it.text().toFloatOrNull() }?.takeIf { it.size == 4 } ?: easing(e.text()) } ?: base.easing,
                from = p.name,
            )
        } else {
            fun prop(name: String) = Regex("""$name\s*:\s*([^;}]+)""").findAll(text).lastOrNull()?.groupValues?.get(1)?.trim()
            base.copy(
                speed = prop("-meo-speed")?.toFloatOrNull() ?: prop("-meo-animation-speed")?.toFloatOrNull() ?: base.speed,
                transition = prop("-meo-transition")?.split(' ')?.first() ?: base.transition,
                durationMs = ms(prop("-meo-transition-duration")) ?: base.durationMs,
                easing = easing(prop("-meo-transition-easing")) ?: base.easing,
                from = p.name,
            )
        }
    }
}
