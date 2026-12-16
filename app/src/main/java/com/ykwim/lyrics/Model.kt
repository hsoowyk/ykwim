package com.ykwim.lyrics

import kotlinx.serialization.Serializable

@Serializable
data class LyricWord(val text: String, val start: Long, val end: Long)

@Serializable
data class LyricLine(val start: Long, val end: Long, val text: String, val words: List<LyricWord> = emptyList())

@Serializable
data class LyricsDoc(
    val source: String,
    val lines: List<LyricLine>,
    /** Lines carry timestamps. */
    val synced: Boolean,
    /** Lines carry per-word timestamps. */
    val wordSynced: Boolean,
) {
    val rank get() = if (wordSynced) 2 else if (synced) 1 else 0
}

/** Lyric file parsers: LRC (incl. enhanced), NetEase YRC, Kugou KRC, TTML. */
object Parse {
    private val lrcTime = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
    private val enhanced = Regex("""<(\d+):(\d+)(?:[.:](\d+))?>""")

    private fun ms(m: String, s: String, frac: String?): Long {
        val f = frac?.let { (it + "00").take(3).toLong() } ?: 0
        return m.toLong() * 60_000 + s.toLong() * 1000 + f
    }

    fun lrc(text: String, source: String): LyricsDoc? {
        val raw = mutableListOf<Pair<Long, String>>()
        text.lineSequence().forEach { line ->
            val stamps = lrcTime.findAll(line).toList()
            if (stamps.isEmpty()) return@forEach
            val body = line.substring(stamps.last().range.last + 1).trim()
            stamps.forEach { m -> raw += ms(m.groupValues[1], m.groupValues[2], m.groupValues[3].ifEmpty { null }) to body }
        }
        if (raw.isEmpty()) return null
        raw.sortBy { it.first }
        var anyWords = false
        val lines = raw.mapIndexed { i, (start, body) ->
            val end = raw.getOrNull(i + 1)?.first ?: (start + 5000)
            val tags = enhanced.findAll(body).toList()
            if (tags.isNotEmpty()) {
                anyWords = true
                val words = tags.mapIndexed { j, t ->
                    val ws = ms(t.groupValues[1], t.groupValues[2], t.groupValues[3].ifEmpty { null })
                    val txt = body.substring(t.range.last + 1, tags.getOrNull(j + 1)?.range?.first ?: body.length)
                    val we = tags.getOrNull(j + 1)?.let { n -> ms(n.groupValues[1], n.groupValues[2], n.groupValues[3].ifEmpty { null }) } ?: end
                    LyricWord(txt, ws, we)
                }.filter { it.text.isNotEmpty() }
                LyricLine(start, end, words.joinToString("") { it.text }.trim(), words)
            } else LyricLine(start, end, body)
        }.filter { it.text.isNotBlank() }
        return LyricsDoc(source, lines, synced = true, wordSynced = anyWords)
    }

    private val yrcLine = Regex("""^\[(\d+),(\d+)]""")
    private val yrcWord = Regex("""\((\d+),(\d+),\d+\)""")

    /** NetEase YRC: [lineStart,lineDur](wordStart,wordDur,0)word… (absolute times). */
    fun yrc(text: String, source: String): LyricsDoc? = wordFormat(text, source, yrcWord, absolute = true)

    private val krcWord = Regex("""<(\d+),(\d+),\d+>""")

    /** Kugou KRC: [lineStart,lineDur]<offset,dur,0>word… (offsets relative to the line). */
    fun krc(text: String, source: String): LyricsDoc? = wordFormat(text, source, krcWord, absolute = false)

