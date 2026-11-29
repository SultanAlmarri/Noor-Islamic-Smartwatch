package com.noor.app.ui.moon

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * (0.29) The Moon page's travel through the month ([MoonTimeline], [ScrubGeometry]) and "Find the Moon" ([MoonPointing],
 * [MoonSkyEvents]): plain arithmetic, checked against the ephemeris's own answers (MoonReport, Moon), which MoonTest
 * checks against JPL's DE421.
 */
class MoonTravelTest {
    private val dubai = GeoPoint(25.2048, 55.2708, 5.0)
    private val dxb = ZoneId.of("Asia/Dubai")
    private val at = ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, dxb).toInstant()
    private val tl = MoonTimeline.build(at, dxb, dubai)

    @Test fun daysAndPositions() {
        assertEquals(15, tl.days)
        for (n in -15..15) {
            assertEquals("day $n is n days on at the same clock time", at.plusSeconds(86400L * n), tl.dayMoment(n))
            assertEquals(n.toDouble(), tl.positionOf(tl.dayMoment(n)), 1e-9)
        }
        assertEquals(2.5, tl.positionOf(at.plus(Duration.ofHours(60))), 1e-9)
        assertEquals(-0.25, tl.positionOf(at.minus(Duration.ofHours(6))), 1e-9)
    }

    @Test fun aDayWithAClockChangeIsLongerAndPositionsFollowIt() {
        // London: the clocks go back on 25 October 2026; day 5 from 20 October noon to day 6 is 25 hours.
        val lon = ZoneId.of("Europe/London")
        val a = ZonedDateTime.of(2026, 10, 20, 12, 0, 0, 0, lon).toInstant()
        val t = MoonTimeline.build(a, lon, GeoPoint(51.5074, -0.1278, 11.0))
        assertEquals(25 * 3600L, Duration.between(t.dayMoment(4), t.dayMoment(5)).seconds)
        assertEquals(12, t.dayMoment(5).atZone(lon).hour)
        assertEquals(4.5, t.positionOf(t.dayMoment(4).plus(Duration.ofMinutes(750))), 1e-9)
    }

    @Test fun thePrincipalPhasesAreTheEphemerisMoments() {
        val kinds = tl.phases.map { it.kind }.toSet()
        assertEquals("all four phases in a month", setOf(Moon.NEW, Moon.FIRST_QUARTER, Moon.FULL, Moon.LAST_QUARTER), kinds)
        // In time order, inside the window, at their positions.
        tl.phases.zipWithNext().forEach { (x, y) -> assertTrue(x.at < y.at) }
        for (p in tl.phases) {
            assertTrue(p.position in -15.0..15.0)
            assertEquals(p.position, tl.positionOf(p.at), 1e-9)
            val e = ((p.state.elongation - 90.0 * p.kind) % 360 + 540) % 360 - 180
            assertTrue("elongation at the ${p.kind} mark is ${p.state.elongation}", abs(e) < 0.01)
        }
        // The next new and full moons the page lists are the marks after now.
        val r = MoonReport.of(at, dubai, dxb)
        val nextFull = tl.phases.first { it.kind == Moon.FULL && it.at > at }
        val nextNew = tl.phases.firstOrNull { it.kind == Moon.NEW && it.at > at }
        assertTrue(abs(Duration.between(r.nextFull, nextFull.at).toMillis()) < 1000)
        if (nextNew != null) assertTrue(abs(Duration.between(r.nextNew, nextNew.at).toMillis()) < 1000)
        // 24 December 2026, 01:28 UTC: the full moon (DE421: MoonTest's table), 12.47 days after the anchor (11 Dec 14:05 UTC).
        assertEquals(12.474, nextFull.position, 0.002)
        // Each phase found exactly once (a month holds one of each, give or take the window's edges).
        assertTrue(tl.phases.size in 4..5)
    }

    @Test fun stopsAndDetents() {
        for (p in tl.phases) {
            val s = tl.stopAt(p.position)
            assertTrue(s.isPhase); assertEquals(p.kind, s.phase)
            assertEquals(p.at, tl.moment(s))
            assertEquals(p.kind, tl.stopAt(p.position + 0.2).phase)
            assertEquals(p.kind, tl.stopAt(p.position - 0.2).phase)
            assertFalse(tl.stopAt(p.position + 0.3).isPhase && tl.stopAt(p.position + 0.3).phase == p.kind)
        }
        var x = -15.0
        while (x <= 15.0) {
            val s = tl.stopAt(x)
            if (abs(x) <= MoonTimeline.NOW_REACH) assertTrue("now keeps its own room at $x", s.isNow)
            if (!s.isPhase) { assertEquals(Math.round(x).toInt(), s.day); assertEquals(tl.dayMoment(s.day), tl.moment(s)) }
            assertTrue(abs(s.position - x) <= 0.5 + 1e-9)
            x += 0.01
        }
        // Clamped to the window.
        assertEquals(15, tl.stopAt(40.0).day); assertEquals(-15, tl.stopAt(-40.0).day)
        assertEquals(tl.stopAt(3.0), tl.dayStop(3))
    }

    @Test fun ageAndPhaseOfEachStop() {
        val r = MoonReport.of(at, dubai, dxb)
        assertEquals(r.ageSeconds, tl.ageSeconds(at), 1.0)
        for (p in tl.phases.filter { it.kind == Moon.NEW }) assertEquals(0.0, tl.ageSeconds(p.at), 1.0)
        for (n in -15..15) {
            val t = tl.dayMoment(n)
            val ref = MoonReport.of(t, dubai, dxb)
            assertEquals("age on day $n", ref.ageSeconds, tl.ageSeconds(t), 1.0)
            val s = tl.state(tl.dayStop(n))
            assertEquals(ref.now.illuminated, s.illuminated, 1e-9)
            assertEquals(ref.phase, Moon.phaseIndex(s.elongation))
        }
        // The full moon's stop is named the full moon, nearly all lit.
        val full = tl.stopAt(tl.phases.first { it.kind == Moon.FULL }.position)
        assertEquals(4, Moon.phaseIndex(tl.state(full).elongation))
        assertTrue(tl.state(full).illuminated > 0.99)
    }

    @Test fun theScrubbersGeometry() {
        val w = 380f; val e = 14f
        for (rtl in listOf(false, true)) {
            var p = -15.0
            while (p <= 15.0) {
                val x = ScrubGeometry.xOf(p, w, e, 15, rtl)
                assertEquals(p, ScrubGeometry.daysAt(x, w, e, 15, rtl).toDouble(), 1e-3)
                p += 0.25
            }
            assertEquals(w / 2, ScrubGeometry.xOf(0.0, w, e, 15, rtl), 1e-3f)
        }
        // Later is to the right in English, to the left in Arabic.
        assertEquals(w - e, ScrubGeometry.xOf(15.0, w, e, 15, false), 1e-3f)
        assertEquals(e, ScrubGeometry.xOf(15.0, w, e, 15, true), 1e-3f)
        assertEquals(15f, ScrubGeometry.daysAt(w + 50f, w, e, 15, false), 1e-6f)
    }

    @Test fun whereTheDialPutsTheMoon() {
        assertEquals(2.0, MoonPointing.relative(232.0, 230.0), 1e-9)
        assertEquals(132.0, MoonPointing.relative(232.0, 100.0), 1e-9)
        assertEquals(20.0, MoonPointing.relative(10.0, 350.0), 1e-9)
        assertEquals(-20.0, MoonPointing.relative(350.0, 10.0), 1e-9)
        assertEquals(180.0, MoonPointing.relative(180.0, 0.0), 1e-9)
        assertEquals(-90.0, MoonPointing.relative(0.0, 90.0), 1e-9)
        assertTrue(MoonPointing.ahead(5.9)); assertTrue(MoonPointing.ahead(-6.0)); assertFalse(MoonPointing.ahead(6.5))
        assertEquals(0, MoonPointing.compassPoint(359.0)); assertEquals(0, MoonPointing.compassPoint(22.4))
        assertEquals(1, MoonPointing.compassPoint(22.6)); assertEquals(5, MoonPointing.compassPoint(232.0))
        assertEquals(2, MoonPointing.compassPoint(112.0)); assertEquals(7, MoonPointing.compassPoint(337.4)); assertEquals(0, MoonPointing.compassPoint(337.6))
    }

    @Test fun theNextRiseAndSet() {
        // Dubai, 11 December 2026, 07:00: the Moon rises at 08:49 (DE421: 08:49:18) and sets at 19:25 (19:25:16).
        val morning = ZonedDateTime.of(2026, 12, 11, 7, 0, 0, 0, dxb).toInstant()
        val ev = MoonSkyEvents.of(morning, dubai)
        val rise = ev.nextRise!!.atZone(dxb); val set = ev.nextSet!!.atZone(dxb)
        assertEquals(8, rise.hour); assertEquals(49, rise.minute)
        assertEquals(19, set.hour); assertEquals(25, set.minute)
        assertEquals(Moon.at(ev.nextRise!!, dubai).azimuth, ev.riseAzimuth!!, 1e-9)
        assertTrue("it rises in the east-south-east in December", ev.riseAzimuth!! in 100.0..125.0)
        assertFalse(Moon.at(morning, dubai).up)
        // At 18:05 it is up; it sets at 19:25, and rises the next morning.
        val ev2 = MoonSkyEvents.of(at, dubai)
        assertTrue(ev2.nextSet!! < ev2.nextRise!!)
        assertEquals(12, ev2.nextRise!!.atZone(dxb).dayOfMonth)
    }

    @Test fun theDialsMoonMarkIsLitOnItsTrueSide() {
        // Bright limb from the zenith, counter-clockwise as seen: 270 lit on the right, 90 on the left, 0 from above, 180 from below.
        assertEquals(0f, litTurn(270.0), 1e-4f)
        assertEquals(180f, abs(litTurn(90.0)), 1e-4f)
        assertEquals(-90f, litTurn(0.0), 1e-4f)
        assertEquals(90f, litTurn(180.0), 1e-4f)
    }
}
