package com.noor.app.ui.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (10 December 2026, the owner: "shuruq is not there, and when I scroll through the day ... the names just disappear")
 * The prayers' names over every detail chart: all six, in rows that never let two overlap, and a moment's word against
 * now ("I thought forecasts were for the future").
 */
class PrayerMarksTest {
    /** Dubai on 10 December 2026 as the app works it out (Fajr 5:31, Shuruq 6:49, Dhuhr 12:14, Asr 3:11, Maghrib 5:33, Isha 6:52), over a 300 px wide chart of the day. */
    private val minutes = listOf(5 * 60 + 31, 6 * 60 + 49, 12 * 60 + 14, 15 * 60 + 11, 17 * 60 + 33, 18 * 60 + 52)
    private fun centres(width: Float) = FloatArray(minutes.size) { minutes[it] / 1440f * width }

    private fun noOverlap(placed: List<Pair<Int, Float>>, widths: FloatArray, gap: Float) {
        for (i in placed.indices) for (j in placed.indices) if (i < j && placed[i].first == placed[j].first) {
            val (a, b) = placed[i].second to placed[i].second + widths[i]
            val (c, d) = placed[j].second to placed[j].second + widths[j]
            assertTrue("names $i and $j overlap in row ${placed[i].first}: [$a, $b] [$c, $d]", b + gap <= c || d + gap <= a)
        }
    }

    @Test fun sixNamesOnAnarrowChartNeverOverlap() {
        // English names at 10.5 sp on a 360 dp phone's chart (about 260 dp, 2.625 px a dp): widths in px.
        val widths = floatArrayOf(58f, 80f, 70f, 50f, 95f, 52f)
        val w = 260f * 2.625f
        val placed = staggerNames(centres(w), widths, w, 5f * 2.625f)
        assertEquals(6, placed.size)
        noOverlap(placed, widths, 5f * 2.625f)
        assertTrue(placed.all { it.first in 0..2 })
        // Every name inside the chart.
        placed.forEachIndexed { i, (_, l) -> assertTrue(l >= 0f && l + widths[i] <= w + 0.01f) }
        // Fajr and Shuruq, 78 minutes apart, are staggered; Asr and Isha are far enough apart to share a row with others.
        assertTrue(placed[0].first != placed[1].first)
    }

    @Test fun wellSpacedNamesStayOnOneRow() {
        val widths = floatArrayOf(20f, 20f, 20f, 20f, 20f, 20f)
        val placed = staggerNames(floatArrayOf(50f, 150f, 250f, 350f, 450f, 550f), widths, 600f, 4f)
        assertTrue(placed.all { it.first == 0 })
    }

    @Test fun aWinterDayFarNorthStillPlacesEveryName() {
        // Prayers crowded into a few hours: rows run out, so the least crowded row is taken (never dropped).
        val widths = FloatArray(6) { 60f }
        val placed = staggerNames(floatArrayOf(300f, 320f, 340f, 360f, 380f, 400f), widths, 700f, 4f)
        assertEquals(6, placed.size)
        assertTrue(placed.all { it.first in 0..2 })
    }

    @Test fun aMomentGoneIsNeverAForecast() {
        val now = 1_000_000L
        assertEquals(Moment.PAST, momentOf(now - 3600, now))
        assertEquals(Moment.NOW, momentOf(now - 300, now))
        assertEquals(Moment.NOW, momentOf(now + 300, now))
        assertEquals(Moment.FUTURE, momentOf(now + 3600, now))
    }
}
