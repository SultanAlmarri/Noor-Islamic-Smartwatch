package com.noor.prayer

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import java.time.LocalDate

/**
 * (0.36 glance) The weather snapshot the phone sends the watch ([WatchWeather]): it survives the trip, an older or newer
 * form is read without harm, and the watch's states (off, none, stale after three hours, fresh) are told apart.
 */
class WatchWeatherTest {
    private val t0 = 1796785200L // 9 December 2026 07:00 in Dubai (03:00 UTC)
    private val hours = (0 until WatchWeather.HOURS).map { i ->
        WatchWeather.Hour(t0 + i * 3600L, 20f + i * 0.5f, rainChance = if (i == 5) 40 else 0, code = if (i == 5) 61 else 1,
            sky = if (i == 5) WatchWeather.Sky.RAIN else WatchWeather.Sky.PARTLY, night = i >= 11)
    }
    private val snap = WatchWeather(
        on = true, fetchedAt = t0 + 432, sentAt = (t0 + 500) * 1000L, fahrenheit = false,
        placeEn = "Dubai", placeAr = "دبي", lat = 25.26, lon = 55.31,
        now = hours[0].copy(at = t0 + 500), feelsLike = 21.4f, day = LocalDate.of(2026, 12, 9), high = 26.3f, low = 18.9f, hours = hours,
    )

    @Test fun itSurvivesTheTrip() {
        val back = WatchWeather.decode(snap.encode())!!
        assertEquals(snap.copy(lat = 25.3, lon = 55.3), back)
        // Off: nothing else is sent, and it reads as off.
        val off = WatchWeather.decode(WatchWeather(false, sentAt = 5L).encode())!!
        assertEquals(WatchWeather(false, sentAt = 5L), off)
        assertEquals(WatchWeather.State.OFF, off.state(0L))
    }

    @Test fun otherFormsAreReadWithoutHarm() {
        // Unknown keys, an unknown kind of sky (a newer phone's), a value that cannot be read: kept to what is known.
        val text = snap.encode() + "future=1\n" + "h=${t0},21.0,10,3,AURORA,0;bad;${t0 + 3600},x,20,0,CLEAR,1\n"
        val w = WatchWeather.decode(text)!!
        assertEquals(2, w.hours.size)
        assertNull(w.hours[0].sky); assertEquals(WatchWeather.Sky.CLOUDY, w.hours[0].kind) // from code 3
        assertTrue(w.hours[1].temperature.isNaN()); assertTrue(w.hours[1].night)
        assertNull(WatchWeather.decode("")); assertNull(WatchWeather.decode("v=1\n")); assertNull(WatchWeather.decode(null))
    }

    @Test fun theStates() {
        val fresh = (t0 + 600) * 1000L
        assertEquals(WatchWeather.State.FRESH, snap.state(fresh))
        assertEquals(WatchWeather.State.FRESH, snap.state((t0 + 432) * 1000L + WatchWeather.STALE_MS))
        assertEquals(WatchWeather.State.STALE, snap.state((t0 + 432) * 1000L + WatchWeather.STALE_MS + 1))
        assertEquals(WatchWeather.State.NONE, snap.copy(fetchedAt = 0L).state(fresh))
        assertEquals(WatchWeather.State.NONE, snap.copy(hours = emptyList()).state(fresh))
        // Hours that no longer reach now: stale whatever the age says.
        assertEquals(WatchWeather.State.STALE, snap.copy(hours = hours.take(1)).state((t0 + 2 * 3600 + 1) * 1000L))
        assertEquals((t0 + 432) * 1000L + WatchWeather.STALE_MS + 1L, snap.staleAtMs)
        // The first moment it is stale, not a millisecond before.
        assertEquals(WatchWeather.State.STALE, snap.state(snap.staleAtMs))
        assertEquals(WatchWeather.State.FRESH, snap.state(snap.staleAtMs - 1L))
    }

    /** (26 December 2026) The phone's clock was five hours ahead and is right again: the hour of noon is not this morning's weather. */
    @Test fun fetchedAheadOfNowItIsNotTheWeatherNow() {
        assertEquals(WatchWeather.State.STALE, snap.state((t0 + 432 - 5 * 3600) * 1000L))
        // The watch's clock a few minutes behind the phone's: fresh all the same.
        assertEquals(WatchWeather.State.FRESH, snap.state((t0 + 432 - 10 * 60) * 1000L))
    }

    @Test fun theTemperatureBetweenTheHours() {
        assertEquals(20f, snap.temperatureAt(t0 - 100), 1e-4f)
        assertEquals(20.25f, snap.temperatureAt(t0 + 1800), 1e-3f)
        assertEquals(hours.last().temperature, snap.temperatureAt(t0 + 99 * 3600), 1e-4f)
        assertEquals(WatchWeather.Sky.RAIN, snap.hourAt(t0 + 5 * 3600 + 10)!!.kind)
        assertNotNull(snap.highLow(LocalDate.of(2026, 12, 9)))
        assertNull(snap.highLow(LocalDate.of(2026, 12, 10)))
        assertEquals(31, WatchWeather.degrees(31.4f, false)); assertEquals(89, WatchWeather.degrees(31.4f, true))
        assertEquals(-1, WatchWeather.degrees(-0.6f, false))
        assertTrue(WatchWeather.near(25.2, 55.3, 25.3, 55.4)); assertTrue(!WatchWeather.near(25.2, 55.3, 24.4, 54.4))
    }

    @Test fun theReportSaysTheWatchShowsTheWeather() {
        val r = WatchReport(43, "0.36.0", 34, false, 0, null, false, null, 1, weatherLevel = WatchWeather.LEVEL)
        assertEquals(WatchWeather.LEVEL, WatchReport.decode(r.encode())!!.weatherLevel)
        assertNull(WatchReport.decode(r.copy(weatherLevel = null).encode())!!.weatherLevel)
    }
}
