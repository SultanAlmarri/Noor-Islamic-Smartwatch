package com.noor.prayer.geo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * (Night hunt, 25 December 2026) The links map apps really make. Android's own form for a pin, "geo:0,0?q=lat,lon(name)",
 * was refused (its first pair is 0,0); so were Google's documented links, whose comma is written %2C; and a Google Maps
 * place link gave the middle of the map as it was scrolled ("/@lat,lon"), not the place itself ("!3dlat!4dlon").
 */
class CoordinatesMapLinksTest {
    private fun ok(s: String, lat: Double, lon: Double) {
        val p = assertNotNull(Coordinates.parse(s), s)
        assertEquals(lat, p.latitude, 1e-6, s); assertEquals(lon, p.longitude, 1e-6, s)
    }

    @Test fun androidsPin() {
        ok("geo:0,0?q=25.2048,55.2708(Dubai)", 25.2048, 55.2708)
        ok("geo:0,0?q=-33.8688,151.2093", -33.8688, 151.2093)
        ok("geo:25.2048,55.2708?z=15", 25.2048, 55.2708)
        ok("geo:25.2048,55.2708?q=mosque", 25.2048, 55.2708)
        assertNull(Coordinates.parse("geo:0,0?q=Dubai+Mall"))
    }

    @Test fun anEncodedComma() {
        ok("https://www.google.com/maps/search/?api=1&query=25.2048%2C55.2708", 25.2048, 55.2708)
        ok("https://www.google.com/maps/@?api=1&map_action=map&center=-33.8688%2c151.2093&zoom=12", -33.8688, 151.2093)
    }

    @Test fun thePlaceNotTheMiddleOfTheMap() {
        ok("https://www.google.com/maps/place/Dubai+Mall/@25.2300,55.3300,12z/data=!3m1!4b1!4m6!3m5!1s0x3e5f!8m2!3d25.1972!4d55.2744!16s", 25.1972, 55.2744)
        // Without a place in it, the middle of the map, as before.
        ok("https://www.google.com/maps/@25.2048,55.2708,12z/data=!3m1!1e3", 25.2048, 55.2708)
    }
}
