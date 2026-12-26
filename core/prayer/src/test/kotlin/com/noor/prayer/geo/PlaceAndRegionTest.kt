package com.noor.prayer.geo

import java.io.File
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (26 December 2026) 161 names of the offline list had their region or country behind a comma («سان فرانسيسكو، قرطبة», "Misato,
 * Saitama"), and it stood under them as well: the region was said twice in the search and where the place is confirmed. The
 * name stands alone now; whoever types the two together, with the comma or without, finds the place first, as before, on
 * the phone and on the watch.
 */
class PlaceAndRegionTest {
    private val gaz = GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader().useLines { Gazetteer.parse(it.toList().asSequence()) }
    private val world = WorldPlaces.of(gaz.places)
    /** The countries' names in English and Arabic, as the phone's search has them (WorldStore.countryNames). */
    private val countries: Map<String, Set<String>> = HashMap<String, MutableSet<String>>().also { m ->
        for (cc in world.countries()) for (lang in listOf("en", "ar")) m.getOrPut(WorldPlaces.countryKey(Locale("", cc).getDisplayCountry(Locale(lang)))) { LinkedHashSet() } += cc
    }

    private fun none(wrong: List<Any>) = assertTrue(wrong.isEmpty(), "${wrong.size}: " + wrong.take(100).joinToString("\n", "\n"))

    @Test fun theRegionStandsUnderTheNameNotInIt() {
        // As a row of the search reads: two that would read the same keep what tells them apart (today none does).
        val rows = gaz.places.groupingBy { Triple(it.countryCode, it.admin1NameAr ?: it.admin1Name, it.nameAr ?: it.name) }.eachCount()
        none(gaz.places.filter { p -> p.nameAr?.let { ar -> '،' in ar && Triple(p.countryCode, p.admin1NameAr ?: p.admin1Name, ar.substringBefore('،').trim()) !in rows } == true })
        // (These two commas are the names' own.)
        assertEquals(setOf("Sant Pere, Santa Caterina i La Ribera", "Thayngen, Altdorf"), gaz.places.filter { ',' in it.name }.map { it.name }.toSet())
        // Nor the country in the region's name: it stands beside it. (Spanish Wells is written so by GeoNames.)
        assertEquals(setOf("سبانش، ويلز"), gaz.places.mapNotNull { it.admin1NameAr }.filter { '،' in it }.toSet())
    }

    /** What [p]'s row says, for a message. */
    private fun WorldPlaces.Place?.said() = this?.let { "$name/$nameAr, $regionName ($countryCode)" }
    private fun GazPlace?.said() = this?.let { "$name/$nameAr, $admin1Name ($countryCode)" }

    @Test fun theNameWithItsRegionFindsThePlaceFirst() {
        val comma = Regex("\\s*[,،]\\s*")
        val mended = gaz.places.filter { p -> (p.otherNames + p.otherNamesAr).any { comma.containsMatchIn(it) && !it.startsWith("Al-Medy") } }
        val wrong = ArrayList<String>()
        var asked = 0
        for (p in mended) {
            val before = (p.otherNames + p.otherNamesAr).filter { comma.containsMatchIn(it) }
            val now = listOf("${p.name}, ${p.admin1Name}") + listOfNotNull(p.nameAr?.let { ar -> p.admin1NameAr?.let { "$ar، $it" } })
            for (typed in (before + now).flatMap { listOf(it, it.replace(comma, " ")) }) {
                asked++
                // (Two of one name in regions of one name, San Juan in Argentina's and in Puerto Rico's, the words cannot tell.)
                fun same(name: String, nameAr: String?, region: String, regionAr: String?) = (name == p.name && region == p.admin1Name) || (nameAr != null && nameAr == p.nameAr && regionAr == p.admin1NameAr)
                for ((where, found) in mapOf("search" to world.search(typed, 60, countries), "one country" to world.search(typed, 60, p.countryCode), "weather" to world.search(typed, 60))) {
                    val at = found.indexOfFirst { it.name == p.name && it.countryCode == p.countryCode && it.regionCodeIs(p) }
                    if (at < 0 || found.take(at).any { !same(it.name, it.nameAr, it.regionName, it.regionNameAr) }) wrong += "$where: $typed -> ${found.firstOrNull().said()}, not ${p.said()}"
                }
                val found = gaz.search(typed, 12); val at = found.indexOf(p)
                if (at < 0 || found.take(at).any { !same(it.name, it.nameAr, it.admin1Name, it.admin1NameAr) }) wrong += "watch: $typed -> ${found.firstOrNull().said()}, not ${p.said()}"
            }
        }
        none(wrong)
        assertTrue(mended.size >= 161 && asked > 600, "${mended.size} places, $asked searches")
    }

    private fun WorldPlaces.Place.regionCodeIs(p: GazPlace) = admin1Code == p.admin1Code && Gazetteer.distanceKm(point, p.point) < 0.1

    /** The same for any other place, which had no such name before. A name that has it all goes first, then the countries, then the regions. */
    @Test fun anyPlaceWithItsRegion() {
        for ((typed, name, cc) in listOf(Triple("Portland Maine", "Portland", "US"), Triple("Maine, Portland", "Portland", "US"), Triple("Rome, Georgia", "Rome", "US"), Triple("Bow England", "Bow", "GB"),
            Triple("قرطبة سان فرانسيسكو", "San Francisco", "AR"), Triple("san francisco,cordoba", "San Francisco", "AR"), Triple("San Francisco", "San Francisco", "US"),
            Triple("Tripoli Lebanon", "Tripoli", "LB"), Triple("New York City", "New York City", "US"))) {
            val phone = world.search(typed, 60, countries).firstOrNull()
            assertEquals(name to cc, phone?.name to phone?.countryCode, "$typed, phone")
        }
        for ((typed, name, cc) in listOf(Triple("Portland Maine", "Portland", "US"), Triple("Rome, Georgia", "Rome", "US"), Triple("San Francisco Cordoba", "San Francisco", "AR"), Triple("San Francisco", "San Francisco", "US"))) {
            val watch = gaz.search(typed, 12).firstOrNull()
            assertEquals(name to cc, watch?.name to watch?.countryCode, "$typed, watch")
        }
        assertEquals("Maine", world.search("Portland Maine", 60).first().regionName); assertEquals("Maine", gaz.search("Portland, Maine").first().admin1Name)
        // Nothing of that name, or no such region: nothing.
        for (typed in listOf("Portland Zzzz", "Zzzz Maine", "Portland,", ",", "a b")) assertEquals(world.search(typed.trim(',', ' ')).size, world.search(typed).size, typed)
        assertTrue(world.search("Portland Zzzz").isEmpty() && gaz.search("Zzzz Maine").isEmpty())
    }

    /** One space, whatever stands between two words; a name written with a dash between spaces is found as before. */
    @Test fun theKeyOfASearch() {
        assertEquals("san francisco cordoba", PlaceSpellings.searchKey(" San Francisco ,  Córdoba "))
        assertEquals("al ain", PlaceSpellings.searchKey("Al-‘Ain"))
        assertEquals("سان فرانسيسكو قرطبه", PlaceSpellings.searchKey("سان فرانسيسكو، قرطبة"))
        assertEquals(listOf("a b" to "c", "b c" to "a", "a" to "b c", "c" to "a b"), PlaceSpellings.placeAndRegion("A, b-c"))
        assertEquals(emptyList(), PlaceSpellings.placeAndRegion("one"))
    }
}
