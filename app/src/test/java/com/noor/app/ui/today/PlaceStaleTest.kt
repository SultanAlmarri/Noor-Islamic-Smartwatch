package com.noor.app.ui.today

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (25 December 2026) When the app, on opening, looks for where the phone is again ([placeStale]). */
class PlaceStaleTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Test fun afterHalfAnHour() {
        assertTrue("never found", placeStale(null, now))
        assertFalse("just found", placeStale(now, now))
        assertFalse(placeStale(now - 29 * minute, now))
        assertTrue(placeStale(now - 31 * minute, now))
    }

    /**
     * A place found while the phone's clock was ahead (set by hand to look at another day, or wrong until the network put
     * it right) is stamped in the future: until now its age was below nothing, so opening the app in another city left
     * the old city's prayer times until the clock had caught up with the stamp, days or months later.
     */
    @Test fun aStampFromAClockThatWasAheadIsOld() {
        assertTrue(placeStale(now + 40 * 24 * 60 * minute, now))
        assertTrue(placeStale(now + 2 * 60 * minute, now))
        assertFalse("the clock corrected by a few seconds", placeStale(now + 5_000L, now))
    }
}
