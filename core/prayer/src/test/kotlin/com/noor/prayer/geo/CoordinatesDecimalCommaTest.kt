package com.noor.prayer.geo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * (Night hunt, 25 December 2026) A decimal comma, as German, French, Spanish, Russian, Turkish and Indonesian write
 * numbers: "52,52 13,40" was read as 52 degrees 52 minutes, 13 degrees 40 minutes, some 40 km from the place typed
 * (and "25,2048 55,2708" was refused). A comma tight between two digits is the decimal mark when the two halves are
 * parted by something else; what stays ambiguous is refused, and degrees, minutes and seconds are read as before.
 */
class CoordinatesDecimalCommaTest {
    private fun ok(s: String, lat: Double, lon: Double) {
        val p = assertNotNull(Coordinates.parse(s), s)
        assertEquals(lat, p.latitude, 1e-6, s); assertEquals(lon, p.longitude, 1e-6, s)
    }

    @Test fun aDecimalCommaIsNotAMinute() {
        ok("52,52 13,40", 52.52, 13.40)
        ok("25,20, 55,27", 25.20, 55.27)       // the dialog's two fields, joined
        ok("25,2048; 55,2708", 25.2048, 55.2708)
        ok("-33,8688 151,2093", -33.8688, 151.2093)
        ok("51,5 -0,12", 51.5, -0.12)
        ok("52,52° N, 13,40° E", 52.52, 13.40)
        ok("25, 55,27", 25.0, 55.27)            // one field with decimals, one without
        ok("٢٥،٢٠ ٥٥،٢٧", 25.20, 55.27)
    }

    @Test fun whatIsAmbiguousIsRefused() {
        for (s in listOf("25,20,55,27", "25,2048,55,2708", "1, 2, 3", "25,20 55")) assertNull(Coordinates.parse(s), s)
    }

    @Test fun everythingElseReadsAsBefore() {
        ok("25,55", 25.0, 55.0)
        ok("-33,151", -33.0, 151.0)
        ok("25, 55", 25.0, 55.0)
        ok("51 30 26, 0 7 39", 51 + 30 / 60.0 + 26 / 3600.0, 7 / 60.0 + 39 / 3600.0)
        ok("25 12, 55 16", 25.2, 55 + 16 / 60.0)
        ok("25,12,17 55,16,14", 25 + 12 / 60.0 + 17 / 3600.0, 55 + 16 / 60.0 + 14 / 3600.0)
    }
}
