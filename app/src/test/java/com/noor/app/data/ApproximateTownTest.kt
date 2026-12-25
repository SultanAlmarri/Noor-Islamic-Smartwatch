package com.noor.app.data

import com.noor.app.NoorApplication
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (Bug hunt, 25 December 2026) Without an answer from the geocoder (no network) a new place is named from the offline list:
 * with the approximate location by the largest town within 30 km, which was taken from over the border too ("Singapore" in
 * Johor Bahru, "Dubai" with Dubai's times in Sharjah). It is a town of the country and emirate the position is in now.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApproximateTownTest {
    @Test fun aTownOfTheCountryOneIsIn() = runBlocking {
        val repo = (RuntimeEnvironment.getApplication() as NoorApplication).container.location
        repo.geocoderForTest = { _, _ -> null }
        val said = listOf(
            GeoPoint(1.4627, 103.7640), GeoPoint(1.4467, 103.7690), GeoPoint(32.7157, -117.1611), GeoPoint(25.3300, 55.4100),
            GeoPoint(25.2048, 55.2708), GeoPoint(24.2400, 55.7500), GeoPoint(24.2500, 55.7900), GeoPoint(21.0285, 105.8542),
        ).map { p ->
            val k = repo.describe(p, precise = false, previous = null)
            val s = AppSettings(locationMode = LocationMode.AUTO, lastLocation = k)
            "${k.placeName}, ${k.countryCode}, ${k.regionCode}, ${PrayerProvider.profile(s, PrayerProvider.place(s)!!).id}"
        }
        assertEquals(listOf(
            "Johor Bahru, MY, null, jakim", "Singapore, SG, null, sgp", "San Diego, US, null, isna", "Sharjah, AE, AE-OTHER, uae_awqaf",
            "Dubai, AE, AE-DU, dubai_iacad", "Al Ain City, AE, AE-OTHER, uae_awqaf", "Al Buraymī, OM, null, mwl", "Hanoi, VN, null, mwl",
        ).joinToString("\n"), said.joinToString("\n"))
        // The exact location in the north of Al Ain, where the nearest listed place is Oman's: the Emirates all the same.
        assertEquals("AE", repo.describe(GeoPoint(24.2400, 55.7500), precise = true, previous = null).countryCode)
    }
}
