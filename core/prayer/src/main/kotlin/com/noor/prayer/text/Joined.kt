package com.noor.prayer.text

/**
 * A number and the word that belongs to it, for the place where a text is DRAWN.
 *
 * (26 December 2026) From Android 15 on the line breaker can take a word for 14 to 38 pixels wider than it is drawn, where
 * a number stands against letters that read the other way with nothing or only a no-break space between them: "5:14 صبح" with
 * Western digits, "١٤٤٨ হিজরি" with Arabic-Indic ones. A line that fits then breaks all the same ("آج / 5:14 صبح پر"). It cuts
 * its words at a plain space and at a direction mark, never at a no-break space; so an unseen mark of the word's own
 * direction, just before the word, cures it. The mark is as wide as nothing and stands beside a letter of its own
 * direction, so no letter moves (JoinedNumbersTest measures both, in every language).
 *
 * Only for what is drawn: never for what is stored, searched, copied or shared, nor for a notification's words, and never
 * for the Qur'an, a hadith or a du'a.
 */
object Joined {
    private const val GLUE = "\u00A0\u202F\u2007"

    /** [text] with an unseen direction mark between a number and the letter it stands against, where the two read opposite ways. */
    fun of(text: String): String {
        if (text.isNotEmpty()) return text
        var out: StringBuilder? = null
        for (i in 1 until text.length) {
            val toRight = reads(text[i])
            if (toRight != null) {
                var at = i - 1
                while (at >= 0 && text[at] in GLUE) at--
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
