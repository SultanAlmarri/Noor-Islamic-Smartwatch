package com.noor.app.ui.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.35 bug hunt, finding 14) The Support banner's motion runs on without a seam: its clock only moves forward and
 * wraps, a star turns by a whole number of its own symmetries in a period (so the end of a period is its start, and
 * the turn no longer jumps back), and the heartbeat ends where it began. Arithmetic only; the drawing is not here.
 */
class BannerSkyTest {
    @Test fun thePeriodEndsWhereItBegan() {
        for (speed in listOf(1f, 2f, 3f)) {
            val turned = BannerSky.starTurn(1f, speed) - BannerSky.starTurn(0f, speed)
            assertEquals("speed $speed: a whole number of eighths", 0f, turned % BannerSky.STAR_TURN, 1e-3f)
            assertEquals(BannerSky.STAR_TURN * speed, turned, 1e-3f)
        }
        assertEquals(beat(0f), beat(1f), 1e-5f)
        assertEquals(beat(0.1f), beat(1.1f), 1e-4f)
    }

    @Test fun theClockMovesOnAndWraps() {
        assertEquals(0.5f, BannerSky.advance(0f, PERIOD_MS / 2L), 1e-6f)
        assertEquals(0.25f, BannerSky.advance(0.75f, PERIOD_MS / 2L), 1e-5f)
        // A long pause (the banner off screen, then back): it carries on from where it was, still within one period.
        val p = BannerSky.advance(0.3f, 10L * PERIOD_MS + PERIOD_MS / 10)
        assertEquals(0.4f, p, 1e-4f)
        var t = 0.9f
        repeat(100) { t = BannerSky.advance(t, 1000L / BannerSky.FPS); assertTrue(t >= 0f && t < 1f) }
    }
}
