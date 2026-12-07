package com.noor.app.data

import android.location.Address
import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.PlaceScript
import com.noor.prayer.text.Langs
import com.noor.shared.geo.GazetteerStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * (0.35, the owner, 7 December 2026: "even though I have the app language set in Arabic, the area that I'm in is still
 * displayed in English") How the automatic location is named, with a stand-in for Android's geocoder (its answers by
 * language) and the real offline data. Not here: Google's real answers on a phone (unverified without a device).
 *
 * One @Test (DataStore allows one instance per process; forkEvery = 1 gives each class its own).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceLanguageTest {
    private fun address(locale: Locale, sub: String?, city: String?, admin: String?, country: String?) = Address(locale).apply {
        subLocality = sub; locality = city; adminArea = admin; countryCode = "AE"; countryName = country
    }

    @Test fun theNameFollowsTheAppsLanguage() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val settings = SettingsRepository(app)
        val repo = LocationRepository(app, settings, GazetteerStore(app), WorldStore(app))
        settings.setLanguage(Language.ARABIC)
        val barsha = GeoPoint(25.1135, 55.1990)
        val jebelAli = GeoPoint(25.01, 55.11)

        // 1. Asked for Arabic, the geocoder names the district in Latin letters, the city in Arabic: the district has no
        // Arabic name (0.34 stored the Latin answer as the Arabic name), so the Arabic app shows the English line, whole
        // ("Al Barsha First, Dubai": the owner, 7 December 2026, never the city in its place, never two scripts).
        repo.geocoderForTest = { _, l ->
            if (l.language == "ar") address(l, "Al Barsha First", "دبي", "دبي", "الإمارات العربية المتحدة")
            else address(l, "Al Barsha First", "Dubai", "Dubai", "United Arab Emirates")
        }
        val a = repo.describe(barsha, precise = true, previous = null)
        assertEquals("Al Barsha First", a.placeName)
        assertNull(a.placeNameAr)
        assertEquals("AE-DU", a.regionCode)
        val aShown = PrayerProvider.place(AppSettings(locationMode = LocationMode.AUTO, lastLocation = a))!!
        assertEquals("Al Barsha First", aShown.name(Langs.AR))
        assertEquals("Dubai", aShown.context(Langs.AR))

        // 2. The Arabic answer fails while the English one comes: the offline list's Arabic name (0.34: none, so English).
        repo.geocoderForTest = { _, l -> if (l.language == "ar") null else address(l, null, "Jebel Ali", "Dubai", "United Arab Emirates") }
        val b = repo.describe(jebelAli, precise = true, previous = null)
        assertEquals("Jebel Ali", b.placeName)
        assertNotNull("an Arabic name from the offline list", b.placeNameAr)
        assertTrue(b.placeNameAr, PlaceScript.fits(b.placeNameAr, Langs.AR))

        // 3. The user stays put: the reused name had no Arabic one, so it is looked up again (0.34 carried the null
        // forward for as long as the user stayed within 300 m).
        val noArabic = b.copy(placeNameAr = null, placeContextAr = null)
        repo.geocoderForTest = { _, l -> if (l.language == "ar") address(l, null, "جبل علي", "دبي", null) else address(l, null, "Jebel Ali", "Dubai", null) }
        val c = repo.describe(jebelAli, precise = true, previous = noArabic)
        assertEquals("Jebel Ali", c.placeName)
        assertEquals("جبل علي", c.placeNameAr)

        // 4. No geocoder at all (offline): the names come from the offline list, each in its own script or none.
        repo.geocoderForTest = { _, _ -> null }
        val d = repo.describe(barsha, precise = true, previous = null)
        assertNotNull(d.placeName)
        assertTrue(d.placeName, PlaceScript.fits(d.placeName, Langs.EN))
        d.placeNameAr?.let { assertTrue(it, PlaceScript.fits(it, Langs.AR)) }

        // 5. The app in French: the French name is asked for and kept; screens show it (ResolvedPlace.name).
        settings.setLanguage(Language.FRENCH)
        repo.geocoderForTest = { _, l -> address(l, null, if (l.language == "fr") "Dubaï" else if (l.language == "ar") "دبي" else "Dubai", null, null) }
        val e = repo.describe(GeoPoint(25.2048, 55.2708), precise = false, previous = null)
        assertEquals("Dubaï", e.names["fr"]?.name)
        val shown = PrayerProvider.place(AppSettings(locationMode = LocationMode.AUTO, lastLocation = e))!!
        assertEquals("Dubaï", shown.name(Langs.FR))
        assertEquals("دبي", shown.name(Langs.AR))
        assertEquals("no German name: the English one", "Dubai", shown.name(Langs.DE))

        // 6. The language changes: the saved place is named in it where it has no name yet.
        settings.saveLocation(e)
        repo.geocoderForTest = { _, l -> address(l, null, if (l.language == "ru") "Дубай" else "Dubai", null, null) }
        repo.nameIn(Langs.RU)
        assertEquals("Дубай", settings.current().lastLocation!!.names["ru"]?.name)
        assertEquals("the other names are kept", "Dubaï", settings.current().lastLocation!!.names["fr"]?.name)

        // 7. Stored and read back (a 13th field; a 0.34 record of 12 reads with none).
        val back = KnownLocation.decode(e.encode())!!
        assertEquals(e, back)
        val old = e.encode().split('\t').take(12).joinToString("\t")
        assertEquals(emptyMap<String, PlaceName>(), KnownLocation.decode(old)!!.names)

        // 8. A place with no Arabic name is shown by its English name, never the nearby city's Arabic one.
        val noAr = PrayerProvider.place(AppSettings(locationMode = LocationMode.AUTO, lastLocation = b.copy(placeNameAr = null, placeContextAr = null)))!!
        assertNull(noAr.nameAr)
        assertEquals("Jebel Ali", noAr.name(Langs.AR))
        noAr.context(Langs.AR)?.let { assertTrue(it, PlaceScript.fits(it, Langs.EN)) }
        Unit
    }
}
