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

    private fun dates(zone: String, offset: Int, days: LongArray): List<LocalDate> {
        val n = days.joinToString(",") { "1" }
        val json = """{"latitude":0,"longitude":0,"utc_offset_seconds":$offset,"timezone":"$zone",
            "hourly":{"time":[${days[0]}],"temperature_2m":[20]},
            "daily":{"time":[${days.joinToString(",")}],"weather_code":[$n],"temperature_2m_max":[$n],"temperature_2m_min":[$n]}}"""
        return Forecast.parse(json, null, null, days[0]).daily.date.toList()
    }
}
