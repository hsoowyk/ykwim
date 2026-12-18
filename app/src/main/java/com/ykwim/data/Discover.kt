package com.ykwim.data

import com.ykwim.plugins.Cap
import com.ykwim.plugins.PArtist
import com.ykwim.plugins.PCollection
import com.ykwim.plugins.PTrack
import com.ykwim.plugins.Plugins
import com.ykwim.plugins.arr
import com.ykwim.plugins.get
import com.ykwim.plugins.text
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.ConcurrentHashMap

/** A mood or genre tile. [id] opens it in Explore. */
data class Mood(val id: String, val title: String, val color: Long?)

data class ExploreSection(
    val title: String,
    val kind: String,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val moods: List<Mood> = emptyList(),
    /** Explore id of the full list ("See all"). */
    val more: String = "",
    val chart: Boolean = false,
    /** Chart moves by song id: "up", "down", "same", "new". */
    val trend: Map<String, String> = emptyMap(),
)

data class ExplorePage(val title: String, val country: String, val countries: List<Pair<String, String>>, val sections: List<ExploreSection>)

/**
 * Plugin API 3 `explore`: moods & genres, charts, new releases (from the first plugin that can).
 * Cached for 30 minutes per page.
 */
object Discover {
    private val cache = ConcurrentHashMap<String, Pair<Long, ExplorePage>>()

    fun available() = Plugins.providers(Cap.EXPLORE).isNotEmpty()

    suspend fun page(id: String = "", country: String = ""): ExplorePage? {
        val key = "$id|$country"
        cache[key]?.takeIf { System.currentTimeMillis() - it.first < 30 * 60_000 }?.let { return it.second }
        for (p in Plugins.providers(Cap.EXPLORE)) {
            val params = JsonObject(buildMap {
                if (id.isNotEmpty()) put("id", JsonPrimitive(id))
                if (country.isNotEmpty()) put("country", JsonPrimitive(country))
            })
            val r = Plugins.call(p.id, "explore", params) ?: continue
            val page = parse(r, p.id)
            if (page.sections.isEmpty()) continue
            cache[key] = System.currentTimeMillis() to page
            return page
        }
        return null
    }

    private fun parse(e: JsonElement, source: String): ExplorePage {
        val sections = e["sections"].arr().orEmpty().map { s ->
            val tracks = s["tracks"].arr().orEmpty().mapNotNull { t -> PTrack.from(t, source)?.let { pt -> Repo.song(pt.copy(source = source)) to t["trend"].text() } }
            ExploreSection(
                title = s["title"].text(),
                kind = s["kind"].text(),
                songs = tracks.map { it.first },
                albums = s["collections"].arr().orEmpty().mapNotNull { PCollection.from(it, source) }.map(Repo::album),
                artists = s["artists"].arr().orEmpty().mapNotNull { PArtist.from(it, source) }.map(Repo::artist),
                moods = s["moods"].arr().orEmpty().mapNotNull { m ->
                    val mid = m["id"].text().ifEmpty { return@mapNotNull null }
                    Mood(mid, m["title"].text(), m["color"].text().removePrefix("#").toLongOrNull(16)?.let { 0xFF000000 or it })
                },
                more = s["more"].text(),
                chart = s["chart"].text() == "true",
                trend = tracks.filter { it.second.isNotEmpty() }.associate { it.first.id to it.second },
            )
        }
        val countries = e["countries"].arr().orEmpty().map { it["code"].text() to it["name"].text() }.filter { it.first.isNotEmpty() }
        return ExplorePage(e["title"].text().ifEmpty { "Explore" }, e["country"].text(), countries, sections)
    }
}
