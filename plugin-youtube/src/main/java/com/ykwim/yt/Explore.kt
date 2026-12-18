package com.ykwim.yt

import org.json.JSONArray
import org.json.JSONObject

/**
 * Plugin API 3 `explore`: YouTube Music's Explore tab.
 *
 * - `explore { country? }` → moods & genres, new releases, charts (with a country), top artists,
 *   new music videos and trending.
 * - `explore { id }` → one page. Ids are ours: "b:<browseId>[:<params>]" is any YouTube Music
 *   browse page (a mood, a genre, a full discography…), "chart:<CC>" is a country's charts.
 *
 * Every section is `{ title, kind, tracks|collections|artists|moods, more? }`. Chart rows carry
 * `rank` and `trend` ("up", "down", "same", "new").
 */
class Explore(private val host: Host, private val music: Music) {

    fun top(country: String): JSONObject {
        val cc = country.uppercase().ifBlank { host.country }.ifBlank { "US" }
        val (moodsPage, chartsPage, releasesPage, explorePage) = parallel(
            { music.browse("FEmusic_moods_and_genres") },
            { charts(cc) },
            { music.browse("FEmusic_new_releases") },
            { music.browse("FEmusic_explore") },
        )
        val sections = mutableListOf<JSONObject>()
        val moods = moodsPage?.let { moodGrids(it) }.orEmpty()
        sections += moods.ifEmpty { fallbackMoods() }

        // New releases: albums & singles first, then the videos.
        val releases = releasesPage?.let { music.shelves(it) }.orEmpty()
        releases.filter { it.len("collections") > 0 }.forEach {
            sections += section(it, "New releases").put("more", it.str("more").ifEmpty { "b:FEmusic_new_releases" })
        }
        chartsPage?.let { chartSections(it, cc, preview = true) }?.let { sections += it }
        val videos = (releases + explorePage?.let { music.shelves(it) }.orEmpty())
            .filter { it.len("tracks") > 0 && it.str("title").contains("video", true) }
            .distinctBy { it.str("title").lowercase().removePrefix("new ") }
        videos.forEach { sections += section(it, "New music videos", kind = "videos").put("more", it.str("more").ifEmpty { "b:FEmusic_new_releases_videos" }) }
        explorePage?.let { music.shelves(it) }.orEmpty()
            .filter { it.str("title").contains("trending", true) && it.len("tracks") > 0 }
            .forEach { sections += section(it, "Trending") }

        return obj(
            "title" to "Explore", "country" to cc,
            "countries" to countries(chartsPage),
            "sections" to sections.filter { s -> listOf("tracks", "collections", "artists", "moods").any { s.len(it) > 0 } },
        )
    }

    fun page(id: String): JSONObject {
        if (id.startsWith("chart:")) {
            val cc = id.removePrefix("chart:").uppercase().ifBlank { host.country }
            val r = charts(cc)
            val name = countries(r).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.firstOrNull { it.str("code") == cc }?.str("name") ?: if (cc == "ZZ") "Global" else cc
            return obj("title" to "Charts · $name", "country" to cc, "countries" to countries(r), "sections" to chartSections(r, cc, preview = false))
        }
        val parts = id.removePrefix("b:").split(':', limit = 2)
        val browseId = parts[0].ifEmpty { error("bad explore id") }
        val r = music.browse(browseId, parts.getOrNull(1)?.ifEmpty { null }?.let { java.net.URLDecoder.decode(it, "UTF-8") })
        val sections = moodGrids(r) + music.shelves(r).map { section(it, "") }
        return obj("title" to pageTitle(r), "sections" to sections.filter { s -> listOf("tracks", "collections", "artists", "moods").any { s.len(it) > 0 } })
    }

    // ── charts ──

    private fun charts(cc: String): JSONObject =
        music.call("browse", obj("browseId" to "FEmusic_charts", "formData" to obj("selectedValues" to arr(listOf(cc)))))

