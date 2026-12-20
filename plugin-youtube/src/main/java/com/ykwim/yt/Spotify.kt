package com.ykwim.yt

import org.json.JSONObject

/**
 * Spotify links: reads the public embed page of a playlist, album or track (no account). The
 * tracks carry only title, artist and length; ykwim finds them on YouTube when they play.
 */
object Spotify {
    private val LINK = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)|spotify:(playlist|album|track):([A-Za-z0-9]+)""")
    /** Collection ids: "spotify:album:ID" (and "album:ID" from the old Spotify links plugin). */
    private val COLLECTION = Regex("""^(?:spotify:)?(playlist|album):([A-Za-z0-9]+)$""")
    private val NEXT_DATA = Regex("""<script id="__NEXT_DATA__" type="application/json">([\s\S]*?)</script>""")

    fun isLink(url: String) = LINK.containsMatchIn(url)
    fun isCollection(id: String) = COLLECTION.matches(id)

    fun link(url: String): JSONObject? {
        val m = LINK.find(url) ?: return null
        val type = m.groupValues[1].ifEmpty { m.groupValues[3] }
        val id = m.groupValues[2].ifEmpty { m.groupValues[4] }
        val e = entity(type, id)
        if (type == "track") return obj("track" to track(e, e.str("uri").ifEmpty { "spotify:track:$id" }, "", cover(e)))
        return obj("collection" to obj("id" to "spotify:$type:$id", "kind" to if (type == "album") "album" else "playlist",
            "title" to name(e), "subtitle" to clean(e.str("subtitle")), "cover" to cover(e)))
    }

    fun open(collectionId: String): JSONObject {
        val (type, id) = COLLECTION.find(collectionId)?.destructured ?: error("not a Spotify collection")
        val e = entity(type, id)
        val art = cover(e)
        val album = type == "album"
        val list = e.optJSONArray("trackList")
        val tracks = (0 until (list?.length() ?: 0)).mapNotNull { list!!.optJSONObject(it) }.map { t ->
            obj("id" to t.str("uri"), "title" to t.str("title"), "artist" to clean(t.str("subtitle")), "durationMs" to t.optLong("duration"),
                "album" to if (album) name(e) else null, "cover" to if (album) art else null)
        }
        return obj("title" to name(e), "subtitle" to clean(e.str("subtitle")), "cover" to art, "tracks" to tracks)
    }

    private fun entity(type: String, id: String): JSONObject {
        val r = Net.get("https://open.spotify.com/embed/$type/$id")
        if (r.code != 200) error("Spotify said ${r.code}")
        val json = NEXT_DATA.find(r.body)?.groupValues?.get(1) ?: error("Spotify changed its page")
        return JSONObject(json).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state").getJSONObject("data").getJSONObject("entity")
    }

    private fun track(e: JSONObject, id: String, album: String, cover: String) =
        obj("id" to id, "title" to name(e), "artist" to artists(e), "durationMs" to e.optLong("duration"), "album" to album.ifEmpty { null }, "cover" to cover)

    private fun name(e: JSONObject) = e.str("name").ifEmpty { e.str("title") }
    private fun clean(s: String) = s.replace('\u00a0', ' ')

    private fun artists(e: JSONObject): String {
        val a = e.optJSONArray("artists")
        if (a != null && a.length() > 0) return (0 until a.length()).joinToString(", ") { a.optJSONObject(it)?.str("name").orEmpty() }
        return clean(e.str("subtitle"))
    }

    /** The biggest picture: coverArt.sources (older pages) or visualIdentity.image. */
    private fun cover(e: JSONObject): String {
        val all = listOfNotNull(e.optJSONObject("coverArt")?.optJSONArray("sources"), e.optJSONObject("visualIdentity")?.optJSONArray("image"))
            .flatMap { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
            .filter { it.str("url").isNotEmpty() }
        return all.maxByOrNull { maxOf(it.optInt("maxHeight"), it.optInt("height"), it.optInt("maxWidth"), it.optInt("width")) }?.str("url").orEmpty()
    }
}
