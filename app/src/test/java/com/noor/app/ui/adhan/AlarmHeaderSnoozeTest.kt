package com.noor.app.ui.adhan

import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (15 December 2026) The top of the alarms' list counts a snooze to come: on the emulator it said "Alarm in 12 h 48 min ·
 * Tomorrow at 5:17 AM" while another alarm was snoozed to ring again a minute later.
 */
class AlarmHeaderSnoozeTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val day = LocalDate.of(2026, 12, 15)
    private fun at(d: Long, h: Int, m: Int) = day.plusDays(d).atTime(h, m).atZone(zone).toInstant()
    private val wake = PrayerAlarm(1, Prayer.FAJR, 17, false, label = "Wake")
    private val test = PrayerAlarm(3, Prayer.MAGHRIB, 67, false, label = "Snooze test")
    private val next = mapOf(
        1 to PlannedAlarm(wake, day.plusDays(1), at(1, 5, 34), at(1, 5, 17)),
        3 to PlannedAlarm(test, day.plusDays(1), at(1, 17, 35), at(1, 16, 28)),
    )
    private val now = at(0, 16, 29)

    @Test fun withoutASnoozeTheSoonestAlarm() {
        assertEquals(at(1, 5, 17), nextHeard(listOf(wake, test), next, emptyMap(), now, zone)!!.at)
    }

    @Test fun aSnoozeSoonerIsTheRingHeardNext() {
        val n = nextHeard(listOf(wake, test), next, mapOf(3 to at(0, 16, 30).toEpochMilli()), now, zone)!!
        assertEquals(at(0, 16, 30), n.at)
        assertEquals("Snooze test", n.alarm.label)
    }

    @Test fun aSnoozeLaterThanAnAlarmDoesNotHideIt() {
        val n = nextHeard(listOf(wake, test), next, mapOf(3 to at(1, 6, 0).toEpochMilli()), now, zone)!!
        assertEquals(at(1, 5, 17), n.at)
    }

    @Test fun aSnoozeCountsEvenWithItsAlarmTurnedOffOrWithoutANextRing() {
        val off = test.copy(enabled = false)
        val n = nextHeard(listOf(off), emptyMap(), mapOf(3 to at(0, 16, 35).toEpochMilli()), now, zone)!!
        assertEquals(at(0, 16, 35), n.at)
        assertEquals(day, n.date)
    }

    @Test fun aPastSnoozeOrOneOfADeletedAlarmDoesNotCount() {
        assertNull(nextHeard(listOf(test.copy(enabled = false)), emptyMap(), mapOf(3 to at(0, 16, 0).toEpochMilli()), now, zone))
        assertEquals(at(1, 5, 17), nextHeard(listOf(wake), mapOf(1 to next[1]!!), mapOf(3 to at(0, 16, 30).toEpochMilli()), now, zone)!!.at)
    }
}