    /**
     * Chart sections. On the top page: the chart playlists and the top artists. On a chart page,
     * the top songs too (the "Top 100" playlist, ranked, with who went up and down).
     */
    private fun chartSections(r: JSONObject, cc: String, preview: Boolean): List<JSONObject> {
        val shelves = music.shelves(r)
        val out = mutableListOf<JSONObject>()
        val lists = shelves.filter { it.len("collections") > 0 && !it.str("title").contains("podcast", true) }
        if (!preview) {
            val top = lists.flatMap { it.arr("collections") }.firstOrNull { it.str("title").contains("top 100", true) }
                ?: lists.flatMap { it.arr("collections") }.firstOrNull { it.str("title").contains("top", true) }
            top?.let { t ->
                runCatching {
                    val listId = Regex("[?&]list=([A-Za-z0-9_-]+)").find(t.str("id"))?.groupValues?.get(1) ?: return@runCatching
                    val songs = music.items(music.browse("VL$listId")).filter { it.has("videoId") }
                    if (songs.isNotEmpty()) out += obj("title" to t.str("title"), "kind" to "tracks", "tracks" to songs.take(100), "chart" to true)
                }.onFailure { host.log("W:chart songs: ${it.message}") }
            }
        }
        lists.forEach { s ->
            val title = s.str("title").let { if (it.contains("video chart", true) || it.isBlank()) "Charts" else it }
            out += section(s, title, kind = "collections").apply { if (preview) put("more", "chart:$cc") }
        }
        shelves.filter { it.len("artists") > 0 }.forEach { s ->
            out += section(s, s.str("title").ifBlank { "Top artists" }, kind = "artists").apply { put("chart", true); if (preview) put("more", "chart:$cc") }
        }
        return out
    }

    /** The countries YouTube Music has charts for, from the charts page's country menu. */
    private fun countries(r: JSONObject?): JSONArray {
        val out = mutableListOf<JSONObject>()
        walk(r ?: return JSONArray()) { k, v ->
            if (k != "musicMultiSelectMenuItemRenderer") return@walk false
            val name = music.text(v.optJSONObject("title")) ?: return@walk true
            val key = runCatching { String(java.util.Base64.getDecoder().decode(java.net.URLDecoder.decode(v.str("formItemEntityKey"), "UTF-8")), Charsets.ISO_8859_1) }.getOrNull()
            val code = key?.let { Regex("menu_\\d+([A-Z]{2})").find(it)?.groupValues?.get(1) } ?: return@walk true
            out += obj("code" to code, "name" to name)
            true
        }
        return arr(out.distinctBy { it.str("code") })
    }

    // ── moods & genres ──

