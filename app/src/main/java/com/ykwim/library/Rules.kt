package com.ykwim.library

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * What the library knows about one song. `null` (or an empty list) means unknown: streamed songs
 * know their title, artist and duration; plugins and, later, local-file tags fill the rest
 * (album, genre, year, BPM, key…). Rules on an unknown field don't match.
 */
data class Facts(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val albumArtist: String? = null,
    val genres: List<String> = emptyList(),
    val composers: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val year: Int? = null,
    /** Real listens (0 when never played: always known). */
    val plays: Int = 0,
    val skips: Int = 0,
    /** 1–5 stars, null when not rated. */
    val rating: Int? = null,
    val bpm: Double? = null,
    /** Musical key, canonical ("A minor"); see [MusicKey]. */
    val key: String? = null,
    val addedAt: Long? = null,
    /** null = never played (that is known: it was never played). */
    val lastPlayed: Long? = null,
    val firstPlayed: Long? = null,
    /** Plugin id the song comes from, and its display name. */
    val source: String? = null,
    val sourceName: String? = null,
    /** ISO 639-1 code when known ("pt"). */
    val language: String? = null,
    val durationSec: Long? = null,
    val downloaded: Boolean = false,
    val favorite: Boolean = false,
    val folder: String? = null,
)

enum class FieldType { TEXT, NUMBER, DURATION, DATE, KEY, BOOL }

/** A field rules and searches can test. [words] are its names in the search syntax (`artist:`). */
enum class Field(val label: String, val type: FieldType, val words: List<String>) {
    ANY("Any text", FieldType.TEXT, listOf("any", "text")),
    TITLE("Title", FieldType.TEXT, listOf("title", "song", "name")),
    ARTIST("Artist", FieldType.TEXT, listOf("artist", "by")),
    ALBUM("Album", FieldType.TEXT, listOf("album")),
    ALBUM_ARTIST("Album artist", FieldType.TEXT, listOf("albumartist", "aa")),
    GENRE("Genre", FieldType.TEXT, listOf("genre")),
    COMPOSER("Composer", FieldType.TEXT, listOf("composer", "writer")),
    MOOD("Mood", FieldType.TEXT, listOf("mood")),
    TAG("Tag", FieldType.TEXT, listOf("tag")),
    LANGUAGE("Language", FieldType.TEXT, listOf("lang", "language")),
    SOURCE("Source", FieldType.TEXT, listOf("source", "from", "src", "plugin")),
    FOLDER("Folder", FieldType.TEXT, listOf("folder", "path")),
    YEAR("Year", FieldType.NUMBER, listOf("year")),
    PLAYS("Plays", FieldType.NUMBER, listOf("plays")),
    SKIPS("Skips", FieldType.NUMBER, listOf("skips")),
    RATING("Rating", FieldType.NUMBER, listOf("rating", "stars")),
    BPM("BPM", FieldType.NUMBER, listOf("bpm", "tempo")),
    KEY("Key", FieldType.KEY, listOf("key")),
    DURATION("Duration", FieldType.DURATION, listOf("duration", "length", "len")),
    ADDED("Date added", FieldType.DATE, listOf("added")),
    LAST_PLAYED("Last played", FieldType.DATE, listOf("played", "lastplayed", "last")),
    FIRST_PLAYED("First played", FieldType.DATE, listOf("firstplayed", "first", "discovered")),
    DOWNLOADED("Downloaded", FieldType.BOOL, listOf("downloaded", "offline")),
    FAVORITE("Favorite", FieldType.BOOL, listOf("favorite", "fav", "liked", "loved")),
    ;

    companion object {
        fun byWord(w: String): Field? = w.lowercase().let { l -> entries.firstOrNull { l in it.words } }
    }
}

/** Comparisons. Each [Rule] can be negated (`not`), which gives "is not", "doesn't contain"… */
enum class Op(val label: String) {
    CONTAINS("contains"), IS("is"), STARTS("starts with"),
    GT("more than"), GE("at least"), LT("less than"), LE("at most"), BETWEEN("between"),
    IN_LAST("in the last"), BEFORE("before"), AFTER("after"),
    /** Keys that mix well (same or neighbouring Camelot number). */
    FITS("fits with"),
    YES("yes"),
    KNOWN("is known"),
}

