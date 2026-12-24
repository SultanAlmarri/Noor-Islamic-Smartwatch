package com.noor.app.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.sky.Observed
import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.util.Formatter
import com.noor.app.widget.WeatherWidgets
import com.noor.prayer.Prayer
import com.noor.prayer.WatchWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.ZoneId

/**
 * (Night hunt, 25 December 2026) One wet hour, told the same everywhere. Open-Meteo's rain, chance of rain, rain and thunder
 * codes and gusts at a time are those of the hour BEFORE it (its documentation, hourly table, "Valid time": "Preceding
 * hour"; the weather code "Instant for clouds and fog, preceding hour for precipitation"). They were read as the hour that
 * begins there, in the hours, the alerts, the widget, on the watch and in the home sky, while the Rain tile read them
 * rightly: the same rain from 3 PM on the tile and from 4 PM in the note over it. Here a storm is written at 16:00 only:
 * everything must say 3 to 4 PM. (The pages drawn: OneWetHourPageTest.) Robolectric for the app's words; no DataStore.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class OneWetHourTest {
    private fun storm(zone: ZoneId = ZoneId.of("Asia/Dubai")) = WxFixture(zone).apply {
        set(rainChance, today(16), 1, 80f); set(rain, today(16), 1, 4f); set(code, today(16), 1, 95); set(gusts, today(16), 1, 70f)
    }
    private val x = storm()
    private val morning = x.today(9, 10)

    @Test fun theHours() {
        val r = x.reading(morning)
        for ((h, m) in listOf(15 to 0, 15 to 18, 15 to 40, 15 to 59)) {
            assertEquals("$h:$m", 80f, r.rainChanceAt(x.today(h, m))); assertEquals("$h:$m", SkyKind.THUNDER, r.kindAt(x.today(h, m)))
        }
        for ((h, m) in listOf(14 to 0, 14 to 59, 16 to 0, 16 to 20)) {
            assertEquals("$h:$m", 0f, r.rainChanceAt(x.today(h, m))); assertEquals("$h:$m", SkyKind.CLEAR, r.kindAt(x.today(h, m)))
        }
        assertEquals(70f, x.reading(x.today(15, 20)).gusts); assertEquals(15f, x.reading(x.today(16, 20)).gusts)
        assertEquals(x.today(15), r.nextRain)
    }

    /** The clouds and the fog are the moment's own: a fog written at 4 PM is at 4 PM. */
    @Test fun theFogStaysAtItsHour() {
        val f = WxFixture(); f.set(f.code, f.today(16), 1, 45)
        val r = f.reading(morning)
        assertEquals(SkyKind.FOG, r.kindAt(f.today(16))); assertEquals(SkyKind.CLEAR, r.kindAt(f.today(15)))
    }

    /** After the forecast's last hour nothing is known: neither dry nor the last hour again. */
    @Test fun theLastHour() {
        val y = WxFixture(); y.rainChance[y.n - 1] = 90f
        val r = y.reading(morning)
        val last = y.time[y.n - 1]
        assertEquals(90f, r.rainChanceAt(Instant.ofEpochSecond(last - 1)))
        assertTrue(r.rainChanceAt(Instant.ofEpochSecond(last)).isNaN())
    }

    @Test fun theNoteTheAlertsAndTheSentence() {
        for (zone in listOf("Asia/Dubai", "Asia/Kolkata", "Asia/Kathmandu")) {
            val z = storm(ZoneId.of(zone)); val r = z.reading(z.today(9, 10))
            val note = r.insights().filterIsInstance<WeatherReading.Insight.Rain>().single()
            assertEquals(zone, z.today(15), note.from); assertEquals(80, note.chance)
            val alerts = WeatherAlerts.find(r)
            assertEquals(zone, listOf(AlertKind.THUNDER, AlertKind.RAIN, AlertKind.WIND), alerts.map { it.kind })
            for (a in alerts) {
                assertEquals("$zone ${a.kind} from", z.today(15), a.from); assertEquals("$zone ${a.kind} until", z.today(16), a.until)
                assertFalse("$zone ${a.kind}", a.ongoing)
            }
            // From 3 PM: before Asr (3:18 PM), so after Dhuhr; whatever the minute it is looked at.
            for (m in listOf(0, 10, 50)) assertEquals("$zone 9:$m", WeatherReading.Spell(SkyKind.RAIN, Prayer.DHUHR), z.reading(z.today(9, m)).spell(z.today(9, m), z.today(17, 35)))
        }
    }

    @Test fun whileItRainsAndAfter() {
        for (m in listOf(0, 10, 50)) {
            val r = x.reading(x.today(15, m))
            assertEquals(SkyKind.THUNDER, r.kindNow); assertEquals(x.today(15, m), r.nextRain)
            for (a in WeatherAlerts.find(r)) { assertTrue("${a.kind}", a.ongoing); assertEquals(x.today(15), a.from); assertEquals(x.today(16), a.until) }
        }
        val after = x.reading(x.today(16, 5))
        assertEquals(SkyKind.CLEAR, after.kindNow); assertEquals(null, after.nextRain)
        assertTrue(WeatherAlerts.find(after).isEmpty())
        assertTrue(after.insights().none { it is WeatherReading.Insight.Rain })
    }

    @Test fun theWidget() {
        val g = WeatherWidgets.glance(RuntimeEnvironment.getApplication(), Formatter(false, Numerals.WESTERN, TimeFormat.H12), true, false,
            x.forecast(morning), morning, x.zone, x.prayers(), "Dubai", 25.2, 55.3)
        assertEquals(listOf(Prayer.ASR to "80%"), g.cols.filter { it.rain != null }.map { it.prayer to it.rain })
        assertEquals(SkyKind.THUNDER, g.cols.single { it.prayer == Prayer.ASR && it.at == x.today(15, 18) }.kind)
    }

    /** The watch shows an hour as it is sent, and moves nothing itself: the hour is right as it leaves the phone. */
    @Test fun theWatch() {
        val w = WeatherToWatch.snapshot(x.forecast(morning), true, false, "Dubai", null, 25.2, 55.3, morning)
        // (A code of -1 is "not given": the hour from 4 PM, whose clouds the code written at 4 PM, the thunder's, says nothing of.)
        val wet = w.hours.filter { it.rainChance > 0 || it.code > 0 || it.sky != WatchWeather.Sky.CLEAR }
        assertEquals(listOf(WatchWeather.Hour(x.today(15).epochSecond, 25f, 80, 95, WatchWeather.Sky.THUNDER, false)), wet)
        val n = WeatherToWatch.snapshot(x.forecast(morning), true, false, "Dubai", null, 25.2, 55.3, x.today(15, 40)).now!!
        assertEquals(80, n.rainChance); assertEquals(95, n.code); assertEquals(WatchWeather.Sky.THUNDER, n.sky)
    }

    @Test fun theHomeSky() {
        val o = Observed.of(x.forecast(morning), x.today(0), x.tomorrow(0))!!
        for (v in listOf(o.rain, o.thunder)) {
            val full = v.max(); assertTrue(full > 0.5f)
            for (h in listOf(15.3f, 15.5f, 15.7f)) assertEquals("$h", full, o.at(v, h), 1e-4f)
            for (h in listOf(14f, 14.5f, 14.7f, 16.3f, 16.5f, 17f)) assertEquals("$h", 0f, o.at(v, h), 1e-4f)
            // It comes and goes in half an hour, round 3 and round 4.
            assertEquals(full / 2, o.at(v, 15f), 1e-4f); assertEquals(full / 2, o.at(v, 16f), 1e-4f)
        }
    }
}
