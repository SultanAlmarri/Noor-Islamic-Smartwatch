package com.noor.alerts

import android.content.Intent
import android.media.AudioManager
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * 0.35: the user's alarms on a simulated phone ([SimPhone]): "Off for today" (one ring skipped, the next rings by itself)
 * against what the scheduler keeps and re-arms, together with a snooze; a snooze claimed as it is delivered (0.35 bug
 * hunt: it could ring twice, or after its note's Dismiss); a call that puts an alarm off rather than dropping it; and a
 * tried alarm's notes in a slot of their own. Days in March 2027 in Dubai, the times from a table (Fajr 05:30).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlarmSkipAndCallTest {
    private val started = ArrayList<org.robolectric.android.controller.ServiceController<AdhanService>>()

    @After fun reset() {
        started.asReversed().forEach { runCatching { it.destroy() } }
        app.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_NORMAL
        SimPhone.reset()
    }

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)   // a Monday
    private val dates = (-3L..20L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")
    private fun config(vararg alarms: PrayerAlarm) = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings(enabled = false, alarms = alarms.toList()))
    private fun snoozeArmed(phone: SimPhone) = phone.armed.filter { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) }
    private val minute = 60_000L

    /** As the app's "Skip" does: the next ring's prayer date skipped, the snooze cancelled, everything re-armed. */
    private fun skip(phone: SimPhone, id: Int) {
        val c = phone.app.config!!
        val a = c.alerts!!.alarms.single { it.id == id }
        val target = AlarmPlanner.skipTarget(c, a, phone.now)!!
        phone.app.config = c.copy(alerts = c.alerts!!.withSkip(id, target.date, phone.now.atZone(c.zone).toLocalDate()))
        AlertScheduler.cancelSnooze(phone.app, id)
        phone.arm()
    }

    @Test fun aSkippedRingDoesNotRingAndTheNextRingsByItself() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false)            // 05:00
        val weekdays = PrayerAlarm(2, Prayer.ASR, 10, after = true, days = 0b0011111, sound = AlarmSound.RINGTONE)  // 15:40, Mon–Fri
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr, weekdays)
        phone.arm()
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        // Skipped at 04:00: today's 05:00 is not armed; tomorrow's is, and Android's next alarm follows.
        skip(phone, 1)
        assertEquals(at(1, 5, 0), phone.armedForAlarm(1))
        phone.run(at(0, 23, 0))
        assertTrue("nothing of alarm 1 today", phone.rang.none { it.alarmId == 1 })
        phone.run(at(3, 23, 0))
        assertEquals(listOf(at(1, 5, 0), at(2, 5, 0), at(3, 5, 0)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })

        // The weekday alarm, on a Friday evening: Skip names Monday's ring; that one alone is missing.
        phone.run(at(4, 20, 0))
        assertEquals(java.time.DayOfWeek.FRIDAY, day0.plusDays(4).dayOfWeek)
        val before = phone.rang.count { it.alarmId == 2 }
        skip(phone, 2)
        assertEquals(at(8, 15, 40), phone.armedForAlarm(2))
        phone.run(at(11, 23, 0))
        assertEquals(listOf(at(8, 15, 40), at(9, 15, 40), at(10, 15, 40), at(11, 15, 40)), phone.rang.filter { it.alarmId == 2 }.drop(before).map { it.nowMs })
    }

    /**
     * The skip set inside the minutes an alarm may still ring late (armed, due, not yet delivered: an inexact alarm):
     * the scheduler does not keep that ring ([AlertScheduler] keepDue), and if it is delivered all the same it does not
     * ring. Skip targets the next ring strictly after now, so here, at 05:02, the ring of tomorrow; the user who wants
     * today's gone set the skip before 05:00. Both are tried.
     */
    @Test fun aSkipInsideTheDueWindowIsKeptByTheScheduler() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false)            // 05:00
        val phone = SimPhone(at(0, 4, 0), exact = false)
        phone.app.config = config(fajr)
        phone.arm()
        // 05:02: due, not yet delivered. Today's ring skipped (as set the evening before, say, read in this moment).
        phone.nowMs = at(0, 5, 2)
        val ring = Intent(phone.intentOf(phone.armed.first { phone.intentOf(it).getIntExtra(AlertScheduler.EXTRA_ALARM, 0) == 1 }))
        phone.app.config = config(fajr.copy(skipDate = day0))
        phone.arm()
        assertEquals("the skipped ring is not kept: tomorrow's is armed", at(1, 5, 0), phone.armedForAlarm(1))
        phone.deliver(ring)
        assertTrue("delivered all the same, it does not ring", phone.rang.none { it.alarmId == 1 })

        // Without a skip, the same moment keeps today's (the 0.33 rule), and Skip at 05:02 names tomorrow's ring.
        val phone2 = SimPhone(at(1, 4, 0), exact = false)
        phone2.app.config = config(fajr)
        phone2.arm()
        phone2.nowMs = at(1, 5, 2)
        phone2.arm()
        assertEquals(at(1, 5, 0), phone2.armedForAlarm(1))
        skip(phone2, 1)
        assertEquals(day0.plusDays(2), phone2.app.config!!.alerts!!.alarms.single().skipDate)
        assertEquals("today's late ring is kept; tomorrow's skipped", at(1, 5, 0), phone2.armedForAlarm(1))
        phone2.run(at(1, 5, 3), lateMs = 3 * minute)
        assertEquals(1, phone2.rang.count { it.alarmId == 1 })
        assertEquals(at(3, 5, 0), phone2.armedForAlarm(1))
    }

    @Test fun skipCancelsTheSnoozeAndASnoozeOfASkippedDayDoesNotRing() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 10)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 5, 0))
        val ringing = phone.rang.single { it.alarmId == 1 }.request
        phone.nowMs = at(0, 5, 1)
        AlertScheduler.snooze(phone.app, ringing)
        phone.settle()
        val snoozed = Intent(phone.intentOf(snoozeArmed(phone).single()))
        // Skip at 05:03: the snooze goes (nothing armed, nothing kept for a restart), and tomorrow's ring is skipped.
        phone.nowMs = at(0, 5, 3)
        skip(phone, 1)
        assertTrue(snoozeArmed(phone).isEmpty())
        assertEquals(at(2, 5, 0), phone.armedForAlarm(1))
        phone.nowMs = at(0, 5, 5); phone.restart()
        assertTrue("a restart does not bring the snooze back", snoozeArmed(phone).isEmpty())
        // Its alarm delivered all the same (it was on its way) does not ring.
        phone.nowMs = at(0, 5, 11); phone.deliver(snoozed)
        phone.run(at(1, 23, 0))
        assertEquals(listOf(at(0, 5, 0)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        phone.run(at(2, 6, 0))
        assertEquals(at(2, 5, 0), phone.rang.last { it.alarmId == 1 }.nowMs)

        // A snooze still armed for a day whose ring was skipped meanwhile (the settings changed some other way) does not ring.
        val phone2 = SimPhone(at(5, 4, 0))
        phone2.app.config = config(fajr)
        phone2.arm()
        phone2.run(at(5, 5, 0))
        phone2.nowMs = at(5, 5, 1)
        AlertScheduler.snooze(phone2.app, phone2.rang.single { it.alarmId == 1 }.request)
        phone2.settle()
        phone2.app.config = config(fajr.copy(skipDate = day0.plusDays(5)))
        phone2.run(at(5, 5, 12))
        assertEquals(1, phone2.rang.count { it.alarmId == 1 })
    }

    /** (0.35 bug hunt) A snooze is claimed as it is delivered: delivered twice at once, or after its Dismiss, it rings once, or not. */
    @Test fun aSnoozeRingsOnceAndNotAfterItsDismiss() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 5)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 5, 0))
        val ringing = phone.rang.single { it.alarmId == 1 }.request
        phone.nowMs = at(0, 5, 1)
        AlertScheduler.snooze(phone.app, ringing)
        phone.settle()
        val snoozed = Intent(phone.intentOf(snoozeArmed(phone).single()))
        // 05:06: Android delivers it, and in the same moment a re-arming has armed it again (it is delivered twice).
        phone.nowMs = at(0, 5, 6)
        snoozeArmed(phone).forEach { a -> a.operation?.let { phone.app.getSystemService(android.app.AlarmManager::class.java).cancel(it) } }
        phone.deliverTogether(listOf(snoozed, snoozed))
        assertEquals("rang again once", 2, phone.rang.count { it.alarmId == 1 })
        phone.arm()
        assertTrue("claimed: not armed again", snoozeArmed(phone).isEmpty())

        // Snoozed again; its note's Dismiss; the alarm already on its way is delivered: it does not ring.
        phone.nowMs = at(0, 5, 7)
        AlertScheduler.snooze(phone.app, ringing)
        phone.settle()
        val again = Intent(phone.intentOf(snoozeArmed(phone).single()))
        phone.deliver(Intent(phone.app, AlertReceiver::class.java).setAction(AlertScheduler.ACTION_ALARM_DISMISS).putExtra(AlertScheduler.EXTRA_ALARM, 1))
        assertTrue(snoozeArmed(phone).isEmpty())
        phone.nowMs = at(0, 5, 12)
        phone.deliver(again)
        assertEquals(2, phone.rang.count { it.alarmId == 1 })
    }

    /**
     * (0.35 bug hunt) An alarm that comes during a call is put off five minutes, and rings when the call is over (until
     * 0.34 it was dropped for good: one silent note). A call that never seems to end (a call app that leaves the phone
     * "in a call") puts it off for an hour at most, then a silent note says why.
     */
    @Test fun anAlarmDuringACallIsPutOffNotDropped() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 0)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr)
        phone.arm()
        val audio = phone.app.getSystemService(AudioManager::class.java)
        audio.mode = AudioManager.MODE_IN_CALL
        phone.run(at(0, 5, 0))
        assertTrue("not during the call", phone.rang.none { it.alarmId == 1 })
        assertEquals(at(0, 5, 5), snoozeArmed(phone).single().triggerAtTime)
        assertTrue("the note says why: ${phone.notes}", phone.notes.any { it.text.startsWith("A call came in: snoozed until") })
        // The call ends at 05:03; at 05:05 it rings.
        phone.nowMs = at(0, 5, 3); audio.mode = AudioManager.MODE_NORMAL
        phone.run(at(0, 5, 6))
        assertEquals(listOf(at(0, 5, 5)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })

        // Tomorrow, "in a call" all morning: put off every five minutes for an hour, then a silent note, and no more.
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        phone.notes.clear()
        phone.run(at(1, 7, 0))
        assertEquals(1, phone.rang.count { it.alarmId == 1 })
        assertTrue(snoozeArmed(phone).isEmpty())
        assertTrue("${phone.notes}", phone.notes.any { it.channel == AlertNotifications.CHANNEL_SILENT && it.text.contains("Silent during a call") })
        assertEquals(12, phone.notes.count { it.text.startsWith("A call came in") })
        assertEquals(at(2, 5, 0), phone.armedForAlarm(1))
    }

    /** (0.35 bug hunt) A ringing alarm that a call ends is put off too; the Adhan, which a call ends, is not. */
    @Test fun aRingingAlarmEndedByACallIsPutOff() {
        val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 5, 0))
        val req = phone.rang.single { it.alarmId == 1 }.request
        assertTrue("a saved alarm may be put off by a call", req.callSnoozeUntilMs > phone.nowMs)
        val ring = File("/data/ok/ring.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(ring.absolutePath), ShadowMediaPlayer.MediaInfo(9_000, 0))
        started += Robolectric.buildService(AdhanService::class.java, req.copy(source = SoundSource.LocalFile(ring)).toIntent(phone.app)).create().startCommand(0, 1)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNotNull(AdhanService.nowPlaying.value)
        phone.app.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_RINGTONE
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull("the call ends the ring", AdhanService.nowPlaying.value)
        phone.settle()
        assertEquals(phone.nowMs + 5 * minute, snoozeArmed(phone).single().triggerAtTime)
        assertTrue(phone.notes.any { it.text.startsWith("A call came in: snoozed until") })
    }

    /** (0.35 bug hunt) A new alarm being tried carries the last id (20); its notes no longer take the saved alarm 20's place. */
    @Test fun aTriedAlarmHasNotesOfItsOwn() {
        val saved = PrayerAlarm(PrayerAlarm.MAX, Prayer.ASR, 10, after = true, sound = AlarmSound.NOTIFICATION)
        val phone = SimPhone(at(0, 15, 0))
        phone.app.config = config(saved)
        phone.arm()
        assertTrue(AlertScheduler.tryAlarm(phone.app, saved.copy(label = "Draft"), 5))
        phone.nowMs = at(0, 15, 0) + 5_000
        phone.deliverDue()
        assertEquals(AlertNotifications.alarmId(0), phone.notes.single().id)
        phone.notes.clear()
        phone.run(at(0, 15, 41))
        assertEquals(AlertNotifications.alarmId(PrayerAlarm.MAX), phone.notes.single().id)
        assertFalse(phone.rang.any { it.alarmId != 0 })
    }
}
