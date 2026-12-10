package com.noor.app.weather

import android.content.Context
import android.content.res.Configuration
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.util.Formatter
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WeatherWidgets.State
import com.noor.prayer.Prayer
import com.noor.prayer.WatchWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * (0.36 glance) What the Weather widget writes and what the watch is sent, from a real Dubai forecast (the one ForecastTest
 * reads: fetched 9 December 2026 07:07 local). Robolectric for Android's org.json and the app's strings; no DataStore,
 * no rendering (WeatherWidgetRenderTest draws the widget).
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class WeatherGlanceTest {
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val fetchedAt = 1796785632L
    private val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), fetchedAt)
    private val zone = ZoneId.of("Asia/Dubai")
    private val today = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayersOf(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.DHUHR to at(d, 12, 19),
        Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    private val prayers = prayersOf(today) + prayersOf(today.plusDays(1))
    /** 2:10 PM in Dubai, seven hours after the forecast was fetched. */
    private val afternoon = at(today, 14, 10)

    private fun ctx(lang: String): Context {
        val base = RuntimeEnvironment.getApplication()
        val c = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
        return base.createConfigurationContext(c)
    }
    private val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
    private val ar = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)

    private fun glance(f: Formatter, lang: String, now: Instant = afternoon, on: Boolean = true, fahrenheit: Boolean = false, forecast: Forecast? = fc,
                       lat: Double = 25.25, lon: Double = 55.36) =
        WeatherWidgets.glance(ctx(lang), f, on, fahrenheit, forecast, now, zone, prayers, if (lang == "ar") "دبي" else "Dubai", lat, lon)

    @Test fun theWidgetsWordsInEnglish() {
        val g = glance(en, "en")
        val r = WeatherReading(fc, afternoon, zone, prayers)
        assertEquals(State.ON, g.state)
        assertEquals("Dubai", g.place)
        assertEquals("${Math.round(r.temperature)}°", g.temp)
        assertEquals(r.kindNow, g.kind)
        assertEquals(ctx("en").getString(WeatherWidgets.kindRes(r.kindNow, r.isNight(afternoon))), g.condition)
        assertEquals("H:${Math.round(r.high)}° L:${Math.round(r.low)}°", g.highLow)
        assertEquals("Updated 7:07 AM", g.updated)
        // The next prayers, the next first: Asr at 3:18 PM with its own hour's temperature; then Maghrib, Isha, tomorrow's Fajr and Dhuhr.
        assertEquals(listOf(Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA, Prayer.FAJR, Prayer.DHUHR), g.cols.map { it.prayer })
        val asr = g.next!!
        assertEquals("Asr", asr.name)
        assertEquals("3:18 PM", asr.time)
        assertEquals("${Math.round(r.temperatureAt(asr.at))}°", asr.temp)
        // A chance of rain is written only from 30 %.
        for (c in g.cols) {
            val p = r.rainChanceAt(c.at)
            if (p.isNaN() || Math.round(p) < WeatherWidgets.RAIN_FROM) assertNull(c.rain) else assertEquals("${Math.round(p)}%", c.rain)
        }
        assertTrue(g.numbers)
    }

    @Test fun theWidgetsWordsInArabic() {
        val g = glance(ar, "ar")
        assertEquals(State.ON, g.state)
        // Arabic-Indic digits everywhere, and no Western digit left.
        for (s in listOf(g.temp, g.highLow!!, g.updated!!, g.next!!.time, g.next!!.temp)) assertFalse("$s has a Western digit", s.any { it in '0'..'9' })
        assertTrue(g.highLow!!.startsWith("ع:"))
        assertEquals("العصر", g.next!!.name)
        assertTrue(g.updated!!.startsWith("حُدّث"))
        assertTrue(g.next!!.time.endsWith("م"))
    }

    @Test fun fahrenheitAndBelowZero() {
        val c = glance(en, "en")
        val f = glance(en, "en", fahrenheit = true)
        val r = WeatherReading(fc, afternoon, zone, prayers)
        assertEquals("${Math.round(r.temperature * 9 / 5 + 32)}°", f.temp)
        assertTrue(c.temp != f.temp)
        // (0.36) Below zero as it is seen: "−3°" in a right-to-left line too (it read "3°−" in Arabic).
        assertEquals("−3°", com.noor.app.FormatterTest.visualRtl(WeatherWidgets.degrees(en, -3.2f, false)))
        assertEquals("−٣°", com.noor.app.FormatterTest.visualRtl(WeatherWidgets.degrees(ar, -3.2f, false)))
        assertEquals("27°", WeatherWidgets.degrees(en, -2.8f, true))
        assertEquals("–", WeatherWidgets.degrees(en, Float.NaN, false))
    }

    @Test fun theOtherStates() {
        // The switch off: it says so, and what to do; nothing of the weather, even with a forecast at hand.
        val off = glance(en, "en", on = false)
        assertEquals(State.OFF, off.state)
        assertEquals("Real weather is off", off.title)
        assertEquals("Tap to turn it on", off.action)
        assertFalse(off.numbers)
        assertTrue(off.cols.isEmpty() && off.temp.isEmpty())
        // On with no forecast yet, or with the forecast of another place (the prayer place moved): waiting.
        assertEquals(State.WAITING, glance(en, "en", forecast = null).state)
        assertEquals(State.WAITING, glance(en, "en", lat = 24.45, lon = 54.38).state)
        // A forecast that no longer covers now, or older than twelve hours: out of date, and since when.
        val old = glance(en, "en", now = afternoon.plusSeconds(4 * 86_400L))
        assertEquals(State.OLD, old.state)
        assertEquals("Weather out of date", old.title)
        assertEquals("Updated Wed 7:07 AM", old.action)
        assertEquals(State.OLD, glance(en, "en", now = Instant.ofEpochSecond(fetchedAt + WeatherWidgets.OLD_SECONDS + 60)).state)
        assertEquals(State.ON, glance(en, "en", now = Instant.ofEpochSecond(fetchedAt + WeatherWidgets.OLD_SECONDS - 60)).state)
        // In Arabic too.
        assertEquals("الطقس الحقيقي متوقف", glance(ar, "ar", on = false).title)
    }

    /**
     * (Bug hunt, 9 Dec 2026) In a zone half an hour or three quarters off UTC the forecast's hours are the place's, never
     * on a whole UTC hour: the watch still gets its hours, from the one holding now.
     */
    @Test fun theWatchGetsItsHoursInHalfHourZones() {
        for (id in listOf("Asia/Kolkata", "Asia/Tehran", "Asia/Kathmandu")) {
            val x = WxFixture(ZoneId.of(id))
            val now = x.today(14, 10)
            val f = x.forecast(now)
            val w = WeatherToWatch.snapshot(f, true, false, "Here", null, f.latitude, f.longitude, now)
            assertEquals(id, WatchWeather.HOURS, w.hours.size)
            assertEquals(id, x.today(14).epochSecond, w.hours.first().at)
            assertEquals(id, WatchWeather.State.FRESH, w.state(now.toEpochMilli()))
        }
    }

    @Test fun theWatchSnapshotSurvivesTheTrip() {
        // Half an hour after the phone fetched it (the watch shows it as now's for three hours).
        val now = Instant.ofEpochSecond(fetchedAt + 1800)
        val w = WeatherToWatch.snapshot(fc, true, false, "Dubai", "دبي", 25.25, 55.36, now)
        val r = WeatherReading(fc, now, zone, emptyList())
        assertTrue(w.on)
        assertEquals(fetchedAt, w.fetchedAt)
        assertEquals(WatchWeather.HOURS, w.hours.size)
        assertEquals(now.epochSecond / 3600 * 3600, w.hours.first().at)
        for (h in w.hours) {
            val i = fc.hourly.time.indexOf(h.at)
            assertTrue(i >= 0)
            assertEquals(fc.hourly.temperature[i], h.temperature, 0.001f)
            assertEquals(r.kindOfHour(i).name, h.sky!!.name)
            assertEquals(fc.hourly.code[i], h.code)
        }
        assertEquals(r.temperature, w.now!!.temperature, 0.001f)
        assertEquals(r.high, w.high, 0.001f)
        assertEquals(r.low, w.low, 0.001f)
        assertEquals(today, w.day)
        assertEquals(WatchWeather.State.FRESH, w.state(now.toEpochMilli()))
        // Encoded and read back on the watch: the same, to the tenth of a degree and of a degree of latitude.
        val back = WatchWeather.decode(w.encode())
        assertNotNull(back)
        assertEquals(w.encode(), back!!.encode())
        assertEquals(w.hours.map { it.at }, back.hours.map { it.at })
        assertEquals(w.hours.map { it.sky }, back.hours.map { it.sky })
        assertEquals(w.now!!.temperature, back.now!!.temperature, 0.051f)
        assertEquals(w.high, back.high, 0.051f)
        assertEquals("دبي", back.placeAr)
        // Small: it travels in every sync.
        assertTrue("${w.encode().length} bytes", w.encode().length < 1200)
        // Off: nothing but "off"; another place's forecast: on, none yet.
        val off = WatchWeather.decode(WeatherToWatch.snapshot(fc, false, false, "Dubai", null, 25.25, 55.36, now).encode())!!
        assertEquals(WatchWeather.State.OFF, off.state(now.toEpochMilli()))
        assertTrue(off.hours.isEmpty() && off.now == null)
        val elsewhere = WeatherToWatch.snapshot(fc, true, true, "Abu Dhabi", null, 24.45, 54.38, now)
        assertEquals(WatchWeather.State.NONE, elsewhere.state(now.toEpochMilli()))
        assertTrue(elsewhere.fahrenheit)
        assertEquals(WatchWeather.State.NONE, WeatherToWatch.snapshot(null, true, false, "Dubai", null, 25.25, 55.36, now).state(now.toEpochMilli()))
        // Three hours on, the watch no longer shows it as now's weather.
        assertEquals(WatchWeather.State.STALE, w.state(fetchedAt * 1000L + WatchWeather.STALE_MS + 1000L))
    }
}
