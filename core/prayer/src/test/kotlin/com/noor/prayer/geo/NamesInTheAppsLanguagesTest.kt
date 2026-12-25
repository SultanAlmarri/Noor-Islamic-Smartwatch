package com.noor.prayer.geo

import com.noor.prayer.Places
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (25 December 2026) The app shows Makkah as «Мекка», "Mekke" or «مکہ» in its other languages, and the offline search
 * knew none of these names. Only names the app has: nothing is made up.
 */
class NamesInTheAppsLanguagesTest {
    private val world = GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
        .useLines { WorldPlaces.of(Gazetteer.parse(it.toList().asSequence()).places) }

    private fun near(query: String, city: com.noor.prayer.City) = world.search(query, 10).any { it.countryCode == city.countryCode && Gazetteer.distanceKm(it.point, city.point) < 25.0 }

    @Test fun everyNameFindsItsCity() {
        val towns = Places.ALL.filter { " - " !in it.nameEn && it.id != "hat" }
        assertEquals(33, towns.size)
        val lost = towns.flatMap { c -> c.names.filter { (_, name) -> !near(name, c) }.map { (lang, name) -> "$lang $name" } }
        assertEquals(emptyList(), lost)
    }

    @Test fun theFirstRow() = assertEquals(
        listOf("Makkah", "Makkah", "Makkah", "Makkah", "Cairo", "Cairo", "Istanbul", "Al Ain City", "New York City"),
        listOf("Мекка", "мекка", "Mekke", "La Mecque", "Kairo", "KAHİRE", "İstanbul", "Эль-Айн", "نیویارک شہر").map { world.search(it).firstOrNull()?.name ?: "nothing for $it" })

    @Test fun arabicPersianAndUrduLettersAreAlike() {
        for (q in listOf("مکہ", "مكه", "مکه", "مكة")) assertEquals("Makkah", world.search(q).firstOrNull { it.countryCode == "SA" }?.name, q)
        for (q in listOf("کراچی", "كراچي", "كراتشي")) assertEquals("Karachi", world.search(q).firstOrNull()?.name, q)
        for (q in listOf("قاہرہ", "القاهره", "القاہرہ")) assertEquals("Cairo", world.search(q).firstOrNull()?.name, q)
    }

    @Test fun aWordInsideANameComesAfterTheNamesThatBeginWithIt() {
        assertTrue(world.search("Mecque").any { it.name == "Makkah" })
        assertEquals("Paris", world.search("paris").first().name)
        assertEquals("London", world.search("london").first().name)
    }
}
