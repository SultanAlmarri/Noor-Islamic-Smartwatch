package com.noor.app.ui.location

import com.noor.prayer.geo.WorldPlaces
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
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
    fun of(p: WorldPlaces.Place, ar: Boolean): String = if (ar) p.nameAr ?: en(p.name, p.countryCode) else en(p.name, p.countryCode)

    /** A region's name as shown. */
    fun of(r: WorldPlaces.Region, ar: Boolean): String = if (ar) r.nameAr ?: en(r.name, r.countryCode) else en(r.name, r.countryCode)

    /**
     * (0.35) A place's name as shown in [lang]: its own name in that language where the list has one, else the Latin
     * name in plain letters ([en]). Until 0.34 the nine languages always had the English name.
     */
    fun of(p: WorldPlaces.Place, lang: Lang): String = when (lang) {
        Langs.EN -> en(p.name, p.countryCode)
        Langs.AR -> p.nameAr ?: en(p.name, p.countryCode)
        else -> p.nameIn(lang) ?: en(p.name, p.countryCode)
    }

    /** (0.35) A region's name as shown in [lang]. */
    fun of(r: WorldPlaces.Region, lang: Lang): String = when (lang) {
        Langs.EN -> en(r.name, r.countryCode)
        Langs.AR -> r.nameAr ?: en(r.name, r.countryCode)
        else -> r.nameIn(lang) ?: en(r.name, r.countryCode)
    }

    /** (0.35) The place the times are for, named in [lang]; an English name in plain letters. */
    fun of(p: com.noor.app.data.ResolvedPlace, lang: Lang): String = p.name(lang).let { n -> if (n == p.nameEn) en(n, p.countryCode) else n }

    /** (0.35) Where that place is, in [lang] (null when nothing is known). */
    fun contextOf(p: com.noor.app.data.ResolvedPlace, lang: Lang): String? = p.context(lang)?.let { c -> if (c == p.contextEn) en(c, p.countryCode) else c }

    /** (0.35) A place about to be chosen, named in [lang]. */
    fun of(p: com.noor.app.data.PickedPlace, lang: Lang): String = shown(p, lang).primary.let { if (it == p.nameEn) en(it, p.countryCode) else it }

    /** (0.35) Where a place about to be chosen is, in [lang] (in the name's script only: the owner's rule). */
    fun contextOf(p: com.noor.app.data.PickedPlace, lang: Lang): String? =
        shown(p, lang).context?.let { if (it == p.contextEn) en(it, p.countryCode) else it }

    private fun shown(p: com.noor.app.data.PickedPlace, lang: Lang): com.noor.prayer.geo.PlaceLabel {
        val ar = lang == Langs.AR || (p.names[lang.tag] == null && com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang))
        val own = if (ar) p.nameAr else p.names[lang.tag]?.name
        val ownContext = if (ar) p.contextAr else p.names[lang.tag]?.context
        return com.noor.prayer.geo.PlaceNaming.shown(lang, own, ownContext, p.nameEn, p.contextEn)
    }

    /** The comma between the parts of a place's line: the Arabic comma in Arabic and Urdu. */
    fun comma(lang: Lang): String = if (lang.script == com.noor.prayer.text.Script.ARABIC) "، " else ", "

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
