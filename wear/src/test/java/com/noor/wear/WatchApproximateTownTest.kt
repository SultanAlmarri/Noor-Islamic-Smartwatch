package com.noor.wear

import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.shared.geo.GazetteerStore
import com.noor.wear.data.WatchLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * (Bug hunt, 25 December 2026) A watch set up without the phone, with the approximate location: its place was the largest
 * town within 30 km, also over a border, and the prayer times that town's: Singapore's in Johor Bahru (Fajr ten minutes
 * early), Dubai's in Sharjah. It is a town on this side of the border now.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchApproximateTownTest {
    @Test fun theTimesAreThisSidesOfTheBorder() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val location = WatchLocation(app, GazetteerStore(app))
        val said = listOf(GeoPoint(1.4627, 103.7640), GeoPoint(25.3300, 55.4100), GeoPoint(32.7157, -117.1611), GeoPoint(25.2048, 55.2708)).map { p ->
            val place = location.describe(p, precise = false)
            val config = LocalSetup(place).toConfig(System.currentTimeMillis(), ZoneId.of(place.zoneId), true) { null }!!
            "${place.nameEn}, ${place.countryCode}, ${place.regionCode}, ${config.profileId}"
        }
        assertEquals(listOf("Johor Bahru, MY, null, jakim", "Sharjah, AE, AE-OTHER, uae_awqaf", "San Diego, US, null, isna", "Dubai, AE, AE-DU, dubai_iacad").joinToString("\n"),
            said.joinToString("\n"))
    }
}
