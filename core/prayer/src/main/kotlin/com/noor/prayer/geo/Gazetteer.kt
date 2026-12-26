package com.noor.prayer.geo

import com.noor.prayer.GeoPoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A populated place from the offline gazetteer (GeoNames, CC BY 4.0). */
data class GazPlace(
    val id: Int,
    val name: String,
    val nameAr: String?,
    val point: GeoPoint,
    val countryCode: String,
    val admin1Code: String,
    val admin1Name: String,
    val population: Int,
    val zoneId: String,
    /** (0.35) A district or neighbourhood of a city (GeoNames' PPLX), not a town of its own. */
    val neighbourhood: Boolean = false,
    /** (0.35) The region's Arabic name (GeoNames' name tagged "ar"), or null. */
    val admin1NameAr: String? = null,
    /**
     * (26 December 2026) What the list called it before its names were mended (tools/geo/names.py), in the place of the Latin
     * and of the Arabic name. Never shown: a search still finds the place by it, and a place saved under it is known again.
     */
    val otherNames: List<String> = emptyList(),
    val otherNamesAr: List<String> = emptyList(),
) {
    /**
     * The names [en] and [ar] a place was saved with that is this one, as the list has them today. Only the list's own names
     * of before give way (the Arabic one to none where it was no Arabic); a name from elsewhere, the phone's place-name
     * service say, stays. Where the Arabic name stood in the Latin one («Sidi Senoussi سيدي سنوسي»), it is one of its own now.
     */
    fun namesToday(en: String?, ar: String?): Pair<String?, String?> =
        (if (en in otherNames) name else en) to (if (ar in otherNamesAr || (ar == null && en in otherNames)) nameAr else ar)

    /** "AE-DU"-style region code where Noor needs one (Dubai emirate for IACAD). */
    val region: String? get() = if (countryCode == "AE" && admin1Code == "03") "AE-DU" else if (countryCode == "AE") "AE-OTHER" else null
}

/**
 * Offline place names for the whole world: every place with 15,000+ inhabitants, every capital and regional seat, and
 * (0.35) as many smaller towns and city districts as about 1 MB holds, shared out fairly among the regions, the Arab
 * world's first (44,166 places; tools/geo/build_gazetteer.py). Used to name a position without network, and to search places offline (the watch, and
 * since 0.35 the phone, which no longer carries world.bin).
 */
class Gazetteer(val places: List<GazPlace>) {
    private val folded: List<String> by lazy { places.map { PlaceSpellings.searchKey(it.name) } }
    /** (0.32 bug hunt) The Arabic names folded as the phone's search folds them ([WorldPlaces.fold]). */
    private val foldedAr: List<String?> by lazy { places.map { p -> p.nameAr?.let { PlaceSpellings.searchKey(it) } } }
    /** (26 December 2026) What the list called a place before ([GazPlace.otherNames]), folded, by its row. */
    private val before: Array<List<String>?> by lazy {
        Array(places.size) { i -> places[i].run { if (otherNames.isEmpty() && otherNamesAr.isEmpty()) null else (otherNames + otherNamesAr).map(PlaceSpellings::searchKey) } }
    }
    /** (25 December 2026) The other usual spellings ([PlaceSpellings]), each with its place, as on the phone. */
    private val spelled: List<Pair<String, GazPlace>> by lazy {
        val wanted = PlaceSpellings.entries.associateBy { it.countryCode to it.name }
        val found = HashMap<PlaceSpellings.Entry, GazPlace>()
        for (i in places.indices) wanted[places[i].countryCode to folded[i]]?.let { e -> if (places[i].population > (found[e]?.population ?: -1)) found[e] = places[i] }
        found.flatMap { (e, g) -> e.spellings.map { it to g } }
    }

