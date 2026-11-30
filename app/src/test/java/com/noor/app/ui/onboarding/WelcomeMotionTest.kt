package com.noor.app.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The welcome's motion (0.33), what can be held without drawing: the mark and the place's header share the top of the
 * sky and are never seen through each other, at any point of either spring (overshoot included); each is whole at
 * rest.
 */
class WelcomeMotionTest {
    @Test fun theMarkAndThePlaceAreNeverSeenThroughEachOther() {
        assertEquals(1f, markAlpha(1f), 0f)
        assertEquals(0f, markAlpha(0f), 0f)
        assertEquals(1f, placeAlpha(1f, 0f), 0f)
        assertEquals(0f, placeAlpha(1f, 1f), 0f)
        for (i in -50..150) for (j in -50..150) {
            val brand = i / 100f; val header = j / 100f
            assertTrue("Both seen at brand $brand, header $header", markAlpha(brand) == 0f || placeAlpha(header, brand) == 0f)
        }
        // Both move one way only as the mark leaves: the mark fades, the place comes.
        for (i in 0 until 100) {
            assertTrue(markAlpha(i / 100f) <= markAlpha((i + 1) / 100f))
            assertTrue(placeAlpha(1f, i / 100f) >= placeAlpha(1f, (i + 1) / 100f))
        }
    }
}
