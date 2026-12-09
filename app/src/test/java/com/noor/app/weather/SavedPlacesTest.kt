package com.noor.app.weather

import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

/**
 * (0.36, plan 036 places) The weather's saved places: the prayer place always first and never in the list itself, at
 * most ten pages in all, no place twice, the order the user gives, and the list kept on the phone.
 * Robolectric: Android's org.json is only a stand-in in plain unit tests.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class SavedPlacesTest {
    private fun place(name: String, lat: Double, lon: Double, zone: String = "UTC") =
        SavedPlace(SavedPlace.idOf(lat, lon), lat, lon, zone, name, null, "GB")

    private val london = place("London", 51.5072, -0.1276, "Europe/London")
    private val riyadh = place("Riyadh", 24.7136, 46.6753, "Asia/Riyadh")
    private val makkah = place("Makkah", 21.4225, 39.8262, "Asia/Riyadh")
    private val dubai = GeoPoint(25.2048, 55.2708)

    @Test fun placesAreAddedInOrderAndNeverTwice() {
        var list = emptyList<SavedPlace>()
        for (p in listOf(london, riyadh, makkah)) {
            val (next, r) = SavedPlacesRules.add(list, p)
            assertEquals(SavedPlacesRules.Added.ADDED, r); list = next
        }
        assertEquals(listOf("London", "Riyadh", "Makkah"), list.map { it.nameEn })
        // the same place, or one within a few kilometres of it, is not added again
        val (same, r1) = SavedPlacesRules.add(list, place("London again", 51.52, -0.10))
        assertEquals(SavedPlacesRules.Added.ALREADY, r1); assertEquals(list, same)
        // a place 30 km away is another place
        assertEquals(SavedPlacesRules.Added.ADDED, SavedPlacesRules.add(list, place("Luton", 51.88, -0.42)).second)
    }

    @Test fun atMostTenPagesInAll() {
        var list = emptyList<SavedPlace>()
        for (k in 0 until 20) list = SavedPlacesRules.add(list, place("P$k", 10.0 + k, 10.0)).first
        assertEquals(SavedPlacesRules.MAX_EXTRA, list.size)
        assertEquals(9, list.size)
        assertEquals(SavedPlacesRules.Added.FULL, SavedPlacesRules.add(list, place("One more", -40.0, 100.0)).second)
        val pages = SavedPlacesRules.pages(list, dubai)
        assertEquals(10, pages.size)
        assertEquals(SavedPlacesRules.MAX_PLACES, pages.size)
        // a longer list (an older file) is cut to ten pages too
        val long = (0 until 15).map { place("Q$it", -10.0 - it, 0.0) }
        assertEquals(10, SavedPlacesRules.pages(long, dubai).size)
        assertEquals(9, SavedPlacesRules.decode(SavedPlacesRules.encode(long)).size)
    }

    @Test fun thePrayerPlaceIsAlwaysFirstAndCannotBeMovedOrRemoved() {
        val list = listOf(london, riyadh, makkah)
        val pages = SavedPlacesRules.pages(list, dubai)
        assertEquals(WeatherPlace.Prayer, pages.first())
        assertEquals(listOf(london, riyadh, makkah), pages.drop(1).map { (it as WeatherPlace.Extra).place })
        // moving the first added place towards the front keeps it after the prayer place
        val moved = SavedPlacesRules.move(list, london.id, -5)
        assertEquals(list, moved)
        assertEquals(WeatherPlace.Prayer, SavedPlacesRules.pages(moved, dubai).first())
        // nothing in the list is the prayer place, so removing never takes it away
        assertEquals(WeatherPlace.Prayer, SavedPlacesRules.pages(emptyList(), dubai).single())
        // an added place where the prayer place now is (the user travelled there) is not shown twice, but is kept
        val there = SavedPlacesRules.pages(list, GeoPoint(24.70, 46.70))
        assertEquals(listOf("London", "Makkah"), there.drop(1).map { (it as WeatherPlace.Extra).place.nameEn })
    }

    @Test fun placesAreRemovedAndReordered() {
        val list = listOf(london, riyadh, makkah)
        assertEquals(listOf(london, makkah), SavedPlacesRules.remove(list, riyadh.id))
        assertEquals(list, SavedPlacesRules.remove(list, "nowhere"))
        assertEquals(listOf(riyadh, london, makkah), SavedPlacesRules.move(list, riyadh.id, -1))
        assertEquals(listOf(london, makkah, riyadh), SavedPlacesRules.move(list, riyadh.id, +1))
        assertEquals(listOf(riyadh, makkah, london), SavedPlacesRules.move(list, london.id, +9))
        assertEquals(list, SavedPlacesRules.move(list, "nowhere", 1))
    }

    @Test fun theListIsKeptOnThePhone() = runBlocking {
        val dir = Files.createTempDirectory("places").toFile()
        val file = File(dir, "weather_places.json")
        val store = SavedPlacesStore(file)
        store.load()
        assertTrue(store.places.value.isEmpty())
        assertEquals(SavedPlacesRules.Added.ADDED, store.add(london.copy(nameAr = "لندن", contextEn = "England, United Kingdom")))
        assertEquals(SavedPlacesRules.Added.ADDED, store.add(riyadh))
        assertEquals(SavedPlacesRules.Added.ALREADY, store.add(riyadh))
        store.move(riyadh.id, -1)
        // read again, as after the app is started again
        val again = SavedPlacesStore(file).also { it.load() }.places.value
        assertEquals(listOf("Riyadh", "London"), again.map { it.nameEn })
        assertEquals("لندن", again[1].nameAr)
        assertEquals("England, United Kingdom", again[1].contextEn)
        assertEquals("Europe/London", again[1].zoneId)
        assertEquals(51.5072, again[1].latitude, 1e-9)
        store.remove(riyadh.id)
        assertEquals(listOf("London"), SavedPlacesStore(file).also { it.load() }.places.value.map { it.nameEn })
        // an unreadable file is an empty list, not an error
        file.writeText("not json")
        assertTrue(SavedPlacesStore(file).also { it.load() }.places.value.isEmpty())
        dir.deleteRecursively(); Unit
    }
}
