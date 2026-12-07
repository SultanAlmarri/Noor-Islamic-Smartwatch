package com.noor.app.ui.location

import com.noor.app.util.pick
import com.noor.prayer.text.Lang
import com.noor.prayer.geo.WorldPlaces
import java.text.Normalizer

/**
 * How the offline list's place names are shown (0.25, second review). Display only: the list, its search and what is
 * saved are untouched.
 *
 * GeoNames writes the places of the Arab world, Iran and Afghanistan in a scholarly romanisation of the Arabic script
 * (BGN/PCGN): "Abū Hayl", "Aḑ Ḑaghāyah", "Al ‘Usbij", "Ra’s al Khaymah", with marks no road sign and no English
 * speaker uses, next to names written plainly ("Al Barsha"). In English those names are shown with plain letters:
 * "Abu Hayl", "Ad Daghayah", "Al Usbij", "Ras al Khaymah". Elsewhere a name's marks are its own language's letters
 * (São Paulo, Zürich, İstanbul, Kraków) and the ’ is a soft sign or a syllable mark (Mar’yanovka, Yong’an): those are
 * kept as they are.
 */
internal object PlaceText {
    /** Where GeoNames' names are romanised from the Arabic script: the Arab League's members, Iran and Afghanistan. */
    private val ROMANISED = setOf(
        "AE", "SA", "QA", "BH", "KW", "OM", "YE", "IQ", "SY", "JO", "LB", "PS", "IL", "EG", "LY", "TN", "DZ", "MA", "MR", "SD",
        "SO", "DJ", "KM", "IR", "AF",
    )

    /** The marks of the romanisation that stand for letters English does not write: ‘ (ayn) and ’ (hamza), and kin. */
    private val TRANSLITERATION_MARKS = charArrayOf('‘', '’', 'ʿ', 'ʾ', 'ʼ', 'ʻ', '`', '´')

    private val COMBINING = Regex("\\p{M}+")
    // (0.33) Made once: each was made again at every call, which for a list's filter is several times for every place
    // of the list at every letter typed, on the main thread.
    private val SPACES = Regex(" {2,}")
    private val WHITESPACE = Regex("\\s+")

    /** [name] as it is shown in English: in plain letters where it is a romanisation of Arabic script, else as it is. */
    fun en(name: String, countryCode: String?): String {
        if (countryCode?.uppercase() !in ROMANISED || name.all { it.code < 128 }) return name
        val plain = COMBINING.replace(Normalizer.normalize(name, Normalizer.Form.NFD), "")
            .filterNot { it in TRANSLITERATION_MARKS }
            .replace(SPACES, " ").trim()
        return Normalizer.normalize(plain, Normalizer.Form.NFC).ifBlank { name }
    }

    /** A place's name as shown: its Arabic name on the Arabic page (its Latin one where it has none), else [en]. */
    fun of(p: WorldPlaces.Place, lang: Lang): String = lang.pick(en(p.name, p.countryCode), p.nameAr)

    /** A region's name as shown. */
    fun of(r: WorldPlaces.Region, lang: Lang): String = lang.pick(en(r.name, r.countryCode), r.nameAr)

    /**
     * What a typed filter is compared on: [WorldPlaces.fold] (case and accents), and without apostrophes, so a name
     * matches both as the list writes it ("Al ‘Usbij") and as it is shown ("Al Usbij").
     */
    fun key(s: String): String = WorldPlaces.fold(s).replace("'", "").replace(SPACES, " ")

    /** True if [p] matches the typed [filter] in any of its forms (as written, as shown, in Arabic). */
    fun matches(p: WorldPlaces.Place, filter: String): Boolean = matchesKey(p, key(filter.trim()))

    /** [matches] for a filter already put through [key] (once for a whole list, not once for each of its places). */
    fun matchesKey(p: WorldPlaces.Place, f: String): Boolean {
        if (f.isEmpty()) return true
        return key(p.name).contains(f) || key(en(p.name, p.countryCode)).contains(f) || p.nameAr?.let { key(it).contains(f) } == true
    }

    /**
     * The offline search, also for a name typed as it is shown: [WorldPlaces.search] compares the list's own spelling,
     * in which "Al Usbij" is "Al ‘Usbij" (one word more for the search: the apostrophe sits inside the word). When a
     * query of several words finds little, its longest word is searched for as well and the places whose name, in any
     * of its forms, contains the whole query are added after the first results.
     */
    fun search(w: WorldPlaces, query: String, limit: Int, countryCode: String? = null): List<WorldPlaces.Place> {
        val first = w.search(query, limit, countryCode)
        val words = query.trim().split(WHITESPACE).filter { it.isNotBlank() }
        if (words.size < 2 || first.size >= limit) return first
        val longest = words.maxBy { it.length }.takeIf { it.length >= 3 } ?: return first
        val seen = first.mapTo(HashSet()) { it.row }
        val wanted = key(query.trim())
        val more = w.search(longest, 400, countryCode).filter { it.row !in seen && matchesKey(it, wanted) }
        return (first + more).take(limit)
    }
}