    /**
     * The place that names [p]. Specific (precise location): the nearest place, and among places about as near
     * (within 0.5 km) the smallest, i.e. the district rather than the city whose centre happens to be there.
     * Not specific (approximate location): the largest place within [maxKm].
     *
     * (25 December 2026) The largest on this side of the border: in the country of the nearest place, and in the Emirates
     * on its side of Dubai's border. It gives the authority too, and was Singapore in Johor Bahru, Tijuana in San Diego and
     * Dubai in Sharjah. [country]: the country [p] is known to lie in; only its places count, if any is that near.
     */
    fun nearest(p: GeoPoint, maxKm: Double = 30.0, specific: Boolean = true, country: String? = null): GazPlace? {
        val near = ArrayList<Pair<GazPlace, Double>>()
        for (g in places) {
            val dLat = g.point.latitude - p.latitude
            if (dLat > 1.0 || dLat < -1.0) continue // quick reject (~110 km)
            val d = distanceKm(p, g.point)
            if (d <= maxKm) near += g to d
        }
        if (near.isEmpty()) return null
        if (country != null && near.any { it.first.countryCode == country }) near.retainAll { it.first.countryCode == country }
        val closest = near.minBy { it.second }
        if (!specific) return near.filter { it.first.countryCode == closest.first.countryCode && it.first.region == closest.first.region }.maxBy { it.first.population }.first
        return near.filter { it.second <= closest.second + 0.5 }.minBy { it.first.population }.first
    }

    /**
     * (26 December 2026) The places of the list at the very point [p]. A place chosen from the list is saved with the
     * list's own point (the phone's search has it to 0.0001 degree, [WorldPlaces]), which is also what its id is made of; so
     * it is known by where it is, not by how it was written.
     */
    fun at(p: GeoPoint): List<GazPlace> {
        fun q(d: Double) = Math.round(d * 1e4)
        return places.filter { q(it.point.latitude) == q(p.latitude) && q(it.point.longitude) == q(p.longitude) }
    }

    /**
     * (26 December 2026) The places within 30 km of [p] that the list called [en] or [ar] before its names were mended: a
     * position is named after a place near it ([nearest]), and is not that place's point.
     */
    fun namedNear(p: GeoPoint, en: String?, ar: String?): List<GazPlace> =
        places.filter { (en in it.otherNames || ar in it.otherNamesAr) && distanceKm(p, it.point) <= 30.0 }

    /**
     * Places whose name starts with (then contains) [query], accent- and case-insensitive; Arabic names too. (26 December
     * 2026) Where none has it all in its name, the place named with its region, as the rows of the search show the two ("San
     * Francisco, Cordoba", with the comma or without), the ones of the whole name first. Before the regions the countries, as on
     * the phone ([WorldPlaces.search]): "Birmingham UK". [countries]: their names for a search ([CountryNames.forSearch]), asked for
     * only where no name has it all.
     */
    fun search(query: String, limit: Int = 30, countries: () -> Map<String, Set<String>> = { emptyMap() }): List<GazPlace> {
        val named = find(PlaceSpellings.searchKey(query))
        if (named.isNotEmpty()) return named.take(limit)
        val codes = countries()
        for ((place, country) in PlaceSpellings.placeAndRegion(query)) {
            val meant = codes[WorldPlaces.countryKey(country)] ?: continue
            val found = find(place).filter { it.countryCode in meant }
            if (found.isNotEmpty()) return found.take(limit)
        }
        for ((place, region) in PlaceSpellings.placeAndRegion(query)) {
            val meant = HashMap<String, Boolean>()   // (each region looked at once, not once for every place of it)
            val found = find(place).filter { p -> meant.getOrPut(p.countryCode + '.' + p.admin1Code) { PlaceSpellings.isRegion(region, p.admin1Name, p.admin1NameAr) } }
            if (found.isNotEmpty()) return found.sortedBy { !PlaceSpellings.isWhole(place, it.name, it.nameAr) }.take(limit)
        }
        return emptyList()
    }

