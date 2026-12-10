package com.noor.app.weather

import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * (0.36) The weather's reading of Open-Meteo's answer: a real answer for Dubai (fetched 9 December 2026 07:07 local,
 * in the app's own request: unix times, the place's zone, one day back and sixteen ahead, 24 hours back and 72 ahead).
 * Robolectric: Android's org.json is only a stand-in in plain unit tests.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class ForecastTest {
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val fetchedAt = 1796785632L
    private val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), fetchedAt)
    private val zone = ZoneId.of("Asia/Dubai")
    private val today = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayersOf(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19),
        Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    private val prayers = prayersOf(today) + prayersOf(today.plusDays(1))
    private val now = Instant.ofEpochSecond(fetchedAt)

    @Test fun readsTheAnswer() {
        assertEquals(zone, fc.zone)
        assertEquals(96, fc.hourly.size)
        assertEquals(17, fc.daily.size)
        assertEquals(today.minusDays(1), fc.daily.date[0])
        assertEquals(today, fc.daily.date[1])
        assertTrue(fc.covers(now))
        assertEquals(0L, fc.ageMinutes(now))
        // a December day in Dubai: warm, not hot, and every hour has a temperature
        fc.hourly.temperature.forEach { assertTrue("$it", it in 10f..35f) }
        assertTrue(fc.daily.high[1] > fc.daily.low[1])
        // the sunrise is the day's own, a little before 7
        val rise = Instant.ofEpochSecond(fc.daily.sunrise[1]).atZone(zone).toLocalTime()
        assertTrue("$rise", rise in LocalTime.of(6, 40)..LocalTime.of(7, 5))
        assertNotNull(fc.air); assertEquals(96, fc.air!!.time.size)
        assertNotNull(fc.sea); assertTrue(fc.sea!!.temperature in 18f..32f)
    }

    /**
     * (Round 12) The Sun card's day is the Sun's own, whatever clock is shown. Found 9 December 2026: a place whose clock
     * was another time zone's (Mountain View on a phone left on Dubai time) showed sunrise at 7:11 PM, sunset at 4:50 AM
     * and the prayers' names on top of each other. Here Dubai's real answer is read on Los Angeles' clock (12 hours off).
     */
    @Test fun theSunsDayIsItsOwnWhateverTheClock() {
        // On the place's own clock: today's prayers, today's sunrise and sunset, as before.
        val own = WeatherReading(fc, now, zone, prayers)
        assertEquals(prayersOf(today), own.sun.prayers)
        assertEquals(fc.daily.sunrise[1], own.sun.rise); assertEquals(fc.daily.sunset[1], own.sun.set)
        assertTrue(own.isNight(now.minusSeconds(3 * 3600))); assertFalse(own.isNight(at(today, 12, 0)))
        // On a clock twelve hours off: still one whole solar day, the one around now, in order, sunrise before sunset.
        val la = WeatherReading(fc, now, ZoneId.of("America/Los_Angeles"), prayers)
        assertEquals(prayersOf(today), la.sun.prayers)
        val rise = la.sun.rise!!; val set = la.sun.set!!
        assertEquals(fc.daily.sunrise[1], rise); assertEquals(fc.daily.sunset[1], set)
        assertTrue("${(set - rise) / 3600.0} h of daylight", (set - rise) in 10 * 3600L..11 * 3600L)
        // Every day of the Sun page: sunrise before sunset, about a day apart from the next.
        for (k in 0..10) {
            val d = la.sunDay(la.today.plusDays(k.toLong()))
            assertTrue("day $k", d.rise != null && d.set != null && d.rise!! < d.set!!)
            if (k > 0) assertEquals(86_400.0, (d.noon - la.sunDay(la.today.plusDays(k - 1L)).noon).toDouble(), 1.0)
        }
        // Day and night by the Sun, not by the clock's hours.
        assertFalse(la.isNight(at(today, 12, 0))); assertTrue(la.isNight(at(today, 23, 0)))
    }

    /**
     * (Round 12) The blend: a real five-model answer for Dubai (9 December 2026). Temperature, feels-like and dew point
     * are the mean of ECMWF 9 km, ECMWF AIFS and ICON; wind the mean of those and GEM; humidity follows from the blended
     * temperature and dew point; the rest is Open-Meteo's own choice ("best_match").
     */
    @Test fun theModelsAreBlendedAsTheBacktestShowed() {
        val raw = org.json.JSONObject(text("forecast_blend.json"))
        val h = raw.getJSONObject("hourly"); val d = raw.getJSONObject("daily")
        fun v(o: org.json.JSONObject, k: String, i: Int) = o.getJSONArray(k).optDouble(i, Double.NaN)
        val b = Forecast.parse(raw.toString(), null, null, fetchedAt)
        assertEquals(96, b.hourly.size)
        for (i in 0 until b.hourly.size) {
            val three = listOf("ecmwf_ifs", "ecmwf_aifs025_single", "icon_seamless").map { v(h, "temperature_2m_$it", i) }
            assertEquals("hour $i", three.average(), b.hourly.temperature[i].toDouble(), 0.01)
            val four = listOf("ecmwf_ifs", "ecmwf_aifs025_single", "icon_seamless", "gem_seamless").map { v(h, "wind_speed_10m_$it", i) }
            assertEquals("hour $i", four.average(), b.hourly.wind[i].toDouble(), 0.01)
            assertTrue(b.hourly.dewPoint[i] <= b.hourly.temperature[i])
            assertTrue(b.hourly.humidity[i] in 1f..100f)
            assertTrue(b.hourly.windFrom[i] in 0f..360f)
            assertEquals(v(h, "precipitation_best_match", i), b.hourly.rain[i].toDouble(), 0.001)
            assertEquals(h.getJSONArray("weather_code_best_match").getInt(i), b.hourly.code[i])
        }
        // The day's high: the same three where they reach; Open-Meteo's own beyond (ICON's run ends after about a week).
        val hi1 = listOf("ecmwf_ifs", "ecmwf_aifs025_single", "icon_seamless").map { v(d, "temperature_2m_max_$it", 1) }.average()
        assertEquals(hi1, b.daily.high[1].toDouble(), 0.01)
        assertEquals(17, b.daily.size); assertTrue(b.daily.sunrise[1] > 0)
        assertTrue((0 until b.daily.size).all { !b.daily.high[it].isNaN() && b.daily.high[it] >= b.daily.low[it] })
    }

    @Test fun aMissingAirOrSeaAnswerIsNoError() {
        val bare = Forecast.parse(text("forecast.json"), "{\"error\":true}", null, fetchedAt)
        assertNull(bare.air); assertNull(bare.sea)
    }

    @Test fun theReading() {
        val r = WeatherReading(fc, now, zone, prayers)
        assertFalse(r.temperature.isNaN())
        assertTrue(r.high >= r.low)
        // 07:07, after sunrise: day
        assertFalse(r.isNight(now))
        assertTrue(r.isNight(at(today, 23, 0)))
        // the day line names the warmest hour's prayer: Dhuhr or Asr on a December day
        val line = r.line()
        assertTrue("$line", line is WeatherReading.Line.Day && line.near in setOf(Prayer.DHUHR, Prayer.ASR))
        // the hours: now first, then every hour but the ones a prayer stands on, and the prayers among them
        val cols = r.columns()
        assertEquals(WeatherReading.Column.Kind.NOW, cols.first().kind)
        assertTrue(cols.zipWithNext().all { (a, b) -> a.at <= b.at })
        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA, Prayer.FAJR, Prayer.SHURUQ),
            cols.mapNotNull { it.prayer })
        // the days: yesterday, today and fourteen more (the owner, 10 Dec 2026: a 15-day forecast, today included)
        val days = r.days()
        assertEquals(16, days.size)
        assertTrue(days[0].yesterday); assertTrue(days[1].today)
    }

    @Test fun thinHighCloudIsNotACloudySky() {
        assertEquals(40f, WeatherReading.seen(0f, 0f, 100f), 0.01f)
        assertEquals(90f, WeatherReading.seen(10f, 100f, 0f), 0.01f)
    }

    @Test fun theCodesKinds() {
        assertEquals(SkyKind.CLEAR, WeatherReading.codeKind(0))
        assertEquals(SkyKind.RAIN, WeatherReading.codeKind(63))
        assertEquals(SkyKind.THUNDER, WeatherReading.codeKind(95))
        assertEquals(SkyKind.FOG, WeatherReading.codeKind(45))
    }

    @Test fun thePositionSentIsRounded() {
        assertEquals(25.2, WeatherRepository.round(25.2141), 1e-9)
        assertEquals(55.25, WeatherRepository.round(55.2609), 1e-9)
        assertEquals(-33.85, WeatherRepository.round(-33.8688), 1e-9)
    }
}
