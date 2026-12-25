package com.noor.app.weather

import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.WatchWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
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

    /**
     * (Night hunt, 25 December 2026) The notes over the hours still walked the UTC's: strong sun from 11 AM to 3 PM was said
     * to last from 10:30 AM to 2:30 PM, dust from 4 PM to come at 4:30, on the page and in the notification.
     */
    @Test fun theNotesKeepToTheForecastsHours() {
        for (id in ZONES) {
            val x = WxFixture(ZoneId.of(id))
            x.set(x.uv, x.today(11), 4, 7f); x.set(x.dust, x.today(16), 3, 100f)
            x.set(x.visibility, x.today(19), 1, 900f)              // (dim in the hour after the dust: not the dust's)
            val r = x.reading(x.today(9, 10))
            val sun = r.insights().filterIsInstance<WeatherReading.Insight.Uv>().single()
            assertEquals("$id, strong sun", x.today(11) to x.today(15), sun.from to sun.until)
            val dust = r.insights().filterIsInstance<WeatherReading.Insight.Dust>().single()
            assertEquals("$id, dust", x.today(16) to x.today(19), dust.from to dust.until)
            assertEquals("$id, dust rises", x.today(16), r.dustRises)
            val told = WeatherAlerts.find(r).single { it.kind == AlertKind.DUST }
            assertEquals("$id, the notification", Triple(x.today(16), x.today(19), 20000f), Triple(told.from, told.until, told.visibility))
            // Under way: from now on, to the same end.
            val later = x.reading(x.today(17, 20)).insights().filterIsInstance<WeatherReading.Insight.Dust>().single()
            assertEquals("$id, dust under way", x.today(17, 20) to x.today(19), later.from to later.until)
        }
    }

    /**
     * (Night hunt, 25 December 2026) Whatever in the weather names an hour names one of the forecast's own, which begin on the
     * place's whole hours: the notes, the alerts and their notification, the hours, the next rain, the watch's hours. A day
     * with rain, thunder, dust, strong sun, gusts and a morning's fog, looked at from ten past nine.
     */
    @Test fun everyHourNamedIsAWholeHourOfThePlace() {
        for (id in ZONES) {
            val x = WxFixture(ZoneId.of(id)); val now = x.today(9, 10)
            x.set(x.uv, x.today(11), 4, 7f); x.set(x.dust, x.today(12), 3, 250f)
            x.set(x.rainChance, x.today(17), 3, 80f); x.set(x.code, x.today(18), 1, 95); x.set(x.gusts, x.today(21), 2, 75f)
            x.set(x.visibility, x.tomorrow(4), 3, 400f); x.set(x.code, x.tomorrow(4), 3, 45)
            val r = x.reading(now); val said = mutableListOf<Pair<String, Instant>>()
            for (i in r.insights()) when (i) {
                is WeatherReading.Insight.Rain -> said += "rain note" to i.from
                is WeatherReading.Insight.Dust -> { said += "dust note" to i.from; said += "dust note's end" to i.until }
                is WeatherReading.Insight.Uv -> { said += "sun note" to i.from; said += "sun note's end" to i.until }
                else -> {}
            }
            for (a in WeatherAlerts.find(r)) { said += "${a.kind} alert" to a.from; said += "${a.kind} alert's end" to a.until }
            r.columns().filter { it.kind == WeatherReading.Column.Kind.HOUR }.forEach { said += "the hours" to it.at }
            said += "next rain" to r.nextRain!!; said += "dust rises" to r.dustRises!!
            val sent = WeatherToWatch.snapshot(x.forecast(now), true, false, "", null, Double.NaN, Double.NaN, now)
            assertEquals("$id, the watch's hours", WatchWeather.HOURS, sent.hours.size)
            sent.hours.forEach { said += "the watch's hours" to Instant.ofEpochSecond(it.at) }
            assertEquals(id, setOf(AlertKind.THUNDER, AlertKind.RAIN, AlertKind.DUST, AlertKind.FOG, AlertKind.WIND), WeatherAlerts.find(r).map { it.kind }.toSet())
            assertEquals("$id: not on the hour", emptyList<String>(), said.filter { it.second.atZone(x.zone).minute != 0 }.map { "${it.first} ${it.second.atZone(x.zone).toLocalTime()}" })
        }
    }

    /** The day's sentence gives the warmest of the hours shown under it, whatever the minute it is looked at. */
    @Test fun theDaysPeakIsTheWarmestHours() {
        for (id in ZONES) for (minute in listOf(0, 10, 30, 50)) {
            val x = WxFixture(ZoneId.of(id)); x.temperature.fill(20f); x.set(x.temperature, x.today(14), 1, 26f)
            val day = x.reading(x.today(9, minute)).line() as WeatherReading.Line.Day
            assertEquals("$id at 9:$minute", 26f, day.peak, 0.01f)
        }
    }

    private companion object { val ZONES = listOf("Asia/Kolkata", "Asia/Tehran", "Asia/Kathmandu", "Pacific/Chatham", "Asia/Dubai") }

    @Test fun wholeHourZonesAreUnchanged() {
        val x = WxFixture()   // Dubai, +4
        val now = x.today(14, 40)
        assertEquals(x.today(14).epochSecond, x.reading(now).hourStart)
    }
}
