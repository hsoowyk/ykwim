package com.ykwim.plugins

import com.ykwim.data.Repo
import com.ykwim.lyrics.LyricLine
import com.ykwim.lyrics.LyricWord
import com.ykwim.lyrics.LyricsDoc
import com.ykwim.lyrics.Parse
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory as Q
import kotlin.math.abs

/** Title/artist matching (ported from meofishes), YouTube lookups and lyric parsing for plugins. */
object Match {
    private val nonAlnum = Regex("""[^\p{L}\p{N}]+""")
    private val bracketed = Regex("""\s*[(\[【].*?[)\]】]""")
    private val featPart = Regex("""(?i)\s+(feat\.?|ft\.?|featuring)\s.*$""")

    private fun norm(s: String) = nonAlnum.replace(featPart.replace(s.lowercase(), ""), " ").trim()

    /** Removes "(Official Video)", "[Remastered]", "feat. X"… */
    fun cleanTitle(s0: String): String {
        var s = featPart.replace(bracketed.replace(s0, ""), "")
        val i = s.indexOf(" | ")
        if (i > 0) s = s.substring(0, i)
        return s.trim()
    }

    /** The first credited artist. */
    fun primaryArtist(s0: String): String {
        var s = s0.removeSuffix(" - Topic")
        for (sep in listOf(",", " & ", " x ", " feat", " ft.", ";", "、", "/")) {
            val i = s.lowercase().indexOf(sep)
            if (i > 0) s = s.substring(0, i)
        }
        return s.trim()
    }

    /** How well a candidate fits (0..1+). */
    fun score(qTitle: String, qArtist: String, qDurMs: Long, title: String, artist: String, durMs: Long): Double {
        val qt = norm(cleanTitle(qTitle)); val ct = norm(cleanTitle(title))
        val qa = norm(qArtist); val ca = norm(artist.removeSuffix(" - Topic"))
        var score = when {
            qt == ct -> 0.5
            ct.contains(qt) || qt.contains(ct) -> 0.35
            else -> 0.5 * overlap(qt, ct)
        }
        val pa = norm(primaryArtist(qArtist))
        score += if (qa == ca || (pa.isNotEmpty() && ca.contains(pa))) 0.35 else 0.35 * overlap(qa, ca)
        if (qDurMs > 0 && durMs > 0) {
            val d = abs(qDurMs - durMs) / 1000.0
            score += when { d <= 2 -> 0.15; d <= 5 -> 0.08; d > 20 -> -0.3; else -> 0.0 }
        } else score += 0.05
        return score
    }

    private fun overlap(a: String, b: String): Double {
        val ta = a.split(' ').filter { it.isNotEmpty() }; val tb = b.split(' ').filter { it.isNotEmpty() }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        return ta.count { it in tb }.toDouble() / ta.size
    }

