package com.noor.alerts

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.service.notification.StatusBarNotification
import com.noor.prayer.Prayer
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
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.time.LocalDate

/**
 * (15 December 2026) Snooze as Samsung's Clock has it (reports/snooze-1215/SAMSUNG.md), on a simulated phone ([SimPhone]:
 * the real scheduler, receiver and dispatcher): each alarm's interval and repeat count; the count carried from one ring
 * to the next, through a restart too; the ring after the last snooze allowed without Snooze; the snoozed notification
 * ("Snoozed until 5:05 AM", a countdown, Dismiss, and it can be swiped away); the list's view of what is snoozed; and an
 * alarm left ringing that snoozes by itself while its repeats last. Pressing Snooze is what the player does with it
 * ([AdhanService.ACTION_SNOOZE] calls [AlertScheduler.snooze] with the ring's request).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class SnoozeSamsungTest {
    private val started = ArrayList<org.robolectric.android.controller.ServiceController<AdhanService>>()

    private val phoneZero = AlertNotifications.phoneZero

    @After fun reset() {
        started.asReversed().forEach { runCatching { it.destroy() } }
        SimPhone.reset()
        AlertNotifications.phoneZero = phoneZero
    }

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val dates = (-2L..9L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")
    private val minute = 60_000L
    private fun config(vararg alarms: PrayerAlarm) = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings(enabled = false, alarms = alarms.toList()))

    /** 05:00 every day, "Wake up". */
    private fun fajr(minutes: Int = 5, repeat: Int = 3) = PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up", snoozeMinutes = minutes, snoozeRepeat = repeat)

    private fun snoozeArmedAt(phone: SimPhone): Long? = phone.armed.firstOrNull { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) }?.triggerAtTime
    private fun snoozeCountArmed(phone: SimPhone): Int? = phone.armed.firstOrNull { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) }
        ?.let { phone.intentOf(it).getIntExtra(AlertScheduler.EXTRA_SNOOZE_COUNT, -1) }
    private fun rings(phone: SimPhone) = phone.rang.filter { it.alarmId == 1 }
    private fun snoozedNote(): StatusBarNotification? = nm.activeNotifications.firstOrNull { it.id == AlertNotifications.snoozedId(1) }
    private val StatusBarNotification.title get() = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private val StatusBarNotification.text get() = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /** Snooze pressed on the ring sounding now: as the player does. */
    private fun snooze(phone: SimPhone) { AlertScheduler.snooze(phone.app, rings(phone).last().request); phone.settle() }

    /** Repeat 3: the alarm and three rings more, every one five minutes after the last; the last has no Snooze. */
    @Test fun threeTimesThenTheLastRingHasNoSnooze() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr())
        phone.arm()
        phone.run(at(0, 5, 0))
        for (n in 0..2) {
            val r = rings(phone).last().request
            assertEquals("ring after $n snoozes", n, r.snoozeCount)
            assertEquals(5, r.snoozeMinutes)
            assertEquals("Snooze 5\u00A0min", r.snoozeLabel)
            assertTrue(r.snoozeByItself)
            phone.nowMs += 30_000L
            snooze(phone)
            assertEquals(phone.nowMs + 5 * minute, snoozeArmedAt(phone))
            assertEquals(n + 1, snoozeCountArmed(phone))
            phone.run(snoozeArmedAt(phone)!!)
        }
        assertEquals(4, rings(phone).size)
        val last = rings(phone).last().request
        assertEquals(3, last.snoozeCount)
        assertEquals("no Snooze on the last ring", 0, last.snoozeMinutes)
        assertNull(last.snoozeLabel)
        assertFalse(last.snoozeByItself)
        // Nothing more is armed for the snooze; tomorrow the alarm rings with its Snooze, the count from 0 again.
        assertNull(snoozeArmedAt(phone))
        phone.run(at(1, 5, 0))
        assertEquals(0, rings(phone).last().request.snoozeCount)
        assertEquals(5, rings(phone).last().request.snoozeMinutes)
    }

    /** Forever: every ring has Snooze. 5 times: the sixth ring is the last. */
    @Test fun foreverAndFiveTimes() {
        for ((repeat, snoozes) in listOf(PrayerAlarm.SNOOZE_FOREVER to 12, 5 to 5)) {
            val phone = SimPhone(at(0, 4, 0))
            phone.app.config = config(fajr(minutes = 10, repeat = repeat))
            phone.arm()
            phone.run(at(0, 5, 0))
            repeat(snoozes) {
                assertEquals(10, rings(phone).last().request.snoozeMinutes)
                snooze(phone)
                phone.run(snoozeArmedAt(phone)!!)
            }
            assertEquals(snoozes + 1, rings(phone).size)
            assertEquals(if (repeat == PrayerAlarm.SNOOZE_FOREVER) 10 else 0, rings(phone).last().request.snoozeMinutes)
            SimPhone.reset()
        }
    }

    /** Samsung's intervals and a Custom one each put the ring off by as many minutes. */
    @Test fun eachIntervalChoice() {
        for (m in listOf(5, 10, 15, 30, 1, 7, 60)) {
            val phone = SimPhone(at(0, 4, 0))
            phone.app.config = config(fajr(minutes = m))
            phone.arm()
            phone.run(at(0, 5, 0))
            assertEquals(m, rings(phone).last().request.snoozeMinutes)
            snooze(phone)
            assertEquals("$m minutes", at(0, 5, 0) + m * minute, snoozeArmedAt(phone))
            phone.run(at(0, 5, 0) + m * minute)
            assertEquals(2, rings(phone).size)
            SimPhone.reset()
        }
        // Snooze off: no Snooze from the first ring.
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr(minutes = 0))
        phone.arm()
        phone.run(at(0, 5, 0))
        assertEquals(0, rings(phone).last().request.snoozeMinutes)
        assertNull(rings(phone).last().request.snoozeLabel)
    }

    /** "Snoozed until 5:05 AM" under the alarm's name, a countdown to it, and Dismiss; swiped away, the snooze still rings. */
    @Test fun theSnoozedNotificationAndItsDismiss() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr())
        phone.arm()
        phone.run(at(0, 5, 0))
        snooze(phone)
        val n = assertNotNullAnd("the snoozed notification", snoozedNote())
        assertEquals("Wake up", n.title)
        assertEquals("Snoozed until 5:05 AM", n.text)
        assertEquals(listOf("Dismiss"), n.notification.actions.map { it.title.toString() })
        assertEquals(at(0, 5, 5), n.notification.`when`)
        assertTrue("a countdown", n.notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertFalse("it can be swiped away, as Samsung's", n.isOngoing)
        assertEquals(mapOf(1 to at(0, 5, 5)), AlertScheduler.snoozed(app).value)
        // Swiped away: the snooze rings all the same, and its note goes with the ring.
        nm.cancel(AlertNotifications.snoozedId(1))
        phone.run(at(0, 5, 5))
        assertEquals(2, rings(phone).size)
        assertTrue(AlertScheduler.snoozed(app).value.isEmpty())
        // Snoozed again; Dismiss: it does not ring again, nothing is armed or kept, the notification and the list's line go.
        snooze(phone)
        assertEquals(at(0, 5, 10), AlertScheduler.snoozed(app).value[1])
        val dismiss = snoozedNote()!!.notification.actions.single()
        phone.deliver(Intent(shadowOf(dismiss.actionIntent).savedIntent))
        assertNull(snoozedNote())
        assertNull(snoozeArmedAt(phone))
        assertTrue(AlertScheduler.snoozed(app).value.isEmpty())
        phone.run(at(0, 6, 0))
        assertEquals(2, rings(phone).size)
        // The alarm itself is untouched: it rings tomorrow.
        phone.run(at(1, 5, 0))
        assertEquals(3, rings(phone).size)
    }

    @Test fun inArabic() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr().copy(label = "")).copy(language = "ar", arabicDigits = true)
        phone.arm()
        phone.run(at(0, 5, 0))
        snooze(phone)
        val n = snoozedNote()!!
        assertEquals("مؤجل حتى ٥:٠٥ ص", n.text)
        assertEquals(listOf("إلغاء"), n.notification.actions.map { it.title.toString() })
        for (t in listOf(n.title!!, n.text!!)) assertFalse(t, Regex("[A-Za-z0-9,]").containsMatchIn(t))
        // On an English phone Android's countdown would write "04:59" above it: none, and no time at all there.
        assertFalse(n.notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(n.notification.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
        // On a phone in Arabic its digits are Minhad's: the countdown is there.
        AlertNotifications.phoneZero = { '\u0660' }
        phone.run(at(0, 5, 5)); snooze(phone)
        assertTrue(snoozedNote()!!.notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
    }

    /** A restart (or an app update) while snoozed arms the snooze again with its count: the repeats are not given back. */
    @Test fun aRestartKeepsTheSnoozeAndItsCount() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr())
        phone.arm()
        phone.run(at(0, 5, 0))
        snooze(phone); phone.run(at(0, 5, 5))
        snooze(phone); phone.run(at(0, 5, 10))
        snooze(phone)
        assertEquals(3, snoozeCountArmed(phone))
        // Restarted at 05:12, before the first unlock; then an app update at 05:13.
        phone.nowMs = at(0, 5, 12)
        phone.restart(Intent.ACTION_LOCKED_BOOT_COMPLETED, unlocked = false)
        assertEquals(at(0, 5, 15), snoozeArmedAt(phone))
        assertEquals(3, snoozeCountArmed(phone))
        phone.nowMs = at(0, 5, 13)
        phone.restart(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertEquals(at(0, 5, 15), snoozeArmedAt(phone))
        assertEquals(mapOf(1 to at(0, 5, 15)), AlertScheduler.snoozed(app).value)
        phone.run(at(0, 5, 15))
        val last = rings(phone).last().request
        assertEquals(at(0, 5, 15), rings(phone).last().nowMs)
        assertEquals(3, last.snoozeCount)
        assertEquals("the last ring, after the restart too", 0, last.snoozeMinutes)
    }

    /** A call's put-off is not one of the snoozes: the count goes on as it was. */
    @Test fun aCallsPutOffIsNotCounted() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr())
        phone.arm()
        phone.run(at(0, 5, 0))
        snooze(phone)
        val req = rings(phone).last().request
        AlertScheduler.snoozeAlarm(phone.app, 1, 1, req.alarmDate!!, AlertScheduler.CALL_SNOOZE_MINUTES, req.title, null, byCall = true, count = 1)
        assertEquals(1, snoozeCountArmed(phone))
    }

    /**
     * An alarm nobody stops snoozes by itself when its time is up (Samsung: "if you miss the alarm while snooze is on,
     * it keeps sounding up to the set count"); on its last ring it stops, and is left in the shade, as before.
     */
    @Test fun leftRingingItSnoozesByItselfWhileItsRepeatsLast() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = config(fajr())
        phone.arm()
        phone.run(at(0, 5, 0))
        val ring = File("/data/ok/ring.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(ring.absolutePath), ShadowMediaPlayer.MediaInfo(9_000, 0))
        fun play(r: PlayRequest) {
            Robolectric.buildService(AdhanService::class.java, r.copy(source = SoundSource.LocalFile(ring), maxSeconds = 3).toIntent(phone.app))
                .create().startCommand(0, 1).also { started += it }
            org.robolectric.shadows.ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.SECONDS)
            phone.settle()
        }
        play(rings(phone).last().request)
        assertEquals("snoozed by itself", at(0, 5, 5), snoozeArmedAt(phone))
        assertEquals(1, snoozeCountArmed(phone))
        // The last ring (after 3 snoozes), left ringing: it stops, and nothing is armed again.
        phone.notes.clear()
        play(rings(phone).last().request.copy(snoozeCount = 3, snoozeMinutes = 0, snoozeLabel = null, snoozeByItself = false))
        assertEquals("the snooze of before only", at(0, 5, 5), snoozeArmedAt(phone))
        assertTrue("left in the shade", phone.notes.any { it.id == AlertNotifications.alarmId(1) })
    }

    private fun <T> assertNotNullAnd(message: String, x: T?): T { assertNotNull(message, x); return x!! }
}