    private fun find(q: String): List<GazPlace> {
        if (q.length < 2) return emptyList()
        // (0.32 bug hunt) Arabic folded as on the phone: until 0.31 the watch's search compared the Arabic names as
        // typed, so «ابوظبي» did not find «أبوظبي», nor «دُبي» «دبي».
        val qa = q
        val others = spelled.filter { it.first.startsWith(q) }.mapTo(HashSet()) { it.second }
        val starts = ArrayList<GazPlace>(); val contains = ArrayList<GazPlace>()
        for (i in places.indices) {
            val g = places[i]; val f = folded[i]
            val ar = foldedAr[i]
            val old = before[i]
            when {
                f.startsWith(q) || (others.isNotEmpty() && g in others) || (ar != null && qa.isNotEmpty() && ar.startsWith(qa)) || old?.any { it.startsWith(q) } == true -> starts += g
                f.contains(q) || (ar != null && qa.isNotEmpty() && ar.contains(qa)) || old?.any { q in it } == true -> contains += g
            }
        }
        return starts.sortedByDescending { it.population } + contains.sortedByDescending { it.population }
    }

    companion object {
        /** Parses the gzip-decoded TSV built by tools/geo/build_gazetteer.py. */
        fun parse(lines: Sequence<String>): Gazetteer = Gazetteer(lines.mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 11) return@mapNotNull null
            runCatching {
                GazPlace(
                    // (0.35) The id is left empty (nothing reads it); the kind and the region's Arabic name follow.
                    // (26 December 2026) Behind a '|' stands what the name was before ([GazPlace.otherNames]).
                    id = f[0].toIntOrNull() ?: 0, name = f[1].substringBefore('|'), nameAr = f[2].substringBefore('|').ifBlank { null },
                    point = GeoPoint(f[3].toInt() / 1e5, f[4].toInt() / 1e5, f[10].toDouble()),
                    countryCode = f[5], admin1Code = f[6], admin1Name = f[7], population = f[8].toInt(), zoneId = f[9],
                    neighbourhood = f.getOrNull(11) == "1", admin1NameAr = f.getOrNull(12)?.ifBlank { null },
                    otherNames = namesBefore(f[1]), otherNamesAr = namesBefore(f[2]),
                )
            }.getOrNull()
        }.toList())

        private fun namesBefore(field: String): List<String> = if ('|' in field) field.split('|').drop(1) else emptyList()

        /**
         * (Bug hunt, 11 December 2026) The phone's fold ([WorldPlaces.fold]), so the watch's search (WearViewModel.search)
         * folds as the phone's does: until then letters with a stroke (ø, ł, đ, ħ) and Turkish dotless ı were kept, and
         * "Tromso", "Wroclaw", "Lodz" or "Diyarbakir" found nothing on the watch.
         */
        fun fold(s: String): String = WorldPlaces.fold(s)

        fun distanceKm(a: GeoPoint, b: GeoPoint): Double {
            val p1 = Math.toRadians(a.latitude); val p2 = Math.toRadians(b.latitude)
            val dp = p2 - p1; val dl = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
            return 2 * 6371.0088 * asin(sqrt(h.coerceIn(0.0, 1.0)))
        }
    }
}

/** Address parts as a reverse geocoder returns them (Android's Geocoder fills these). */
data class AddressParts(
    val subLocality: String?,
    val locality: String?,
    val subAdminArea: String?,
    val adminArea: String?,
    val countryCode: String?,
    val countryName: String?,
)

/** A display name: the most specific reliable area first, then where it is. */
data class PlaceLabel(val primary: String, val context: String?)

/**
 * Picks the name to show for a position. Precise location: neighbourhood or district when the geocoder knows one
 * ("Za'abeel", context "Dubai"); approximate location: the town or city only. Never invents a name: codes, numbers
 * and empty values are skipped, and when nothing usable is left the caller falls back to the offline gazetteer.
 */
object PlaceNaming {
    private val junk = Regex("^[0-9A-Z]{4,}\\+[0-9A-Z]{2,}.*|^[0-9\\s\\-]+$") // plus codes, pure numbers

    private fun clean(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() && !junk.matches(it) }

