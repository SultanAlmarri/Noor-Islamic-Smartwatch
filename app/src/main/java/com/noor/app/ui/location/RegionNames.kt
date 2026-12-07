package com.noor.app.ui.location

import com.noor.app.R
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Script
import java.util.Locale

/**
 * (0.35 bug hunt) The location page's names of countries, of the kinds of regions and of time zones, in the language of
 * the screen. Until 0.34 they were in English for every language but Arabic ("Germany", "States", "Gulf Standard Time"
 * on a Turkish or Russian page). Countries and time zones come from Android's own locale data; Israel (IL) and the
 * Palestinian territories (PS) are both named Palestine (the display rule, as their flag: [com.noor.prayer.geo.Flags]).
 */
internal object RegionNames {
    /** The language the app's words are in on a screen whose locale is [ui] (a language Minhad has not: English). */
    fun appLocale(ui: Locale): Locale = Locale.forLanguageTag(Langs.of(ui.language, Locale.ENGLISH).tag)

    /** Whether the app's language on [ui] is written in letters of its own (Latin names in it read as foreign words). */
    fun ownScript(ui: Locale): Boolean = Langs.of(ui.language, Locale.ENGLISH).script != Script.LATIN

    /** Palestine in each of the app's languages (Android's data says "Palestinian Territories" and the like). */
    private val palestine = mapOf(
        "en" to "Palestine", "ar" to "فلسطين", "in" to "Palestina", "id" to "Palestina", "ms" to "Palestin", "tr" to "Filistin",
        "fr" to "Palestine", "de" to "Palästina", "es" to "Palestina", "ru" to "Палестина", "ur" to "فلسطین", "bn" to "ফিলিস্তিন",
    )

    /** [code]'s name in the app's language on [ui]. */
    fun country(code: String, ui: Locale): String {
        val cc = com.noor.prayer.geo.Flags.displayCountry(code) ?: code
        val lang = Langs.of(ui.language, Locale.ENGLISH).tag
        if (cc == "PS") return palestine[lang] ?: palestine.getValue("en")
        return Locale("", cc).getDisplayCountry(appLocale(ui)).ifBlank { code }
    }

    /** What a country's regions are called: emirates, states, governorates, provinces, or regions. */
    fun word(cc: String): Int = when (cc) {
        "AE" -> R.string.loc_regions_emirates
        "US", "IN", "MY", "NG", "SD", "SS", "AU", "MX", "BR", "VE" -> R.string.loc_regions_states
        // (Germany's and Austria's Länder: "States" in English, their own word where the language has one.)
        "DE", "AT" -> R.string.loc_regions_lands
        "EG", "JO", "IQ", "SY", "YE", "OM", "KW", "BH", "PS", "LB", "TN" -> R.string.loc_regions_governorates
        // (Turkey's 81 "il" are provinces; until 0.34 they were called states.)
        "CA", "PK", "IR", "AF", "ID", "CN", "ZA", "IT", "ES", "NL", "AR", "PH", "KR", "DZ", "TR" -> R.string.loc_regions_provinces
        else -> R.string.loc_regions_regions
    }
}
