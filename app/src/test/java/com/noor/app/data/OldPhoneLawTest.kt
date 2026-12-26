package com.noor.app.data

import android.app.Application
import com.noor.app.ui.location.zoneText
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.geo.ZoneLaw
import com.noor.prayer.text.Langs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * (26 December 2026) Cairo looked at from Dubai, on a phone with the zone data of 2022, before Egypt took summer time back: its times
 * stood an hour out from May to October. What the phone's data has of Cairo is played by Johannesburg here, two hours ahead all year.
 * (The laws themselves, and a Java that knows nothing else: core/prayer's ZoneLawTest.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldPhoneLawTest {
    private val before = java.util.TimeZone.getDefault()
    init {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Dubai"))
        ZoneLaw.device = object : ZoneLaw.Device() {
            override val version = "2022a"
            override fun zone(name: String): ZoneId? = super.zone(if (name == "Africa/Cairo") "Africa/Johannesburg" else name)
        }
    }
    @After fun back() { java.util.TimeZone.setDefault(before); ZoneLaw.device = ZoneLaw.Device() }

    private val point = GeoPoint(30.0444, 31.2357)
    private val s = AppSettings(locationMode = LocationMode.MANUAL, manualPlace = KnownLocation(point, "Africa/Cairo", "Cairo", "EG", null, 0L))
    private val july = Instant.parse("2027-07-01T09:00:00Z")

    @Test fun theTimesAreCairos() {
        val place = PrayerProvider.place(s)!!
        assertEquals("+03:00", place.zone.rules.getOffset(july).id)
        val noon = PrayerProvider.resolve(LocalDate.of(2027, 7, 1), place, PrayerProvider.profile(s, place), s, null).day.instant(Prayer.DHUHR)!!.atZone(place.zone).toLocalTime()
        assertTrue("$noon", noon in LocalTime.of(12, 55)..LocalTime.of(13, 5))
        assertEquals("the phone's own clock is no one else's", "Asia/Dubai", ZoneLaw.of("Asia/Dubai").id)
    }

    /** The name Minhad's own law goes by is no one's but java.time's. */
    @Test fun itsNameStaysInTheApp() {
        val sent = WearSync.configFor(s, july.toEpochMilli())!!
        assertEquals("Africa/Cairo", sent.zoneId)
        assertTrue(sent.encode(), "zone=Africa/Cairo\n" in sent.encode() && "zoneOffset=+03:00\n" in sent.encode())
        val zone = PrayerProvider.place(s)!!.zone; val u = WeatherRepository.urls(30.04, 31.24, zone)
        for (x in listOf(u.forecast, u.hourlyBlend, u.dailyBlend)) assertTrue(x, "timezone=Africa%2FCairo&" in x)
        for (x in listOf(sent.encode(), u.forecast, u.hourlyBlend, u.dailyBlend, u.air, u.sea)) assertFalse(x, "Minhad/" in x || "Minhad%2F" in x)
    }

    /**
     * The phone itself comes to Cairo while Minhad lives, and leaves again: the place is asked for anew, by the phone's clock there and by
     * Cairo's law from anywhere else. No Adhan and no alarm moves by it: an alarm is so many minutes from its prayer, a prayer is the Sun's.
     */
    @Test fun thePhoneComesToCairoAndLeaves() = kotlinx.coroutines.runBlocking {
        val alarm = com.noor.prayer.alerts.PrayerAlarm(1, Prayer.FAJR, 30, false)
        val here = s.copy(alerts = s.alerts.copy(alarms = listOf(alarm)))
        suspend fun look(zone: String): Triple<ZoneId, String, List<Instant?>> {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
            val c = DailyConfig.get(here, null)!!; val day = c.day(LocalDate.of(2027, 7, 1))
            return Triple(PrayerProvider.place(here)!!.zone, c.zone.id, Prayer.entries.map { day.instant(it) } + com.noor.prayer.alerts.AlarmPlanner.next(c, alarm, july)!!.at)
        }
        val away = look("Asia/Dubai"); val there = look("Africa/Cairo"); val again = look("Asia/Dubai")
        assertEquals("+03:00", away.first.rules.getOffset(july).id)
        assertEquals("the phone's own clock, whatever it says", ZoneId.systemDefault().rules.javaClass, there.first.rules.javaClass)
        assertFalse(there.first.id + there.second, "Minhad/" in there.first.id + there.second)
        assertEquals(away, again)
        assertEquals("no ring moves", away.third, there.third)
    }

    /** A forecast kept for Cairo is Cairo's still, and is read by Cairo's clock. */
    @Test fun itsWeatherIsStillItsOwn() {
        val raw = org.json.JSONObject(javaClass.getResource("/weather/forecast_blend.json")!!.readText()).put("timezone", "Africa/Cairo").toString()
        val f = Forecast.parse(raw, null, null, 1796785632L).askedFor(WeatherRepository.round(point.latitude), WeatherRepository.round(point.longitude), "Africa/Cairo")
        assertEquals("+03:00", f.zone.rules.getOffset(july).id)
        assertTrue(f.isFor(point, PrayerProvider.place(s)!!.zone))
        assertFalse(f.isFor(point, ZoneId.of("Asia/Dubai")))
    }

    @Test fun theLocationPageSaysSo() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val (name, offset) = zoneText("Africa/Cairo", Langs.EN, f, july)
        assertEquals("+3", offset); assertEquals("Eastern European Summer Time", name)
        assertEquals("+2", zoneText("Africa/Cairo", Langs.EN, f, Instant.parse("2027-01-15T09:00:00Z")).second)
        assertTrue("the clocks change there every year", ZoneLaw.everyYear(ZoneLaw.of("Africa/Cairo")))
    }
}