    fun label(a: AddressParts, precise: Boolean): PlaceLabel? {
        val sub = clean(a.subLocality)
        val city = clean(a.locality) ?: clean(a.subAdminArea)
        val admin = clean(a.adminArea)
        val country = clean(a.countryName)
        if (precise && sub != null && !sub.equals(city, true)) {
            return PlaceLabel(sub, city ?: admin ?: country)
        }
        val primary = city ?: admin ?: return null
        val context = listOf(admin, country).firstOrNull { it != null && !it.equals(primary, true) }
        return PlaceLabel(primary, context)
    }

    /**
     * (0.35) A saved place's line in [lang], by the owner's rule (7 December 2026): the place's own name in [lang] where
     * a real source has one ([own], in [lang]'s script, with [ownContext] where that is in the script too), else the
     * English name and its context ([en], [enContext]: "Al Barsha First, Dubai" in the Arabic app). Minhad never
     * translates or transliterates a name, and never puts two scripts in one line ("Al Barsha First، دبي").
     */
    /**
     * (Polish hunt, 15 December 2026) True where a place with no name of its own in [lang] is named by its Arabic name:
     * a language written in the Arabic script (Urdu), whose screens must show no Latin letters. The Arabic name is a
     * real source's (GeoNames, an authority's) and in the script [lang] is written in, so the owner's rule holds: never
     * translated or transliterated by Minhad. ("Dubai" on an Urdu screen was the English name.)
     */
    fun arabicStandsIn(lang: com.noor.prayer.text.Lang): Boolean =
        lang != com.noor.prayer.text.Langs.AR && lang.script == com.noor.prayer.text.Script.ARABIC

    /** Where GeoNames' names are romanised from the Arabic script: the Arab League's members, Iran and Afghanistan. */
    private val ROMANISED = setOf(
        "AE", "SA", "QA", "BH", "KW", "OM", "YE", "IQ", "SY", "JO", "LB", "PS", "IL", "EG", "LY", "TN", "DZ", "MA", "MR", "SD",
        "SO", "DJ", "KM", "IR", "AF",
    )

    /** The marks of the romanisation that stand for letters English does not write: ‘ (ayn) and ’ (hamza), and kin. */
    private val TRANSLITERATION_MARKS = charArrayOf('‘', '’', 'ʿ', 'ʾ', 'ʼ', 'ʻ', '`', '´')

