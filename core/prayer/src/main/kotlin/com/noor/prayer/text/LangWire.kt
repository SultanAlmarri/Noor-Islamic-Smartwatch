package com.noor.prayer.text

/**
 * 0.34 step C/D: the questions that were `arabic ? x : y` about data, and the language and digits on the wire.
 */

/**
 * Data that exists in English and Arabic only (a profile's or a city's name, a sound's title, the place's name sent by
 * the phone): the Arabic for Arabic, the English for every other language, until the data carries that language's own
 * (plan 2.11). With English and Arabic this is exactly 0.33's `if (arabic) ar else en`.
 */
fun <T> Lang.pick(en: T, ar: T): T = if (this == Langs.AR) ar else en

/** Written in the Arabic script (Arabic, Urdu, Persian): reads text in Arabic letters as its own (the dhikr, the Kufi titles). */
val Lang.arabicScript: Boolean get() = script == Script.ARABIC

/**
 * The language and digits as the phone-to-watch formats carry them (plan 2.12 point 6). `lang` keeps the tag of a
 * language the reader knows ([Langs.all]; "id" is read as "in"), else "" (the device's own language): a 0.33 reader
 * took only "en", "ar" and "". `digits` is new in 0.34, written beside the old `arabicDigits` (still written, still
 * read when `digits` is absent or unknown), so an older watch or phone reads what it always read.
 */
object LangWire {
    /** A stored or received language tag: a known language's own tag, or "" for "the device's language". */
    fun tag(value: String?): String = Langs.byTag(value)?.tag ?: ""

    /** The `digits` key's value for [d]. */
    fun key(d: Digits): String = when (d) {
        Digits.WESTERN -> "western"
        Digits.ARABIC_INDIC -> "arab"
        Digits.PERSIAN -> "persian"
        Digits.BENGALI -> "bengali"
    }

    /** The digits a `digits` value names, or null for none or a value this reader does not know. */
    fun digits(value: String?): Digits? = Digits.entries.firstOrNull { key(it) == value }

    /** What 0.33's Boolean says. */
    fun digits(arabicDigits: Boolean): Digits = if (arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN

    /**
     * The extra digits a configuration keeps beside its `arabicDigits`: null when [arabicDigits] already says them (all
     * of 0.33's choices), so that a configuration read from an old phone and one read from a new phone are equal.
     */
    fun numerals(digits: Digits?, arabicDigits: Boolean): Digits? = digits?.takeIf { it != digits(arabicDigits) }
}
