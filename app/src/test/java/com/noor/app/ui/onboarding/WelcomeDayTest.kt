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
        // (Round 12b, the owner's wave, 9 December 2026) The path is one wave across the screen, midnight at both edges,
        // (until then a broad arch of two thirds to five sixths of it). (26 December 2026, the owner: "it should be
        // constant": the arch takes the curve's one share of the width, not the day's own, which it had until then.)
        assertEquals("The arch is the curve's share of the width: $rise..$set", 1 - 2 * com.noor.prayer.sky.DayCurve.CROSSING.toFloat(), (set - rise) / w, 0.01f)
        assertTrue("Fajr's and Isha's marks some quarter of the arch deep: ${WelcomeDay.marksDeep}", WelcomeDay.marksDeep in 0.2f..0.32f)
        assertTrue("A whole day, not a sliver: $rise..$set", (set - rise) / w in 0.4f..0.6f)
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

    /**
     * (0.33 review) Once a place is known the Sun stands where the hour is there: between the marks of the prayer whose
     * time it is and of the next, so the next mark ahead of it is the prayer the place's header names (the review found
     * "Asr · 3:09 PM" over a morning Sun). Through midnight too.
     */
    @Test fun aPlacesHourIsBetweenItsPrayersMarks() {
        val order = Prayer.entries
        for ((i, since) in order.withIndex()) {
            val next = order[(i + 1) % order.size]
            for (k in 0..20) {
                val p = k / 20.0
                val f = WelcomeDay.between(since, next, p)
                assertTrue(f in 0.0..1.0)
                if (k in 1..19) {
                    assertEquals("$since + $p: whose time it is", since, WelcomeDay.prayerAt(f))
                    // The first mark ahead of the Sun (round the day) is the next prayer's.
                    val ahead = WelcomeDay.events.minByOrNull { (_, m) -> ((m - f) % 1.0 + 1.0) % 1.0 }!!.first
                    assertEquals("$since + $p: the next mark ahead", next, ahead)
                }
            }
            assertEquals(at(since), WelcomeDay.between(since, next, 0.0), 1e-9)
        }
        // Half way from Dhuhr to Asr is half way between their marks.
        assertEquals((at(Prayer.DHUHR) + at(Prayer.ASR)) / 2, WelcomeDay.between(Prayer.DHUHR, Prayer.ASR, 0.5), 1e-9)
    }

    /**
     * (0.33 review) The cover's tag (whose time it is) stands beside the Sun, inside its arch, through the whole day
     * the Sun is up or near it: clear of the Sun's ring, close to it, inside the sky over the land; it moves with the Sun
     * without a jump at any moment (under the finger too), and deep in the night it rests in the middle of the arch.
     * On a phone, a small phone and a phone on its side (px at density 2).
     */
    @Test fun theTagStandsBesideTheSun() {
        val dp = 2f
        for ((w, h, top, horizon) in listOf(listOf(824f, 1130f, 640f, 970f), listOf(720f, 820f, 380f, 640f), listOf(1830f, 540f, 96f, 430f))) {
            val g = SkyGeometry(scene, w, horizon, top, horizon + 100f)
            val tagW = 120 * dp; val tagH = 36 * dp
            val slot = androidx.compose.ui.geometry.Offset(w / 2f, top + (horizon - top) * 0.58f)
            var last: androidx.compose.ui.geometry.Offset? = null
            for (i in 0..2000) {
                val f = i / 2000.0
                val c = SunTag.centre(g, f, tagW, tagH, slot, dp)
                val el = scene.elevationAt(f)
                val sun = androidx.compose.ui.geometry.Offset(g.x(f), g.y(el, f))
                // (The tag's nearest point to the Sun's centre.)
                val nx = sun.x.coerceIn(c.x - tagW / 2, c.x + tagW / 2); val ny = sun.y.coerceIn(c.y - tagH / 2, c.y + tagH / 2)
                val dist = kotlin.math.hypot(sun.x - nx, sun.y - ny)
                assertTrue("$w: inside the box at $f", c.x - tagW / 2 >= 0f && c.x + tagW / 2 <= w && c.y - tagH / 2 >= 0f)
                assertTrue("$w: over the land at $f", c.y + tagH / 2 <= horizon)
                if (el > -1.0) {
                    assertTrue("$w: clear of the Sun's ring at $f (${dist / dp} dp)", dist >= 16 * dp)
                    assertTrue("$w: beside the Sun at $f (${dist / dp} dp)", dist <= 60 * dp)
                }
                if (el < -14.0) assertEquals("$w: in the night, the arch's middle at $f", 0f, (c - slot).getDistance(), 0.5f)
                last?.let { assertTrue("$w: no jump at $f: ${(c - it).getDistance() / dp} dp", (c - it).getDistance() <= 12 * dp) }
                last = c
            }
            // Shuruq's tag is on the Sun's own side of the sky (the review: it stood in the middle, far from the Sun).
            // (Round 12b, the wave) The Sun now rises a quarter of the way across, not at the edge, and the tag (120 dp wide)
            // stands on its inner side: it is wholly or mostly on the rising half, clear of the middle (the review's fault was
            // a tag in the middle, far from the Sun; that it is close to the Sun is the loop's "beside the Sun" above).
            run {
                val sh = at(Prayer.SHURUQ) + 0.005
                val c = SunTag.centre(g, sh, tagW, tagH, slot, dp)
                assertTrue("$w: Shuruq's tag on the rising side (${c.x} of $w, the Sun at ${g.x(sh)})", c.x <= w * 0.5f - 8 * dp && c.x > g.x(sh))
            }
            // Asr's on the setting side: its Sun is in the setting half and its tag, on the arch's inside (towards the
            // middle), reaches into that half too, never across to the rising side.
            val asr = at(Prayer.ASR) + 0.01
            assertTrue("$w: Asr's Sun in the setting half", g.x(asr) > w * 0.5f)
            val asrTag = SunTag.centre(g, asr, tagW, tagH, slot, dp)
            assertTrue("$w: Asr's tag reaches the setting half (${asrTag.x / dp} dp of ${w / dp})", asrTag.x + tagW / 2 > w * 0.5f + 8 * dp)
            assertTrue("$w: Asr's tag on the Sun's rising side of it, inside the arch", asrTag.x < g.x(asr))
        }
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
