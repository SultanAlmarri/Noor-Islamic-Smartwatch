package com.noor.app.data

import com.noor.app.NoorApplication
import com.noor.app.weather.PlaceForecasts
import com.noor.app.weather.SavedPlace
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) A place chosen before the offline list's names were mended keeps working, and takes the list's name of
 * today by where it is ([namesOfToday]): the place of the prayer times, the last position and the weather's own places.
 * (One test method: DataStore allows one instance per process.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NamesTodayTest {
    @Test fun theSavedPlacesTakeTheNamesOfToday() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val settings = app.container.settings
        val weather = PlaceForecasts.of(app).places
        val prefs = app.getSharedPreferences("noor_migrations", 0)
        // The app does it itself, some seconds after it starts (here with no place saved yet).
        val until = System.currentTimeMillis() + 40_000
        while (!prefs.getBoolean("place_names_1226", false) && System.currentTimeMillis() < until) Thread.sleep(50)
        assertTrue("the app looked as it started", prefs.getBoolean("place_names_1226", false))

        runBlocking {
            // As the version before left them: chosen in the phone's search, with the names the list had then.
            val list = app.container.world.places()
            suspend fun chosen(typed: String, cc: String) = app.container.world.picked(list.search(typed, 60).first { it.countryCode == cc })
            val marl = chosen("Marl", "DE").let { KnownLocation(it.point, it.zoneId, "Marl", it.countryCode, it.regionCode, 5L, "مارل، آلمان", it.contextEn, it.contextAr) }
            val arish = chosen("Abu Arish", "SA").point
            val position = KnownLocation(GeoPoint(arish.latitude + 0.03, arish.longitude, 70.0), "Asia/Riyadh", "Abū ‘Arīsh", "SA", null, 9L, "ٲبو عريش", "Jazan Region")
            suspend fun page(typed: String, cc: String, en: String, ar: String?) = chosen(typed, cc).let { SavedPlace(SavedPlace.idOf(it.point.latitude, it.point.longitude), it.point.latitude, it.point.longitude, it.zoneId, en, ar, cc, it.regionCode, it.contextEn, it.contextAr) }
            val pages = listOf(page("City of Milford", "US", "City of Milford (balance)", null), page("Dubai", "AE", "Dubai", "دبي"),
                page("Sidi Senoussi", "DZ", "Sidi Senoussi سيدي سنوسي", null),
                // (Named by the phone's place-name service at the very point of a town of the list.)
                page("Lohr am Main", "DE", "Altstadt", "لور"),
                page("San Francisco", "AR", "San Francisco", "سان فرانسيسكو، قرطبة"))
            settings.setManualPlace(marl); settings.saveLocation(position)
            for (p in pages) weather.add(p)
            assertEquals(pages, weather.places.value)

            prefs.edit().remove("place_names_1226").commit()
            namesOfToday(app, settings, weather) { app.container.gazetteer.get() }

            val s = settings.current()
            assertEquals(marl.copy(placeNameAr = null), s.manualPlace)
            assertEquals(LocationMode.MANUAL, s.locationMode)
            assertEquals(position.copy(placeNameAr = "أبو عريش"), s.lastLocation)
            assertEquals(listOf(pages[0].copy(nameEn = "City of Milford"), pages[1], pages[2].copy(nameEn = "Sidi Senoussi", nameAr = "سيدي سنوسي"), pages[3], pages[4].copy(nameAr = "سان فرانسيسكو")), weather.places.value)
            assertEquals("the ids", pages.map { it.id }, weather.places.value.map { it.id })
            // Chosen today: the region is said once, under the name.
            chosen("San Francisco", "AR").let { assertEquals("سان فرانسيسكو" to "قرطبة، الأرجنتين", it.nameAr to it.contextAr) }
            // Read again from the file.
            assertEquals(weather.places.value, com.noor.app.weather.SavedPlacesStore(java.io.File(app.filesDir, "weather_places.json")).run { load(); places.value })

            // Once: afterwards the list is not even looked at.
            settings.setManualPlace(marl)
            namesOfToday(app, settings, weather) { error("not again") }
            assertEquals("مارل، آلمان", settings.current().manualPlace!!.placeNameAr)
            assertNull(settings.current().manualPlace!!.names["de"])
        }
    }
}
