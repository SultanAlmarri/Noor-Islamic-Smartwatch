package com.noor.app.ui.weather.map

import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (26 December 2026) MapLibre covers its view with a colour until the style is there: a pale cream of its own, for up to three seconds on the
 * dark weather map. It is the map's own ground now.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapIsDarkFromTheStartTest {
    @Test fun theGroundsColourFromTheFirstFrame() {
        val o = weatherMapOptions(ApplicationProvider.getApplicationContext(), GeoPoint(25.2, 55.27))
        assertEquals("the map's settings", "#141E30", String.format("#%06X", o.foregroundLoadColor and 0xFFFFFF)); assertEquals(255, o.foregroundLoadColor ushr 24)
        assertEquals(MAP_GROUND, o.foregroundLoadColor)
    }
}
