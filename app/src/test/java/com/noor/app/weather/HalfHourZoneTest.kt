package com.noor.app.weather

import com.noor.app.ui.weather.WeatherReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * (Bug hunt, 10 December 2026) In a half-hour time zone (India, +5:30) the forecast's hours are local whole hours. The
 * hour-by-hour columns used to start at the UTC hour, half past the local one, and were labelled half an hour out.
 */
class HalfHourZoneTest {
    @Test fun theHoursAreTheForecastsOwnHours() {
        val x = WxFixture(ZoneId.of("Asia/Kolkata"))
        val now = x.today(14, 40)
        val r = x.reading(now)
        assertEquals(x.today(14).epochSecond, r.hourStart)
        val hours = r.columns().filter { it.kind == WeatherReading.Column.Kind.HOUR }
        assertTrue(hours.isNotEmpty())
        for (c in hours) assertEquals("column at ${c.at.atZone(x.zone)}", 0, c.at.atZone(x.zone).minute)
        assertEquals(x.today(15).epochSecond, hours.first().at.epochSecond)
    }

    @Test fun wholeHourZonesAreUnchanged() {
        val x = WxFixture()   // Dubai, +4
        val now = x.today(14, 40)
        assertEquals(x.today(14).epochSecond, x.reading(now).hourStart)
    }
}
