package com.noor.prayer.geo

import com.noor.prayer.GeoPoint
import com.noor.prayer.authority.Authorities
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (Bug hunt, 25 December 2026) The approximate location is named by the largest town within 30 km, and on a watch set up
 * alone that town's country gives the prayer-time authority. It was taken from over the border too: 300 of the list's
 * 44,167 places would have had another country's (or in the Emirates another emirate's) authority.
 */
class LargestTownThisSideTest {
    private val list by lazy {
        GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader().useLines { Gazetteer.parse(it.toList().asSequence()) }
    }

    @Test fun theLargestTownIsOnThisSideOfTheBorder() {
        for ((name, cc) in listOf(
            "San Diego" to "US", "El Paso" to "US", "Johor Bahru" to "MY", "Batam" to "ID", "Mulhouse" to "FR", "Offenburg" to "DE", "Kortrijk" to "BE",
            "Khorramshahr" to "IR", "Dubrovnik" to "HR", "Tabarka" to "TN", "Mytilene" to "GR", "Al Majaz" to "AE", "Raxaul" to "IN",
        )) {
            val at = list.places.filter { it.name == name && it.countryCode == cc }.maxBy { it.population }
            val town = list.nearest(at.point, 30.0, specific = false)!!
            assertEquals(cc, town.countryCode, "$name's largest town is ${town.name}")
            assertEquals(at.region, town.region, "$name's largest town is ${town.name}")
            assertTrue(town.population >= at.population, "$name: ${town.name} is no smaller")
        }
        // As before away from a border: a suburb is named by its city.
        assertEquals("Dubai", list.nearest(GeoPoint(25.1135, 55.1990), 30.0, specific = false)!!.name)
        assertEquals("Singapore", list.nearest(GeoPoint(1.4467, 103.7690), 30.0, specific = false)!!.name)
    }

    /** The countries of Europe, the Gulf, the Levant and North Africa, where the borders are close together: every listed place there. */
    @Test fun noPlaceTakesAnotherCountrysAuthority() {
        val near = list.places.filter { it.point.latitude in 20.0..52.0 && it.point.longitude in 1.0..58.0 }
        assertTrue(near.size > 5000)
        val wrong = near.filter { a -> list.nearest(a.point, 30.0, specific = false)!!.let { b -> Authorities.forPlace(a.countryCode, a.region) != Authorities.forPlace(b.countryCode, b.region) } }
        // (Two places at the very same point on both sides of a border cannot be told apart by distance.)
        assertTrue(wrong.all { a -> list.places.any { it.countryCode != a.countryCode && Gazetteer.distanceKm(it.point, a.point) < 0.05 } }, wrong.joinToString { it.name + " " + it.countryCode })
    }

    @Test fun onlyTheKnownCountrysPlacesCount() {
        // The north of Al Ain: the nearest listed place is Oman's, 2 km away; the position is in the Emirates.
        val p = GeoPoint(24.2400, 55.7500)
        assertEquals("OM", list.nearest(p)!!.countryCode)
        for (specific in listOf(true, false)) assertEquals("AE", list.nearest(p, 30.0, specific, country = "AE")!!.countryCode)
        // A country with no place that near: as if it were not given.
        assertEquals(list.nearest(p), list.nearest(p, 30.0, true, country = "NZ"))
    }
}
