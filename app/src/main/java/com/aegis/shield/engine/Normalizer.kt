package com.aegis.shield.engine

import java.util.Locale

/** Text after cleaning. [spaced] keeps word breaks, [tight] has no spaces at all. */
class Norm(val spaced: String, val tight: String)

/**
 * Turns messy Persian, Arabic and English chat text into one stable form so the rules still
 * match when people type "س ک س", "سسسکس", "p0rn", Arabic letters, Arabic digits, ZWNJ and so on.
 */
object Normalizer {
    private val WS = Regex("\\s+")
    private val PUNCT = Regex("[\\p{Punct}\\u060C\\u061B\\u061F\\u066A-\\u066D\\u00AB\\u00BB\\u2018-\\u201F\\u2026\\u2022\\u00B7]+")
    private val SPACED_LETTERS = Regex("(?<![\\p{L}\\p{N}])(?:\\p{L}[\\s.\\-_*]+){2,}\\p{L}(?![\\p{L}\\p{N}])")
    private val LEET_SYMBOLS = Regex("(?<=\\p{L})[@$](?=\\p{L})")

    private fun mapChar(c: Char, out: StringBuilder) {
        when (c) {
            in '۰'..'۹' -> out.append('0' + (c - '۰'))
            in '٠'..'٩' -> out.append('0' + (c - '٠'))
            'ي', 'ى', 'ئ' -> out.append('ی')
            'ك' -> out.append('ک')
            'ة', 'ۀ' -> out.append('ه')
            'أ', 'إ', 'آ', 'ٱ' -> out.append('ا')
            'ؤ' -> out.append('و')
            '\u200c' -> out.append(' ')
            '\u200d', '\u200e', '\u200f', '\uFEFF', '\u0640' -> {}
            // Cyrillic look-alikes people use to dodge filters
            'а' -> out.append('a')
            'е' -> out.append('e')
            'о' -> out.append('o')
            'р' -> out.append('p')
            'с' -> out.append('c')
            'х' -> out.append('x')
            'у' -> out.append('y')
            'і' -> out.append('i')
            else -> {
                val code = c.code
                val skip = (code in 0x064B..0x065F) || code == 0x0670 || (code in 0x0610..0x061A) ||
                    (code in 0x202A..0x202E) || (code in 0x2066..0x2069)
                if (!skip) out.append(c)
            }
        }
    }

    private fun collapse(s: String): String {
        val sb = StringBuilder(s.length)
        var prev = ' '
        for (c in s) {
            if (c.isLetter() && c == prev && c != 'x') continue
            sb.append(c)
            prev = c
        }
        return sb.toString()
    }

    /** Light form used for lexicon terms: no leet, no letter-joining. */
    fun canon(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (c in raw.lowercase(Locale.ROOT)) mapChar(c, sb)
        val s = PUNCT.replace(sb.toString(), " ")
        return WS.replace(collapse(s), " ").trim()
    }

    private fun leetTokens(s: String): String {
        if (s.none { it.isDigit() }) return ""
        val extra = StringBuilder()
        for (p in s.split(' ')) {
            val hasLatin = p.any { it in 'a'..'z' }
            val hasDigit = p.any { it.isDigit() }
            if (!hasLatin || !hasDigit) continue
            val m = StringBuilder()
            for (ch in p) {
                when (ch) {
                    '0' -> m.append('o')
                    '1' -> m.append('i')
                    '3' -> m.append('e')
                    '4' -> m.append('a')
                    '5' -> m.append('s')
                    '7' -> m.append('t')
                    '8' -> m.append('b')
                    else -> m.append(ch)
                }
            }
            if (extra.isNotEmpty()) extra.append(' ')
            extra.append(m)
        }
        return extra.toString()
    }

    fun normalize(raw: String): Norm {
        val sb = StringBuilder(raw.length)
        for (c in raw.lowercase(Locale.ROOT)) mapChar(c, sb)
        var s = sb.toString()
        s = LEET_SYMBOLS.replace(s) { m -> if (m.value == "@") "a" else "s" }
        s = SPACED_LETTERS.replace(s) { m -> m.value.filter { it.isLetter() } }
        s = PUNCT.replace(s, " ")
        s = collapse(s)
        s = WS.replace(s, " ").trim()
        val extra = leetTokens(s)
        val full = if (extra.isEmpty()) s else "$s $extra"
        return Norm(full, full.replace(" ", ""))
    }

    /** Iranian national id checksum (10 digits). */
    fun validNationalId(d: String): Boolean {
        if (d.length != 10 || d.any { !it.isDigit() } || d.all { it == d[0] }) return false
        var sum = 0
        for (i in 0 until 9) sum += (d[i] - '0') * (10 - i)
        val r = sum % 11
        val check = d[9] - '0'
        return if (r < 2) check == r else check == 11 - r
    }

    /** Luhn check used for bank card numbers. */
    fun luhn(d: String): Boolean {
        if (d.length < 13 || d.any { !it.isDigit() }) return false
        var sum = 0
        var alt = false
        for (i in d.length - 1 downTo 0) {
            var n = d[i] - '0'
            if (alt) { n *= 2; if (n > 9) n -= 9 }
            sum += n
            alt = !alt
        }
        return sum % 10 == 0
    }
}
