package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (11 December 2026, the owner, of the Sun dragged onto a prayer's mark: "that circle is huge. What even is that? ... that
 * smaller circle in the middle should be there, shouldn't disappear. But it should be just a little different because the
 * sun has passed through it.") A mark the Sun stands on stays, at its own size, and only lights up: a filled dot, a thin
 * rim and a soft glow, nothing much larger than the mark itself. Away from the Sun it is exactly as it was (round 12b).
 */
class PrayerMarkLookTest {
    private val steps = (0..20).map { it / 20f }

    @Test fun theMarkStaysAndLightsUpUnderTheSun() {
        for (passed in steps) {
            val l = PrayerMarkLook.of(onSun = 1f, passed = passed)
            assertEquals("a filled dot under the Sun (passed $passed)", 1f, l.dotAlpha, 1e-6f)
            assertEquals("the dot in the Sun's own light (passed $passed)", 1f, l.dotLit, 1e-6f)
            assertEquals("a thin rim at the mark's own edge (passed $passed)", 1f, l.rimAlpha, 1e-6f)
            assertTrue("the mark's dark edge still there (passed $passed): ${l.edgeAlpha}", l.edgeAlpha >= 0.2f)
            assertTrue("a soft glow (passed $passed): ${l.glowAlpha}", l.glowAlpha in 0.2f..0.7f)
            assertEquals("no empty ring of a prayer to come (passed $passed)", 0f, l.hollowAlpha, 1e-6f)
        }
        // On the way there and away again, never less of a mark than either end.
        for (onSun in steps) for (passed in steps) {
            val l = PrayerMarkLook.of(onSun, passed)
            assertTrue("dot or empty ring always seen (onSun $onSun passed $passed)", maxOf(l.dotAlpha, l.hollowAlpha / 0.9f) >= 0.5f)
            assertTrue("dark edge always seen (onSun $onSun passed $passed)", l.edgeAlpha >= 0.2f)
        }
    }

    @Test fun noLargeCircle() {
        // The 10 December ring was 15 dp round the mark (30 dp across, the Sun's disc 15): the whole look stays within
        // twice the mark's own edge now.
        assertTrue("largest drawn ${PrayerMarkLook.LARGEST_DP} dp", PrayerMarkLook.LARGEST_DP <= 2f * PrayerMarkLook.EDGE_DP)
        assertTrue(PrayerMarkLook.GLOW_DP <= PrayerMarkLook.LARGEST_DP && PrayerMarkLook.EDGE_DP <= PrayerMarkLook.LARGEST_DP)
        assertTrue(PrayerMarkLook.NEXT_RING_DP <= PrayerMarkLook.LARGEST_DP)
    }

    @Test fun awayFromTheSunAsBefore() {
        for (passed in steps) {
            val l = PrayerMarkLook.of(onSun = 0f, passed = passed)
            assertEquals(0.55f + 0.35f * passed, l.edgeAlpha, 1e-6f)
            assertEquals(passed, l.dotAlpha, 1e-6f)
            assertEquals(0.9f * (1f - passed), l.hollowAlpha, 1e-6f)
            assertEquals(0f, l.dotLit, 1e-6f)
            assertEquals(0f, l.rimAlpha, 1e-6f)
            assertEquals(0f, l.glowAlpha, 1e-6f)
        }
    }
}
