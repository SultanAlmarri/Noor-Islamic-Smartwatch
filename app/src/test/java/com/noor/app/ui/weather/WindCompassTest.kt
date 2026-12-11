package com.noor.app.ui.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * (11 December 2026) The wind's compass ([WindCompass]): its words and numbers, the arrow's turning (always the shorter
 * way, never a jump), the direction between two hours, and the sway with gusts.
 */
class WindCompassTest {
    private val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
    private val arIndic = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)

    @Test fun eightPoints() {
        val expect = mapOf(0f to 0, 22.4f to 0, 22.5f to 1, 45f to 1, 67.6f to 2, 90f to 2, 135f to 3, 180f to 4, 202.4f to 4, 225f to 5,
            270f to 6, 292.6f to 7, 315f to 7, 337.4f to 7, 337.5f to 0, 359.9f to 0, 360f to 0, 720f to 0, -90f to 6, -45f to 7)
        for ((d, i) in expect) assertEquals("$d°", i, windPoint(d))
        assertEquals(-1, windPoint(Float.NaN))
    }

    /** One line's parts are joined with the Arabic comma in Arabic script ("أقوى هبّة، 2:00 م"), never a Latin one. */
    @Test fun theCommaIsTheLanguages() {
        assertEquals(", ", listComma(en))
        assertEquals("، ", listComma(arIndic))
        assertEquals("، ", listComma(Formatter(true, Numerals.WESTERN, TimeFormat.H12)))
    }

    @Test fun degreesInTheDigitsChosen() {
        // (Every value is a left-to-right isolate, so an Arabic line shows "282°", never "°282".)
        fun plain(s: String): String { assertTrue("isolated: $s", s.startsWith("\u2066") && s.endsWith("\u2069")); return s.drop(1).dropLast(1) }
        assertEquals("270°", plain(windDegrees(en, 270f)))
        assertEquals("0°", plain(windDegrees(en, 359.6f)))
        assertEquals("0°", plain(windDegrees(en, 360f)))
        assertEquals("90°", plain(windDegrees(en, 89.5f)))
        assertEquals("315°", plain(windDegrees(en, -45f)))
        assertEquals("–", windDegrees(en, Float.NaN))
        assertEquals("\u2066٢٧٠°\u2069", windDegrees(arIndic, 270f))
        assertTrue("no Latin letter in Arabic", windDegrees(arIndic, 45f).none { it in 'A'..'Z' || it in 'a'..'z' })
    }

    /** The arrow turns the shorter way round, from wherever it is (its angle is unwrapped), and lands on the same direction. */
    @Test fun theArrowTurnsTheShorterWay() {
        assertEquals(370f, turnTowards(350f, 10f), 1e-4f)          // 350 -> 10 through north: +20
        assertEquals(-10f, turnTowards(10f, 350f), 1e-4f)          // 10 -> 350: -20
        assertEquals(-90f, turnTowards(0f, 270f), 1e-4f)           // shown: from north to the west, a quarter turn back
        assertEquals(720f + 90f, turnTowards(720f + 80f, 90f), 1e-4f)
        assertEquals(5f, turnTowards(5f, Float.NaN), 0f)
        // Over every pair of directions, the turn is at most half a turn and ends on the target.
        var a = 0f
        for (t in 0..2000) {
            val target = ((t * 137.5f) % 360f)
            val to = turnTowards(a, target)
            assertTrue("$a -> $target turned ${to - a}", abs(to - a) <= 180f + 1e-3f)
            assertEquals(0f, ((to - target) % 360f + 360f) % 360f, 1e-2f)
            a = to
        }
    }

    private fun hourly(dirs: FloatArray): Forecast.Hourly {
        val n = dirs.size
        fun z() = FloatArray(n)
        return Forecast.Hourly(LongArray(n) { 1_800_000_000L + it * 3600L }, z(), z(), z(), z(), z(), z(), IntArray(n), z(), z(), z(), z(), z(), z(), dirs, z(), z(), z())
    }

    /** Between two hours the direction goes the shorter way round (350° then 10° passes north, not south), continuously. */
    @Test fun theDirectionBetweenTwoHours() {
        val h = hourly(floatArrayOf(350f, 10f, 100f, 260f, 250f, Float.NaN))
        val t0 = h.time[0]
        assertEquals(0f, windFromAt(h, t0 + 1800L), 1e-3f)
        assertEquals(355f, windFromAt(h, t0 + 900L), 1e-3f)
        assertEquals(5f, windFromAt(h, t0 + 2700L), 1e-3f)
        assertEquals(55f, windFromAt(h, t0 + 3600L + 1800L), 1e-3f)
        assertTrue(windFromAt(h, t0 - 1L).isNaN())
        // A finger sweeping the hours: never more than the hour's own change per step, no 180° jumps.
        var last = windFromAt(h, t0)
        var t = t0
        while (t < h.time[4]) {
            t += 60L
            val v = windFromAt(h, t)
            val step = abs(((v - last) % 360f + 540f) % 360f - 180f)
            assertTrue("a jump of $step° at ${t - t0} s", step <= 160f / 60f + 1e-3f)
            last = v
        }
        // Next to a missing hour: the nearer hour's own.
        assertEquals(250f, windFromAt(h, h.time[4] + 600L), 1e-3f)
    }

    @Test fun swayWithGustsOnly() {
        assertEquals(0f, swayDeg(20f, 22f), 0f)                // steady
        assertEquals(0f, swayDeg(2f, 30f), 0f)                 // calm
        assertEquals(0f, swayDeg(Float.NaN, 30f), 0f)
        assertTrue(swayDeg(20f, 32f) > 0f)                     // gusts 60% above it
        assertTrue(swayDeg(20f, 32f) < swayDeg(20f, 45f))
        assertEquals(5f, swayDeg(20f, 80f), 0f)                // never more than 5°
    }
}