    /** Those of [ROMANISED] whose towns the list spells the French way ("Béni Mellal", "Zahlé"), and French's own letters. */
    private val FRENCH_SPELT = setOf("DZ", "TN", "MA", "MR", "LB", "KM", "DJ")
    private const val FRENCH_LETTERS = "éèêëàâçîïôûùüœÉÈÊËÀÂÇÎÏÔÛÙÜŒ"
    private val COMBINING = Regex("\\p{M}+")
    private val SPACES = Regex(" {2,}")
    /** The scripts of a romanised name's letters: Latin, and the marks for ayn and hamza, which belong to none. */
    private val LATIN = setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED)

    /**
     * The list's (English) name as it is shown in [lang]: in plain letters where it is a romanisation of Arabic script
     * ("Al Buraymī" is "Al Buraymi"), else as it is. (25 December 2026: here for the phone and the watch alike. It was the
     * location page's and Settings' own, and every other screen, the widgets and the watch wrote the list's letters.) Only
     * for showing: what is saved, sent and compared keeps the list's name. A place known only by its name in another script
     * keeps every letter (the marks taken off were an Arabic name's hamzas too: "الأندلس"). A French page keeps French
     * accents where towns are spelt the French way ("Béni Mellal"), and a word cut short its apostrophe in every language
     * ("Cité d’Urgence", "M’Lila": it is no hamza).
     */
    fun plain(name: String, countryCode: String?, lang: com.noor.prayer.text.Lang): String {
        fun latin(s: String) = s.none { it.isLetter() && Character.UnicodeScript.of(it.code) !in LATIN }
        val country = countryCode?.uppercase()
        if (country !in ROMANISED || name.all { it.code < 128 } || !latin(name)) return name
        val frenchSpelt = country in FRENCH_SPELT
        val accents = frenchSpelt && lang == com.noor.prayer.text.Langs.FR
        val n = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
        /** The apostrophe at [i] stands after a single letter that begins a word, and before another letter. */
        fun cutShort(i: Int) = frenchSpelt && n[i] == '’' && i > 0 && n[i - 1].isLetter() && n.getOrNull(i - 2)?.isLetter() != true && n.getOrNull(i + 1)?.isLetter() == true
        val letters = buildString {
            for ((i, ch) in n.withIndex()) when {
                ch in TRANSLITERATION_MARKS -> if (cutShort(i)) append(ch)
                ch.code < 128 || (accents && ch in FRENCH_LETTERS) -> append(ch)
                else -> append(COMBINING.replace(java.text.Normalizer.normalize(ch.toString(), java.text.Normalizer.Form.NFD), ""))
            }
        }
        return java.text.Normalizer.normalize(letters.replace(SPACES, " ").trim(), java.text.Normalizer.Form.NFC).ifBlank { name }
    }

    fun shown(lang: com.noor.prayer.text.Lang, own: String?, ownContext: String?, en: String, enContext: String?): PlaceLabel {
        if (lang != com.noor.prayer.text.Langs.EN) {
            own?.trim()?.takeIf { PlaceScript.fits(it, lang) }?.let { o ->
                return PlaceLabel(o, ownContext?.trim()?.takeIf { PlaceScript.fits(it, lang) && !it.equals(o, true) })
            }
        }
        return PlaceLabel(en, enContext?.takeIf { sameScript(en, it) })
    }

    /** True if [a] and [b] are written in the same script (by their first letters; a text with no letters fits any). */
    fun sameScript(a: String, b: String): Boolean {
        fun script(s: String): Character.UnicodeScript? {
            var i = 0
            while (i < s.length) {
                val cp = s.codePointAt(i); i += Character.charCount(cp)
                if (!Character.isLetter(cp)) continue
                val sc = Character.UnicodeScript.of(cp)
                if (sc != Character.UnicodeScript.COMMON && sc != Character.UnicodeScript.INHERITED) return sc
            }
            return null
        }
        val x = script(a) ?: return true
        val y = script(b) ?: return true
        return x == y
    }

    /**
     * (0.35) As [label], in [lang]: the place's name is kept only where it is written in [lang]'s script
     * ([PlaceScript.fits]), and the context only from the parts in that script. A geocoder asked for Arabic often
     * answers a district in Latin letters ("Al Barsha First") beside its city in Arabic («دبي»): that district has no
     * Arabic name, so the answer is null and the app shows the English name (the owner's rule: the name in the user's
     * language where a real source has one, else the English one; never the city in its place). Until 0.34 the Latin
     * answer was stored as the Arabic name.
     */
    fun label(a: AddressParts, precise: Boolean, lang: com.noor.prayer.text.Lang?): PlaceLabel? {
        if (lang == null) return label(a, precise)
        val primary = label(a, precise) ?: return null
        if (!PlaceScript.fits(primary.primary, lang)) return null
        fun ok(s: String?): String? = clean(s)?.takeIf { PlaceScript.fits(it, lang) && !it.equals(primary.primary, true) }
        val context = primary.context?.let(::ok) ?: listOf(a.locality, a.subAdminArea, a.adminArea, a.countryName).firstNotNullOfOrNull(::ok)
        return PlaceLabel(primary.primary, context)
    }

    /**
     * Label from the offline gazetteer (district or town, then its province/emirate). (0.35) In Arabic: the place's
     * Arabic name, or null when it has none (until 0.34 its Latin name was returned, and stored as the Arabic name: the
     * owner's "the area I'm in is still displayed in English"). The province is GeoNames' English name, so the Arabic
     * label has no context.
     */
    fun label(g: GazPlace, arabic: Boolean): PlaceLabel? {
        if (arabic) return g.nameAr?.takeIf { PlaceScript.fits(it, com.noor.prayer.text.Langs.AR) }?.let { PlaceLabel(it, null) }
        return PlaceLabel(g.name, g.admin1Name.takeIf { it.isNotBlank() && !it.equals(g.name, true) })
    }
}