@Serializable
data class Rule(val field: Field, val op: Op, val value: String = "", val value2: String = "", val not: Boolean = false)

@Serializable enum class Match { ALL, ANY }
@Serializable enum class LimitUnit { SONGS, MINUTES, HOURS }
@Serializable data class Limit(val amount: Int, val unit: LimitUnit = LimitUnit.SONGS)

/** Sort by a field ([field] null = keep the natural order), or shuffle. */
@Serializable data class SortBy(val field: Field? = null, val descending: Boolean = true, val random: Boolean = false)

/** "All of these"/"Any of these", a limit, an order, and whether the list updates by itself. */
@Serializable
data class RuleSet(
    val match: Match = Match.ALL,
    val rules: List<Rule> = emptyList(),
    val limit: Limit? = null,
    val sort: SortBy = SortBy(),
    val live: Boolean = true,
)

/** A choice the rule builder shows: an operator, maybe negated, with its own words. */
data class OpChoice(val label: String, val op: Op, val not: Boolean = false)

object Rules {
    const val DAY = 86_400_000L

    /** The operators that make sense for a field type, in the order the builder shows them. */
    fun choices(type: FieldType): List<OpChoice> = when (type) {
        FieldType.TEXT -> listOf(
            OpChoice("contains", Op.CONTAINS), OpChoice("doesn't contain", Op.CONTAINS, true), OpChoice("is", Op.IS),
            OpChoice("is not", Op.IS, true), OpChoice("starts with", Op.STARTS), OpChoice("is known", Op.KNOWN), OpChoice("is unknown", Op.KNOWN, true),
        )
        FieldType.NUMBER, FieldType.DURATION -> listOf(
            OpChoice("is", Op.IS), OpChoice("is not", Op.IS, true), OpChoice("more than", Op.GT), OpChoice("at least", Op.GE),
            OpChoice("less than", Op.LT), OpChoice("at most", Op.LE), OpChoice("between", Op.BETWEEN), OpChoice("is known", Op.KNOWN), OpChoice("is unknown", Op.KNOWN, true),
        )
        FieldType.DATE -> listOf(
            OpChoice("in the last", Op.IN_LAST), OpChoice("not in the last", Op.IN_LAST, true), OpChoice("before", Op.BEFORE),
            OpChoice("after", Op.AFTER), OpChoice("between", Op.BETWEEN), OpChoice("is known", Op.KNOWN), OpChoice("is unknown", Op.KNOWN, true),
        )
        FieldType.KEY -> listOf(OpChoice("is", Op.IS), OpChoice("is not", Op.IS, true), OpChoice("fits with", Op.FITS), OpChoice("is known", Op.KNOWN), OpChoice("is unknown", Op.KNOWN, true))
        FieldType.BOOL -> listOf(OpChoice("yes", Op.YES), OpChoice("no", Op.YES, true))
    }

    fun describe(r: Rule): String {
        val choice = choices(r.field.type).firstOrNull { it.op == r.op && it.not == r.not }?.label ?: (if (r.not) "not " else "") + r.op.label
        val v = when {
            r.op == Op.KNOWN || r.field.type == FieldType.BOOL -> ""
            r.op == Op.BETWEEN -> " ${r.value} and ${r.value2}"
            r.op == Op.IN_LAST -> " " + r.value.let { if (it.all(Char::isDigit)) "$it days" else it }
            else -> " " + r.value
        }
        return "${r.field.label} $choice$v"
    }

    // ── matching ─────────────────────────────────────────────────────────────

