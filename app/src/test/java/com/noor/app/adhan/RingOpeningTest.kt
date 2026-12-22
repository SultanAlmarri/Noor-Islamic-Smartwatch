package com.noor.app.adhan

import com.noor.app.ui.today.Atmosphere
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan

/**
 * (22 December 2026) The colour the Adhan screen opens on over the lock screen when no picture of the scene was drawn
 * ahead ([RingOpening]) is the sky of the moment it fades into ([openingSky]: [RingBase] laid out as [drawRingBase]
 * lays it), averaged: so the sky comes in over it without a jump, and Fajr and Isha open on night, not on a dusk blue.
 */
class RingOpeningTest {
    /** The screen's sky of the moment, averaged in light, as [drawRingBase] lays it on a 1080 x 2400 screen. */
    private fun mean(el: Double): DoubleArray {
        val base = RingBase.of(el)
        val w = 1080.0; val h = 2400.0; val horizon = h * RING_HORIZON
        val focal = 1.15 * w // SunLift.FOCAL
        val sum = DoubleArray(3)
        val rows = 48; val cols = 48
        for (r in 0 until rows) {
            val alt = Math.toDegrees(atan((1.0 - (r + 0.5) / rows) * horizon / focal))
            for (i in 0 until cols) {
                val c = base.skyAt((i + 0.5) / cols, alt)
                sum[0] += Atmosphere.linear(c.red.toDouble()) * horizon / (rows * cols)
                sum[1] += Atmosphere.linear(c.green.toDouble()) * horizon / (rows * cols)
                sum[2] += Atmosphere.linear(c.blue.toDouble()) * horizon / (rows * cols)
            }
        }
        // The land: from the far land's colour to the land's own within 3% of the height, then to the foot.
        val near = (0.03 * h / (h - horizon)).coerceIn(0.01, 0.5)
        val n = 200
        for (s in 0 until n) {
            val t = (s + 0.5) / n
            for (k in 0..2) {
                fun ch(c: androidx.compose.ui.graphics.Color) = when (k) { 0 -> c.red; 1 -> c.green; else -> c.blue }.toDouble()
                val v = if (t < near) ch(base.far) + (ch(base.land) - ch(base.far)) * t / near
                    else ch(base.land) + (ch(base.foot) - ch(base.land)) * (t - near) / (1 - near)
                sum[k] += Atmosphere.linear(v) * (h - horizon) / n
            }
        }
        return DoubleArray(3) { Atmosphere.srgb(sum[it] / h) * 255 }
    }

    @Test fun opensOnTheSkyOfTheMoment() {
        val made = RingOpening.ELS.map { mean(it) }
        println("RingOpening.COLOURS = " + made.joinToString(", ") { c -> "0x%02X%02X%02X".format(*c.map { (it + 0.5).toInt().coerceIn(0, 255) }.toTypedArray()) })
        for ((i, el) in RingOpening.ELS.withIndex()) {
            val c = RingOpening.colour(el)
            val got = intArrayOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
            for (k in 0..2) assertTrue("Sun $el: channel $k ${got[k]} where the sky of the moment is ${made[i][k]}", abs(got[k] - made[i][k]) <= 3.0)
        }
        // The short formula the window uses for the Sun's height is the full one's, within a degree (it has no refraction).
        val dubai = com.noor.prayer.GeoPoint(25.2048, 55.2708)
        for (iso in listOf("2026-12-22T01:37:00Z", "2026-12-22T11:16:00Z", "2026-12-22T13:38:00Z", "2026-06-21T08:00:00Z", "2027-03-20T15:00:00Z")) {
            val t = java.time.Instant.parse(iso)
            val full = com.noor.prayer.astro.SunPath.elevation(t, dubai)
            val short = RingOpening.elevation(t.toEpochMilli(), dubai.latitude, dubai.longitude)
            assertTrue("$iso: $short against $full", abs(short - full) < 1.0)
        }
        // Fajr and Isha (the Sun 17 or 18 degrees down) open darker than the app's dusk blue (#26355C) they used to.
        val dusk = 0.2126 * Atmosphere.linear(0x26 / 255.0) + 0.7152 * Atmosphere.linear(0x35 / 255.0) + 0.0722 * Atmosphere.linear(0x5C / 255.0)
        for (el in listOf(-18.0, -17.0)) {
            val c = RingOpening.colour(el)
            val y = 0.2126 * Atmosphere.linear(((c shr 16) and 0xFF) / 255.0) + 0.7152 * Atmosphere.linear(((c shr 8) and 0xFF) / 255.0) + 0.0722 * Atmosphere.linear((c and 0xFF) / 255.0)
            assertTrue("Sun $el: night, darker than the dusk blue ($y against $dusk)", y < dusk)
        }
    }
}
