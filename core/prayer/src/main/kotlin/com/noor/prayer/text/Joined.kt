package com.noor.prayer.text

/**
 * A number and the word that belongs to it, for the place where a text is DRAWN.
 *
 * (26 December 2026) Android 15's line breaker can take a word for 14 to 38 pixels wider than it is drawn, where a number
 * and letters that read the other way stand in one word: "5:14 صبح" with Western digits, "١٤٤٨ হিজরি" with Arabic-Indic ones, with
 * a no-break space, a sign ("٢٤. Rabi’") or nothing between them. A line that fits then breaks all the same ("آج / 5:14 صبح پر").
 * It ends its words at a plain space and at a direction mark, never at a no-break space; so an unseen mark of the word's
 * own direction, just before the word, cures it. The mark has no width and stands beside a letter of its own direction,
 * so nothing moves (JoinedNumbersTest compares the pictures, in every language).
 *
 * Only for what is drawn: never for what is stored, searched, copied or shared, nor for a notification's words, and never
 * for the Qur'an, a hadith or a du'a.
 */
object Joined {
    /** Where Android's line breaker ends a word: at a space that may break, and at a direction mark. */
    private fun cuts(c: Char) = c == ' ' || c in '\u2000'..'\u200A' || c == '\u3000' || c == '\u200E' || c == '\u200F' || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069'

    /** [text] with an unseen direction mark before a word's first letter after a number, where the two read opposite ways. */
    fun of(text: String): String {
        var out: StringBuilder? = null
        for (i in 1 until text.length) {
            val toRight = reads(text[i])
            if (toRight != null) {
                var at = i - 1
                while (at >= 0 && !text[at].isLetterOrDigit() && !cuts(text[at])) at--
                if (at >= 0 && opposite(text[at], toRight)) (out ?: StringBuilder(text.length + 2).append(text, 0, i).also { out = it }).append(if (toRight) '\u200E' else '\u200F')
            }
            out?.append(text[i])
        }
        return out?.toString() ?: text
    }

    /** True for a letter read from the left, false for one read from the right, null for anything else. */
    private fun reads(c: Char): Boolean? = when {
        !c.isLetter() -> null
        else -> when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> true
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> false
            else -> null
        }
    }

    /** Whether [digit] is one that stands the other way than the letters beside it: Arabic-Indic and Persian digits beside a Latin or Bengali word, all others beside an Arabic one. */
    private fun opposite(digit: Char, toRight: Boolean): Boolean = when {
        !digit.isDigit() -> false
        toRight -> digit in '٠'..'٩' || digit in '۰'..'۹'
        else -> digit !in '٠'..'٩'
    }
}
