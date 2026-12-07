package com.noor.prayer.text

import java.util.Locale

/**
 * 0.34 (docs/LANGUAGES_PLAN.md, section 2.12): a language is an object, not the Boolean `arabic`. Everything that asks
 * "is it Arabic?" today asks the question it means instead: [Lang.rtl] (direction and order), [Lang.cased] (capitals),
 * [Lang.joined] (letter-spacing, cutting words short), [Lang.script] (font and sizes), the [Digits] chosen (digits and
 * their marks). Step A of the plan: nothing in the apps uses these yet.
 */
enum class Script { LATIN, ARABIC, CYRILLIC, BENGALI }

/**
 * A set of decimal digits. [zero] is the digit 0 (the others follow it in Unicode). [decimal] and [group] are the
 * marks that go with them, as the app writes them today: the Arabic decimal and thousands marks (٫ ٬) with
 * Arabic-Indic digits, the Latin ones otherwise. [arabicNumber]: to Unicode's rules for mixed text these digits are
 * "Arabic numbers" (class AN), which move a sign or unit beside them inside a right-to-left line (0.32's "°٢٥٩"); the
 * Persian/Urdu digits (۰-۹) are "European numbers" (EN) like the Western ones, and need no such care (plan 1.4).
 */
enum class Digits(val zero: Char, val decimal: Char, val group: Char, val arabicNumber: Boolean) {
    WESTERN('0', '.', ',', false),
    ARABIC_INDIC('٠', '٫', '٬', true),
    /** Persian and Urdu digits (U+06F0..U+06F9; the font draws Urdu's 4, 6 and 7 only in text marked as Urdu). Marks: to check (plan 1.4). */
    PERSIAN('۰', '٫', '٬', false),
    BENGALI('০', '.', ',', false);

    /** [s] with every decimal digit of any script written in these digits. */
    fun write(s: String): String {
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (Character.isDigit(ch) && ch != zero + Character.digit(ch, 10)) break
            i++
        }
        if (i == s.length) return s
        val b = StringBuilder(s.length)
        b.append(s, 0, i)
        while (i < s.length) {
            val ch = s[i]
            val d = if (Character.isDigit(ch)) Character.digit(ch, 10) else -1
            b.append(if (d < 0) ch else zero + d)
            i++
        }
        return b.toString()
    }
}

/**
 * One language of the interface. [tag] is the tag the app stores and Android's resource folders use ("in" for
 * Indonesian: Android's old code, `values-in`; [aliases] holds "id", which newer Android and Java answer). [ownDigits]
 * is what the Numerals choice offers beside Western (null: Western only). [default24h] is only the fallback when
 * nothing better says which clock its readers use (plan 1.4). [offered]: false for a language prepared but not to be
 * offered (Persian: plan 1.3).
 */
data class Lang(
    val tag: String,
    /** The language's name in itself, for a list of languages ("Türkçe", "اردو"). */
    val autonym: String,
    val script: Script,
    val rtl: Boolean,
    /** May be written in capitals (false: Arabic, Urdu, Bengali, Persian). */
    val cased: Boolean,
    /** Its letters join or stack: never letter-spaced, never cut short with take(3). */
    val joined: Boolean,
    val defaultDigits: Digits,
    val ownDigits: Digits?,
    val default24h: Boolean,
    val offered: Boolean = true,
    val aliases: Set<String> = emptySet(),
) {
    /** The digit sets a Numerals choice offers in this language: Western and the language's own. */
    val digitChoices: List<Digits> get() = listOfNotNull(Digits.WESTERN, ownDigits?.takeIf { it != Digits.WESTERN })

    override fun toString(): String = tag
}

/** The languages Minhad knows (plan 1.4), and the one place that answers "which language for this tag or device". */
object Langs {
    val EN = Lang("en", "English", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, Digits.ARABIC_INDIC, default24h = false)
    val AR = Lang("ar", "العربية", Script.ARABIC, rtl = true, cased = false, joined = true, Digits.WESTERN, Digits.ARABIC_INDIC, default24h = false)
    val IN = Lang("in", "Bahasa Indonesia", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true, aliases = setOf("id"))
    val MS = Lang("ms", "Bahasa Melayu", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = false)
    val TR = Lang("tr", "Türkçe", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true)
    val FR = Lang("fr", "Français", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true)
    val DE = Lang("de", "Deutsch", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true)
    val ES = Lang("es", "Español", Script.LATIN, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true)
    val RU = Lang("ru", "Русский", Script.CYRILLIC, rtl = false, cased = true, joined = false, Digits.WESTERN, null, default24h = true)
    val UR = Lang("ur", "اردو", Script.ARABIC, rtl = true, cased = false, joined = true, Digits.WESTERN, Digits.PERSIAN, default24h = false)
    val BN = Lang("bn", "বাংলা", Script.BENGALI, rtl = false, cased = false, joined = true, Digits.BENGALI, Digits.BENGALI, default24h = false)
    /** Prepared, not offered: Iran's own calendar and a question that is the owner's (plan 1.3). */
    val FA = Lang("fa", "فارسی", Script.ARABIC, rtl = true, cased = false, joined = true, Digits.PERSIAN, Digits.PERSIAN, default24h = true, offered = false)

    /** Every language known, in the plan's order. */
    val all: List<Lang> = listOf(EN, AR, IN, MS, TR, FR, DE, ES, RU, UR, BN, FA)

    /**
     * The languages the app offers: English, Arabic and (0.34) the nine of the first wave, the nine marked "Beta" in
     * the language list ([beta]). [of] chooses among these by default. For English and Arabic it answers exactly as
     * 0.33 did; a tag of one of the nine, which 0.33 sent to the device's language, now names that language.
     */
    val shipped: List<Lang> = listOf(EN, AR, IN, MS, TR, FR, DE, ES, RU, UR, BN)

    /** 0.34: the languages translated by AI and not yet read by a native speaker (docs/LANGUAGES_PLAN.md 5.4). */
    val beta: Set<Lang> = setOf(IN, MS, TR, FR, DE, ES, RU, UR, BN)

    /** The shipped language a stored or sent tag names ("" or an unknown tag: null, i.e. "the device's own"). */
    fun shippedTag(tag: String?): String? = byTag(tag)?.takeIf { it in shipped }?.tag

    /**
     * The known language a tag names, whatever its form: "tr", "TR", "tr-TR", "tr_TR", "in" or "id" (Indonesian:
     * Java 17 and newer Android answer "id", older Android "in"). Null for "", null or a language not known.
     */
    fun byTag(tag: String?): Lang? {
        val lang = tag?.trim()?.substringBefore('-')?.substringBefore('_')?.lowercase(Locale.ROOT)
        if (lang.isNullOrEmpty()) return null
        return all.firstOrNull { it.tag == lang || lang in it.aliases }
    }

    /**
     * The language to show: the one [tag] names (the app's or the phone's choice, "" for "the device's own") if it is
     * among [among], else the [device]'s language if it is, else English. With [among] = [shipped] this answers
     * exactly as the watch, the alerts and the face do today ("ar" Arabic, "en" English, anything else the device's
     * language if Arabic, else English).
     */
    fun of(tag: String?, device: Locale, among: List<Lang> = shipped): Lang =
        byTag(tag)?.takeIf { it in among } ?: byTag(device.language)?.takeIf { it in among } ?: EN

    /** As [of], with the device's language already known ([device]; the face is told only whether the watch is in Arabic). */
    fun of(tag: String?, device: Lang, among: List<Lang> = shipped): Lang =
        byTag(tag)?.takeIf { it in among } ?: device.takeIf { it in among } ?: EN
}
