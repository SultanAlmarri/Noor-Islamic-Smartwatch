package com.noor.app.ui.location

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.WorldPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Polish hunt, 16 December 2026) The confirmation's satellite picture opened every place at street level: "Dubai"
 * picked from the list showed a motorway junction. A city now opens on the city, a district on its streets; a point put
 * on the map or typed in still opens on the point itself.
 */
class ConfirmZoomTest {
    private fun place(population: Int, neighbourhood: Boolean = false) = WorldPlaces.Place(
        0, "X", null, GeoPoint(25.0772, 55.3093), "AE", "03", "Dubai", null, population, "Asia/Dubai", neighbourhood)

    @Test fun aCityOpensOnTheCityAndAPointOnThePoint() {
        assertEquals(10.5, confirmZoom(place(3_000_000)), 0.0)   // Dubai, Riyadh, Cairo: some 35 km across
        assertEquals(11.5, confirmZoom(place(250_000)), 0.0)
        assertEquals(12.5, confirmZoom(place(20_000)), 0.0)
        assertEquals(13.5, confirmZoom(place(80_000, neighbourhood = true)), 0.0)
        assertTrue("every place picked from the list opens wider than a pinned point", listOf(3_000_000, 250_000, 20_000, 0).all { confirmZoom(place(it)) < POINT_ZOOM })
        assertEquals(15.5, POINT_ZOOM, 0.0)
    }
}
