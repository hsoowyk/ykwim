package com.ykwim.lyrics

/**
 * Latin letters for lyrics (meofishes): Japanese kana (Hepburn), Korean hangul (Revised
 * Romanization) and Cyrillic. Kanji can't be read without a dictionary, so they stay as-is.
 */
object Romanize {
    fun needed(text: String) = text.any { it in '\u3040'..'\u30ff' || it in '\uac00'..'\ud7a3' || it in '\u0400'..'\u04ff' }

    fun of(text: String): String {
        if (!needed(text)) return text
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch in '\uac00'..'\ud7a3' -> {
                    val start = i
                    while (i < text.length && text[i] in '\uac00'..'\ud7a3') i++
                    sb.append(hangul(text.substring(start, i))); continue
                }
                ch in '\u3040'..'\u30ff' -> {
                    val start = i
                    while (i < text.length && text[i] in '\u3040'..'\u30ff') i++
                    sb.append(kana(text.substring(start, i))); continue
                }
                ch in '\u0400'..'\u04ff' -> sb.append(cyr(ch))
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    // ── Hangul ──
    private val initials = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val vowels = arrayOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")
    private val finals = arrayOf("", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t")

    private fun hangul(word: String): String {
        val sb = StringBuilder()
        for ((n, c) in word.withIndex()) {
            val code = c.code - 0xAC00
            val ini = code / 588; val vow = (code % 588) / 28; val fin = code % 28
            var first = initials[ini]
            // ㄹ at the start of a word reads n/r; between vowels it's r; after a final it's handled below.
            if (ini == 5 && n == 0) first = "r"
            sb.append(first).append(vowels[vow])
            // A final consonant followed by a silent ㅇ moves over (liaison): 한국어 → hangugeo.
            val nextIni = word.getOrNull(n + 1)?.let { (it.code - 0xAC00) / 588 }
            if (fin != 0 && nextIni == 11) {
                sb.append(when (fin) { 1 -> "g"; 4 -> "n"; 7 -> "d"; 8 -> "r"; 16 -> "m"; 17 -> "b"; 19 -> "s"; 21 -> "ng"; 22 -> "j"; 23 -> "ch"; else -> finals[fin] })
            } else sb.append(finals[fin])
        }
        return sb.toString()
    }

    // ── Kana ──
    private val kanaMap: Map<Char, String> by lazy {
        val h = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをんがぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽぁぃぅぇぉゃゅょゎゔ"
        val r = listOf("a", "i", "u", "e", "o", "ka", "ki", "ku", "ke", "ko", "sa", "shi", "su", "se", "so", "ta", "chi", "tsu", "te", "to",
            "na", "ni", "nu", "ne", "no", "ha", "hi", "fu", "he", "ho", "ma", "mi", "mu", "me", "mo", "ya", "yu", "yo",
            "ra", "ri", "ru", "re", "ro", "wa", "o", "n", "ga", "gi", "gu", "ge", "go", "za", "ji", "zu", "ze", "zo",
            "da", "ji", "zu", "de", "do", "ba", "bi", "bu", "be", "bo", "pa", "pi", "pu", "pe", "po",
            "a", "i", "u", "e", "o", "ya", "yu", "yo", "wa", "vu")
        val m = HashMap<Char, String>()
        h.forEachIndexed { i, c -> m[c] = r[i]; m[c + 0x60] = r[i] } // katakana is hiragana + 0x60
        m
    }

    private fun kana(s: String): String {
        val sb = StringBuilder()
        var i = 0
        var doubleNext = false
        while (i < s.length) {
            val c = s[i]
            if (c == 'っ' || c == 'ッ') { doubleNext = true; i++; continue }
            if (c == 'ー') { sb.lastOrNull()?.let { if (it in "aeiou") sb.append(it) }; i++; continue }
            var syl = kanaMap[c]
            if (syl == null) { sb.append(c); i++; continue }
            // Small ya/yu/yo combine: きゃ → kya, しゃ → sha.
            val next = s.getOrNull(i + 1)
            if (next != null && next in "ゃゅょャュョ" && syl.length >= 2 && syl.endsWith("i")) {
                val y = kanaMap[next]!!
                syl = when { syl.startsWith("sh") || syl.startsWith("ch") || syl == "ji" -> syl.dropLast(1) + y.drop(1); else -> syl.dropLast(1) + y }
                i++
            } else if (next != null && next in "ぁぃぅぇぉァィゥェォ" && syl.length >= 2) {
                syl = syl.dropLast(1) + kanaMap[next]!!; i++
            }
            if (doubleNext) { sb.append(if (syl.startsWith("ch")) 't' else syl[0]); doubleNext = false }
            sb.append(syl)
            i++
        }
        return sb.toString()
    }

    // ── Cyrillic ──
    private val cyrMap = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya", 'і' to "i", 'ї' to "yi", 'є' to "ye", 'ґ' to "g", 'ў' to "w", 'ј' to "j", 'љ' to "lj",
        'њ' to "nj", 'ћ' to "ć", 'ђ' to "đ", 'џ' to "dž",
    )

    private fun cyr(c: Char): String {
        val low = c.lowercaseChar()
        val r = cyrMap[low] ?: return c.toString()
        return if (c.isUpperCase()) r.replaceFirstChar { it.uppercaseChar() } else r
    }
}
