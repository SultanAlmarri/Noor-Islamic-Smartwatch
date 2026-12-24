package com.noor.app

import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.weather.Forecast
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * (Night hunt, 25 December 2026) Where a summer's Isha comes after midnight (A Coruña in July: about a quarter past
 * twelve), the Weather widget looked only at today's and tomorrow's prayers, and from midnight until that Isha it named
 * Fajr as the next prayer. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherWidgetLateIshaTest {
    @After fun restore() { WeatherWidgets.source = null }

    @Test fun afterMidnightTheNextPrayerIsStillTheIshaToCome() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val zone = ZoneId.of("Europe/Madrid")
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL)
        repo.setManualPlace(KnownLocation(GeoPoint(43.3623, -8.4115, 20.0), "Europe/Madrid", "A Coruña", "ES", null, 0L))
        val thursday = LocalDate.of(2027, 7, 15)
        val isha = WearSync.configFor(repo.current(), thursday.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), app.container.timetables)!!
            .day(thursday).instant(Prayer.ISHA)!!
        val before = isha.minusSeconds(300)
        assertEquals("already the next day: $before", thursday.plusDays(1), before.atZone(zone).toLocalDate())
        // The render test's real forecast (Dubai, 9 December 2026), moved to this place and day.
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val real = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        val shift = (before.epochSecond - 1796785632L) / 86400 * 86400
        for (i in real.hourly.time.indices) real.hourly.time[i] += shift
        val fc = Forecast(43.3623, -8.4115, zone, before.epochSecond - 1800, real.hourly, real.daily, null, null)
        WeatherWidgets.source = { fc }
        repo.setRealWeather(true)
        suspend fun next(at: java.time.Instant) = WeatherWidgets.glance(Widgets.ctxFor(Widgets.frame(app, at), WidgetKind.WEATHER, WidgetKind.WEATHER.defaults, 176, 176)).let { g ->
            assertEquals(WeatherWidgets.State.ON, g.state); g.next?.prayer
        }
        assertEquals("an hour before, the evening before midnight", Prayer.ISHA, next(isha.minusSeconds(3600)))
        assertEquals("five minutes before, after midnight", Prayer.ISHA, next(before))
        assertEquals("a minute after", Prayer.FAJR, next(isha.plusSeconds(60)))
    }
}
