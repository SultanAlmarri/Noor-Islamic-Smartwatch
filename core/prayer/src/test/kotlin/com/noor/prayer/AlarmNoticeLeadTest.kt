package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** (15 December 2026) The "Upcoming alarm" notice's lead time, the user's choice: its planning, encoding and migration. */
class AlarmNoticeLeadTest {
    private val ring = Instant.parse("2027-03-01T01:00:00Z")
    private val planned = PlannedAlarm(PrayerAlarm(1, Prayer.FAJR, 30, false), LocalDate.of(2027, 3, 1), ring.plusSeconds(1800), ring)

    @Test fun choicesAndDefault() {
        assertEquals(listOf(5, 10, 15, 30), AlertSettings.ALARM_NOTICE_CHOICES)
        assertEquals(30, AlertSettings().alarmNoticeMinutes)
        assertEquals(Duration.ofMinutes(30), AlarmPlanner.HEADS_UP)
        assertEquals(Duration.ofMinutes(30), AlarmPlanner.leadOf(null))
    }

    @Test fun eachLeadPlansItsTime() {
        for (m in AlertSettings.ALARM_NOTICE_CHOICES) {
            val lead = AlarmPlanner.leadOf(AlertSettings(alarmNoticeMinutes = m))
            assertEquals(Duration.ofMinutes(m.toLong()), lead)
            val early = ring.minus(Duration.ofHours(2))
            assertEquals(AlarmPlanner.HeadsUp.At(ring.minus(lead)), AlarmPlanner.headsUp(planned, early, lead))
            assertEquals(AlarmPlanner.HeadsUp.Now, AlarmPlanner.headsUp(planned, ring.minus(lead), lead))
            assertEquals(AlarmPlanner.HeadsUp.None, AlarmPlanner.headsUp(planned, ring.minusSeconds(60), lead))
        }
    }

    @Test fun encodedOnlyWhenChangedAndReadBack() {
        val base = AlertSettings(enabled = true)
        assertFalse(base.encode().contains("anotice"))
        for (m in AlertSettings.ALARM_NOTICE_CHOICES) assertEquals(m, AlertSettings.decode(base.copy(alarmNoticeMinutes = m).encode()).alarmNoticeMinutes)
        // Written before (no field), or damaged: 30.
        assertEquals(30, AlertSettings.decode("v=1;on=1;dev=PHONE").alarmNoticeMinutes)
        assertEquals(30, AlertSettings.decode("v=1;on=1;anotice=7").alarmNoticeMinutes)
        assertEquals(30, AlertSettings.decode("v=1;on=1;anotice=x").alarmNoticeMinutes)
        assertEquals(30, AlarmPlanner.leadOf(AlertSettings(alarmNoticeMinutes = 7)).toMinutes())
    }
}
