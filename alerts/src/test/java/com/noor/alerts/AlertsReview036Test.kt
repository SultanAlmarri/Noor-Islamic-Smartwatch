package com.noor.alerts

import android.app.NotificationManager
import android.content.Intent
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * (0.36 alerts review) Its findings on a simulated phone ([SimPhone]: the real scheduler, receiver and dispatcher):
 * 1. one of the user's alarms (or its snooze) more than ten minutes late says "Missed alarm", with the history, rather
 *    than vanishing; also after a restart;
 * 2. without exact alarms, a wake-up re-arms everything before the next alert, and calls nothing twice;
 * 4. a prayer's late note stays an hour and a half, not a minute;
 * 6. a reminder due and not yet delivered keeps its time when the alarms are re-armed;
 * 7. a snooze delivered when its times cannot be read still takes its "Snoozed until" note away.
 * Days in March 2027 in Dubai, the times from a table (05:30, 06:40, 12:10, 15:30, 18:20, 19:40).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlertsReview036Test {
    @After fun reset() = SimPhone.reset()

    private val day0: LocalDate = LocalDate.of(2027, 3, 1)   // a Monday
    private val dates = (-5L..20L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private val on = AlertSettings(enabled = true)
    private val off = AlertSettings(enabled = false)
    private fun dubai(alerts: AlertSettings): WatchConfig = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = alerts)
    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")
    private val minute = 60_000L
    private fun missedNotes(phone: SimPhone, id: Int) = phone.notes.filter { it.id == AlertNotifications.alarmId(id) && it.title.startsWith("Missed alarm") }
    private fun missedHistory(phone: SimPhone) = AlertLog.all(phone.app).filter { it.outcome == AlertOutcome.ALARM_MISSED }

    @Test fun anAlarmTooLateToRingSaysItWasMissed() {
        val wake = PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up")      // 05:00
        val asr = PrayerAlarm(2, Prayer.ASR, 15, after = true)                            // 15:45
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = dubai(off.copy(alarms = listOf(wake, asr)))
        phone.arm()
        // Delivered twenty minutes late (the phone asleep): it does not ring, it says so, quietly, and the history has it.
        phone.run(at(0, 5, 30), lateMs = 20 * minute)
        assertTrue(phone.rang.none { it.alarmId == 1 })
        val note = missedNotes(phone, 1).single()
        assertEquals("Missed alarm: Wake up, 5:00 AM", note.title)
        assertEquals(AlertNotifications.CHANNEL_SILENT, note.channel)
        assertTrue(note.text, note.text.contains("could not ring on time"))
        val h = missedHistory(phone).single()
        assertEquals("Wake up", h.alarm); assertEquals(Prayer.FAJR, h.prayer); assertEquals(20 * minute, h.delayMs)
        assertEquals("its next is armed as usual", at(1, 5, 0), phone.armedForAlarm(1))
        // Ten minutes late: it rings, as before; and nothing says it was missed.
        phone.run(at(0, 15, 56), lateMs = 10 * minute)
        assertEquals(1, phone.rang.count { it.alarmId == 2 })
        assertTrue(missedNotes(phone, 2).isEmpty())

        // The phone off from 04:55 to 07:00 (a restart two hours after the alarm): said too, in Arabic with its digits,
        // the alarm's name being what it is ("30 minutes before Fajr" when it has no label).
        phone.app.config = dubai(off.copy(alarms = listOf(wake.copy(label = ""), asr))).copy(language = "ar", arabicDigits = true)
        phone.arm()
        phone.run(at(1, 4, 55))
        phone.nowMs = at(1, 7, 0); phone.restart(); phone.run(phone.nowMs)
        val ar = phone.notes.last { it.id == AlertNotifications.alarmId(1) }
        assertTrue(ar.title, ar.title.startsWith("منبه فائت: ") && ar.title.contains("٥:٠٠") && ar.title.contains("الفجر"))
        assertEquals(2, missedHistory(phone).size)
        assertEquals(at(2, 5, 0), phone.armedForAlarm(1))
        // More than three hours: nothing at all, as a prayer's.
        phone.run(at(2, 4, 55))
        phone.nowMs = at(2, 8, 5); phone.restart(); phone.run(phone.nowMs)
        assertEquals(2, missedHistory(phone).size)
        assertTrue(phone.rang.none { it.alarmId == 1 })
    }

    @Test fun aSnoozeTooLateSaysItWasMissedAndItsNoteAlwaysGoes() {
        val wake = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 10)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = dubai(off.copy(alarms = listOf(wake)))
        phone.arm()
        phone.run(at(0, 5, 0))
        val ringing = phone.rang.single { it.alarmId == 1 }.request
        phone.nowMs = at(0, 5, 1)
        AlertScheduler.snooze(phone.app, ringing)       // until 05:11
        phone.settle()
        // The phone off until 05:40: the snooze, armed again at the restart, comes 29 minutes late: said, not rung.
        phone.nowMs = at(0, 5, 40); phone.restart(); phone.run(phone.nowMs)
        assertEquals(1, phone.rang.count { it.alarmId == 1 })
        // (Its time is the snooze's: when it was to ring again.)
        assertEquals("Missed alarm: 30 minutes before Fajr, 5:11 AM", missedNotes(phone, 1).single().title)
        assertEquals(29 * minute, missedHistory(phone).single().delayMs)

        // (Finding 7) A snooze delivered when its times cannot be read: its "Snoozed until …" note goes all the same.
        phone.run(at(1, 5, 0))
        phone.nowMs = at(1, 5, 1)
        AlertScheduler.snooze(phone.app, phone.rang.last { it.alarmId == 1 }.request)
        phone.settle()
        val snooze = Intent(phone.intentOf(phone.armed.single { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) }))
        val nm = phone.app.getSystemService(NotificationManager::class.java)
        AlertNotifications.postSnoozed(phone.app, 1, "30 minutes before Fajr", "Snoozed until 5:11 AM", Instant.ofEpochMilli(at(1, 5, 11)), "Dismiss")
        assertNotNull(nm.activeNotifications.firstOrNull { it.id == AlertNotifications.snoozedId(1) })
        phone.app.config = null
        phone.nowMs = at(1, 5, 11)
        phone.deliver(snooze)
        assertTrue("${phone.notes}", phone.notes.none { it.nowMs == at(1, 5, 11) && it.id == AlertNotifications.snoozedId(1) })
    }

    @Test fun withoutExactAlarmsAWakeUpReArmsBeforeEachAlertAndCallsNothingTwice() {
        val phone = SimPhone(at(0, 4, 0), exact = false)
        phone.app.config = dubai(on.copy(alarms = listOf(PrayerAlarm(1, Prayer.FAJR, 20, after = true))))   // 05:50
        phone.arm()
        fun wakes() = phone.armed.filter { phone.intentOf(it).action == AlertScheduler.ACTION_REARM }
        // One wake-up, where the planning puts it, before Fajr's 05:30 (0.37: and before the alarm's notice, 05:20).
        assertEquals(AlertPlanner.wakeAt(phone.now, listOf(Instant.ofEpochMilli(at(0, 5, 30)), Instant.ofEpochMilli(at(0, 5, 50)), Instant.ofEpochMilli(at(0, 5, 20)))),
            Instant.ofEpochMilli(wakes().single().triggerAtTime))
        assertEquals(5, phone.armed.count { phone.intentOf(it).action == AlertScheduler.ACTION_FIRE })
        // A day and a half, every alarm (wake-ups too) on its time: each prayer once, the alarm once, and a wake-up armed
        // ahead of each, none left once there is no need.
        phone.run(at(1, 13, 0))
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA, Prayer.FAJR, Prayer.DHUHR), phone.adhans.map { it.prayer })
        assertTrue(phone.adhans.all { it.nowMs == it.request.atMs })
        assertEquals(2, phone.rang.count { it.alarmId == 1 })
        assertTrue(wakes().single().triggerAtTime < at(1, 15, 30))
        // Each wake-up delivered as late as it may be (the worst Android may do): still before the alert, still once each.
        val late = SimPhone(at(5, 4, 0), exact = false)
        late.app.config = dubai(on)
        late.arm()
        var guard = 0
        while (late.nowMs < at(6, 0, 0) && guard++ < 200) {
            val next = late.armed.first()
            val i = late.intentOf(next)
            val due = if (i.action == AlertScheduler.ACTION_REARM)
                AlertPlanner.inexactLatest(late.now, Instant.ofEpochMilli(next.triggerAtTime)).toEpochMilli() else next.triggerAtTime
            late.nowMs = maxOf(late.nowMs, due)
            if (i.action == AlertScheduler.ACTION_REARM) assertTrue("a wake-up comes before the alert it is for", late.nowMs < late.armed.first { late.intentOf(it).action == AlertScheduler.ACTION_FIRE }.triggerAtTime)
            late.deliverDue()
        }
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), late.adhans.map { it.prayer })
        // With exact alarms there is none.
        late.nowMs = at(6, 9, 0); late.arm()
        assertTrue(late.armed.any { late.intentOf(it).action == AlertScheduler.ACTION_REARM })
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        late.system("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
        assertTrue(late.armed.none { late.intentOf(it).action == AlertScheduler.ACTION_REARM })
    }

    @Test fun aLatePrayerNoteStaysAnHourAndAHalf() {
        // Fajr reported two hours late, after sunrise: the note stayed a minute (until the next prayer, already past).
        val phone = SimPhone(at(0, 7, 30))
        val nm = phone.app.getSystemService(NotificationManager::class.java)
        AlertNotifications.postLate(phone.app, dubai(on), Prayer.FAJR, day0, Instant.ofEpochMilli(at(0, 5, 30)))
        val n = nm.activeNotifications.single { it.id == AlertNotifications.idFor(Prayer.FAJR) }.notification
        assertEquals(90 * minute, n.timeoutAfter)
        // And on the simulated phone, delivered late: the note is there.
        phone.app.config = dubai(on)
        phone.nowMs = at(1, 4, 0); phone.arm()
        phone.run(at(1, 7, 40), lateMs = 2 * 60 * minute)
        assertTrue(phone.notes.any { it.id == AlertNotifications.idFor(Prayer.FAJR) && it.text.contains("could not sound on time") })
    }

    @Test fun aReminderDueAndNotYetDeliveredKeepsItsTime() {
        val s = on.withBefore(Prayer.ASR, 15)                                              // 15:15
        val phone = SimPhone(at(0, 14, 0), exact = false)
        phone.app.config = dubai(s)
        phone.arm()
        fun reminderAt() = phone.armed.firstOrNull { phone.intentOf(it).let { i -> i.action == AlertScheduler.ACTION_REMIND && i.getStringExtra(AlertScheduler.EXTRA_PRAYER) == "ASR" } }?.triggerAtTime
        assertEquals(at(0, 15, 15), reminderAt())
        // 15:17: not delivered yet (an inexact alarm), and everything is re-armed (a setting saved, the watch's settings
        // arriving): it keeps today's time; until 0.35 tomorrow's took its place and it never came.
        phone.nowMs = at(0, 15, 17)
        phone.arm()
        assertEquals(at(0, 15, 15), reminderAt())
        val ring = Intent(phone.intentOf(phone.armed.first { phone.intentOf(it).action == AlertScheduler.ACTION_REMIND }))
        phone.deliverDue()
        assertEquals(1, phone.notes.count { it.title == "Asr in 13 minutes" })
        // Delivered, it is done with: the next is tomorrow's, and a second delivery adds nothing new to plan.
        assertEquals(at(1, 15, 15), reminderAt())
        phone.arm()
        assertEquals(at(1, 15, 15), reminderAt())
        phone.deliver(ring)
        assertEquals(at(1, 15, 15), reminderAt())
    }
}
