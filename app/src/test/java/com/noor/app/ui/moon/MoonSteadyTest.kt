package com.noor.app.ui.moon

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * (11 December 2026, the owner: "It keeps dancing around when I'm scrolling. It's like flipping up and down and left and
 * right") The Moon travelling through the month turns only as the Moon itself does, never with the sky's daily turn.
 *
 * The cause, measured here: the page showed each day at the same clock time "as seen from here", up = the zenith. The
 * Moon rises about 50 minutes later each day, so at a fixed clock time it stands at a different hour angle each day, and
 * the principal phases come at any hour; the turn between the zenith and the celestial north (the parallactic angle)
 * then differs from one stop to the next by tens of degrees, up to half a turn near the zenith (Dubai, 25° N, where the
 * Moon passes close overhead). Going stop to stop the picture swung by that much and back.
 */
class MoonSteadyTest {
    private class Case(val name: String, val point: GeoPoint, val zone: ZoneId, val at: ZonedDateTime)

    private val cases = listOf(
        Case("Dubai Dec", GeoPoint(25.2048, 55.2708, 5.0), ZoneId.of("Asia/Dubai"), ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, ZoneId.of("Asia/Dubai"))),
        Case("Dubai Jun 3am", GeoPoint(25.2048, 55.2708, 5.0), ZoneId.of("Asia/Dubai"), ZonedDateTime.of(2027, 6, 20, 3, 0, 0, 0, ZoneId.of("Asia/Dubai"))),
        Case("Makkah", GeoPoint(21.4225, 39.8262, 277.0), ZoneId.of("Asia/Riyadh"), ZonedDateTime.of(2027, 3, 15, 21, 30, 0, 0, ZoneId.of("Asia/Riyadh"))),
        Case("London", GeoPoint(51.5074, -0.1278, 11.0), ZoneId.of("Europe/London"), ZonedDateTime.of(2026, 10, 20, 12, 0, 0, 0, ZoneId.of("Europe/London"))),
        Case("Jakarta", GeoPoint(-6.2088, 106.8456, 8.0), ZoneId.of("Asia/Jakarta"), ZonedDateTime.of(2027, 1, 5, 6, 0, 0, 0, ZoneId.of("Asia/Jakarta"))),
        Case("Sydney", GeoPoint(-33.8688, 151.2093, 3.0), ZoneId.of("Australia/Sydney"), ZonedDateTime.of(2027, 8, 1, 20, 0, 0, 0, ZoneId.of("Australia/Sydney"))),
    )

    /** Where the Moon's north pole points on the screen (deg from up, counter-clockwise), from a look's face rows. */
    private fun pole(look: FloatArray): Double = Math.toDegrees(atan2(-look[9].toDouble(), -look[10].toDouble()))

    private fun wrap(d: Double) = ((d % 360.0) + 540.0) % 360.0 - 180.0

    private fun lightAngle(a: FloatArray, b: FloatArray): Double {
        val dot = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).toDouble()
        val na = sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).toDouble()); val nb = sqrt((b[0] * b[0] + b[1] * b[1] + b[2] * b[2]).toDouble())
        return Math.toDegrees(acos((dot / (na * nb)).coerceIn(-1.0, 1.0)))
    }

    /**
     * Sweeping the whole month a hundredth of a day at a time: the Moon's axis on the screen never turns more than 10° over
     * a day of travel (it is the Moon's own position angle, which wanders some ±25° over a month, up to 6° to 7° a day), never more than 0.1°
     * between two steps, and its total turning over the month stays under 150° (the Moon's own wandering); the sunlight on it turns about as fast as the
     * phase goes (12° to 13° a day), never more than 18° over a day. Before, the same sweep turned the axis by tens of
     * degrees between neighbouring stops (measured in [theCauseTheSkysDailyTurn]).
     */
    @Test fun noFlippingWhileSweepingTheMonth() {
        val report = StringBuilder()
        for (c in cases) {
            val tl = MoonTimeline.build(c.at.toInstant(), c.zone, c.point)
            val n = 3000
            val looks = Array(n + 1) { FloatArray(MoonTimeline.LOOK) }
            val pos = DoubleArray(n + 1) { -15.0 + 30.0 * it / n }
            for (i in 0..n) tl.lookAt(pos[i], looks[i])
            var worstStep = 0.0; var total = 0.0; var worstDayPole = 0.0; var worstDayLight = 0.0
            for (i in 1..n) {
                val d = abs(wrap(pole(looks[i]) - pole(looks[i - 1])))
                worstStep = maxOf(worstStep, d); total += d
            }
            val day = n / 30
            for (i in day..n) {
                worstDayPole = maxOf(worstDayPole, abs(wrap(pole(looks[i]) - pole(looks[i - day]))))
                worstDayLight = maxOf(worstDayLight, lightAngle(looks[i], looks[i - day]))
            }
            report.append(String.format(java.util.Locale.ROOT, "%-14s axis: worst step %.3f°, worst day %.2f°, total over the month %.1f° | light: worst day %.2f°\n",
                c.name, worstStep, worstDayPole, total, worstDayLight))
            assertTrue("${c.name}: the axis turned $worstStep° in a hundredth of a day", worstStep < 0.1)
            assertTrue("${c.name}: the axis turned $worstDayPole° over a day of travel", worstDayPole < 10.0)
            assertTrue("${c.name}: the axis turned $total° in all over the month", total < 150.0)
            assertTrue("${c.name}: the light turned $worstDayLight° over a day of travel", worstDayLight < 18.0)
        }
        println(report)
    }

    /**
     * The cause, kept as a fact: the zenith-referenced tilt the page used to draw ([com.noor.prayer.astro.MoonState.axis])
     * jumps between neighbouring stops (days at the same clock time, and the phases at their own hours) by tens of degrees,
     * while the Moon's own position angle ([com.noor.prayer.astro.MoonState.axisNorth]) barely moves.
     */
    @Test fun theCauseTheSkysDailyTurn() {
        val report = StringBuilder()
        var worstAnywhere = 0.0
        for (c in cases) {
            val tl = MoonTimeline.build(c.at.toInstant(), c.zone, c.point)
            val stops = ((-15..15).map { tl.stopAt(it.toDouble()) } + tl.phases.map { tl.stopAt(it.position) }).distinct().sortedBy { it.position }
            val states = stops.map { tl.state(it) }
            var zen = 0.0; var own = 0.0
            for ((a, b) in states.zipWithNext()) {
                zen = maxOf(zen, abs(wrap(b.axis - a.axis)))
                own = maxOf(own, abs(wrap(b.axisNorth - a.axisNorth)))
            }
            worstAnywhere = maxOf(worstAnywhere, zen)
            report.append(String.format(java.util.Locale.ROOT, "%-14s between neighbouring stops: tilt from the zenith up to %.1f°, the Moon's own axis up to %.2f°\n", c.name, zen, own))
            assertTrue("${c.name}: the Moon's own axis moves little between stops ($own°)", own < 10.0)
        }
        println(report)
        assertTrue("the zenith-referenced tilt swings by tens of degrees between stops ($worstAnywhere°)", worstAnywhere > 30.0)
    }

    /** At rest on now nothing changes: the Moon turned to now's own sky is exactly the Moon as seen now. */
    @Test fun nowIsExactlyAsSeen() {
        for (c in cases) {
            val s = Moon.at(c.at.toInstant(), c.point)
            val t = MoonTimeline.turned(s, MoonTimeline.northOf(s))
            assertEquals(0.0, wrap(t.axis - s.axis), 1e-9)
            assertEquals(0.0, wrap(t.brightLimb - s.brightLimb), 1e-9)
            val a = FloatArray(MoonTimeline.LOOK); val b = FloatArray(MoonTimeline.LOOK)
            MoonTimeline.looks(s, a); MoonTimeline.looks(t, b)
            for (k in a.indices) assertEquals(a[k], b[k], 1e-6f)
        }
    }

    /**
     * Momentum (the owner: "I have to scroll my finger multiple times to get to a certain place"): a lifted finger's speed
     * carries the month on in proportion (about a third of a second's worth of it), the Moon starting at the finger's own
     * speed, slowing smoothly and coming to rest exactly on a stop. Android's list fling, used until now, carried a gentle
     * flick (300 dp/s) under two days and a medium one (500 dp/s) about four.
     */
    /**
     * (11 December 2026, the review's targets) The finger tracks the Moon one to one while it drags; let go, the month
     * runs on by the square of its speed: a slow lift adds at most about a day, a medium flick 3 to 7 days, a fast one two
     * weeks or more; on the page's window of a lunation and a day either side; always landing on a stop, starting at the
     * finger's own speed.
     */
    @Test fun aFlingCarriesTheFingersSpeedAndLandsOnAStop() {
        val c = cases[0]
        val tl = MoonTimeline.build(c.at.toInstant(), c.zone, c.point, MoonTimeline.PAGE_DAYS)
        assertTrue("a lunation either side", tl.days >= 30)
        val dpPerDay = MOON_DRAG_DP_PER_DAY
        var last = 0f
        for (dps in listOf(76f, 150f, 190f, 286f, 457f, 762f, 1143f, 3000f)) {
            val v = dps / dpPerDay
            val p = MoonTravel.planFling(0f, v, tl)
            // (A slow lift whose nearest stop is where it is: the spring settles it there, no fling.)
            val rest = p?.target ?: tl.stopAt((v * MoonTravel.glideTau(v)).toDouble()).position.toFloat()
            if (p != null) {
                val stop = tl.stopAt(p.target.toDouble())
                assertEquals("lands on a stop", stop.position.toFloat(), p.target, 1e-6f)
                // It ends where the plan says: v0 / (4.2 friction) days on.
                assertEquals(p.target, p.velocity / (4.2f * p.friction), 0.02f)
            }
            assertTrue("further for a faster finger: $dps dp/s goes $rest days", rest >= last); last = rest
            assertTrue("never past the window", abs(rest) <= tl.days)
            println(String.format(java.util.Locale.ROOT, "fling %5.0f dp/s (%5.2f days/s): runs on %5.2f days (unrounded %5.2f), %s",
                dps, v, rest, v * MoonTravel.glideTau(v), p?.let { String.format(java.util.Locale.ROOT, "starts at %.2f days/s, slows by e every %.2f s", it.velocity, 1f / (4.2f * it.friction)) } ?: "spring to the stop"))
        }
        fun runsOn(dps: Float): Float { val v = dps / dpPerDay; return v * MoonTravel.glideTau(v) }
        // A slow lift: hours to about a day.
        assertTrue(runsOn(76f) <= 0.3f); assertTrue(runsOn(190f) <= 1.2f)
        // A medium flick: 3 to 7 days; a fast one: two weeks or more.
        assertTrue(runsOn(457f) in 3f..7f)
        assertTrue(runsOn(1143f) >= 14f)
        // By the square of the speed: twice as fast, four times as far.
        assertEquals(4f, runsOn(600f) / runsOn(300f), 1e-3f)
        // Landing on its stop, it starts at the finger's own speed (within the rounding to the stop).
        val mid = MoonTravel.planFling(0f, 457f / dpPerDay, tl)!!
        assertEquals(457f / dpPerDay, mid.velocity, 457f / dpPerDay * 0.25f)
        // Backwards (to the left in English) the same.
        assertTrue(MoonTravel.planFling(0f, -1143f / dpPerDay, tl)!!.target <= -14f)
    }
}
