package com.noor.alerts

import android.app.NotificationManager
import android.service.notification.StatusBarNotification
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (15 December 2026) The "Upcoming alarm" notice's lead time is the user's, as in Samsung's Clock ("Tap Upcoming alarm
 * notification to choose the number of minutes before an upcoming alarm": Galaxy S22 User Guide, p. 76): 5, 10, 15 or
 * 30 minutes ([AlertSettings.alarmNoticeMinutes]), for every alarm. On a simulated phone ([SimPhone]), alarm at 05:00.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class UpcomingLeadTest {
    @After fun reset() = SimPhone.reset()

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val dates = (-3L..10L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")
    private val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up")     // 05:00 every day
    private val asr = PrayerAlarm(2, Prayer.ASR, 30, after = false, label = "Asr")          // 15:00 every day
    private fun config(lead: Int?) = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times },
        alerts = AlertSettings(enabled = false, alarms = listOf(fajr, asr)).let { if (lead == null) it else it.copy(alarmNoticeMinutes = lead) })

    private fun noticeArmed(phone: SimPhone, id: Int): Long? = phone.armed.firstOrNull { phone.intentOf(it).let { i ->
        i.action == UpcomingAlarms.ACTION_UPCOMING && i.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) == id } }?.triggerAtTime
    private fun notice(id: Int): StatusBarNotification? = nm.activeNotifications.firstOrNull { it.id == AlertNotifications.upcomingId(id) }
    /** The steps at which alarm [id]'s notice was in the shade ([SimPhone.notes] lists it at every step it is there). */
    private fun posted(phone: SimPhone, id: Int) = phone.notes.filter { it.id == AlertNotifications.upcomingId(id) }.map { it.nowMs }.distinct()

    @Test fun eachChoiceIsHonouredForEveryAlarm() {
        for (lead in AlertSettings.ALARM_NOTICE_CHOICES) {
            SimPhone.reset()
            nm.cancelAll()
            val phone = SimPhone(at(0, 3, 0))
            phone.keepNotifications = true
            phone.app.config = config(lead)
            phone.arm()
            assertEquals("lead $lead", at(0, 5, 0) - lead * 60_000L, noticeArmed(phone, 1))
            assertEquals("lead $lead, the other alarm too", at(0, 15, 0) - lead * 60_000L, noticeArmed(phone, 2))
            phone.run(at(0, 5, 0) - lead * 60_000L - 1)
            assertNull("lead $lead: not early", notice(1))
            phone.run(at(0, 5, 0) - lead * 60_000L)
            assertNotNull("lead $lead: posted", notice(1))
            assertEquals(listOf(at(0, 5, 0) - lead * 60_000L), posted(phone, 1))
            // Its text and button are those of every lead.
            assertEquals(listOf("Dismiss"), notice(1)!!.notification.actions.map { it.title.toString() })
        }
    }

    @Test fun settingsWrittenBeforeHaveThirtyMinutes() {
        val old = AlertSettings(enabled = true, alarms = listOf(fajr)).encode()
        assertEquals(30, AlertSettings.decode(old).alarmNoticeMinutes)
        val phone = SimPhone(at(0, 3, 0))
        phone.app.config = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings.decode(old).copy(enabled = false))
        phone.arm()
        assertEquals(at(0, 4, 30), noticeArmed(phone, 1))
    }

    @Test fun aChangeMovesTheNoticeStillToCome() {
        val phone = SimPhone(at(0, 3, 0))
        phone.app.config = config(30)
        phone.arm()
        assertEquals(at(0, 4, 30), noticeArmed(phone, 1))
        phone.app.config = config(10)
        phone.arm()
        assertEquals(at(0, 4, 50), noticeArmed(phone, 1))
        assertEquals(at(0, 14, 50), noticeArmed(phone, 2))
        phone.app.config = config(5)
        phone.arm()
        assertEquals(at(0, 4, 55), noticeArmed(phone, 1))
    }

    @Test fun aNoticeShownForTheOldTimeIsReplaced() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(30)
        phone.arm()
        phone.run(at(0, 4, 30))
        assertNotNull("the 30-minute notice", notice(1))
        // At 04:35 the user chooses 5 minutes: the notice is too early for that; it goes and comes again at 04:55.
        phone.run(at(0, 4, 35))
        phone.app.config = config(5)
        phone.arm()
        assertNull("gone: it is not yet 5 minutes before", notice(1))
        assertEquals(at(0, 4, 55), noticeArmed(phone, 1))
        phone.run(at(0, 4, 55))
        assertNotNull("again at 04:55", notice(1))
        assertEquals(listOf(at(0, 4, 30), at(0, 4, 55)), posted(phone, 1))
        // The alarm still rings at 05:00, and the notice goes with it.
        phone.run(at(0, 5, 0))
        assertEquals(listOf(at(0, 5, 0)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        assertNull(notice(1))
    }

    @Test fun aLongerLeadWithLessTimeToGoPostsItNow() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(5)
        phone.arm()
        phone.run(at(0, 4, 40))
        assertNull(notice(1))
        // 20 minutes to go and 30 chosen now: it comes at once, as for an alarm made late.
        phone.app.config = config(30)
        phone.arm()
        assertNotNull(notice(1))
        assertEquals(listOf(at(0, 4, 40)), posted(phone, 1))
        assertNull("nothing left armed for it", noticeArmed(phone, 1))
    }

    @Test fun aShorterLeadLeavesANoticeAlreadyInItsTimeAlone() {
        val phone = SimPhone(at(0, 4, 0))
        phone.keepNotifications = true
        phone.app.config = config(30)
        phone.arm()
        phone.run(at(0, 4, 57))
        assertNotNull(notice(1))
        val shown = UpcomingAlarms.shown(app, 1)
        // 3 minutes to go, 5 chosen: the notice is in its time for 5 too; it stays as it was, nothing armed again.
        phone.app.config = config(5)
        phone.arm()
        assertNotNull(notice(1))
        assertEquals(shown, UpcomingAlarms.shown(app, 1))
        assertNull(noticeArmed(phone, 1))
    }
}
