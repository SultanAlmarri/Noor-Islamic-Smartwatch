package com.noor.prayer.sky

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** (26 December 2026) The Sun's one constant curve ([DayCurve]): its shape is the same for every day, only the pace along it is the day's. */
class DayCurveTest {
    /** Dubai in December and June, London in December and June, a day of an hour, and a night of an hour (fractions of the day). */
    private val days = listOf(DayCurve(0.2935, 0.5146, 0.7357), DayCurve(0.2285, 0.5160, 0.8035), DayCurve(0.3375, 0.5005, 0.6637), DayCurve(0.1550, 0.5015, 0.8480),
        DayCurve(0.48, 0.5, 0.52), DayCurve(0.02, 0.5, 0.98))

    @Test fun `noon is the top in the middle, sunrise and sunset are on the horizon at the same places, midnight is the bottom at the edges`() {
        for (d in days) {
            assertEquals(0.5, d.across(d.noon), 1e-12); assertEquals(1.0, d.height(d.noon), 1e-12)
            assertEquals(DayCurve.CROSSING, d.across(d.rise), 1e-12); assertEquals(1 - DayCurve.CROSSING, d.across(d.set), 1e-12)
            assertEquals(0.0, d.height(d.rise), 1e-12); assertEquals(0.0, d.height(d.set), 1e-12)
            assertEquals(0.0, d.across(d.start), 1e-12); assertEquals(1.0, d.across(d.end), 1e-12)
            assertEquals(DayCurve.LOWEST, d.height(d.start), 1e-12); assertEquals(DayCurve.LOWEST, d.height(d.end), 1e-12)
        }
    }

    @Test fun `it is one pure wave, with no corner and no level stretch`() {
        // The same cosine all the way: its bend at every place is the wave's own.
        val a = 1 / (1 - cos(2 * PI * (DayCurve.CROSSING - 0.5)))
        for (i in 0..1000) { val u = i / 1000.0; assertEquals(a * cos(2 * PI * (u - 0.5)), DayCurve.heightAt(u) - (DayCurve.LOWEST + a), 1e-12) }
        assertTrue(DayCurve.LOWEST in -1.0..-0.4, "the night's depth against the arch's height: ${DayCurve.LOWEST}")
        val h = 1e-6; assertEquals(DayCurve.SLOPE, (DayCurve.heightAt(DayCurve.CROSSING + h) - DayCurve.heightAt(DayCurve.CROSSING - h)) / (2 * h), 1e-6)
    }

    @Test fun `the Sun goes one way along it, evenly by day and by night`() {
        for (d in days) for (lead in listOf(0.0, 0.004)) {
            val c = DayCurve(d.rise, d.noon, d.set, 1.0, lead); var before = c.across(-0.2)
            for (i in 1..2800) { val u = c.across(-0.2 + i / 2000.0); assertTrue(u > before, "back at ${-0.2 + i / 2000.0}"); before = u }
        }
        val d = days[0]
        assertEquals((d.across(0.40) - d.across(0.35)), (d.across(0.45) - d.across(0.40)), 1e-12)
        assertEquals((d.across(0.90) - d.across(0.85)), (d.across(0.95) - d.across(0.90)), 1e-12)
        // And on into the days beside it, without a step at the midnights.
        assertEquals(1 + d.across(0.1), d.across(1.1), 1e-12); assertEquals(d.across(0.9) - 1, d.across(-0.1), 1e-12)
        assertTrue(abs(d.across(d.end + 1e-7) - d.across(d.end - 1e-7)) < 1e-6)
    }

    @Test fun `the Sun never turns back, however short the day or the night`() {
        // From a day of two minutes (by the polar night) to a night of two minutes (by the midnight Sun).
        for (half in listOf(1, 2, 5, 10, 20, 30, 45, 60, 90, 120, 180, 300, 420, 540, 600, 660, 690, 705, 715, 718, 719)) for (lead in listOf(0.0, 0.03)) {
            if (lead > 0 && half < 120) continue   // (a short day is quicker by the horizon than any lead asks)
            val c = DayCurve(0.5 - half / 1440.0, 0.5, 0.5 + half / 1440.0, 1.0, lead); var before = c.across(0.0)
            for (i in 1..17280) { val u = c.across(i / 17280.0); assertTrue(u > before, "half a day of $half min, lead $lead: back at ${i / 12.0} min"); before = u }
            assertEquals(1.0, before, 1e-9)
        }
    }

    @Test fun `where it stands a given height is found again`() {
        for (i in 0..100) { val h = DayCurve.LOWEST + (1 - DayCurve.LOWEST) * i / 100; assertEquals(h, DayCurve.heightAt(DayCurve.acrossAt(h)), 1e-9); assertEquals(h, DayCurve.heightAt(1 - DayCurve.acrossAt(h)), 1e-9) }
    }

    @Test fun `the pace does not change at a stroke at the horizon`() {
        // The night, longer or shorter than the day, takes up the day's pace at the sunset (and gives it back at the sunrise) and has its own a quarter of an hour on.
        val s = 1.0 / 86400
        for (d in days) for (lead in listOf(0.0, 0.004)) {
            val c = DayCurve(d.rise, d.noon, d.set, 1.0, lead)
            for (t in listOf(c.rise, c.set)) {
                val before = c.across(t) - c.across(t - s); val after = c.across(t + s) - c.across(t)
                assertEquals(1.0, after / before, 0.01)
            }
        }
        val d = days[0]; val even = DayCurve.CROSSING / (d.end - d.set) * s
        assertEquals(1.0, (d.across(d.set + 0.02) - d.across(d.set + 0.02 - s)) / even, 0.05)
    }

    @Test fun `a lead moves the disc along the curve only by the horizon, and leaves sunrise, noon, sunset and midnight where they are`() {
        for (d in days.take(4)) {
            val c = DayCurve(d.rise, d.noon, d.set, 1.0, 0.004); val minute = 1.0 / 1440
            for (t in listOf(d.start, d.rise, d.noon, d.set, d.end)) assertEquals(d.across(t), c.across(t), 1e-9)
            // Three minutes before the sunset it stands higher, by what tanh gives of the lead; over it all, never more than the lead.
            assertEquals(0.004 * kotlin.math.tanh(3 / DayCurve.LEAD_MINUTES), d.across(d.set - 3 * minute) - c.across(d.set - 3 * minute), 1e-4)
            for (i in 0..1440) assertTrue(abs(c.across(d.start + i * minute) - d.across(d.start + i * minute)) <= 0.004)
        }
    }

    @Test fun `any unit of time gives the same curve`() {
        val d = days[0]; val s = DayCurve(d.rise * 86400, d.noon * 86400, d.set * 86400, 86400.0, 0.003); val f = DayCurve(d.rise, d.noon, d.set, 1.0, 0.003)
        for (i in 0..96) assertEquals(f.across(i / 96.0), s.across(i * 900.0), 1e-9)
    }

    @Test fun `a day without a sunrise or a sunset is refused`() {
        assertFailsWith<IllegalArgumentException> { DayCurve(0.5, 0.5, 0.5) }
        assertFailsWith<IllegalArgumentException> { DayCurve(0.0, 0.5, 1.0) }
    }
}