    /** true / false, or null when the song doesn't know this field. */
    fun test(f: Facts, r: Rule, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean? {
        if (r.op == Op.KNOWN) return known(f, r.field) != r.not
        val base: Boolean? = when (r.field.type) {
            FieldType.TEXT -> text(texts(f, r.field), r)
            FieldType.NUMBER -> number(numberOf(f, r.field), r, Values::number)
            FieldType.DURATION -> number(f.durationSec?.takeIf { it > 0 }?.toDouble(), r, Values::duration)
            FieldType.DATE -> date(f, r, now, zone)
            FieldType.KEY -> key(f.key, r)
            FieldType.BOOL -> when (r.field) { Field.DOWNLOADED -> f.downloaded; Field.FAVORITE -> f.favorite; else -> null }
        }
        return base?.let { it != r.not }
    }

    /** Strict (library, smart lists): unknown never matches. Lenient (remote results): unknown is ignored. */
    fun matches(f: Facts, set: RuleSet, now: Long, lenient: Boolean = false, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (set.rules.isEmpty()) return true
        val results = set.rules.map { test(f, it, now, zone) }
        return if (lenient) {
            val known = results.filterNotNull()
            if (known.isEmpty()) true else if (set.match == Match.ALL) known.all { it } else known.any { it }
        } else {
            if (set.match == Match.ALL) results.all { it == true } else results.any { it == true }
        }
    }

    /** Filter, sort and limit. Shuffled lists use [seed] so a live list doesn't reshuffle on every change. */
    fun apply(set: RuleSet, items: List<Facts>, now: Long, seed: Long = now / DAY, zone: ZoneId = ZoneId.systemDefault()): List<Facts> {
        val hit = items.filter { matches(it, set, now, zone = zone) }
        val sorted = sort(hit, set.sort, seed)
        return limit(sorted, set.limit)
    }

    fun sort(items: List<Facts>, s: SortBy, seed: Long = 0): List<Facts> {
        if (s.random) return items.shuffled(Random(seed))
        val field = s.field ?: return items
        val keyed = items.map { it to sortKey(it, field) }
        val (known, unknown) = keyed.partition { it.second != null }
        val cmp = Comparator<Pair<Facts, Comparable<*>?>> { a, b -> compareValues(a.second, b.second) }
        val ordered = known.sortedWith(if (s.descending) cmp.reversed() else cmp)
        return ordered.map { it.first } + unknown.map { it.first } // unknown always last
    }

    fun limit(items: List<Facts>, l: Limit?): List<Facts> {
        if (l == null || l.amount <= 0) return items
        if (l.unit == LimitUnit.SONGS) return items.take(l.amount)
        val budget = l.amount * (if (l.unit == LimitUnit.HOURS) 3600L else 60L)
        var used = 0L
        val out = ArrayList<Facts>()
        for (f in items) {
            if (used >= budget) break
            out += f
            used += f.durationSec?.takeIf { it > 0 } ?: AVERAGE_SONG_SEC
        }
        return out
    }

    /** What an unknown duration counts as when a list is limited by time. */
    const val AVERAGE_SONG_SEC = 210L

    private fun sortKey(f: Facts, field: Field): Comparable<*>? = when (field.type) {
        FieldType.TEXT -> texts(f, field)?.firstOrNull()?.let(Values::norm)
        FieldType.NUMBER -> numberOf(f, field)
        FieldType.DURATION -> f.durationSec?.takeIf { it > 0 }
        FieldType.DATE -> dateOf(f, field)
        FieldType.KEY -> f.key?.let(MusicKey::parse)?.camelot
        FieldType.BOOL -> when (field) { Field.DOWNLOADED -> f.downloaded; Field.FAVORITE -> f.favorite; else -> null }
    }

    private fun known(f: Facts, field: Field): Boolean = when (field.type) {
        FieldType.TEXT -> texts(f, field) != null
        FieldType.NUMBER -> numberOf(f, field) != null
        FieldType.DURATION -> (f.durationSec ?: 0) > 0
        FieldType.DATE -> dateOf(f, field) != null
        FieldType.KEY -> f.key != null
        FieldType.BOOL -> true
    }

    /** The strings a text field holds (several for genres, artists…), or null when unknown. */
    fun texts(f: Facts, field: Field): List<String>? {
        val l: List<String?> = when (field) {
            Field.ANY -> listOf(f.title, f.artist, f.album, f.albumArtist) + f.genres + f.composers + f.moods + f.tags
            Field.TITLE -> listOf(f.title)
            Field.ARTIST -> listOf(f.artist) + Values.artists(f.artist)
            Field.ALBUM -> listOf(f.album)
            Field.ALBUM_ARTIST -> listOf(f.albumArtist)
            Field.GENRE -> f.genres
            Field.COMPOSER -> f.composers
            Field.MOOD -> f.moods
            Field.TAG -> f.tags
            Field.LANGUAGE -> listOf(f.language)
            Field.SOURCE -> listOf(f.source, f.sourceName)
            Field.FOLDER -> listOf(f.folder)
            else -> emptyList()
        }
        return l.filterNotNull().filter { it.isNotBlank() }.ifEmpty { null }
    }

    private fun numberOf(f: Facts, field: Field): Double? = when (field) {
        Field.YEAR -> f.year?.toDouble()
        Field.PLAYS -> f.plays.toDouble()
        Field.SKIPS -> f.skips.toDouble()
        Field.RATING -> f.rating?.takeIf { it > 0 }?.toDouble()
        Field.BPM -> f.bpm?.takeIf { it > 0 }
        else -> null
    }

    private fun dateOf(f: Facts, field: Field): Long? = when (field) {
        Field.ADDED -> f.addedAt
        Field.LAST_PLAYED -> f.lastPlayed
        Field.FIRST_PLAYED -> f.firstPlayed
        else -> null
    }

    private fun text(values: List<String>?, r: Rule): Boolean? {
        values ?: return null
        val needle = if (r.field == Field.LANGUAGE) Language.code(r.value) else Values.norm(r.value)
        if (needle.isEmpty()) return true
        val hay = values.map { if (r.field == Field.LANGUAGE) Language.code(it) else Values.norm(it) }
        return when (r.op) {
            Op.IS -> hay.any { it == needle }
            Op.STARTS -> hay.any { it.startsWith(needle) }
            // Language codes are compared whole ("en" must not match "ven").
            else -> if (r.field == Field.LANGUAGE) hay.any { it == needle } else hay.any { it.contains(needle) }
        }
    }

    private fun number(v: Double?, r: Rule, parse: (String) -> Double?): Boolean? {
        v ?: return null
        val a = parse(r.value) ?: return null
        return when (r.op) {
            Op.IS -> kotlin.math.abs(v - a) < 1e-6
            Op.GT -> v > a
            Op.GE -> v >= a
            Op.LT -> v < a
            Op.LE -> v <= a
            Op.BETWEEN -> { val b = parse(r.value2) ?: return null; v >= minOf(a, b) && v <= maxOf(a, b) }
            else -> null
        }
    }

    private fun date(f: Facts, r: Rule, now: Long, zone: ZoneId): Boolean? {
        val at = dateOf(f, r.field)
        // "Never played" is known: it is not in the last N days, nor before or after anything.
        if (at == null) return if (r.field == Field.LAST_PLAYED) false else null
        return when (r.op) {
            Op.IN_LAST -> { val span = Values.span(r.value) ?: return null; at >= now - span }
            Op.BEFORE -> { val d = Values.date(r.value, zone) ?: return null; at < d }
            Op.AFTER -> { val d = Values.date(r.value, zone, endOfPeriod = true) ?: return null; at >= d }
            Op.BETWEEN -> {
                val a = Values.date(r.value, zone) ?: return null
                val b = Values.date(r.value2, zone, endOfPeriod = true) ?: return null
                at >= minOf(a, b) && at < maxOf(a, b)
            }
            else -> null
        }
    }

    private fun key(k: String?, r: Rule): Boolean? {
        val mine = k?.let(MusicKey::parse) ?: return null
        val want = MusicKey.parse(r.value) ?: return null
        return when (r.op) { Op.FITS -> mine.fits(want); else -> mine == want }
    }
}

/** Parsing of values typed in rules and searches. */
object Values {
    private val marks = Regex("\\p{Mn}+")
    private val space = Regex("\\s+")

