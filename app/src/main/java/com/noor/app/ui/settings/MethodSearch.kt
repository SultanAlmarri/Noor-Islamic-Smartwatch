package com.noor.app.ui.settings

import com.noor.prayer.text.Langs
import com.noor.prayer.text.Lang
import com.noor.prayer.CalculationProfile
import com.noor.prayer.Profiles
import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.WorldPlaces

/**
 * (0.27, the owner: "for the calculation method, you should add a search bar") What a calculation method is found by in
 * its list: its own name, the names of the authorities that use it, the countries where Minhad chooses it by itself
 * (the Muslim World League for every country without an authority of its own), each in English and in Arabic and as its
 * ISO code, and its Fajr and Isha angles (so "15" finds North America's 15°). Typed in either language and in either
 * digits; every word typed must be found, as in Settings' own search; accents, case and the forms of alef do not matter
 * ([WorldPlaces.fold], the location search's own folding).
 */
internal object MethodSearch {
    /** The text [p] is found by. [countryName] names a country (ISO code) in a language: each language Minhad ships. */
    fun haystack(p: CalculationProfile, countryName: (String, Lang) -> String): String {
        val authorities = Authorities.ALL.filter { it.profile.id == p.id }
        val countries = authorities.flatMap { it.countries }.toMutableSet()
        if (p.id == Profiles.MWL.id) countries += java.util.Locale.getISOCountries().filter { it !in Authorities.mappedCountries }
        return buildList {
            add(p.nameEn); add(p.nameAr)
            for (a in authorities) { add(a.nameEn); add(a.nameAr) }
            for (c in countries) { add(c); for (l in Langs.shipped) add(countryName(c, l)) }
            add(angle(p.fajrAngle)); p.ishaAngle?.let { add(angle(it)) }
        }.joinToString(" ").let(::fold)
    }

    /** True when every word of [query] is in [haystack] (a [haystack] result). An empty query matches everything. */
    fun matches(haystack: String, query: String): Boolean {
        val words = fold(query).split(' ', ' ', '\t').filter { it.isNotBlank() }
        return words.all { it in haystack }
    }

    /** Lower case, accents and Arabic marks gone, the forms of alef as one, and Arabic-Indic digits as Western ones. */
    fun fold(s: String): String = WorldPlaces.fold(buildString(s.length) {
        for (ch in s) append(when (ch) { in '٠'..'٩' -> '0' + (ch - '٠'); in '۰'..'۹' -> '0' + (ch - '۰'); else -> ch })
    })

    private fun angle(d: Double): String = if (d == Math.floor(d)) d.toInt().toString() else d.toString()
}
