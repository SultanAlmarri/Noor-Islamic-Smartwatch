package com.noor.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (25 December 2026) The days whose times the owner agreed to change, walked through on the simulated phone ([SimPhone]):
 * by the date line, and the far north's night of the clock change. Each prayer of each day rings once, at the time the
 * screens print for it (PrayerDay.clock), and nothing else rings; so does an alarm half an hour before Fajr.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class SuchDaysRingTest {
    @After fun reset() = SimPhone.reset()

    @Test fun eachRingsOnceAtTheTimeShown() {
        val problems = ArrayList<String>()
        for ((place, day) in listOf(
            SimPhone.config(-18.1416, 178.4415, "Pacific/Fiji", Profiles.MWL.id, "Suva") to LocalDate.of(2027, 9, 20),
            SimPhone.config(-16.4332, 179.3645, "Pacific/Fiji", Profiles.MWL.id, "Labasa") to LocalDate.of(2027, 4, 29),
            SimPhone.config(69.6489, 18.9551, "Europe/Oslo", Profiles.MWL.id, "Tromsø") to LocalDate.of(2027, 3, 28),
            SimPhone.config(64.1835, -51.7216, "America/Nuuk", Profiles.MWL.id, "Nuuk") to LocalDate.of(2026, 3, 28),
            SimPhone.config(50.4501, 30.5234, "Europe/Kiev", Profiles.MWL.id, "Kyiv") to LocalDate.of(2027, 3, 28),
        )) {
            val zone = ZoneId.of(place.zoneId)
            val config = place.copy(alerts = AlertSettings(enabled = true).copy(alarms = listOf(PrayerAlarm(1, Prayer.FAJR, 30, after = false))))
            val start = day.minusDays(3).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(); val end = day.plusDays(3).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            val phone = SimPhone(start)
            phone.app.config = config; phone.arm(); phone.run(end)
            val rang = phone.rang.filter { it.alarmId == 0 }.map { it.prayer!! to LocalDateTime.ofInstant(Instant.ofEpochMilli(it.nowMs), zone) }
            val shown = (-4L..4L).map { day.plusDays(it) }.flatMap { d -> place.day(d).clock.entries.filter { it.key.isPrayer && it.value != null }.map { (p, m) -> p to d.atStartOfDay().plusMinutes(m!!.toLong()) } }
                .filter { (_, t) -> t.isAfter(LocalDateTime.ofInstant(Instant.ofEpochMilli(start), zone)) && !t.isAfter(LocalDateTime.ofInstant(Instant.ofEpochMilli(end), zone)) }.sortedBy { it.second }
            println("RING ${place.placeEn}: ${rang.filter { it.second.toLocalDate() == day || it.second.toLocalDate() == day.minusDays(1) }}")
            if (rang != shown) problems += "${place.placeEn}: rang $rang\n shown $shown"
            if (rang.size !in 29..31) problems += "${place.placeEn}: ${rang.size} in six days"
            val own = phone.rang.filter { it.alarmId == 1 }.map { it.nowMs }
            val fajrs = phone.rang.filter { it.prayer == Prayer.FAJR }.map { it.nowMs - 30 * 60_000L }
            if (own != fajrs) problems += "${place.placeEn}: the alarm before Fajr at $own, not $fajrs"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
