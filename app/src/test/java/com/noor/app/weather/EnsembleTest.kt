package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.36, plan 036 places) The forecast's confidence, from real answers of Open-Meteo's Ensemble API (ECMWF IFS 0.25°,
 * 51 runs, 15 days), fetched on 9 December 2026 with the app's own request ([PlaceForecasts.url]): London (51.50,
 * -0.15, a wet and unsettled week) and Dubai (25.20, 55.25, dry). The expected figures were worked out independently
 * from the same files with a short Python script (percentiles straight between the sorted values; the day's rain from
 * the hours that end in it).
 * Robolectric: Android's org.json is only a stand-in in plain unit tests.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class EnsembleTest {
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val london = Ensemble.parse(text("ensemble_london.json"), 1796818434L)
    private val dubai = Ensemble.parse(text("ensemble_dubai.json"), 1796818377L)
    private val londonC = Confidence(london, ZoneId.of("Europe/London"))
    private val dubaiC = Confidence(dubai, ZoneId.of("Asia/Dubai"))
    private fun near(expected: Double, actual: Float) = assertEquals(expected, actual.toDouble(), 1e-3)

    @Test fun readsAllFiftyOneRuns() {
        assertEquals(51, london.members); assertEquals(51, dubai.members)
        assertEquals(360, london.hours); assertEquals(360, dubai.hours)
        assertEquals(1796774400L, london.time[0])       // midnight in London, 9 December
        assertEquals(1796760000L, dubai.time[0])        // midnight in Dubai
        assertEquals(51, london.rain.size)
        // the control run comes first
        assertEquals(9.0f, london.temp[0][0], 2f)
        london.temp.forEach { m -> m.forEach { assertTrue("$it", it in -15f..25f) } }
        dubai.temp.forEach { m -> m.forEach { assertTrue("$it", it in 5f..40f) } }
    }

    @Test fun hourByHourPercentiles() {
        near(8.8, londonC.p10[0]); near(9.3, londonC.p50[0]); near(9.7, londonC.p90[0])
        near(10.1, londonC.p10[30]); near(10.8, londonC.p50[30]); near(11.3, londonC.p90[30])
        near(39.0 / 51, londonC.wetHour[30])
        near(22.7, dubaiC.p10[0]); near(23.1, dubaiC.p50[0]); near(23.3, dubaiC.p90[0])
        near(0.0, dubaiC.wetHour[30])
        // the spread around the middle run, straight between the hours
        val (below, above) = londonC.spreadAt(london.time[30])!!
        near(10.1 - 10.8, below); near(11.3 - 10.8, above)
        val half = londonC.spreadAt(london.time[0] + 1800)!!
        assertTrue(half.first <= 0f && half.second >= 0f)
        assertNull(londonC.spreadAt(london.time[0] - 3600))
        assertNull(londonC.spreadAt(london.time[359] + 3600))
    }

    @Test fun dayByDay() {
        assertEquals(LocalDate.of(2026, 12, 9), londonC.days.first().date)
        assertEquals(15, londonC.days.size)   // the 15 days the ensemble covers
        val d13 = londonC.day(LocalDate.of(2026, 12, 13))!!
        near(8.8, d13.highP10); near(10.1, d13.highP50); near(10.9, d13.highP90)
        near(5.1, d13.lowP10); near(5.9, d13.lowP50); near(7.5, d13.lowP90)
        near(24.0 / 51, d13.rainShare)
        near(49.0 / 51, londonC.day(LocalDate.of(2026, 12, 10))!!.rainShare)
        near(12.0 / 51, londonC.day(LocalDate.of(2026, 12, 11))!!.rainShare)
        val d14 = londonC.day(LocalDate.of(2026, 12, 14))!!
        near(8.3 - 12.0, d14.highBelow); near(14.4 - 12.0, d14.highAbove)
        // Dubai: every run dry, the highs within a degree
        val dd = dubaiC.day(LocalDate.of(2026, 12, 10))!!
        near(0.0, dd.rainShare); near(23.2, dd.highP10); near(23.7, dd.highP50); near(24.1, dd.highP90)
        near(4.0 / 51, dubaiC.day(LocalDate.of(2026, 12, 18))!!.rainShare)
        assertNull(londonC.day(LocalDate.of(2026, 12, 24)))
    }

    @Test fun saysOnlyWhatMatters() {
        fun london(d: Int) = londonC.day(LocalDate.of(2026, 12, d))!!
        fun dubai(d: Int) = dubaiC.day(LocalDate.of(2026, 12, d))!!
        // the runs split on rain: 24 of 51
        assertEquals(Confidence.Say.UnsureRain(50), london(13).say(60f))
        assertEquals(Confidence.Say.UnsureRain(60), london(15).say(Float.NaN))
        // 49 of 51 bring rain: said where the forecast's own chance plays it down, not where it already says rain
        assertEquals(Confidence.Say.AgreeRain, london(10).say(35f))
        assertNull(london(10).say(80f))
        // 12 of 51, a sure high: nothing to say
        assertNull(london(11).say(30f))
        // a high unsure by 6 degrees
        val s = london(14).say(90f)
        assertTrue("$s", s is Confidence.Say.UnsureHigh)
        // Dubai: dry and sure, nothing said; said only when the forecast's own chance makes rain look likely
        assertNull(dubai(10).say(0f))
        assertEquals(Confidence.Say.AgreeDry, dubai(10).say(45f))
        assertNull(dubai(17).say(10f))   // a high unsure by 4.2 degrees is under the 5 that is said
    }

    @Test fun theRequestIsTheRoundedPosition() {
        val url = PlaceForecasts.url(WeatherRepository.round(25.2048), WeatherRepository.round(55.2708), ZoneId.of("Asia/Dubai"))
        assertTrue(url, url.startsWith("https://ensemble-api.open-meteo.com/v1/ensemble?latitude=25.2&longitude=55.25&timezone=Asia%2FDubai"))
        assertTrue(url, "models=ecmwf_ifs025" in url && "hourly=temperature_2m,precipitation" in url && "forecast_days=15" in url)
        // nothing but the place, the zone and what is asked for
        assertTrue(url, url.substringAfter('?').split('&').map { it.substringBefore('=') }.toSet() ==
            setOf("latitude", "longitude", "timezone", "timeformat", "models", "hourly", "forecast_days"))
    }

    @Test fun refusesWhatIsNotAnEnsemble() {
        try { Ensemble.parse(text("forecast.json"), 0L); fail("a plain forecast is not an ensemble") } catch (e: Exception) { assertNotNull(e.message) }
        try { Ensemble.parse("{\"error\":true,\"reason\":\"x\"}", 0L); fail() } catch (_: Exception) {}
    }

    @Test fun anOldEnsembleIsNotShown() {
        assertTrue(!londonC.stale(Instant.ofEpochSecond(1796818434L + 3600)))
        assertTrue(londonC.stale(Instant.ofEpochSecond(1796818434L + 49 * 3600)))
    }
}
