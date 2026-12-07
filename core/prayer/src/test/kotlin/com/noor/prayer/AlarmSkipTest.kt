package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.35: "Off for today" on the user's alarms (the owner: "turn off an alarm just for today, and I want it to
 * automatically turn on for tomorrow, just like in the Samsung Alarms app"). One ring, named by its prayer date, does not
 * ring; every other ring does, and nothing has to be turned back on.
 */
class AlarmSkipTest {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )
    private val london = dubai.copy(point = GeoPoint(51.5074, -0.1278, 11.0), zoneId = "Europe/London", placeEn = "London", profileId = Profiles.MWL.id)
    private fun at(c: WatchConfig, y: Int, mo: Int, d: Int, h: Int, mi: Int): Instant = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, c.zone).toInstant()
    private fun saved(a: PrayerAlarm) = AlertSettings().withAlarm(a).alarms[0]

    /** Every ring from [from] to [until], one after another, as the scheduler arms them (each strictly after the last). */
    private fun rings(c: WatchConfig, a: PrayerAlarm, from: Instant, until: Instant): List<PlannedAlarm> {
        val out = ArrayList<PlannedAlarm>()
        var t = from
        while (true) {
            val p = AlarmPlanner.next(c, a, t) ?: break
            if (p.at.isAfter(until)) break
            out += p
            t = p.at
        }
        return out
    }

    @Test fun theSkipIsKeptInTheAlarmAndOldEntriesReadAsBefore() {
        val a = saved(PrayerAlarm(0, Prayer.FAJR, 25, after = false, label = "Wake, up; 100%|ok", volumePercent = 70))
        val skipped = a.copy(skipDate = LocalDate.of(2026, 12, 9))
        assertEquals(skipped, PrayerAlarm.decode(skipped.encode()))
        assertEquals(LocalDate.of(2026, 12, 9), AlertSettings.decode(AlertSettings().withAlarm(skipped).encode()).alarms.single().skipDate)
        // Nothing skipped: the entry is exactly 0.34's (13 fields), so a watch or an older phone reads it as before.
        assertEquals(13, a.encode().split(',').size)
        assertEquals(14, skipped.encode().split(',').size)
        // A reader that stops before the new field (0.34's) sees the same alarm, without the skip.
        assertEquals(a, PrayerAlarm.decode(skipped.encode().split(',').take(13).joinToString(",")))
        // Entries written by 0.27 (13 fields) and 0.17 (11): no skip.
        assertNull(PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,Wake,0,100")!!.skipDate)
        assertNull(PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,")!!.skipDate)
        // A date that cannot be read is no skip: the alarm rings.
        assertNull(PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,Wake,0,100,2026-13-40")!!.skipDate)
    }

    @Test fun skippingTheNextRingLeavesEveryOtherAndComesBackByItself() {
        val a = saved(PrayerAlarm(0, Prayer.FAJR, 25, after = false))
        val now = at(dubai, 2026, 12, 7, 22, 0)
        val target = AlarmPlanner.skipTarget(dubai, a, now)!!
        assertEquals(LocalDate.of(2026, 12, 8), target.date)
        val s = a.copy(skipDate = target.date)
        val next = AlarmPlanner.next(dubai, s, now)!!
        assertEquals(target.date.plusDays(1), next.date, "the day after the skipped one")
        // The target does not move once skipped (a second Skip names the same ring, not the one after it).
        assertEquals(target, AlarmPlanner.skipTarget(dubai, s, now))
        // The plan, the list and Android's next alarm follow.
        val settings = AlertSettings().withAlarm(s)
        assertEquals(next, AlarmPlanner.plan(dubai, settings, now).single())
        assertEquals(next, AlarmPlanner.nextOfEach(dubai, settings.alarms, now)[s.id])
        // The skipped ring, if it is delivered all the same (armed before the skip), does not ring; the next does.
        assertNull(AlarmPlanner.onFire(dubai, settings, s.id, target.date, target.at))
        assertNotNull(AlarmPlanner.onFire(dubai, settings, s.id, next.date, next.at))
        // A week of rings: every day but the skipped one, each once.
        val week = rings(dubai, s, now, now.plus(Duration.ofDays(7)))
        assertEquals((2..7).map { LocalDate.of(2026, 12, 7).plusDays(it.toLong()) }, week.map { it.date })
    }

    @Test fun afterIshaPastMidnightSkipsThePrayersDateNotThePhones() {
        // London in July: "3 h after Isha" rings after midnight, on the calendar day after its prayer date.
        val a = saved(PrayerAlarm(0, Prayer.ISHA, 180, after = true))
        val day = LocalDate.of(2026, 7, 10)
        val ring = london.day(day).instant(Prayer.ISHA)!!.plus(Duration.ofMinutes(180))
        assertTrue(ring.atZone(london.zone).toLocalDate().isAfter(day), "rings after midnight")
        // Seen in the evening of the 10th, before Isha: the ring to skip is the one of Isha of the 10th (after midnight).
        val evening = at(london, 2026, 7, 10, 20, 0)
        val target = AlarmPlanner.skipTarget(london, a, evening)!!
        assertEquals(day, target.date)
        assertEquals(ring, target.at)
        // Seen after midnight, before it rings: still the same ring (the phone's date is already the 11th).
        assertEquals(target, AlarmPlanner.skipTarget(london, a, ring.minus(Duration.ofMinutes(20))))
        val s = a.copy(skipDate = day)
        val next = AlarmPlanner.next(london, s, ring.minus(Duration.ofMinutes(20)))!!
        assertEquals(day.plusDays(1), next.date)
        assertTrue(next.at.isAfter(ring.plus(Duration.ofHours(20))))
        assertNull(AlarmPlanner.onFire(london, AlertSettings().withAlarm(s), s.id, day, ring))
        // The next night rings: exactly one ring is missing.
        assertEquals(listOf(day.plusDays(1), day.plusDays(2)), rings(london, s, evening, evening.plus(Duration.ofDays(3))).map { it.date })
    }

    @Test fun twentyFourHoursBeforeOrAfterSkipOneRing() {
        val before = saved(PrayerAlarm(0, Prayer.FAJR, PrayerAlarm.MAX_MINUTES, after = false))
        val after = saved(PrayerAlarm(0, Prayer.ISHA, PrayerAlarm.MAX_MINUTES, after = true))
        val now = at(dubai, 2026, 12, 7, 12, 0)
        for (a in listOf(before, after)) {
            val target = AlarmPlanner.skipTarget(dubai, a, now)!!
            // A whole day away from its prayer: the prayer date is not the day it rings.
            assertEquals(1L, Math.abs(Duration.between(target.at.atZone(dubai.zone).toLocalDate().atStartOfDay(), target.date.atStartOfDay()).toDays()))
            val s = a.copy(skipDate = target.date)
            val all = rings(dubai, a, now, now.plus(Duration.ofDays(6)))
            val some = rings(dubai, s, now, now.plus(Duration.ofDays(6)))
            assertEquals(all.filterNot { it.date == target.date }.map { it.date to it.at }, some.map { it.date to it.at }, "${a.prayer}: every ring but the skipped one")
            assertEquals(all.size - 1, some.size)
            assertNull(AlarmPlanner.onFire(dubai, AlertSettings().withAlarm(s), s.id, target.date, target.at))
        }
    }

    @Test fun aDaylightSavingWeekSkipsExactlyOneRing() {
        // London, the week the clocks go forward (Sunday 29 March 2026, 01:00 becomes 02:00): Fajr moves by an hour of
        // the clock, the ring keeps its distance from it, and the skip is of one prayer date whatever the clock does.
        val a = saved(PrayerAlarm(0, Prayer.FAJR, 25, after = false))
        val from = at(london, 2026, 3, 26, 12, 0)
        val dst = LocalDate.of(2026, 3, 29)
        assertFalse(london.zone.rules.isDaylightSavings(at(london, 2026, 3, 28, 12, 0)))
        assertTrue(london.zone.rules.isDaylightSavings(at(london, 2026, 3, 30, 12, 0)))
        for (skip in listOf(dst, dst.minusDays(1), dst.plusDays(1))) {
            val s = a.copy(skipDate = skip)
            val got = rings(london, s, from, from.plus(Duration.ofDays(7)))
            val all = rings(london, a, from, from.plus(Duration.ofDays(7)))
            assertEquals(all.map { it.date } - skip, got.map { it.date }, "skipping $skip")
            for (p in got) assertEquals(london.day(p.date).instant(Prayer.FAJR)!!.minus(Duration.ofMinutes(25)), p.at)
        }
    }

    @Test fun anAlarmOnSomeWeekdaysSkipsExactlyOneRing() {
        // Monday to Friday; seen on a Friday evening, the next ring is Monday's.
        val a = saved(PrayerAlarm(0, Prayer.FAJR, 30, after = false, days = 0b0011111))
        val friday = at(dubai, 2026, 12, 11, 20, 0)
        assertEquals(DayOfWeek.FRIDAY, friday.atZone(dubai.zone).dayOfWeek)
        val target = AlarmPlanner.skipTarget(dubai, a, friday)!!
        assertEquals(DayOfWeek.MONDAY, target.date.dayOfWeek)
        val s = a.copy(skipDate = target.date)
        assertEquals(DayOfWeek.TUESDAY, AlarmPlanner.next(dubai, s, friday)!!.date.dayOfWeek)
        val two = rings(dubai, s, friday, friday.plus(Duration.ofDays(14)))
        val all = rings(dubai, a, friday, friday.plus(Duration.ofDays(14)))
        assertEquals(9, two.size)
        assertEquals(all.drop(1).map { it.date to it.at }, two.map { it.date to it.at })
        assertTrue(two.all { it.date.dayOfWeek !in listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) })
    }

    @Test fun skipsAreSetUndoneAndClearedWhenStale() {
        val today = LocalDate.of(2026, 12, 7)
        var s = AlertSettings().withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, after = false)).withAlarm(PrayerAlarm(0, Prayer.ASR, 10, after = true))
        s = s.withSkip(1, today.plusDays(1), today)
        assertEquals(today.plusDays(1), s.alarms[0].skipDate)
        assertNull(s.alarms[1].skipDate)
        assertNull(s.withSkip(1, null, today).alarms[0].skipDate, "Undo")
        // Another alarm's skip long gone by is cleared when one is set; a recent one (a ring a day away) is kept.
        val old = s.copy(alarms = listOf(s.alarms[0], s.alarms[1].copy(skipDate = today.minusDays(5))))
        assertNull(old.withSkip(1, today, today).alarms[1].skipDate)
        val recent = s.copy(alarms = listOf(s.alarms[0], s.alarms[1].copy(skipDate = today.minusDays(1))))
        assertEquals(today.minusDays(1), recent.withSkip(1, today, today).alarms[1].skipDate)
        assertNull(PrayerAlarm(1, Prayer.FAJR, 5, false, skipDate = today.minusDays(3)).withoutStaleSkip(today).skipDate)
        assertEquals(today.minusDays(2), PrayerAlarm(1, Prayer.FAJR, 5, false, skipDate = today.minusDays(2)).withoutStaleSkip(today).skipDate)
        // A skip of a day gone by changes nothing: the next ring is the same as with none.
        val a = saved(PrayerAlarm(0, Prayer.FAJR, 25, after = false))
        val now = at(dubai, 2026, 12, 7, 22, 0)
        assertEquals(AlarmPlanner.next(dubai, a, now)!!.at, AlarmPlanner.next(dubai, a.copy(skipDate = today.minusDays(1)), now)!!.at)
    }
}