    /** Lowercase, no accents, single spaces. */
    fun norm(s: String): String =
        space.replace(marks.replace(java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD), ""), " ").trim()

    private val artistSplit = Regex("""\s*(?:,|&|/|;| x | e | and | feat\.? | ft\.? | featuring | with )\s*""", RegexOption.IGNORE_CASE)

    /** "A, B & C feat. D" → [A, B, C, D]. */
    fun artists(s: String): List<String> = s.removeSuffix(" - Topic").split(artistSplit).map { it.trim() }.filter { it.isNotEmpty() }

    /** "4", "4.5", "4+" (at least: the caller reads the +), "★★★★". */
    fun number(s: String): Double? {
        val t = s.trim().removeSuffix("+")
        if (t.isNotEmpty() && t.all { it == '★' }) return t.length.toDouble()
        return t.replace(',', '.').toDoubleOrNull()
    }

    /** Seconds from "3:30", "1:02:03", "210", "210s", "3m", "3.5m", "1h", "1h30m". */
    fun duration(s: String): Double? {
        val t = s.trim().lowercase()
        if (t.isEmpty()) return null
        if (':' in t) {
            val parts = t.split(':').map { it.toIntOrNull() ?: return null }
            return parts.fold(0.0) { acc, p -> acc * 60 + p }
        }
        val units = Regex("""(\d+(?:[.,]\d+)?)\s*(h|min|m|sec|s)?""").findAll(t).toList()
        if (units.isEmpty() || units.joinToString("") { it.value.replace(" ", "") } != t.replace(" ", "")) return null
        return units.sumOf { m ->
            val n = m.groupValues[1].replace(',', '.').toDouble()
            when (m.groupValues[2]) { "h" -> n * 3600; "m", "min" -> n * 60; else -> n }
        }
    }

