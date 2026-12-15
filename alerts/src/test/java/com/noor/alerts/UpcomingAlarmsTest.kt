package com.noor.alerts

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.service.notification.StatusBarNotification
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmPlanner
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate

/**
 * (0.37) An alarm's notice 30 minutes before it rings ([UpcomingAlarms]); since 15 December 2026 Samsung's "Upcoming
 * alarm" with Dismiss (until then "Alarm at 5:00 AM" with Skip today and Keep, and a "Skipped" notice with Undo, whose
 * buttons on a notice posted before the update still work: [legacy]), on a simulated phone
 * ([SimPhone]: the real scheduler, receiver and dispatcher; Robolectric's AlarmManager and NotificationManager). Days in
 * March 2027 in Dubai with the times from a table (Fajr 05:30, Asr 15:30), as AlarmSkipAndCallTest; London's calculated
 * times across its changes of the clocks.
 *
 * Minhad's alarms all repeat: each rings on the days of the week chosen, at least one (the editor allows no fewer), and
 * there is no "once" alarm. The nearest is an alarm on one day of the week; skipping its ring makes it ring a week later.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class UpcomingAlarmsTest {
    @After fun reset() = SimPhone.reset()

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)   // a Monday
    private val dates = (-3L..30L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(day: Int, h: Int, m: Int, s: Int = 0) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai") + s * 1000L
    private fun config(vararg alarms: PrayerAlarm) = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings(enabled = false, alarms = alarms.toList()))
    private val minute = 60_000L

    private val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up")     // 05:00 every day

    /** When the notice of alarm [id] is armed for, or null. */
    private fun noticeArmed(phone: SimPhone, id: Int): Long? = phone.armed.firstOrNull { phone.intentOf(it).let { i ->
        i.action == UpcomingAlarms.ACTION_UPCOMING && i.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) == id } }?.triggerAtTime

    /** Alarm [id]'s notice in the shade now, or null. */
    private fun notice(id: Int): StatusBarNotification? = nm.activeNotifications.firstOrNull { it.id == AlertNotifications.upcomingId(id) }
    private val StatusBarNotification.title get() = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private val StatusBarNotification.text get() = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private val StatusBarNotification.buttons get() = notification.actions.orEmpty().map { it.title.toString() }

    /** The button [label] of alarm [id]'s notice pressed now. */
    private fun press(phone: SimPhone, id: Int, label: String) {
        val n = need("no notice of alarm $id", notice(id))
        val a = n.notification.actions.single { it.title.toString() == label }
        phone.deliver(Intent(shadowOf(a.actionIntent).savedIntent))
    }

    /** The times notices of alarm [id] were posted (each once: the shade is cleared at every step). */
    private fun noticesPosted(phone: SimPhone, id: Int) = phone.notes.filter { it.id == AlertNotifications.upcomingId(id) }.map { it.nowMs }
    private fun rings(phone: SimPhone, id: Int) = phone.rang.filter { it.alarmId == id }.map { it.nowMs }
    private fun skipDate(phone: SimPhone, id: Int) = phone.app.config!!.alerts!!.alarms.single { it.id == id }.skipDate
    private fun history(phone: SimPhone) = AlertLog.all(phone.app).filter { it.outcome == AlertOutcome.ALARM_SKIPPED || it.outcome == AlertOutcome.ALARM_SKIP_UNDONE }

    /**
     * (15 December 2026) A button of a notice posted before the update ([UpcomingAlarms.ACTION_UNDO] on "Skipped",
     * [UpcomingAlarms.ACTION_KEEP] on the notice), pressed now: its intent as 0.37 made it.
     */
    private fun legacy(phone: SimPhone, action: String, id: Int, day: Int, ringMs: Long) = phone.deliver(Intent(app, AlertReceiver::class.java).setAction(action)
        .putExtra(AlertScheduler.EXTRA_ALARM, id).putExtra(AlertScheduler.EXTRA_DATE, day0.plusDays(day.toLong()).toString()).putExtra(AlertScheduler.EXTRA_AT, ringMs))

    /** [x], which must be there. */
    private fun <T> need(message: String, x: T?): T { assertNotNull(message, x); return x!! }

    @Test fun exactlyThirtyMinutesBeforeQuietWithDismissAndGoneWhenItRings() {
        // (One constant says how long before: Samsung's own pages do not say, Galaxy users on One UI 7 see 30 minutes.)
        assertEquals(Duration.ofMinutes(30), AlarmPlanner.HEADS_UP)
        val phone = SimPhone(at(0, 3, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        assertEquals(at(0, 4, 30), noticeArmed(phone, 1))
        // A plain exact alarm, not an alarm-clock one: Android's "next alarm" stays the alarm itself.
        assertEquals(at(0, 5, 0), app.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime)
        phone.run(at(0, 4, 30) - 1)
        assertNull("not a moment early", notice(1))
        phone.run(at(0, 4, 30))
        val n = need("posted at 04:30", notice(1))
        assertEquals(listOf(at(0, 4, 30)), phone.notes.filter { it.id == n.id }.map { it.nowMs }.distinct())
        assertEquals("Upcoming alarm", n.title)
        assertEquals("5:00 AM · Wake up · 30 minutes before Fajr", n.text)
        assertEquals(listOf("Dismiss"), n.buttons)
        // Its own quiet category, never the Adhan's or the alarms': no sound, no vibration, no full screen, no heads-up.
        assertEquals(AlertNotifications.CHANNEL_UPCOMING, n.notification.channelId)
        val ch = nm.getNotificationChannel(AlertNotifications.CHANNEL_UPCOMING)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ch.importance)
        assertNull(ch.sound)
        assertFalse(ch.shouldVibrate())
        assertEquals("Upcoming alarms", ch.name.toString())
        assertNull(n.notification.fullScreenIntent)
        assertEquals(Notification.CATEGORY_REMINDER, n.notification.category)
        assertFalse(n.isOngoing)
        // Swiping it away changes nothing (no delete action); a tap opens the alarms' list.
        assertNull(n.notification.deleteIntent)
        assertEquals("com.noor.test.ALARMS", shadowOf(n.notification.contentIntent).savedIntent.action)
        // It goes by itself when the ring comes; Dismiss wants the phone unlocked.
        assertEquals(30 * minute, n.notification.timeoutAfter)
        assertTrue(n.notification.actions[0].isAuthenticationRequired)
        // The alarm rings at 05:00 and its notice goes with it; tomorrow's is armed.
        phone.run(at(0, 5, 0))
        assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
        assertNull(notice(1))
        assertEquals(at(1, 4, 30), noticeArmed(phone, 1))
    }

    /** Every ring of a repeating alarm has its notice, and only its rings: a weekday alarm has none on the weekend. */
    @Test fun eachRingOfARepeatingAlarmHasItsNotice() {
        val weekdays = PrayerAlarm(2, Prayer.ASR, 10, after = true, days = 0b0011111)        // 15:40, Mon–Fri
        val phone = SimPhone(at(0, 0, 10))
        phone.app.config = config(fajr, weekdays)
        phone.arm()
        phone.run(at(14, 0, 0))
        assertEquals(14, rings(phone, 1).size)
        assertEquals(rings(phone, 1).map { it - 30 * minute }, noticesPosted(phone, 1))
        assertEquals(10, rings(phone, 2).size)
        assertEquals(rings(phone, 2).map { it - 30 * minute }, noticesPosted(phone, 2))
        assertTrue(noticesPosted(phone, 2).none { java.time.Instant.ofEpochMilli(it).atZone(SimPhone.DUBAI.zone).dayOfWeek.value >= 6 })
        // Never for a prayer's own Adhan: the prayers alert, and no notice is armed for them.
        val p2 = SimPhone(at(0, 0, 10))
        p2.app.config = config().copy(alerts = AlertSettings(enabled = true))
        p2.arm()
        assertTrue(p2.armed.none { p2.intentOf(it).action == UpcomingAlarms.ACTION_UPCOMING })
        p2.run(at(1, 23, 0))
        assertTrue(p2.adhans.isNotEmpty())
        assertTrue(p2.notes.none { it.channel == AlertNotifications.CHANNEL_UPCOMING })
    }

    /** Dismiss skips that one ring: the alarm stays on, and rings again on its next day; the notice goes, as Samsung's. */
    @Test fun dismissSkipsThatRingOnlyAndTheHistoryHasIt() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 4, 30))
        phone.nowMs = at(0, 4, 35)
        press(phone, 1, "Dismiss")
        assertEquals(day0, skipDate(phone, 1))
        assertTrue("still on", phone.app.config!!.alerts!!.alarms.single().enabled)
        // Today's ring and its notice are no longer armed; tomorrow's are.
        assertEquals(at(1, 5, 0), phone.armedForAlarm(1))
        assertEquals(at(1, 4, 30), noticeArmed(phone, 1))
        assertNull("the notice goes, nothing in its place", notice(1))
        val h = history(phone).single()
        assertEquals(AlertOutcome.ALARM_SKIPPED, h.outcome)
        assertEquals("Wake up", h.alarm)
        assertEquals(Prayer.FAJR, h.prayer)
        assertEquals(at(0, 5, 0), h.dueAtMs)
        assertEquals(at(0, 4, 35), h.firedAtMs)
        assertTrue(h.detail!!, h.detail!!.contains("notification"))
        assertTrue(h.exactAlarms)
        // A re-arming meanwhile (the app opened) posts nothing again.
        phone.arm()
        assertNull(notice(1))
        // Nothing rings today; tomorrow it rings by itself, with its notice at 04:30.
        phone.keepNotifications = false
        phone.notes.clear(); nm.cancelAll()
        phone.run(at(0, 23, 0))
        assertTrue(rings(phone, 1).isEmpty())
        phone.run(at(2, 23, 0))
        assertEquals(listOf(at(1, 5, 0), at(2, 5, 0)), rings(phone, 1))
        assertEquals(listOf(at(1, 4, 30), at(2, 4, 30)), noticesPosted(phone, 1))
        assertEquals(1, history(phone).size)
    }

    /** The Undo of a "Skipped" notice posted before the update still brings the ring and its notice back until its time. */
    @Test fun undoBringsTheRingAndTheNoticeBackUntilItsTime() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 4, 30))
        phone.nowMs = at(0, 4, 35)
        press(phone, 1, "Dismiss")
        phone.nowMs = at(0, 4, 40)
        legacy(phone, UpcomingAlarms.ACTION_UNDO, 1, 0, at(0, 5, 0))
        assertNull(skipDate(phone, 1))
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        val n = need("the notice back", notice(1))
        assertEquals("Upcoming alarm", n.title)
        assertEquals(listOf("Dismiss"), n.buttons)
        assertEquals(AlertOutcome.ALARM_SKIP_UNDONE, history(phone).single().outcome)
        phone.run(at(0, 5, 1))
        assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
        // Skipped again tomorrow, then Undo after the ring's time: too late, nothing changes, nothing rings.
        phone.run(at(1, 4, 30))
        phone.nowMs = at(1, 4, 50)
        press(phone, 1, "Dismiss")
        phone.nowMs = at(1, 5, 2)
        legacy(phone, UpcomingAlarms.ACTION_UNDO, 1, 1, at(1, 5, 0))
        assertEquals(day0.plusDays(1), skipDate(phone, 1))
        assertNull(notice(1))
        phone.run(at(1, 6, 0))
        assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
        assertEquals(listOf(AlertOutcome.ALARM_SKIPPED, AlertOutcome.ALARM_SKIP_UNDONE), history(phone).map { it.outcome })
    }

    /** Keep (on a notice posted before the update) and swiping change nothing, and the notice does not come back. */
    @Test fun keepAndSwipingChangeNothingAndTheNoticeDoesNotComeBack() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 4, 30))
        phone.nowMs = at(0, 4, 31)
        nm.cancel(AlertNotifications.upcomingId(1))
        legacy(phone, UpcomingAlarms.ACTION_KEEP, 1, 0, at(0, 5, 0))
        assertNull(notice(1))
        assertNull(skipDate(phone, 1))
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        phone.arm()
        assertNull("not posted again", notice(1))
        // Tomorrow's, swiped away: nothing changes, and a re-arming does not post it again.
        phone.run(at(1, 4, 30))
        nm.cancel(AlertNotifications.upcomingId(1))
        phone.arm()
        assertNull(notice(1))
        phone.run(at(1, 5, 0))
        assertEquals(listOf(at(0, 5, 0), at(1, 5, 0)), rings(phone, 1))
        assertTrue(history(phone).isEmpty())
    }

    @Test fun editedTurnedOffOrDeletedTheNoticeFollows() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 4, 30))
        assertNotNull(notice(1))
        // Edited to 20 minutes before Fajr (05:10): the notice of 05:00 goes; the new one is armed for 04:40.
        phone.nowMs = at(0, 4, 32)
        phone.app.config = config(fajr.copy(minutes = 20))
        phone.arm()
        assertNull(notice(1))
        assertEquals(at(0, 4, 40), noticeArmed(phone, 1))
        phone.run(at(0, 4, 40))
        assertEquals("5:10 AM · Wake up · 20 minutes before Fajr", notice(1)?.text)
        // Edited to 40 minutes before (04:50), five minutes from now: its notice at once.
        phone.nowMs = at(0, 4, 45)
        phone.app.config = config(fajr.copy(minutes = 40))
        phone.arm()
        assertEquals("4:50 AM · Wake up · 40 minutes before Fajr", notice(1)?.text)
        // Turned off: gone, and nothing armed. Turned on again three minutes before: at once.
        phone.nowMs = at(0, 4, 46)
        phone.app.config = config(fajr.copy(minutes = 40, enabled = false))
        phone.arm()
        assertNull(notice(1)); assertNull(noticeArmed(phone, 1)); assertNull(phone.armedForAlarm(1))
        phone.nowMs = at(0, 4, 47)
        phone.app.config = config(fajr.copy(minutes = 40))
        phone.arm()
        assertEquals("4:50 AM · Wake up · 40 minutes before Fajr", notice(1)?.text)
        // Deleted: gone.
        phone.nowMs = at(0, 4, 48)
        phone.app.config = config()
        phone.arm()
        assertNull(notice(1)); assertNull(noticeArmed(phone, 1))
        phone.run(at(1, 23, 0))
        assertTrue(rings(phone, 1).isEmpty())
    }

    /** Dismissed, then edited or turned off: the history stays true of what happened. */
    @Test fun aSkipEndedByAnEditOrTurnedOffIsToldTruly() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        phone.run(at(0, 4, 30))
        phone.nowMs = at(0, 4, 31)
        press(phone, 1, "Dismiss")
        // Saved from the editor (as the app does: its skip ends): the ring is back, so the history says the skip was undone.
        phone.nowMs = at(0, 4, 33)
        phone.app.config = config(fajr.copy(label = "Get up"))
        phone.arm()
        assertEquals(AlertOutcome.ALARM_SKIP_UNDONE, history(phone).single().outcome)
        assertEquals("5:00 AM · Get up · 30 minutes before Fajr", notice(1)?.text)
        // Dismissed again, then turned off: it does not ring, so the line stays a skip, with why.
        phone.nowMs = at(0, 4, 34)
        press(phone, 1, "Dismiss")
        phone.nowMs = at(0, 4, 36)
        phone.app.config = config(fajr.copy(label = "Get up", enabled = false))
        phone.arm()
        assertNull(notice(1))
        val last = history(phone).first()
        assertEquals(AlertOutcome.ALARM_SKIPPED, last.outcome)
        assertTrue(last.detail!!, last.detail!!.contains("turned off"))
        // Skipped in the alarms' list (the app writes the skip, then re-arms): one line, said to come from the list.
        val p2 = SimPhone(at(3, 4, 0))
        p2.app.config = config(fajr)
        p2.arm()
        val c = p2.app.config!!
        p2.app.config = c.copy(alerts = c.alerts!!.withSkip(1, AlarmPlanner.skipTarget(c, c.alerts!!.alarms[0], p2.now)!!.date, day0.plusDays(3)))
        p2.arm(); p2.arm()
        val h = history(p2).single()
        assertEquals(AlertOutcome.ALARM_SKIPPED, h.outcome)
        assertTrue(h.detail!!, h.detail!!.contains("list"))
        assertEquals(at(3, 5, 0), h.dueAtMs)
        assertNull(noticeArmed(p2, 1)?.takeIf { it < at(4, 0, 0) })
    }

    /** "Once a week" is the nearest Minhad has to a one-time alarm: skipped, it rings the week after, notice and all. */
    @Test fun anAlarmOfOneDayOfTheWeekSkippedRingsTheWeekAfter() {
        val wednesday = PrayerAlarm(3, Prayer.FAJR, 15, after = false, days = 0b0000100)      // 05:15 on Wednesdays
        val phone = SimPhone(at(2, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(wednesday)
        phone.arm()
        assertEquals(at(2, 4, 45), noticeArmed(phone, 3))
        phone.run(at(2, 4, 45))
        phone.nowMs = at(2, 4, 50)
        press(phone, 3, "Dismiss")
        assertEquals(at(9, 5, 15), phone.armedForAlarm(3))
        assertEquals(at(9, 4, 45), noticeArmed(phone, 3))
        phone.keepNotifications = false
        phone.run(at(9, 6, 0))
        assertEquals(listOf(at(9, 5, 15)), rings(phone, 3))
    }

    @Test fun lessThanThirtyMinutesAwayAtOnceButNotInTheLastMinute() {
        for ((madeAt, expected) in listOf(at(0, 4, 45) to true, at(0, 4, 58, 30) to true, at(0, 4, 59, 30) to false, at(0, 4, 59, 59) to false)) {
            val phone = SimPhone(madeAt)
            phone.app.config = config(fajr)
            phone.arm()
            assertEquals("made at ${java.time.Instant.ofEpochMilli(madeAt)}", expected, noticesPosted(phone, 1) == listOf(madeAt))
            assertNull(noticeArmed(phone, 1))
            phone.run(at(0, 5, 1))
            assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
            assertEquals(if (expected) 1 else 0, noticesPosted(phone, 1).size)
            SimPhone.reset()
        }
    }

    @Test fun aRestartBeforeOrAfterTheNoticeAndBeforeTheFirstUnlock() {
        val boot = { n: Int -> android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, n) }
        boot(1)
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        // Restarted at 04:10, before the first unlock: armed again from the copy kept for that moment.
        phone.nowMs = at(0, 4, 10)
        boot(2)
        phone.restart(Intent.ACTION_LOCKED_BOOT_COMPLETED, unlocked = false)
        assertEquals(at(0, 4, 30), noticeArmed(phone, 1))
        phone.run(at(0, 4, 30))
        assertEquals("Upcoming alarm", notice(1)?.title)
        // Restarted at 04:40 (a restart empties the shade): the notice is back, once.
        phone.nowMs = at(0, 4, 40)
        nm.cancelAll()
        boot(3)
        phone.restart()
        assertEquals("Upcoming alarm", notice(1)?.title)
        phone.arm()
        assertEquals(1, nm.activeNotifications.count { it.id == AlertNotifications.upcomingId(1) })
        // Put away with Keep (a notice from before the update), it does not come back after a restart.
        nm.cancel(AlertNotifications.upcomingId(1))
        legacy(phone, UpcomingAlarms.ACTION_KEEP, 1, 0, at(0, 5, 0))
        nm.cancelAll(); boot(4)
        phone.restart()
        assertNull(notice(1))
        phone.run(at(0, 5, 0))
        assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
        // Dismissed, then a restart: nothing comes back to the shade, and the ring stays skipped.
        phone.run(at(1, 4, 30))
        phone.nowMs = at(1, 4, 31)
        press(phone, 1, "Dismiss")
        nm.cancelAll(); boot(5)
        phone.restart()
        assertNull(notice(1))
        phone.run(at(1, 6, 0))
        assertEquals(listOf(at(0, 5, 0)), rings(phone, 1))
    }

    @Test fun aClockOrTimeZoneChangeMovesTheNotice() {
        val phone = SimPhone(at(0, 3, 0))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.arm()
        assertEquals(at(0, 4, 30), noticeArmed(phone, 1))
        // The clock set forward to 04:45: the notice at once (its own alarm, now past, is not needed).
        phone.nowMs = at(0, 4, 45)
        phone.system(Intent.ACTION_TIME_CHANGED)
        assertEquals("5:00 AM · Wake up · 30 minutes before Fajr", notice(1)?.text)
        assertNull(noticeArmed(phone, 1))
        phone.run(at(0, 5, 0))
        // The traveller lands in London (place and zone change): the notice follows London's Fajr, half an hour before.
        val london = SimPhone.LONDON.copy(alerts = AlertSettings(enabled = false, alarms = listOf(fajr)))
        phone.app.config = london
        phone.system(Intent.ACTION_TIMEZONE_CHANGED)
        val ring = AlarmPlanner.next(london, fajr, phone.now)!!
        assertEquals(ring.at.toEpochMilli() - 30 * minute, noticeArmed(phone, 1))
        assertNull("Dubai's is gone", notice(1))
    }

    /** London across both changes of the clocks: each ring's notice half an hour of real time before it. */
    @Test fun daylightSavingInLondon() {
        for (start in listOf(LocalDate.of(2027, 3, 24), LocalDate.of(2027, 10, 27))) {
            val alarm = PrayerAlarm(1, Prayer.FAJR, 45, after = false)
            val phone = SimPhone(SimPhone.at(start, 12, 0, "Europe/London"))
            phone.app.config = SimPhone.LONDON.copy(alerts = AlertSettings(enabled = false, alarms = listOf(alarm)))
            phone.arm()
            phone.run(SimPhone.at(start.plusDays(8), 12, 0, "Europe/London"))
            val r = rings(phone, 1)
            assertEquals(8, r.size)
            assertEquals(r.map { it - 30 * minute }, noticesPosted(phone, 1))
            // (The ring is the planner's: 45 minutes before that day's Fajr, in real time, the change of the clocks or not.)
            for (t in r) assertEquals(Duration.ofMinutes(45), Duration.between(java.time.Instant.ofEpochMilli(t),
                SimPhone.LONDON.day(java.time.Instant.ofEpochMilli(t).plus(Duration.ofMinutes(45)).atZone(SimPhone.LONDON.zone).toLocalDate()).instant(Prayer.FAJR)))
            SimPhone.reset()
        }
    }

    /** Without "Alarms & reminders" the notice is armed inexactly and brought forward by the wake-ups: before the ring still. */
    @Test fun withoutExactAlarmsItStillComesBeforeTheRingAndTheHistorySaysSo() {
        val phone = SimPhone(at(0, 1, 0), exact = false)
        phone.app.config = config(fajr)
        phone.arm()
        assertTrue(phone.armed.any { phone.intentOf(it).action == AlertScheduler.ACTION_REARM })
        phone.run(at(0, 5, 20), lateMs = 9 * minute)
        val posted = noticesPosted(phone, 1).single()
        assertTrue("posted ${java.time.Instant.ofEpochMilli(posted)}", posted in at(0, 4, 30)..at(0, 4, 59))
        // A skip without exact alarms is recorded as such.
        val p2 = SimPhone(at(1, 4, 40), exact = false)
        p2.keepNotifications = true
        p2.app.config = config(fajr)
        p2.arm()
        press(p2, 1, "Dismiss")
        assertFalse(history(p2).single().exactAlarms)
    }

    @Test fun aSkipThatCannotBeWrittenLeavesTheNoticeAndTheAlarm() {
        val phone = SimPhone(at(0, 4, 40))
        phone.keepNotifications = true
        phone.app.config = config(fajr)
        phone.app.canWrite = false
        phone.arm()
        press(phone, 1, "Dismiss")
        assertNull(skipDate(phone, 1))
        assertEquals("Upcoming alarm", notice(1)?.title)
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        assertTrue(history(phone).isEmpty())
        // Pressed on a notice whose alarm was deleted meanwhile: it only goes.
        phone.app.canWrite = true
        phone.app.config = config()
        press(phone, 1, "Dismiss")
        assertNull(notice(1))
    }

    @Test fun inTheLanguageDigitsAndClockChosen() {
        val phone = SimPhone(at(0, 4, 40))
        phone.keepNotifications = true
        phone.app.config = config(fajr.copy(label = "")).copy(language = "ar", arabicDigits = true)
        phone.arm()
        val n = notice(1)!!
        assertEquals("منبه قادم", n.title)
        assertTrue(n.text!!, n.text!!.startsWith("٥:٠٠ ص") && n.text!!.contains("الفجر") && n.text!!.contains("٣٠"))
        assertEquals(listOf("إلغاء"), n.buttons)
        for (t in listOf(n.title, n.text) + n.buttons) assertFalse(t, Regex("[A-Za-z0-9,]").containsMatchIn(t!!))
        press(phone, 1, "إلغاء")
        assertNull(notice(1))
        assertEquals(day0, skipDate(phone, 1))
        // English with a 24-hour clock; and another of the eleven (Turkish).
        val p2 = SimPhone(at(1, 4, 40))
        p2.keepNotifications = true
        p2.app.config = config(fajr).copy(use24h = true)
        p2.arm()
        assertTrue(notice(1)!!.text!!, notice(1)!!.text!!.startsWith("05:00 · Wake up"))
        p2.app.config = config(fajr.copy(minutes = 25)).copy(language = "tr", use24h = true)
        p2.arm()
        assertEquals("Yaklaşan alarm", notice(1)?.title)
        assertTrue(notice(1)!!.text!!, notice(1)!!.text!!.startsWith("05:05 · "))
        assertEquals(listOf("Kapat"), notice(1)?.buttons)
    }

    /** The watch does not ring the alarms, so it arms no notice and shows none. */
    @Test fun aDeviceThatDoesNotRingAlarmsHasNoNotices() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.rings = false
        phone.app.config = config(fajr)
        phone.arm()
        assertNull(noticeArmed(phone, 1))
        phone.run(at(0, 6, 0))
        assertTrue(phone.notes.none { it.channel == AlertNotifications.CHANNEL_UPCOMING })
        assertTrue(rings(phone, 1).isEmpty())
        // On the phone, an alarm that is itself only a notification has none either: it does not ring.
        val p2 = SimPhone(at(1, 4, 0))
        p2.app.config = config(fajr.copy(sound = com.noor.prayer.alerts.AlarmSound.NOTIFICATION))
        p2.arm()
        assertNull(noticeArmed(p2, 1))
        p2.run(at(1, 5, 1))
        assertEquals(listOf(AlertNotifications.alarmId(1)), p2.notes.map { it.id })
    }
}
