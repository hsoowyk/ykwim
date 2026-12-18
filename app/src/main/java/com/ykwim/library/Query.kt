package com.ykwim.library

/**
 * A search box query split into free words, excluded words (`-live`) and field rules
 * (`artist:queen year:1970..1979 bpm:120..130 key:Am rating:>=4 plays:>20 lang:pt is:fav`).
 */
data class ParsedQuery(
    val raw: String,
    val words: List<String>,
    val excluded: List<String>,
    val rules: List<Rule>,
) {
    val text: String get() = words.joinToString(" ")
    val hasOperators: Boolean get() = rules.isNotEmpty() || excluded.isNotEmpty()
    val isEmpty: Boolean get() = words.isEmpty() && !hasOperators

    /**
     * What to send to a remote source: free words plus the values of text rules a search engine
     * understands (artist, album, title). Everything else is stripped and post-filtered.
     */
    fun remoteQuery(): String {
        val extra = rules.filter { !it.not && it.field in REMOTE_FIELDS && it.op != Op.KNOWN }.map { it.value }
        return (words + extra).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    /** All rules, with the excluded words as "title/artist/album doesn't contain". */
    fun ruleSet(): RuleSet = RuleSet(Match.ALL, rules + excluded.map { Rule(Field.ANY, Op.CONTAINS, it, not = true) })

    companion object {
        private val REMOTE_FIELDS = setOf(Field.ARTIST, Field.ALBUM, Field.TITLE, Field.ANY, Field.ALBUM_ARTIST)
    }
}

object QueryParser {
    /** Splits on spaces, keeping "quoted phrases" (also after `field:` and `-`) together. */
    fun tokens(q: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        for (ch in q) {
            when {
                ch == '"' || ch == '“' || ch == '”' -> { quoted = !quoted; cur.append('"') }
                ch.isWhitespace() && !quoted -> { if (cur.isNotEmpty()) out += cur.toString(); cur.clear() }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    private fun unquote(s: String) = s.trim().removePrefix("\"").removeSuffix("\"").trim()

    fun parse(q: String): ParsedQuery {
        val words = ArrayList<String>(); val excluded = ArrayList<String>(); val rules = ArrayList<Rule>()
        for (tok in tokens(q)) {
            val neg = tok.length > 1 && tok.startsWith('-')
            val body = if (neg) tok.substring(1) else tok
            val colon = body.indexOf(':')
            if (colon > 0 && colon < body.length - 1 && !body.startsWith('"')) {
                val name = body.substring(0, colon)
                val value = unquote(body.substring(colon + 1))
                val rule = rule(name, value, neg)
                if (rule != null) { rules += rule; continue }
            }
            when {
                neg -> unquote(body).takeIf { it.isNotEmpty() }?.let { excluded += it }
                else -> unquote(tok).takeIf { it.isNotEmpty() }?.let { words += it }
            }
        }
        return ParsedQuery(q, words, excluded, rules)
    }

    /** One `name:value` token as a rule, or null when the name isn't a field (so "re:zero" stays text). */
    fun rule(name: String, value: String, neg: Boolean): Rule? {
        if (value.isEmpty()) return null
        if (name.equals("is", true) || name.equals("has", true)) {
            val f = Field.byWord(value)?.takeIf { it.type == FieldType.BOOL } ?: when (value.lowercase()) {
                "rated" -> return Rule(Field.RATING, Op.KNOWN, not = neg)
                "played" -> return Rule(Field.PLAYS, Op.GT, "0", not = neg)
                else -> return null
            }
            return Rule(f, Op.YES, not = neg)
        }
        val field = Field.byWord(name) ?: return null
        return when (field.type) {
            FieldType.TEXT -> when {
                value == "?" -> Rule(field, Op.KNOWN, not = !neg)
                value == "*" -> Rule(field, Op.KNOWN, not = neg)
                value.startsWith("=") -> Rule(field, Op.IS, value.substring(1), not = neg)
                value.startsWith("^") -> Rule(field, Op.STARTS, value.substring(1), not = neg)
                else -> Rule(field, Op.CONTAINS, value, not = neg)
            }
            FieldType.NUMBER, FieldType.DURATION -> numeric(field, value, neg)
            FieldType.DATE -> dated(field, value, neg)
            FieldType.KEY -> if (value.startsWith("~")) Rule(field, Op.FITS, value.substring(1), not = neg)
                else MusicKey.normalize(value)?.let { Rule(field, Op.IS, it, not = neg) }
            FieldType.BOOL -> when (value.lowercase()) {
                "yes", "y", "true", "1", "on" -> Rule(field, Op.YES, not = neg)
                "no", "n", "false", "0", "off" -> Rule(field, Op.YES, not = !neg)
                else -> null
            }
        }
    }

    private fun numeric(field: Field, v: String, neg: Boolean): Rule? {
        val parse: (String) -> Double? = if (field.type == FieldType.DURATION) Values::duration else Values::number
        fun ok(s: String) = parse(s) != null
        if (field == Field.YEAR) Values.decade(v)?.let { return Rule(field, Op.BETWEEN, it.first.toString(), it.last.toString(), neg) }
        val range = v.split("..", "–").takeIf { it.size == 2 }
        if (range != null) {
            val (a, b) = range.map { it.trim() }
            return when {
                a.isEmpty() && ok(b) -> Rule(field, Op.LE, b, not = neg)
                b.isEmpty() && ok(a) -> Rule(field, Op.GE, a, not = neg)
                ok(a) && ok(b) -> Rule(field, Op.BETWEEN, a, b, neg)
                else -> null
            }
        }
        val (op, rest) = when {
            v.startsWith(">=") -> Op.GE to v.substring(2)
            v.startsWith("<=") -> Op.LE to v.substring(2)
            v.startsWith(">") -> Op.GT to v.substring(1)
            v.startsWith("<") -> Op.LT to v.substring(1)
            v.startsWith("=") -> Op.IS to v.substring(1)
            v.endsWith("+") && field.type == FieldType.NUMBER -> Op.GE to v.dropLast(1)
            else -> Op.IS to v
        }
        return if (ok(rest)) Rule(field, op, rest.trim(), not = neg) else null
    }

    /**
     * Dates: `added:<30d` (in the last 30 days), `played:>3mo` (not in the last 3 months),
     * `added:2024`, `added:>2024-05-01`, `added:2023..2024`.
     */
    private fun dated(field: Field, v: String, neg: Boolean): Rule? {
        val range = v.split("..").takeIf { it.size == 2 }
        if (range != null) {
            val (a, b) = range.map { it.trim() }
            return if (isDate(a) && isDate(b)) Rule(field, Op.BETWEEN, a, b, neg) else null
        }
        val (sign, rest) = when {
            v.startsWith(">=") || v.startsWith("<=") -> v.substring(0, 1) to v.substring(2)
            v.startsWith(">") || v.startsWith("<") -> v.substring(0, 1) to v.substring(1)
            else -> "" to v
        }
        if (Values.span(rest) != null && !isDate(rest)) {
            // "<30d" = less than 30 days ago = in the last 30 days; ">30d" = longer ago.
            return when (sign) { "<", "" -> Rule(field, Op.IN_LAST, rest, not = neg); else -> Rule(field, Op.IN_LAST, rest, not = !neg) }
        }
        if (!isDate(rest)) return null
        return when (sign) {
            "<" -> Rule(field, Op.BEFORE, rest, not = neg)
            ">" -> Rule(field, Op.AFTER, rest, not = neg)
            else -> Rule(field, Op.BETWEEN, rest, rest, neg)
        }
    }

    private fun isDate(s: String) = Values.date(s, java.time.ZoneOffset.UTC) != null
}

/** Typo-tolerant matching for library results ("beyonse" finds Beyoncé). */
object Fuzzy {
    private val nonWord = Regex("""[^\p{L}\p{N}]+""")

    fun tokens(s: String): List<String> = nonWord.split(Values.norm(s)).filter { it.isNotEmpty() }

    /** Edits a word of this length may have and still match. */
    fun allowed(len: Int) = when { len <= 3 -> 0; len <= 6 -> 1; else -> 2 }

    /** Optimal-string-alignment distance (Levenshtein + swapped neighbours), giving up past [max]. */
    fun distance(a: String, b: String, max: Int = Int.MAX_VALUE): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        val n = a.length; val m = b.length
        var prev2 = IntArray(m + 1); var prev = IntArray(m + 1) { it }; var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return prev[m]
    }

    /** How well one typed word matches one word of the text: 0 = not at all, 1 = exactly. */
    fun wordScore(q: String, t: String): Double {
        if (q == t) return 1.0
        if (q.length >= 2 && t.startsWith(q)) return 0.9
        val max = allowed(q.length)
        if (max == 0) return 0.0
        val d = distance(q, t, max)
        if (d <= max) return 0.8 - 0.1 * d
        // A typo in a word still being typed: compare with the start of the text word.
        if (t.length > q.length) {
            val dp = distance(q, t.substring(0, q.length), max)
            if (dp <= max) return 0.6 - 0.1 * dp
        }
        return 0.0
    }

    /** 0 when a typed word matches nothing; otherwise the average word score (plus a bonus for the exact phrase). */
    fun score(query: String, text: String): Double {
        val qs = tokens(query)
        if (qs.isEmpty()) return 0.0
        val ts = tokens(text)
        if (ts.isEmpty()) return 0.0
        var sum = 0.0
        for (q in qs) {
            val best = ts.maxOf { wordScore(q, it) }
            if (best <= 0.0) return 0.0
            sum += best
        }
        val phrase = if (Values.norm(text).contains(Values.norm(query))) 0.2 else 0.0
        return sum / qs.size + phrase
    }
}

/** "In my library" search: rules first (strict), then typo-tolerant ranking on the free words. */
object LibrarySearch {
    fun haystack(f: Facts) = listOfNotNull(f.title, f.artist, f.album, f.albumArtist).joinToString(" ")

    fun search(q: ParsedQuery, items: List<Facts>, now: Long, fuzzy: Boolean = true): List<Facts> {
        val set = q.ruleSet()
        val pool = items.filter { Rules.matches(it, set, now) }
        if (q.words.isEmpty()) return pool.sortedByDescending { it.plays }
        val text = q.text
        val scored = pool.mapNotNull { f ->
            val s = if (fuzzy) Fuzzy.score(text, haystack(f)) else if (Values.norm(haystack(f)).contains(Values.norm(text))) 1.0 else 0.0
            if (s > 0) f to s + minOf(f.plays, 50) / 500.0 + (if (f.favorite) 0.05 else 0.0) else null
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * Remote results: what can be checked is checked (unknown fields are let through), excluded
     * words are always applied to title and artist.
     */
    fun postFilter(q: ParsedQuery, items: List<Facts>, now: Long): List<Facts> {
        if (!q.hasOperators) return items
        val set = q.ruleSet()
        return items.filter { Rules.matches(it, set, now, lenient = true) }
    }
}
