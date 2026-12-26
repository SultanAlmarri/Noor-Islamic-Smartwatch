package com.noor.app.data

import android.app.Application
import com.noor.app.ui.location.zoneText
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.geo.ZoneLaw
import com.noor.prayer.geo.byNewerLaw
import com.noor.prayer.geo.changesEveryYear
import com.noor.prayer.geo.offsetAt
import com.noor.prayer.text.Langs
import com.noor.shared.DeviceClock
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.zone.ZoneRules

/**
 * (26 December 2026) Cairo looked at from Dubai, on a phone with the zone data of 2022, before Egypt took summer time back: its times
 * stood an hour out from May to October. What the phone's data has of Cairo is played by Johannesburg here, two hours ahead all year.
 * (The laws themselves, and a Java that knows nothing else: core/prayer's ZoneLawTest.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldPhoneLawTest {
    private val before = java.util.TimeZone.getDefault()
    private fun phoneIn(zone: String) = java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
    init {
        phoneIn("Asia/Dubai")
        ZoneLaw.device = object : ZoneLaw.Device({ "2022a" }) {
            override fun rules(zone: ZoneId): ZoneRules = super.rules(if (zone.id == "Africa/Cairo") ZoneId.of("Africa/Johannesburg") else zone)
        }
    }
    @After fun back() { java.util.TimeZone.setDefault(before); ZoneLaw.device = ZoneLaw.Device() }

    private val point = GeoPoint(30.0444, 31.2357)
    private val s = AppSettings(locationMode = LocationMode.MANUAL, manualPlace = KnownLocation(point, "Africa/Cairo", "Cairo", "EG", null, 0L))
    private val july = Instant.parse("2027-07-01T09:00:00Z")
    private val day = LocalDate.of(2027, 7, 1)

    @Test fun theTimesAreCairos() {
        val place = PrayerProvider.place(s)!!
        assertEquals("+03:00", place.zone.offsetAt(july).id)
        val noon = PrayerProvider.resolve(day, place, PrayerProvider.profile(s, place), s, null).day
        assertEquals("the minute on the page is the moment by Cairo's clock", 180, noon.minutes[Prayer.DHUHR]!! - noon.instant(Prayer.DHUHR)!!.let { it.epochSecond.mod(86_400L) / 60 }.toInt())
        assertTrue("${noon.minutes[Prayer.DHUHR]}", noon.minutes[Prayer.DHUHR]!! in 12 * 60 + 55..13 * 60 + 5)
        assertFalse("the phone's own clock is no one else's", ZoneId.systemDefault().byNewerLaw)
    }

    /**
     * The phone itself comes to Cairo while Minhad lives, and leaves again: there the page goes by the phone's clock, as every clock on
     * it does, from anywhere else by Cairo's law, and nothing kept from the one is shown at the other. No Adhan and no alarm moves by it.
     */
    @Test fun thePhoneComesToCairoAndLeaves() = runBlocking {
        val alarm = PrayerAlarm(1, Prayer.FAJR, 30, false)
        val here = s.copy(alerts = s.alerts.copy(alarms = listOf(alarm)))
        val config = WearSync.configFor(here, 0L)!!; val kept = config.day(day) // (Kept by a screen all the while.)
        class Look(val hours: List<Int?>, val again: List<Int?>, val rings: List<Instant?>)
        suspend fun look(zone: String): Look {
            phoneIn(zone)
            val c = DailyConfig.get(here, null)!!; val d = c.day(day)
            return Look(Prayer.entries.map { d.minutes[it] }, Prayer.entries.map { config.day(day).minutes[it] }, Prayer.entries.map { d.instant(it) } + Prayer.entries.map { kept.instant(it) } + AlarmPlanner.next(c, alarm, july)!!.at)
        }
        val away = look("Asia/Dubai"); val there = look("Africa/Cairo"); val gone = look("Asia/Dubai")
        for (x in listOf(away, there, gone)) assertEquals("the same page, by whichever way it comes", x.hours, x.again)
        assertEquals("there by the phone's clock, an hour behind the law", away.hours.map { it!! - 60 }, there.hours)
        assertEquals(away.hours, gone.hours)
        assertEquals("no ring moves", away.rings, there.rings); assertEquals(away.rings, gone.rings)
        phoneIn("Asia/Dubai"); val a = PrayerProvider.place(here); phoneIn("Africa/Cairo")
        assertNotEquals("what is kept by the place is worked out anew", a, PrayerProvider.place(here))
    }

    /** A forecast kept for Cairo is read by Cairo's clock. */
    @Test fun itsWeatherIsReadByItsClock() {
        val raw = org.json.JSONObject(javaClass.getResource("/weather/forecast_blend.json")!!.readText()).put("timezone", "Africa/Cairo").toString()
        val f = Forecast.parse(raw, null, null, 1796785632L).askedFor(WeatherRepository.round(point.latitude), WeatherRepository.round(point.longitude), "Africa/Cairo")
        assertEquals("+03:00", f.zone.offsetAt(july).id)
        assertTrue(f.isFor(point, PrayerProvider.place(s)!!.zone))
    }

    @Test fun theLocationPageSaysSo() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val (name, offset) = zoneText("Africa/Cairo", Langs.EN, f, july)
        assertEquals("+3", offset); assertEquals("Eastern European Summer Time", name)
        assertEquals("+2", zoneText("Africa/Cairo", Langs.EN, f, Instant.parse("2027-01-15T09:00:00Z")).second)
        assertTrue("the clocks change there every year", ZoneId.of("Africa/Cairo").changesEveryYear(july))
    }

    /** The apps name the release of the phone's own data when they start. (Here Robolectric's Android, whose data is a real, older one.) */
    @Test fun theAppsSayHowOldTheDataIs() {
        assertFalse(ZoneLaw.Device().isOlder)
        DeviceClock.install()
        val release = android.icu.util.TimeZone.getTZDataVersion()
        assertTrue(release, Regex("20[0-9][0-9][a-z]").matches(release))
        assertEquals(release, release < ZoneLaw.VERSION, ZoneLaw.device.isOlder)
    }
}
