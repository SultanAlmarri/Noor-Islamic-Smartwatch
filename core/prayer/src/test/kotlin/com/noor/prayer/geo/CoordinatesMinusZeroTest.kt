package com.noor.prayer.geo

import kotlin.test.assertEquals
import kotlin.test.Test

/**
 * (Bug hunt, 10 December 2026) A minus sign on zero degrees is kept: "-0 7 39" (London's longitude, written without
 * N/E/W letters) is west of Greenwich. Before, -0.0 degrees was not < 0 and the point came out east of it, about a
 * minute off in every prayer time.
 */
class CoordinatesMinusZeroTest {
    @Test fun londonWestOfGreenwich() {
        val p = Coordinates.parse("51 30 26, -0 7 39")!!
        assertEquals(51.507, p.latitude, 0.001)
        assertEquals(-0.1275, p.longitude, 0.001)
    }

    @Test fun quitoSouthOfTheEquator() {
        val p = Coordinates.parse("-0 13 47, -78 31 30")!!
        assertEquals(-0.2297, p.latitude, 0.001)
        assertEquals(-78.525, p.longitude, 0.001)
    }

    @Test fun plainZeroStaysPositive() {
        val p = Coordinates.parse("0 7 39, 0 13 47")!!
        assertEquals(0.1275, p.latitude, 0.001)
        assertEquals(0.2297, p.longitude, 0.001)
    }
}
