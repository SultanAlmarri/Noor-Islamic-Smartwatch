package com.noor.prayer.text

/**
 * (26 December 2026) One o'clock in Spanish is "la una": "a la 1:00", "desde la 01:30 p. m.", and "las" with every other hour. The
 * sentences are written with "las" before the hour put into them ("Probable desde las %1$s"), and said "desde las 1:00". [set] puts the article
 * right in a finished sentence; one with no "las" before a one comes back as it is, in any language.
 */
object SpanishHour {
    // (In any of the digits the app writes. "las 10:00", "las 11:00" and "las 12:00" stay.)
    private val ONE = Regex("""(?<!\p{L})([Ll]a)s(?=[ \u00A0][0٠۰]?[1١۱](?![0-9٠-٩۰-۹.,]))""")

    fun set(sentence: String): String = if (sentence.contains("las", ignoreCase = true)) ONE.replace(sentence, "$1") else sentence
}