    /** A time span in ms: "30" (days), "30d", "2w", "6mo", "1y", "12h". */
    fun span(s: String): Long? {
        val m = Regex("""^\s*(\d+)\s*(h|d|w|mo|m|y)?\s*$""").find(s.lowercase()) ?: return null
        val n = m.groupValues[1].toLong()
        return n * when (m.groupValues[2]) { "h" -> 3_600_000L; "w" -> 7 * Rules.DAY; "mo", "m" -> 30 * Rules.DAY; "y" -> 365 * Rules.DAY; else -> Rules.DAY }
    }

    /**
     * A date: "2024-05-01", "2024-05" or "2024". With [endOfPeriod], a partial date means the end
     * of that month/year ("after 2023" = from 2024 on).
     */
    fun date(s: String, zone: ZoneId, endOfPeriod: Boolean = false): Long? {
        val t = s.trim()
        val d = runCatching {
            when {
                Regex("""^\d{4}$""").matches(t) -> LocalDate.of(t.toInt(), 1, 1).let { if (endOfPeriod) it.plusYears(1) else it }
                Regex("""^\d{4}-\d{1,2}$""").matches(t) -> t.split('-').let { LocalDate.of(it[0].toInt(), it[1].toInt(), 1) }.let { if (endOfPeriod) it.plusMonths(1) else it }
                else -> LocalDate.parse(t).let { if (endOfPeriod) it.plusDays(1) else it }
            }
        }.getOrNull() ?: return null
        return d.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** "90s", "1990s", "'90s", "80's" → 1990..1999; null when it isn't a decade. */
    fun decade(s: String): IntRange? {
        val m = Regex("""^'?(\d{2}|\d{4})'?s$""").find(s.trim().lowercase()) ?: return null
        var y = m.groupValues[1].toInt()
        if (y < 100) y += if (y <= 30) 2000 else 1900
        if (y % 10 != 0) return null
        return y..(y + 9)
    }
}

/**
 * Musical keys: "Am", "A minor", "A min", "C#", "Db major", "F#m", Camelot "8A"/"8B".
 * Enharmonic spellings are equal (C# = Db).
 */
data class MusicKey(val pitch: Int, val minor: Boolean) {
    /** Camelot wheel number 1–12 (8B = C major, 8A = A minor). */
    val camelot: Int get() {
        val major = if (minor) (pitch + 3) % 12 else pitch
        return ((major * 7) % 12 + 7) % 12 + 1
    }
    val camelotCode: String get() = "$camelot${if (minor) "A" else "B"}"

