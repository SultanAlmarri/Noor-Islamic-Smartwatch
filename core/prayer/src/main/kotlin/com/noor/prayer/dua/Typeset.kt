package com.noor.prayer.dua

/**
 * (0.27, review) How a hadith's text is set on screen: typography only, never a word. The texts are kept exactly as
 * published ([Evidence]); the published editions carry plain typewriter marks (straight quotes, a backtick for the
 * letter ʿayn in "`Abdullah", and in the Arabic a right-to-left mark around each quotation mark) that look broken in a
 * sheet that frames the Arabic in «». Here: in English, quotation marks become curly, a quotation inside a quotation
 * single, and the backtick ʿ; in Arabic, the quotation marks inside the hadith go (the sheet's «» frame it) and the
 * marks around a full stop are dropped. `TypesetTest` checks that no letter of any text changes.
 */
object Typeset {
    private const val RLM = '\u200F'

    fun english(s: String): String {
        val out = StringBuilder(s.length)
        var depth = 0
        for ((i, ch) in s.withIndex()) {
            when (ch) {
                '`' -> out.append('ʿ')
                '"' -> {
                    val prev = if (i == 0) ' ' else s[i - 1]
                    val opens = prev.isWhitespace() || prev in "([:—–-“‘" || (depth == 0)
                    if (opens && !(depth > 0 && (prev.isLetterOrDigit() || prev in ".,!?;’”"))) {
                        out.append(if (depth % 2 == 0) '“' else '‘'); depth++
                    } else {
                        depth = (depth - 1).coerceAtLeast(0)
                        out.append(if (depth % 2 == 0) '”' else '’')
                    }
                }
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    fun arabic(s: String): String =
        s.replace(Regex("\\s*$RLM?\"$RLM?\\s*"), " ")
            .replace(Regex("$RLM([.:،؛])$RLM"), "$1")
            .replace(Regex(" +\\."), ".")
            .replace(Regex(" {2,}"), " ")
            .trim()
}
