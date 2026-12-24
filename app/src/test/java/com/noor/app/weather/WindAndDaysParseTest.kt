package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (Night hunt, 25 December 2026) What Open-Meteo's answers become: gusts beside the wind, and the days' dates. Robolectric
 * for Android's org.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WindAndDaysParseTest {
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()

    /**
     * The wind is several models' mean and the gusts Open-Meteo's own choice, so "Wind 12, gusts 9 km/h" came out (21 of
     * Dubai's 96 hours on 25 December 2026; 3 of this answer's). A gust is the strongest wind of its hour: never below it.
     */
    @Test fun gustsAreNeverBelowTheWind() {
        val h = Forecast.parse(text("forecast_blend.json"), null, null, 1796785632L).hourly
        val below = (0 until h.size).filter { h.gusts[it] < h.wind[it] }
        assertEquals("hours with gusts below the wind", emptyList<Int>(), below)
    }

    /**
     * The day's highest wind is the highest of the hours the page draws. It was Open-Meteo's own model's beside the hours'
     * blend: Dubai on 25 December 2026, "20 km/h" for the day over a chart that reaches 23.
     */
    @Test fun theDaysHighestWindIsItsHours() {
        val f = Forecast.parse(text("forecast_blend.json"), null, null, 1796785632L)
        val h = f.hourly; var checked = 0
        for (j in 0 until f.daily.size) {
            val start = f.daily.date[j].atStartOfDay(f.zone).toEpochSecond()
            val v = (0 until h.size).filter { h.time[it] in start until start + 86_400 }.map { h.wind[it] }
            if (v.size == 24) { assertEquals("day ${f.daily.date[j]}", v.max(), f.daily.windMax[j], 1e-4f); checked++ }
        }
        assertTrue("days with all their hours: $checked", checked >= 2)
    }

    /**
     * Open-Meteo counts every day of an answer from midnight in the one offset the place keeps when it is asked. Sydney's
     * clocks went forward on 4 October 2026; asked in December, its 1 October starts at 30 September 13:00 UTC, which is
     * 11 PM on the 30th there. Its days were read a day early, so the date was out and "today" could be missing; and in
     * Europe, asked in October before the clocks go back, every day after the change. (The answer's own days, as it
     * writes them when asked for dates: 1 to 6 October.)
     */
    @Test fun daysKeepTheirDatesAcrossAChangeOfClocks() {
        val days = longArrayOf(1790773200, 1790859600, 1790946000, 1791032400, 1791118800, 1791205200)
        assertEquals((1..6).map { LocalDate.of(2026, 10, it) }, dates("Australia/Sydney", 39_600, days))
        // London asked on 20 October 2026 (summer time, an hour ahead): the clocks go back on the 25th.
        val first = LocalDate.of(2026, 10, 19)
        val london = LongArray(14) { first.plusDays(it.toLong()).toEpochDay() * 86_400L - 3600 }
        assertEquals((0L..13L).map { first.plusDays(it) }, dates("Europe/London", 3600, london))
        // Dubai, whose clocks never change.
        val dubai = LongArray(3) { first.plusDays(it.toLong()).toEpochDay() * 86_400L - 4 * 3600 }
        assertEquals((0L..2L).map { first.plusDays(it) }, dates("Asia/Dubai", 14_400, dubai))
    }

    private fun dates(zone: String, offset: Int, days: LongArray): List<LocalDate> {
        val n = days.joinToString(",") { "1" }
        val json = """{"latitude":0,"longitude":0,"utc_offset_seconds":$offset,"timezone":"$zone",
            "hourly":{"time":[${days[0]}],"temperature_2m":[20]},
            "daily":{"time":[${days.joinToString(",")}],"weather_code":[$n],"temperature_2m_max":[$n],"temperature_2m_min":[$n]}}"""
        return Forecast.parse(json, null, null, days[0]).daily.date.toList()
    }
}