    /** Grids of colored tiles (moods & genres) on a page, one section per grid. */
    internal fun moodGrids(root: JSONObject): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        walk(root) { k, v ->
            if (k != "gridRenderer" && k != "musicCarouselShelfRenderer") return@walk false
            val tiles = mutableListOf<JSONObject>()
            walk(v) { kk, b -> if (kk == "musicNavigationButtonRenderer") { tile(b)?.let { tiles += it }; true } else false }
            // Explore's own "New releases / Charts / Podcasts" buttons are not moods.
            val moods = tiles.filter { !it.str("id").startsWith("b:FEmusic_") || it.str("id").startsWith("b:FEmusic_moods_and_genres_category") || it.str("id").startsWith("b:FEmusic_home:") }
            if (moods.isEmpty()) return@walk tiles.isNotEmpty()
            val title = music.text(find(v.optJSONObject("header") ?: JSONObject(), "title").firstOrNull()) ?: ""
            out += obj("title" to title.ifBlank { "Moods & genres" }, "kind" to "moods", "moods" to moods)
            true
        }
        return out
    }

    private fun tile(b: JSONObject): JSONObject? {
        val title = music.text(b.optJSONObject("buttonText")) ?: return null
        val be = find(b.optJSONObject("clickCommand"), "browseEndpoint").firstOrNull() ?: b.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint") ?: return null
        val id = music.browseRef(be) ?: return null
        val stripe = b.optJSONObject("solid")?.optLong("leftStripeColor", 0L) ?: 0L
        return obj("id" to id, "title" to title, "color" to if (stripe != 0L) color(stripe) else null)
    }

    /**
     * When YouTube Music doesn't send its moods page: the home's mood chips (Energize, Relax,
     * Focus, Workout…), which open the home filtered by that mood.
     */
    private fun fallbackMoods(): List<JSONObject> {
        val home = runCatching { music.browse("FEmusic_home") }.onFailure { host.log("W:moods: ${it.message}") }.getOrNull() ?: return emptyList()
        val moods = mutableListOf<JSONObject>()
        walk(home) { k, v ->
            if (k != "chipCloudChipRenderer") return@walk false
            val title = music.text(v.optJSONObject("text")) ?: return@walk true
            val be = find(v.optJSONObject("navigationEndpoint"), "browseEndpoint").firstOrNull() ?: v.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            val id = be?.let { music.browseRef(it) }
            if (id != null && !title.equals("Podcasts", true)) moods += obj("id" to id, "title" to title, "color" to moodColor(title))
            true
        }
        return if (moods.isEmpty()) emptyList() else listOf(obj("title" to "Moods & moments", "kind" to "moods", "moods" to moods.distinctBy { it.str("id") }))
    }

    // ── helpers ──

    private fun section(s: JSONObject, title: String, kind: String? = null): JSONObject {
        val k = kind ?: when {
            s.len("tracks") >= s.len("collections") && s.len("tracks") >= s.len("artists") && s.len("tracks") > 0 ->
                if (s.str("title").contains("video", true)) "videos" else "tracks"
            s.len("collections") >= s.len("artists") -> "collections"
            else -> "artists"
        }
        return obj(
            "title" to title.ifBlank { s.str("title") }, "kind" to k,
            "tracks" to s.optJSONArray("tracks"), "collections" to s.optJSONArray("collections"), "artists" to s.optJSONArray("artists"),
            "more" to s.str("more").ifEmpty { null },
        )
    }

    private fun pageTitle(r: JSONObject): String {
        for (key in listOf("musicHeaderRenderer", "musicImmersiveHeaderRenderer", "musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer", "musicVisualHeaderRenderer")) {
            find(r.optJSONObject("header") ?: r, key).firstOrNull()?.let { h -> music.text(h.optJSONObject("title"))?.let { return it } }
        }
        return ""
    }

    private fun JSONObject.len(k: String) = optJSONArray(k)?.length() ?: 0
    private fun JSONObject.arr(k: String): List<JSONObject> = optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    /** Runs the requests at the same time; a failed one is null. */
    private fun parallel(vararg jobs: () -> JSONObject): List<JSONObject?> {
        val out = arrayOfNulls<JSONObject>(jobs.size)
        val threads = jobs.mapIndexed { i, f ->
            Thread({ out[i] = runCatching(f).onFailure { host.log("W:explore: ${it.message}") }.getOrNull() }, "yt-explore-$i").apply { isDaemon = true; start() }
        }
        val until = System.currentTimeMillis() + 20_000
        threads.forEach { it.join((until - System.currentTimeMillis()).coerceAtLeast(1)) }
        return out.toList()
    }

    companion object {
        /** ARGB int (YouTube's stripe colors) → "#RRGGBB". */
        fun color(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)

        private val palette = listOf("#F2A93B", "#E8505B", "#7C5CFA", "#2EC4B6", "#3A86FF", "#FF7F50", "#8AC926", "#FF006E", "#6A4C93", "#1982C4")
        private val known = mapOf(
            "energize" to "#F2A93B", "workout" to "#E8505B", "relax" to "#2EC4B6", "commute" to "#3A86FF", "feel good" to "#FFB703",
            "party" to "#FF006E", "focus" to "#7C5CFA", "romance" to "#FF5D8F", "sleep" to "#4361EE", "sad" to "#577590", "chill" to "#43AA8B",
        )

        fun moodColor(title: String): String = known[title.lowercase()] ?: palette[Math.floorMod(title.lowercase().hashCode(), palette.size)]
    }
}

