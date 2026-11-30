package com.noor.app.ui.onboarding

import com.noor.app.ui.today.SkyGeometry
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The welcome's model day (0.33): that it is a whole, ordinary day of the app's own engine (the six events in their
 * order, the Sun going from left to right over a broad arch), that the welcome's moments are what their names say (the
 * last of the night, a morning with the Sun just up, the middle of the morning, the hour before sunset), how fast it
 * passes on the cover, and where the way out takes it.
 */
class WelcomeDayTest {
    private val scene = WelcomeDay.scene
    private fun at(p: Prayer) = WelcomeDay.at(p)

    @Test fun theDayIsWholeAndInOrder() {
        assertEquals(Prayer.entries.toList(), WelcomeDay.events.map { it.first })
        val f = WelcomeDay.events.map { it.second }
        assertTrue("In order within the day: $f", f.zipWithNext().all { (a, b) -> a < b } && f.first() > 0.1 && f.last() < 0.95)
        assertEquals(Prayer.ISHA, WelcomeDay.prayerAt(0.02))
        assertEquals(Prayer.FAJR, WelcomeDay.prayerAt(at(Prayer.FAJR) + 0.001))
        assertEquals(Prayer.ASR, WelcomeDay.prayerAt(at(Prayer.MAGHRIB) - 0.001))
        assertEquals(Prayer.ISHA, WelcomeDay.prayerAt(0.99))
    }

    @Test fun theSunGoesFromLeftToRightOverABroadArch() {
        val w = 1000f
        val g = SkyGeometry(scene, w, 500f, 200f, 560f)
        assertEquals("Left to right", 1, g.travel)
        val rise = g.x(g.rise); val set = g.x(g.set)
        assertTrue("The arch is between two thirds and five sixths of the width: $rise..$set", (set - rise) / w in 0.66f..0.84f)
        assertTrue("…in the middle of the screen", kotlin.math.abs((rise + set) / 2f - w / 2f) < 0.03f * w)
        assertTrue("Noon at its top", kotlin.math.abs(g.y(0.0, scene.noonFraction) - 200f) < 2f)
        // The finger's place and the Sun's are one mapping, both ways.
        for (f in listOf(0.2, 0.35, 0.5, 0.7, 0.85)) assertEquals(f, g.fractionAt(g.dragX(f)), 0.004)
    }

    @Test fun theMomentsAreWhatTheirNamesSay() {
        fun el(f: Double) = scene.elevationAt(f)
        assertTrue("The cover begins in the last of the night", WelcomeDay.dawn < at(Prayer.FAJR) && el(WelcomeDay.dawn) < -12.0)
        assertTrue("Without motion the cover is a morning, the Sun just up: ${el(WelcomeDay.still)}", WelcomeDay.still > at(Prayer.SHURUQ) && el(WelcomeDay.still) in 2.0..9.0)
        assertTrue("The place: the middle of the morning: ${el(WelcomeDay.morning)}", WelcomeDay.morning in at(Prayer.SHURUQ)..at(Prayer.DHUHR) && el(WelcomeDay.morning) > 25.0)
        assertTrue("The Adhan: the hour before sunset: ${el(WelcomeDay.evening)}", WelcomeDay.evening in at(Prayer.ASR)..at(Prayer.MAGHRIB) && el(WelcomeDay.evening) in 1.0..9.0)
    }

    @Test fun theDayPassesInAboutAQuarterOfAMinuteAndTheNightFaster() {
        // The time one round takes, the pace added up through the day.
        var seconds = 0.0
        val steps = 2000
        for (i in 0 until steps) seconds += (1.0 / steps) / WelcomeDay.pace((i + 0.5) / steps)
        assertTrue("One round of the day takes $seconds s", seconds in 14.0..20.0)
        assertTrue("The night passes faster than the day", WelcomeDay.pace(0.02) > 2.5 * WelcomeDay.pace(0.5))
    }

    @Test fun theWayOutGoesToTheStartOfTheTimeItIs() {
        // In the afternoon: Asr's own mark.
        assertEquals(at(Prayer.ASR), WelcomeDay.handOver(at(Prayer.ASR) + 0.05), 1e-9)
        // Late at night: Isha's. Before Fajr: three hours back, and never before the day's start.
        assertEquals(at(Prayer.ISHA), WelcomeDay.handOver(0.98), 1e-9)
        assertEquals(0.0, WelcomeDay.handOver(0.1), 1e-9)
        assertEquals(0.18 - 3.0 / 24, WelcomeDay.handOver(0.18), 1e-9)
        // Just after a prayer's time has begun: fifty minutes back, so there is a way to go (as the home screen's own run).
        assertEquals(at(Prayer.DHUHR) + 0.001 - 50.0 / 1440, WelcomeDay.handOver(at(Prayer.DHUHR) + 0.001), 1e-9)
        for (i in 0..100) { val now = i / 100.0; assertTrue(WelcomeDay.handOver(now) in 0.0..now) }
    }
}
