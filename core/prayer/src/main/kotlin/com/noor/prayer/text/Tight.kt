package com.noor.prayer.text

/**
 * Large figures and titles are drawn a little closer together (letter spacing below nothing), but only in the alphabets
 * that Android spaces: Latin, Greek and Cyrillic, their digits and the signs between them.
 *
 * (26 December 2026) Arabic letters and digits are never spaced by Android (nor Bengali's or Hindi's letters), yet from
 * Android 15 on its line breaker takes the spacing off a line's two ends all the same. Below nothing, that asks for MORE
 * room than the text is wide: the last letter, or the last digit, falls to a second line that nobody sees. Fifteen counts
 * stood on the watch as "١", and a time could lose its last digit. So a text with one such letter is not drawn closer at
 * all; nothing is lost by it, for its letters never were. The phone and the watch both ask here, and nowhere else is a
 * spacing below nothing written (TightOnlyHereTest).
 */
object Tight {
    /** Whether [text] may be drawn closer: every character is of an alphabet Android spaces, or a sign. */
    fun may(text: CharSequence): Boolean = text.all { it < '\u0530' || it in '\u1E00'..'\u23FF' }

    /** The spacing [by] (below nothing) for [text], or none where its letters are never spaced. */
    fun of(text: CharSequence, by: Float): Float = if (may(text)) by else 0f
}
