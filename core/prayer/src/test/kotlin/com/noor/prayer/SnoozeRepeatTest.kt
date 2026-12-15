package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * (15 December 2026) An alarm's snooze as Samsung's Clock sets it (reports/snooze-1215/SAMSUNG.md): the Interval, 5, 10,
 * 15 or 30 minutes or Custom 1 to 60; the Repeat, 3 times, 5 times or Forever; 5 minutes and 3 times by default, for a
 * new alarm and for every alarm saved before it (which keeps its own interval).
 */
class SnoozeRepeatTest {
    private val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false)

    @Test fun samsungsDefaultsAndChoices() {
        assertEquals(5, fajr.snoozeMinutes)
        assertEquals(3, fajr.snoozeRepeat)
        assertEquals(listOf(0, 5, 10, 15, 30), PrayerAlarm.SNOOZE_CHOICES)
        assertEquals(listOf(3, 5, PrayerAlarm.SNOOZE_FOREVER), PrayerAlarm.REPEAT_CHOICES)
        assertEquals(60, PrayerAlarm.MAX_SNOOZE)
        // Every preset and every Custom minute from 1 to 60 is kept as set; beyond, brought into range; 0 is off.
        for (m in 1..60) assertEquals(m, fajr.copy(snoozeMinutes = m).normalized().snoozeMinutes)
        assertEquals(60, fajr.copy(snoozeMinutes = 90).normalized().snoozeMinutes)
        assertEquals(0, fajr.copy(snoozeMinutes = 0).normalized().snoozeMinutes)
        // A repeat that is not one of Samsung's is its default.
        for (r in PrayerAlarm.REPEAT_CHOICES) assertEquals(r, fajr.copy(snoozeRepeat = r).normalized().snoozeRepeat)
        assertEquals(3, fajr.copy(snoozeRepeat = 4).normalized().snoozeRepeat)
        assertEquals(3, fajr.copy(snoozeRepeat = -1).normalized().snoozeRepeat)
    }

    /** With 3: the alarm's own ring and the next three rings, but the last of those has no Snooze. */
    @Test fun theCountAndTheLastRing() {
        assertTrue(PrayerAlarm.LAST_RING_HAS_NO_SNOOZE)
        val three = fajr.copy(snoozeRepeat = 3)
        assertEquals(listOf(true, true, true, false, false), (0..4).map { three.canSnooze(it) })
        assertEquals(listOf(true, true, true, false), (0..3).map { three.snoozesByItself(it) })
        val five = fajr.copy(snoozeRepeat = 5)
        assertEquals(listOf(true, true, true, true, true, false), (0..5).map { five.canSnooze(it) })
        val forever = fajr.copy(snoozeRepeat = PrayerAlarm.SNOOZE_FOREVER)
        assertTrue((0..500).all { forever.canSnooze(it) && forever.snoozesByItself(it) })
        // Snooze off: never, whatever the repeat.
        val off = fajr.copy(snoozeMinutes = 0, snoozeRepeat = PrayerAlarm.SNOOZE_FOREVER)
        assertFalse(off.canSnooze(0)); assertFalse(off.snoozesByItself(0))
    }

    /** Saved before 15 December 2026: read with Samsung's 3 repeats, the interval and the switch as they were. */
    @Test fun alarmsSavedBeforeAreMigratedToSamsungsDefault() {
        // 0.34 (no date skipped), 0.35 (a date skipped), 0.18 (no volume), with the old default of 10 minutes and off.
        val old = listOf("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,Wake,0,100", "2,1,ASR,A,5,31,PHONE_ALARM,,0,15,,0,80,2027-03-01",
            "3,0,ISHA,A,30,127,RINGTONE,,1,0,,0", "4,1,DHUHR,B,10,127,PHONE_ALARM,,1,10,")
        val read = old.map { PrayerAlarm.decode(it)!! }
        assertEquals(listOf(10, 15, 0, 10), read.map { it.snoozeMinutes })
        assertEquals(listOf(3, 3, 3, 3), read.map { it.snoozeRepeat })
        assertEquals(LocalDate.of(2027, 3, 1), read[1].skipDate)
        // Written again with the default repeat, exactly as before: an older reader (the watch) reads what it always did.
        assertEquals(old.take(2), read.take(2).map { it.encode() })
        // The whole settings line too.
        val s = AlertSettings.decode("v=1;on=1;alarms=" + old.joinToString("|"))
        assertEquals(listOf(3, 3, 3, 3), s.alarms.map { it.snoozeRepeat })
        assertEquals(s, AlertSettings.decode(s.encode()))
    }

    @Test fun aRepeatOtherThanTheDefaultRoundTrips() {
        for (skip in listOf(null, LocalDate.of(2027, 3, 2))) for (r in listOf(5, PrayerAlarm.SNOOZE_FOREVER)) for (m in listOf(1, 7, 30, 60)) {
            val a = fajr.copy(snoozeMinutes = m, snoozeRepeat = r, skipDate = skip, label = "Wake, up").normalized()
            assertEquals(a, PrayerAlarm.decode(a.encode()), a.encode())
            assertEquals(listOf(a), AlertSettings.decode(AlertSettings(alarms = listOf(a)).encode()).alarms)
        }
        // An empty date field (a repeat with no skip) is no skip.
        assertEquals(null, PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,5,,0,100,,5")!!.skipDate)
        assertEquals(5, PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,5,,0,100,,5")!!.snoozeRepeat)
    }

    /** The upcoming-alarm notice: one constant, 30 minutes before each ring (Galaxy users' reports; see SAMSUNG.md). */
    @Test fun theUpcomingNoticeTiming() {
        assertEquals(Duration.ofMinutes(30), AlarmPlanner.HEADS_UP)
        val ring = PlannedAlarm(fajr, LocalDate.of(2027, 3, 1), Instant.parse("2027-03-01T01:30:00Z"), Instant.parse("2027-03-01T01:00:00Z"))
        assertEquals(AlarmPlanner.HeadsUp.At(Instant.parse("2027-03-01T00:30:00Z")), AlarmPlanner.headsUp(ring, Instant.parse("2027-02-28T20:00:00Z")))
        assertEquals(AlarmPlanner.HeadsUp.Now, AlarmPlanner.headsUp(ring, Instant.parse("2027-03-01T00:45:00Z")))
        assertEquals(AlarmPlanner.HeadsUp.None, AlarmPlanner.headsUp(ring, Instant.parse("2027-03-01T00:59:30Z")))
    }
}
