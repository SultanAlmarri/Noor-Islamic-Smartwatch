package com.noor.prayer.geo

import com.noor.prayer.GeoPoint
import kotlin.math.pow

/**
 * The phone's offline places (GeoNames, CC BY 4.0). Since 0.35 the offline gazetteer's ([of]: 44,166 towns, cities and
 * districts, tools/geo/build_gazetteer.py); from 0.9.7 to 0.34 world.bin's 839,301 (7.8 MB, removed: the owner finds
 * the app large enough). The online search finds the places it does not hold.
 *
 * Kept compact (names as UTF-8 bytes, numbers in flat arrays), and loaded only while the location screens are open. Browse: [countries] → [cities] of a country → [areas] of a city. Search: [search], in English (accents
 * and case ignored) or Arabic (diacritics and letter forms ignored). Each place carries its time zone.
 */
class WorldPlaces private constructor(
    private val zones: Array<String>,
    private val adminKeys: Array<String>,
    private val adminNames: Array<String>,
    private val adminNamesAr: Array<String>,
    private val names: ByteArray, private val nameStart: IntArray,
    private val namesAr: ByteArray, private val nameArStart: IntArray,
    private val lat: IntArray, private val lon: IntArray,
    private val admin: ShortArray, private val pop: IntArray, private val zone: ShortArray, private val elev: ShortArray,
    private val kind: ByteArray,
) {
    val size: Int get() = lat.size

    /** A place, by its row. */
    data class Place(
        val row: Int, val name: String, val nameAr: String?, val point: GeoPoint, val countryCode: String,
        val admin1Code: String, val regionName: String, val regionNameAr: String?, val population: Int, val zoneId: String,
        val neighbourhood: Boolean,
        /** (0.35) Its names in the languages other than English and Arabic, by tag (only where the list has one). */
        val names: Map<String, String> = emptyMap(),
        /** (0.35) Its region's names in the languages other than English and Arabic, by tag. */
        val regionNames: Map<String, String> = emptyMap(),
    ) {
        /**
         * (0.35) Its name in [lang] (Arabic or one of the nine), or null when the list has none. (21 December 2026) A
         * bundled city's name in [lang] before the Arabic stands in (Urdu «دبئی» for Dubai, not «دبي»).
         */
        fun nameIn(lang: com.noor.prayer.text.Lang): String? = if (lang == com.noor.prayer.text.Langs.AR) nameAr else names[lang.tag]
            ?: com.noor.prayer.Places.namesFor(name, countryCode)[lang.tag] ?: nameAr?.takeIf { PlaceNaming.arabicStandsIn(lang) }

        /** (0.35) Its region's name in [lang] (Arabic or one of the nine), or null when the list has none. */
        fun regionNameIn(lang: com.noor.prayer.text.Lang): String? = if (lang == com.noor.prayer.text.Langs.AR) regionNameAr else regionNames[lang.tag] ?: regionNameAr?.takeIf { PlaceNaming.arabicStandsIn(lang) }

        /** "AE-DU"-style region code where Noor needs one (Dubai emirate for IACAD), as [GazPlace.region]. */
        val region: String? get() = if (countryCode == "AE" && admin1Code == "03") "AE-DU" else if (countryCode == "AE") "AE-OTHER" else null
    }

    fun place(row: Int): Place {
        val a = admin[row].toInt()
        val key = adminKeys[a]
        val dot = key.indexOf('.')
        // The name shown is the first; the others (after '|') are other spellings, for search ([GazPlace.otherNames]).
        return Place(row, name(row), text(namesAr, nameArStart, row).substringBefore('|').ifEmpty { null },
            GeoPoint(lat[row] / Q, lon[row] / Q, elev[row].toDouble()), key.substring(0, dot), key.substring(dot + 1),
            adminNames[a], adminNamesAr[a].ifEmpty { null }, pop[row], zones[zone[row].toInt()], kind[row].toInt() == 1)
    }

    private fun text(b: ByteArray, st: IntArray, row: Int) = String(b, st[row], st[row + 1] - 1 - st[row], Charsets.UTF_8)
    private fun name(row: Int) = text(names, nameStart, row).substringBefore('|')

    private fun cc(row: Int): String = adminKeys[admin[row].toInt()].substring(0, 2)

    private val countryRanges: Map<String, IntRange> by lazy {
        val m = LinkedHashMap<String, IntRange>()
        var start = 0
        for (i in 1..size) if (i == size || admin[i] != admin[start] && cc(i) != cc(start)) { m[cc(start)] = start until i; start = i }
        m
    }

    /** Every country with places, by ISO code. */
    fun countries(): Set<String> = countryRanges.keys

    /** How many places a country has. */
    fun count(countryCode: String): Int = countryRanges[countryCode]?.let { it.last - it.first + 1 } ?: 0

    /** A region of a country (state, province, emirate, governorate: GeoNames' first-level divisions). */
    data class Region(
        val index: Int, val countryCode: String, val code: String, val name: String, val nameAr: String?,
        /** Towns, cities and villages in it. */
        val places: Int,
        /** Its largest town or city. */
        val largest: Place?,
        /** (0.35) Its names in the languages other than English and Arabic, by tag. */
        val names: Map<String, String> = emptyMap(),
    ) {
        /** (0.35) Its name in [lang] (Arabic or one of the nine), or null when the list has none. */
        fun nameIn(lang: com.noor.prayer.text.Lang): String? = if (lang == com.noor.prayer.text.Langs.AR) nameAr else names[lang.tag] ?: nameAr?.takeIf { PlaceNaming.arabicStandsIn(lang) }
    }

    private val adminRanges: Map<Int, IntRange> by lazy {
        val m = HashMap<Int, IntRange>()
        var start = 0
        for (i in 1..size) if (i == size || admin[i] != admin[start]) { m[admin[start].toInt()] = start until i; start = i }
        m
    }

    /**
     * The regions of a country, in alphabetical order (of the names in [arabic] or English), each with its number of
     * places and its largest town. Places GeoNames gives no region come last, under an empty name.
     */
    fun regions(countryCode: String, arabic: Boolean = false): List<Region> {
        val r = countryRanges[countryCode] ?: return emptyList()
        val seen = LinkedHashSet<Int>()
        for (i in r) seen += admin[i].toInt()
        return seen.map { a ->
            val ar = adminRanges.getValue(a)
            val towns = ar.filter { kind[it].toInt() == 0 }
            val key = adminKeys[a]
            Region(a, countryCode, key.substring(key.indexOf('.') + 1), adminNames[a], adminNamesAr[a].ifEmpty { null }, towns.size,
                towns.maxByOrNull { pop[it] }?.let { place(it) })
        }.filter { it.places > 0 }.sortedWith(compareBy<Region> { it.name.isBlank() || it.code == "00" }.thenBy { sortKey(if (arabic) it.nameAr ?: it.name else it.name) })
    }

    /** Towns, cities and villages of one region: largest first, then by name. */
    fun cities(region: Region): List<Place> {
        val r = adminRanges[region.index] ?: return emptyList()
        return r.filter { kind[it].toInt() == 0 }.map { place(it) }.sortedWith(compareByDescending<Place> { it.population }.thenBy { fold(it.name) })
    }

    /** The [n] largest towns and cities of a country. */
    fun largest(countryCode: String, n: Int): List<Place> {
        val r = countryRanges[countryCode] ?: return emptyList()
        return r.filter { kind[it].toInt() == 0 }.sortedByDescending { pop[it] }.take(n).map { place(it) }
    }

    /** Towns, cities and villages of a country: largest first, then by name. */
    fun cities(countryCode: String): List<Place> {
        val r = countryRanges[countryCode] ?: return emptyList()
        return r.filter { kind[it].toInt() == 0 }.map { place(it) }.sortedWith(compareByDescending<Place> { it.population }.thenBy { fold(it.name) })
    }

    /** How far a city's districts reach from its centre: about 7 km for 100,000 people, 26 km for 3 million. */
    fun reachKm(population: Int): Double = (5.0 * (population.coerceAtLeast(1) / 50_000.0).pow(0.4)).coerceIn(3.0, 45.0)

    /**
     * The districts and neighbourhoods of [city] (within its reach, same country), and the small places of its own
     * region inside that reach (suburbs and villages GeoNames lists as places), alphabetically.
     */
    fun areas(city: Place): List<Place> {
        val r = countryRanges[city.countryCode] ?: return emptyList()
        val reach = reachKm(city.population)
        val cityAdmin = admin[city.row]
        val out = ArrayList<Place>()
        val win = (reach / 111.0 * Q).toInt() + 1
        val la = lat[city.row]
        for (i in r) {
            if (i == city.row || lat[i] < la - win || lat[i] > la + win) continue
            val isArea = kind[i].toInt() == 1 || (admin[i] == cityAdmin && pop[i] < minOf(city.population, 50_000))
            if (!isArea) continue
            if (Gazetteer.distanceKm(GeoPoint(lat[i] / Q, lon[i] / Q), city.point) <= reach) out += place(i)
        }
        return out.sortedBy { sortKey(it.name) }
    }

    /**
     * The city [p] belongs to: of the towns and cities of [countryCode] whose reach ([reachKm]) covers [p], the largest
     * (Dubai Marina belongs to Dubai, not to the smaller Palm Jumeirah next to it); else the nearest town within 30 km.
     */
    fun cityOf(p: GeoPoint, countryCode: String): Place? {
        val r = countryRanges[countryCode] ?: return null
        var best = -1; var nearest = -1; var nearestD = 30.0
        val la = (p.latitude * Q).toInt(); val win = (45.0 / 111.0 * Q).toInt() + 1
        for (i in r) {
            if (kind[i].toInt() != 0 || lat[i] < la - win || lat[i] > la + win) continue
            val d = Gazetteer.distanceKm(p, GeoPoint(lat[i] / Q, lon[i] / Q))
            if (pop[i] >= 20_000 && d <= reachKm(pop[i]) && (best < 0 || pop[i] > pop[best])) best = i
            if (d < nearestD) { nearestD = d; nearest = i }
        }
        return (if (best >= 0) best else nearest).takeIf { it >= 0 }?.let { place(it) }
    }

    /** The named place nearest [p] (any kind), within [maxKm]; for naming a point picked on the map. */
    fun nearest(p: GeoPoint, maxKm: Double = 25.0, neighbourhoods: Boolean = true): Place? {
        var best = -1; var bestD = maxKm
        val la = (p.latitude * Q).toInt()
        val win = (maxKm / 111.0 * Q).toInt() + 1
        for (i in 0 until size) {
            if (lat[i] < la - win || lat[i] > la + win || (!neighbourhoods && kind[i].toInt() == 1)) continue
            val d = Gazetteer.distanceKm(p, GeoPoint(lat[i] / Q, lon[i] / Q))
            if (d < bestD) { bestD = d; best = i }
        }
        return if (best >= 0) place(best) else null
    }

    /**
     * Places whose name matches [query]: names that start with it first, then names with a word that starts with it,
     * then names that contain it; within each, towns and cities by size, then neighbourhoods. Latin queries ignore case
     * and accents; Arabic queries ignore diacritics and the forms of alef, ta marbuta and alef maqsura. (25 December 2026)
     * A hyphen is a space and an apostrophe is nothing ("Al-Ain", "Taif", "Sana'a" found nothing), and a place is found by
     * its other usual spellings too ([PlaceSpellings]: "Mecca" found nothing), as if its name began with them; so are the
     * cities whose names the app has in its other languages ([com.noor.prayer.Places]: «Мекка», "Kairo", «مکہ»).
     * (26 December 2026) Where no name has it all, the place named with its region ([inRegion]).
     */
    fun search(query: String, limit: Int = 60, countryCode: String? = null): List<Place> = named(query, limit, countryCode).ifEmpty { inRegion(query, limit, countryCode) }

    private fun named(query: String, limit: Int, countryCode: String?): List<Place> =
        find(PlaceSpellings.searchKey(query), limit, listOf(countryCode?.let { countryRanges[it] } ?: (0 until size)))

    /**
     * (26 December 2026) The place named with its region, as the rows of the search show the two: "San Francisco, Cordoba",
     * with the comma or without, in either order. The ones of the whole name first.
     */
    private fun inRegion(query: String, limit: Int, countryCode: String?): List<Place> {
        for ((place, region) in PlaceSpellings.placeAndRegion(query)) {
            val regions = adminRanges.filterKeys { a -> (countryCode == null || adminKeys[a].startsWith("$countryCode.")) && PlaceSpellings.isRegion(region, adminNames[a], adminNamesAr[a]) }
            val found = find(place, Int.MAX_VALUE, regions.values.toList())
            if (found.isNotEmpty()) return found.sortedBy { !PlaceSpellings.isWhole(place, it.name, it.nameAr) }.take(limit)
        }
        return emptyList()
    }

    private fun find(needle: String, limit: Int, ranges: List<IntRange>): List<Place> {
        if (needle.length < 2) return emptyList()
        val arabic = needle.any { it in '؀'..'ۿ' }
        val bytes = if (arabic) namesAr else names
        val starts = if (arabic) nameArStart else nameStart
        val buf = CharArray(256)
        /** The letters an apostrophe stood before: they begin a word. */
        val begins = BooleanArray(256)
        val n0 = needle[0]
        val hits = ArrayList<Long>()
        fun hit(tier: Int, row: Int) = (tier.toLong() shl 60) or (kind[row].toLong() shl 56) or ((Int.MAX_VALUE - pop[row]).toLong() shl 24) or row.toLong()
        for (range in ranges) for (row in range) {
            // Fold the row's name (UTF-8) into buf, then look for the needle in it.
            var p = starts[row]; val end = starts[row + 1] - 1
            if (end - p < needle.length) continue
            var len = 0
            var after = false
            while (p < end && len < buf.size) {
                val b0 = bytes[p].toInt() and 0xff
                val cp: Int
                if (b0 < 0x80) { cp = b0; p += 1 }
                else if (b0 < 0xE0) { cp = ((b0 and 0x1f) shl 6) or (bytes[p + 1].toInt() and 0x3f); p += 2 }
                else if (b0 < 0xF0) { cp = ((b0 and 0x0f) shl 12) or ((bytes[p + 1].toInt() and 0x3f) shl 6) or (bytes[p + 2].toInt() and 0x3f); p += 3 }
                else { cp = 0xFFFD; p += 4 }
                val f = searched(cp)
                if (f == '\'') after = true
                else if (f != DROP && (f != ' ' || (len > 0 && buf[len - 1] != ' '))) { begins[len] = after; after = false; buf[len++] = f }
            }
            var tier = 3
            var i = 0
            while (i <= len - needle.length && tier > 0) {
                if (buf[i] == n0) {
                    var k = 1
                    while (k < needle.length && buf[i + k] == needle[k]) k++
                    if (k == needle.length) {
                        val tt = if (i == 0 || buf[i - 1] == '|') 0 else if (buf[i - 1] == ' ' || begins[i]) 1 else 2
                        if (tt < tier) tier = tt
                    }
                }
                i++
            }
            if (tier < 3) hits += hit(tier, row)
        }
        val others = HashMap<Int, Int>()
        for ((spelling, row) in spelled) if (ranges.any { row in it }) {
            val tier = if (spelling.startsWith(needle)) 0 else if (" $needle" in spelling) 1 else continue
            others.merge(row, tier) { a, b -> minOf(a, b) }
        }
        if (others.isNotEmpty()) {
            hits.removeAll { h -> val row = (h and 0xFFFFFF).toInt(); (row in others).also { if (it) others.merge(row, (h ushr 60).toInt()) { a, b -> minOf(a, b) } } }
            others.mapTo(hits) { (row, tier) -> hit(tier, row) }
        }
        hits.sort()
        return hits.take(limit).map { place((it and 0xFFFFFF).toInt()) }
    }

    /**
     * [search], and where nothing has the whole text in its name, the place named with its country ("Birmingham UK",
     * "Tripoli, Lebanon", «ليبيا طرابلس»), in either order (25 December 2026). [countries]: the countries' names, as
     * [countryKey] writes them, and their codes. A name with a country's in it is so found by its name ("Mexico City").
     * (26 December 2026) After the countries, the regions ([inRegion]): "Rome Georgia" is in the United States.
     */
    fun search(query: String, limit: Int, countries: Map<String, Set<String>>): List<Place> {
        val whole = named(query, limit, null)
        if (whole.isNotEmpty()) return whole
        val words = query.split(' ', ',', '،').filter { it.isNotBlank() }
        for (n in words.size - 1 downTo 1) for ((country, name) in listOf(words.takeLast(n) to words.dropLast(n), words.take(n) to words.drop(n))) {
            val found = countries[countryKey(country.joinToString(" "))].orEmpty().filter { it in countryRanges }.flatMap { named(name.joinToString(" "), limit, it) }
            if (found.isNotEmpty()) return found.take(limit)
        }
        return inRegion(query, limit, null)
    }

    /** The other spellings of [PlaceSpellings], each with the row of its place (the largest of that name in the country). */
    private val spelled: List<Pair<String, Int>> by lazy {
        PlaceSpellings.entries.groupBy { it.countryCode }.flatMap { (cc, entries) ->
            val wanted = entries.associateBy { it.name }
            val row = HashMap<String, Int>()
            for (i in countryRanges[cc] ?: IntRange.EMPTY) {
                val key = PlaceSpellings.searchKey(name(i))
                if (key in wanted && row[key].let { it == null || pop[i] > pop[it] }) row[key] = i
            }
            entries.flatMap { e -> row[e.name]?.let { r -> e.spellings.map { it to r } }.orEmpty() }
        } + com.noor.prayer.Places.ALL.flatMap { city ->
            // The town of that name there ("Al Ain" is the list's "Al Ain City"); a district of Dubai has none.
            val key = PlaceSpellings.searchKey(city.nameEn)
            (countryRanges[city.countryCode] ?: IntRange.EMPTY).filter { i ->
                kind[i].toInt() == 0 && PlaceSpellings.searchKey(name(i)).let { it == key || it.startsWith("$key ") } &&
                    Gazetteer.distanceKm(GeoPoint(lat[i] / Q, lon[i] / Q), city.point) < 25.0
            }.maxByOrNull { pop[it] }?.let { r -> city.names.values.map(PlaceSpellings::searchKey).distinct().map { it to r } }.orEmpty()
        }
    }

    companion object {
        private const val Q = 1e4
        internal const val DROP = '\u0000'

        /** A country's name as [search] compares it: [PlaceSpellings.searchKey] without full stops ("U.K."). */
        fun countryKey(name: String): String = PlaceSpellings.searchKey(name.replace(".", ""))

        /** The countries' usual short names, which no list of full names has. */
        val COUNTRY_SHORT = mapOf("GB" to listOf("UK", "Britain", "بريطانيا"), "US" to listOf("USA", "US", "America", "أمريكا"),
            "AE" to listOf("UAE", "Emirates", "الإمارات"), "SA" to listOf("KSA", "Saudi", "السعودية"), "TR" to listOf("Turkey"))

        /** Alphabetical order that ignores accents, case and leading marks such as ‘ in ‘Ayāl. */
        fun sortKey(name: String): String = fold(name).trimStart('\'', ' ', '-', '(')

        /**
         * Text folded for search, one character at a time: lower case, accents and Arabic diacritics and tatweel
         * removed; the forms of alef become alef, ta marbuta ha, alef maqsura ya, and the hamza seats their letter;
         * Turkish dotless ı becomes i.
         */
        fun fold(s: String): String {
            val b = StringBuilder(s.length)
            for (ch in s) { val f = folded(ch.code); if (f != DROP) b.append(f) }
            return b.toString()
        }

        private fun isMark(ch: Char): Boolean = Character.getType(ch).let {
            it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() || it == Character.ENCLOSING_MARK.toInt()
        }

        /**
         * What each letter is folded to, 256 letters at a time, made when one of them is first met. (26 December 2026: all
         * 65,536 were made for the first name folded in a process, 80 to 100 ms on an emulator, before the first page of
         * whoever has a saved or found place. A name needs one page or two.)
         */
        private val pages = java.util.concurrent.atomic.AtomicReferenceArray<CharArray>(256)
        internal fun folded(c: Int): Char {
            val page = pages.get(c shr 8) ?: CharArray(256) { foldOne((c and 0xff00) or it) }.also { pages.set(c shr 8, it) }
            return page[c and 0xff]
        }
        /** [folded] for the place searches: a hyphen and a comma are spaces ([PlaceSpellings.searchKey]). */
        internal fun searched(c: Int): Char = folded(c).let { if (it == '-' || it == ',' || it == '،') ' ' else it }
        /** How many of the 256 pages are made (for the test). */
        internal fun pagesMade(): Int = (0 until pages.length()).count { pages.get(it) != null }

        private fun foldOne(c: Int): Char {
            val ch = c.toChar()
            return when {
                c == 0 -> DROP
                c < 128 -> ch.lowercaseChar()
                ch == 'ـ' || isMark(ch) -> DROP
                ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> 'ا'
                ch == 'ة' -> 'ه'
                ch == 'ى' || ch == 'ئ' -> 'ي'
                ch == 'ؤ' -> 'و'
                // (25 December 2026) Persian's and Urdu's own forms of kaf, ya and ha: «مکہ» is «مكة».
                ch == 'ک' -> 'ك'
                ch == 'ی' || ch == 'ے' || ch == 'ۓ' -> 'ي'
                ch == 'ہ' || ch == 'ۂ' || ch == 'ۃ' || ch == 'ھ' || ch == 'ە' || ch == 'ۀ' -> 'ه'
                ch == '’' || ch == '‘' || ch == 'ʼ' || ch == 'ʻ' -> '\''
                // (0.35 bug hunt) Turkish dotless i has no accent to take off: "Diyarbakır" typed on a Turkish
                // keyboard never found "Diyarbakir". (Dotted capital İ folds to i through its accent, below.)
                ch == 'ı' -> 'i'
                // (Bug hunt, 11 December 2026) Letters whose stroke is not an accent Unicode takes off either: "Tromso",
                // "Wroclaw" and "Lodz" typed on a plain keyboard found nothing offline (Tromsø, Wrocław, Łódź).
                ch == 'ø' || ch == 'Ø' -> 'o'
                ch == 'ł' || ch == 'Ł' -> 'l'
                ch == 'đ' || ch == 'Đ' -> 'd'
                ch == 'ħ' || ch == 'Ħ' -> 'h'
                Character.isSurrogate(ch) -> ch
                else -> {
                    val d = java.text.Normalizer.normalize(ch.toString(), java.text.Normalizer.Form.NFD)
                    (if (d.length > 1 && d.drop(1).all { isMark(it) }) d[0] else ch).lowercaseChar()
                }
            }
        }

        /**
         * (0.35) The places of the offline gazetteer (assets/gazetteer.bin, [Gazetteer]), in the order the list needs:
         * by country, region, kind (towns first), then population, largest first. world.bin (7.8 MB, 839,301 places),
         * read here until 0.34, was removed from the phone (the owner: the app is large enough); the gazetteer, about
         * 1 MB and 44,166 places, is what is left offline, and the online search finds the rest.
         */
        fun of(gazetteer: List<GazPlace>): WorldPlaces {
            val rows = gazetteer.sortedWith(compareBy<GazPlace>({ it.countryCode }, { it.admin1Code }, { if (it.neighbourhood) 1 else 0 })
                .thenByDescending { it.population }.thenBy { it.name })
            val n = rows.size
            val zones = rows.map { it.zoneId }.distinct().sorted()
            val zi = zones.withIndex().associate { it.value to it.index }
            val keys = ArrayList<String>(); val keyNames = ArrayList<String>(); val keyNamesAr = ArrayList<String>()
            val ki = HashMap<String, Int>()
            val admin = ShortArray(n)
            for ((r, g) in rows.withIndex()) {
                val key = "${g.countryCode}.${g.admin1Code}"
                admin[r] = ki.getOrPut(key) { keys += key; keyNames += g.admin1Name; keyNamesAr += g.admin1NameAr.orEmpty(); keys.size - 1 }.toShort()
            }
            fun column(get: (GazPlace) -> String): Pair<ByteArray, IntArray> {
                val out = java.io.ByteArrayOutputStream(n * 12)
                val st = IntArray(n + 1)
                for ((r, g) in rows.withIndex()) {
                    st[r] = out.size()
                    out.write(get(g).replace('\n', ' ').toByteArray(Charsets.UTF_8)); out.write('\n'.code)
                }
                st[n] = out.size()
                return out.toByteArray() to st
            }
            fun all(shown: String, others: List<String>) = if (others.isEmpty()) shown else (listOf(shown) + others).joinToString("|")
            val (names, nameStart) = column { all(it.name, it.otherNames) }
            val (namesAr, nameArStart) = column { all(it.nameAr.orEmpty(), it.otherNamesAr) }
            return WorldPlaces(zones.toTypedArray(), keys.toTypedArray(), keyNames.toTypedArray(), keyNamesAr.toTypedArray(),
                names, nameStart, namesAr, nameArStart,
                IntArray(n) { Math.round(rows[it].point.latitude * Q).toInt() }, IntArray(n) { Math.round(rows[it].point.longitude * Q).toInt() },
                admin, IntArray(n) { rows[it].population }, ShortArray(n) { zi.getValue(rows[it].zoneId).toShort() },
                ShortArray(n) { rows[it].point.elevationM.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() },
                ByteArray(n) { if (rows[it].neighbourhood) 1 else 0 })
        }
    }
}