    private val ytId = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\.be/|music\.youtube\.com/watch\?(?:.*&)?v=)([A-Za-z0-9_-]{11})""")

    /** The video id inside a YouTube URL, or "". */
    fun youtubeId(url: String): String = ytId.find(url)?.groupValues?.get(1).orEmpty()

    fun looksLikePage(u: String): Boolean {
        val l = u.lowercase()
        return listOf("youtube.com/", "youtu.be/", "soundcloud.com/", "bandcamp.com/").any { l.contains(it) }
    }

    private val yt get() = ServiceList.YouTube

    /** YouTube search (one request, songs filter unless [site] says videos). Blocking. */
    fun youtubeSearch(query: String, limit: Int, site: String = "ytmusic"): List<PTrack> {
        val filter = if (site == "youtube") Q.VIDEOS else Q.MUSIC_SONGS
        val items = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query, listOf(filter), "")).relatedItems
        return items.filterIsInstance<StreamInfoItem>().take(limit.coerceIn(1, 50)).map { it.toTrack() }
    }

    fun youtubePlaylist(url: String, limit: Int): List<PTrack> =
        PlaylistInfo.getInfo(yt, url).relatedItems.take(limit.coerceIn(1, 200)).map { it.toTrack() }

    private fun StreamInfoItem.toTrack(): PTrack {
        val id = runCatching { Repo.idFromUrl(url) }.getOrDefault(youtubeId(url))
        return PTrack(
            id = id, source = "youtube", title = name, artist = uploaderName.orEmpty().removeSuffix(" - Topic"),
            durationMs = duration.coerceAtLeast(0) * 1000, cover = Repo.bigThumb(thumbnails),
            streamUrl = "https://www.youtube.com/watch?v=$id", videoId = id,
        )
    }

    /** Find a metadata-only track on YouTube and return its video id. Blocking. */
    fun matchYoutube(t: PTrack): String? {
        if (t.videoId.isNotEmpty()) return t.videoId
        youtubeId(t.streamUrl).takeIf { it.isNotEmpty() }?.let { return it }
        val q = listOf(primaryArtist(t.artist), cleanTitle(t.title)).filter { it.isNotBlank() }.joinToString(" ")
        val found = runCatching { youtubeSearch(q, 8) }.getOrDefault(emptyList())
            .ifEmpty { runCatching { youtubeSearch(q, 8, "youtube") }.getOrDefault(emptyList()) }
        val best = found.maxByOrNull { score(t.title, t.artist, t.durationMs, it.title, it.artist, it.durationMs) } ?: return null
        val s = score(t.title, t.artist, t.durationMs, best.title, best.artist, best.durationMs)
        com.ykwim.util.Log.d("plugin", "match \"$q\" → ${best.videoId} ${best.artist} – ${best.title} (score ${"%.2f".format(s)})")
        return if (s >= 0.4) best.videoId else null
    }

    // ------------------------------------------------------------ lyrics

    private val lrcStamp = Regex("""\[\d+:\d+""")
    private val wordLine = Regex("""(?m)^\[\d+,\d+]""")

    /** Parse lyric text in a meofishes format (ttml, lrc, krc, yrc, plain, auto/""). */
    fun parseLyrics(format: String, content: String, source: String): LyricsDoc? {
        val f = format.lowercase().trim()
        return when (f) {
            "ttml" -> Parse.ttml(content, source)
            "lrc", "enhanced", "elrc" -> Parse.lrc(content, source)
            "krc" -> Parse.krc(content, source)
            "yrc" -> Parse.yrc(content, source)
            "plain", "text", "txt" -> Parse.plain(content, source)
            else -> {
                val t = content.trimStart()
                when {
                    t.startsWith("<") -> runCatching { Parse.ttml(t, source) }.getOrNull()
                    wordLine.containsMatchIn(t) -> if (t.contains('<')) Parse.krc(t, source) else Parse.yrc(t, source)
                    lrcStamp.containsMatchIn(t) -> Parse.lrc(t, source)
                    else -> null
                } ?: Parse.plain(t, source)
            }
        }
    }

    /** Lyrics already structured as {lines:[{start,end,text,words}]}. */
    fun structuredLyrics(o: JsonObject, source: String): LyricsDoc? {
        val lines = o["lines"].arr()?.mapNotNull { l ->
            val text = l["text"].text()
            val start = (l["start"] ?: l["startMs"] ?: l["time"]).text().toDoubleOrNull()?.toLong() ?: 0
            val end = (l["end"] ?: l["endMs"]).text().toDoubleOrNull()?.toLong() ?: 0
            val words = l["words"].arr()?.map { w ->
                LyricWord(w["text"].text(), (w["start"] ?: w["startMs"]).text().toDoubleOrNull()?.toLong() ?: 0, (w["end"] ?: w["endMs"]).text().toDoubleOrNull()?.toLong() ?: 0)
            }.orEmpty()
            if (text.isBlank() && words.isEmpty()) null else LyricLine(start, end, text.ifBlank { words.joinToString("") { it.text }.trim() }, words)
        }.orEmpty()
        if (lines.isEmpty()) return null
        val fixed = lines.mapIndexed { i, l -> if (l.end > l.start) l else l.copy(end = lines.getOrNull(i + 1)?.start ?: (l.start + 5000)) }
        return LyricsDoc(source, fixed, synced = fixed.any { it.start > 0 }, wordSynced = fixed.any { it.words.isNotEmpty() })
    }

    private val krcKey = intArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206, 210, 110, 105)

    /** Kugou's encrypted KRC (base64) → text. */
    fun decodeKrc(b64: String): String {
        val raw = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        val body = raw.copyOfRange(4, raw.size)
        for (i in body.indices) body[i] = (body[i].toInt() xor krcKey[i % 16]).toByte()
        return java.util.zip.InflaterInputStream(body.inputStream()).readBytes().toString(Charsets.UTF_8)
    }

    fun lyricsToJson(doc: LyricsDoc): JsonElement = Manifest.json.encodeToJsonElement(LyricsDoc.serializer(), doc)
}