    private fun wordFormat(text: String, source: String, wordRe: Regex, absolute: Boolean): LyricsDoc? {
        val lines = text.lineSequence().mapNotNull { line ->
            val head = yrcLine.find(line) ?: return@mapNotNull null
            val ls = head.groupValues[1].toLong()
            val ld = head.groupValues[2].toLong()
            val body = line.substring(head.range.last + 1)
            val tags = wordRe.findAll(body).toList()
            val words = tags.mapIndexed { j, t ->
                val ws = t.groupValues[1].toLong() + if (absolute) 0 else ls
                val wd = t.groupValues[2].toLong()
                LyricWord(body.substring(t.range.last + 1, tags.getOrNull(j + 1)?.range?.first ?: body.length), ws, ws + wd)
            }.filter { it.text.isNotEmpty() }
            // Kugou opens with tiny credit lines ("Lyrics by…"); they last a few ms.
            if (words.isEmpty() || ld <= 100) null else LyricLine(ls, ls + ld, words.joinToString("") { it.text }.trim(), words)
        }.filter { it.text.isNotBlank() }.toList()
        return if (lines.isEmpty()) null else LyricsDoc(source, lines, synced = true, wordSynced = true)
    }

    /** TTML (Apple-style, used by Better Lyrics): <p begin end><span begin end>word</span>…</p>. */
    fun ttml(xml: String, source: String): LyricsDoc? {
        val parser = android.util.Xml.newPullParser()
        parser.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(xml.reader())
        val lines = mutableListOf<LyricLine>()
        var inP = false; var pStart = 0L; var pEnd = 0L
        var words = mutableListOf<LyricWord>()
        var spanStart = -1L; var spanEnd = -1L; var spanDepth = 0; var skipDepth = 0
        val pText = StringBuilder()
        var ev = parser.eventType
        while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            when (ev) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':')
                    val role = parser.getAttributeValue(null, "ttm:role") ?: ""
                    if (name == "p") {
                        inP = true; words = mutableListOf(); pText.clear()
                        pStart = time(parser.getAttributeValue(null, "begin")); pEnd = time(parser.getAttributeValue(null, "end"))
                    } else if (name == "span" && inP) {
                        if (skipDepth > 0 || role.startsWith("x-bg") || role == "x-translation" || role == "x-roman") skipDepth++
                        else {
                            spanDepth++
                            parser.getAttributeValue(null, "begin")?.let { spanStart = time(it); spanEnd = time(parser.getAttributeValue(null, "end")) }
                        }
                    }
                }
                org.xmlpull.v1.XmlPullParser.TEXT -> if (inP && skipDepth == 0) {
                    val t = parser.text
                    if (spanDepth > 0 && spanStart >= 0 && t.isNotBlank()) words += LyricWord(t, spanStart, spanEnd)
                    else if (t.isNotEmpty() && t.isBlank() && words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                        val l = words.removeAt(words.lastIndex); words += l.copy(text = l.text + " ")
                    } else if (spanDepth == 0 && t.isNotBlank()) pText.append(t)
                }
                org.xmlpull.v1.XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':')
                    if (name == "span" && inP) { if (skipDepth > 0) skipDepth-- else { spanDepth--; if (spanDepth == 0) spanStart = -1 } }
                    if (name == "p" && inP) {
                        inP = false
                        val text = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else pText.toString().trim()
                        if (text.isNotBlank()) lines += LyricLine(pStart, pEnd, text, words.toList())
                    }
                }
            }
            ev = parser.next()
        }
        if (lines.isEmpty()) return null
        return LyricsDoc(source, lines, synced = lines.any { it.start > 0 }, wordSynced = lines.any { it.words.isNotEmpty() })
    }

    /** "1:02.345", "00:01:02.345", "62.345s", "62345ms". */
    fun time(v: String?): Long {
        if (v.isNullOrBlank()) return 0
        val s = v.trim()
        if (s.endsWith("ms")) return s.dropLast(2).toDoubleOrNull()?.toLong() ?: 0
        if (s.endsWith("s")) return ((s.dropLast(1).toDoubleOrNull() ?: 0.0) * 1000).toLong()
        val parts = s.split(':')
        var sec = 0.0
        parts.forEach { sec = sec * 60 + (it.toDoubleOrNull() ?: 0.0) }
        return (sec * 1000).toLong()
    }

    fun plain(text: String, source: String): LyricsDoc? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(0, 0, it) }
        return if (lines.isEmpty()) null else LyricsDoc(source, lines, synced = false, wordSynced = false)
    }
}