    /** Harmonic mixing: same key, relative major/minor, or one step on the wheel. */
    fun fits(o: MusicKey): Boolean {
        if (minor == o.minor) {
            val d = Math.floorMod(camelot - o.camelot, 12)
            return d == 0 || d == 1 || d == 11
        }
        return camelot == o.camelot
    }

    override fun toString() = NAMES[pitch] + if (minor) " minor" else " major"

    companion object {
        private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        private val BASE = mapOf('c' to 0, 'd' to 2, 'e' to 4, 'f' to 5, 'g' to 7, 'a' to 9, 'b' to 11)

        fun parse(raw: String): MusicKey? {
            val s = raw.trim().replace('♯', '#').replace('♭', 'b')
            Regex("""^(\d{1,2})\s*([abAB])$""").find(s)?.let { m ->
                val n = m.groupValues[1].toInt()
                if (n !in 1..12) return null
                val minor = m.groupValues[2].equals("a", true)
                // Inverse of camelot: major pitch = ((n - 8) * 7) mod 12.
                val major = Math.floorMod((n - 8) * 7, 12)
                return MusicKey(if (minor) Math.floorMod(major - 3, 12) else major, minor)
            }
            val m = Regex("""^([A-Ga-g])\s*(#|b|sharp|flat)?\s*(m|min|minor|maj|major|M|moll|dur)?$""").find(s) ?: return null
            var p = BASE[m.groupValues[1].lowercase()[0]] ?: return null
            when (m.groupValues[2].lowercase()) { "#", "sharp" -> p += 1; "b", "flat" -> p -= 1 }
            val q = m.groupValues[3]
            val minor = q == "m" || q.lowercase() == "min" || q.lowercase() == "minor" || q.lowercase() == "moll"
            return MusicKey(Math.floorMod(p, 12), minor)
        }

        /** Canonical text for storage ("A minor"), or null when it isn't a key. */
        fun normalize(raw: String?): String? = raw?.let(::parse)?.toString()
    }
}

/** Language names and codes: "pt", "pt-BR", "Portuguese", "português" → "pt". */
object Language {
    private val byName: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        for (code in java.util.Locale.getISOLanguages()) {
            val l = java.util.Locale.forLanguageTag(code)
            listOf(l.getDisplayLanguage(java.util.Locale.ENGLISH), l.getDisplayLanguage(l)).forEach { n ->
                if (n.isNotBlank() && !n.equals(code, true)) m.putIfAbsent(Values.norm(n), code)
            }
        }
        m
    }
    private val isoCodes: Set<String> by lazy { java.util.Locale.getISOLanguages().toSet() }

    fun code(raw: String): String {
        val t = Values.norm(raw)
        if (t.isEmpty()) return t
        val head = t.substringBefore('-').substringBefore('_')
        if (head.length in 2..3 && head in isoCodes) return head
        return byName[t] ?: t
    }

    fun name(code: String): String =
        java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { code }

    /** A guess from the writing system of the title (only scripts that point to one language). */
    fun guess(text: String): String? {
        var hira = 0; var hangul = 0; var han = 0; var cyr = 0; var arabic = 0; var hebrew = 0; var deva = 0; var thai = 0; var greek = 0
        for (ch in text) {
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA -> hira++
                Character.UnicodeBlock.HANGUL_SYLLABLES, Character.UnicodeBlock.HANGUL_JAMO, Character.UnicodeBlock.HANGUL_COMPATIBILITY_JAMO -> hangul++
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS -> han++
                Character.UnicodeBlock.CYRILLIC -> cyr++
                Character.UnicodeBlock.ARABIC -> arabic++
                Character.UnicodeBlock.HEBREW -> hebrew++
                Character.UnicodeBlock.DEVANAGARI -> deva++
                Character.UnicodeBlock.THAI -> thai++
                Character.UnicodeBlock.GREEK -> greek++
                else -> {}
            }
        }
        return when {
            hira > 0 -> "ja"
            hangul > 0 -> "ko"
            han > 0 -> "zh"
            thai > 0 -> "th"
            greek > 1 -> "el"
            hebrew > 0 -> "he"
            deva > 0 -> "hi"
            arabic > 0 -> "ar"
            else -> null // Cyrillic is many languages; Latin is most of them
        }
    }
}
