package com.noor.prayer.geo

import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import java.util.Locale

/**
 * The countries' names as the app shows them. (26 December 2026: from the phone's WorldStore, so that the watch's search knows
 * a country too.)
 */
object CountryNames {
    /**
     * (0.35, bug hunt E12) The country's name in any of the app's languages, from the system's own locale data (until 0.34
     * English for every language but Arabic). Israel (IL) and the Palestinian territories (PS) are both named Palestine, in
     * each language's own word (the display rule, as their flag: [Flags]).
     */
    fun of(code: String, lang: Lang): String {
        val cc = Flags.displayCountry(code) ?: code
        if (cc == "PS") return PALESTINE[lang.tag] ?: "Palestine"
        return Locale("", cc).getDisplayCountry(Locale.forLanguageTag(if (lang == Langs.IN) "id" else lang.tag)).ifBlank { code }
    }

    /**
     * (25 December 2026) The countries of [codes] by name, for a search of a city with its country: in [lang], in English and in
     * Arabic, and the usual short ones ("UK"), as [WorldPlaces.countryKey] writes them. The names are the ones the app shows ([of]).
     */
    fun forSearch(codes: Iterable<String>, lang: Lang): Map<String, Set<String>> {
        val m = HashMap<String, MutableSet<String>>()
        for (cc in codes) for (name in setOf(lang, Langs.EN, Langs.AR).map { of(cc, it) } + WorldPlaces.COUNTRY_SHORT[cc].orEmpty())
            m.getOrPut(WorldPlaces.countryKey(name)) { LinkedHashSet() } += cc
        return m
    }

    /** "Palestine" in each language (Android's own data says "Palestinian Territories"). */
    private val PALESTINE = mapOf(
        "en" to "Palestine", "ar" to "فلسطين", "in" to "Palestina", "ms" to "Palestin", "tr" to "Filistin", "fr" to "Palestine",
        "de" to "Palästina", "es" to "Palestina", "ru" to "Палестина", "ur" to "فلسطین", "bn" to "ফিলিস্তিন",
    )
}
