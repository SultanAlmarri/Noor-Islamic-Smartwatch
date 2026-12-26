package com.noor.alerts

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * (26 December 2026, from a first-time user's walk) A touch on a notice goes back to the home screen that is there and closes what
 * stands on it: until then a second one came on top of a page left open there, and Back showed that old page. Also where Android still
 * keeps the touch an older version made: its extras are renewed at an update, its flags never. What a sounding Adhan's notice does
 * besides stays as it was: its full screen, its Stop, its Snooze. While it sounds a touch on it opens the ringing screen, with the
 * large Stop, as Android's own clock and the watch do: the app, which it opened until then, has none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class NoticeOpensTheAppTest {
    @After fun reset() = SimPhone.reset()

    private val app get() = RuntimeEnvironment.getApplication() as TestHostApp
    private val old = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    private val want = old or Intent.FLAG_ACTIVITY_CLEAR_TOP
    private val how = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    // (Android 13: from 14 on a simulated phone gives no app the full screen.)
    @Test @Config(sdk = [33]) fun whileItSoundsAndAfterwards() {
        val before = PendingIntent.getActivity(app, 0, app.launchIntent(app).addFlags(old), how)
        AlertNotifications.ensureChannels(app)
        val adhan = AlertNotifications.playing(app, "Dhuhr", "12:18 PM", Instant.now(), null, "Stop")
        val alarm = AlertNotifications.playing(app, "Wake", "5:10 AM", Instant.now(), null, "Stop", snoozeLabel = "Snooze")
        AlertNotifications.post(app, 77, AlertNotifications.CHANNEL_SILENT, "Asr", "3:18 PM", Instant.now())
        val note = app.getSystemService(NotificationManager::class.java).activeNotifications.single { it.id == 77 }.notification
        val i = shadowOf(note.contentIntent).savedIntent
        assertEquals("a prayer's note opens the app", app.launchIntent(app).action, i.action)
        assertEquals("a prayer's note goes back to the home screen that is there", want, i.flags and want)
        for ((name, n) in listOf("the Adhan" to adhan, "the alarm" to alarm)) {
            val touch = shadowOf(n.contentIntent).savedIntent
            assertEquals("$name: a touch opens the ringing screen", app.adhanScreen(app).action, touch.action)
            assertEquals("$name: which has a task of its own", Intent.FLAG_ACTIVITY_NEW_TASK, touch.flags)
            assertEquals("$name: and is told that it was touched, to be there at once", true, touch.getBooleanExtra("com.noor.alerts.TOUCHED", false))
            // (Not the touch's: Android opens this one by itself, and it may wait out of sight for its scene.)
            assertEquals("$name: its full screen was not touched", false, shadowOf(n.fullScreenIntent).savedIntent.hasExtra("com.noor.alerts.TOUCHED"))
        }
        for ((name, n) in listOf("the Adhan" to adhan, "the alarm" to alarm)) {
            val full = shadowOf(n.fullScreenIntent).savedIntent
            assertEquals("$name: its full screen as it was", Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION, full.flags)
            val stop = shadowOf(n.actions.last().actionIntent).savedIntent
            assertEquals("$name: its Stop as it was", AdhanService.ACTION_STOP, stop.action)
        }
        assertEquals(old, shadowOf(before).savedIntent.flags and want)
    }

    /**
     * (The same day) A prayer's notice opens Today, not the page left open in the app; an alarm's opens the app as it was left; one that
     * still sounds, its ringing screen. All made before any is looked at: Android takes two touches with one number for the same one, and
     * the last made would speak for both.
     */
    @Test fun aPrayersOpensTodayAnAlarmsTheAppAsItIs() {
        AlertNotifications.ensureChannels(app)
        val now = Instant.now(); val day = LocalDate.of(2026, 12, 26)
        val posted = listOf("the prayer's note" to AlertNotifications.idFor(Prayer.ASR), "the reminder" to AlertNotifications.reminderId(Prayer.ASR), "the prayer's backup" to AlertNotifications.idFor(Prayer.ISHA),
            "the alarm's note" to AlertNotifications.alarmId(1), "the alarm's own note" to AlertNotifications.alarmId(2), "the alarm's backup" to AlertNotifications.alarmId(3), "the snoozed alarm" to AlertNotifications.snoozedId(4))
        AlertNotifications.post(app, posted[0].second, AlertNotifications.CHANNEL_SILENT, "Asr", "3:18 PM", now)
        AlertNotifications.postReminder(app, SimPhone.DUBAI, com.noor.prayer.alerts.DueReminder(Prayer.ASR, day, now.plusSeconds(900), 15))
        AlertNotifications.postBackup(app, posted[2].second, "Isha", "6:59 PM", now, null)
        AlertNotifications.post(app, posted[3].second, AlertNotifications.CHANNEL_SILENT, "Wake", "5:10 AM", now)
        AlertNotifications.postAlarmNote(app, 2, "Wake", "5:10 AM", now)
        AlertNotifications.postAlarmBackup(app, posted[5].second, "Wake", "5:10 AM", now, null)
        AlertNotifications.postSnoozed(app, 4, "Wake", "Snoozed until 5:20 AM", now.plusSeconds(600), "Dismiss")
        val there = app.getSystemService(NotificationManager::class.java).activeNotifications.associate { it.id to it.notification }
        val adhan = AlertNotifications.playing(app, "Dhuhr", "12:18 PM", now, null, "Stop")
        val alarm = AlertNotifications.playing(app, "Wake", "5:10 AM", now, null, "Stop", alarm = true)
        val seen = (posted.map { (name, id) -> name to there[id] } + ("the Adhan" to adhan) + ("the alarm" to alarm))
            .joinToString("\n") { (name, n) -> "$name: ${if (n == null) "not there" else shadowOf(n.contentIntent).savedIntent.let { if (it.action == app.adhanScreen(app).action) "the ringing screen" else it.getStringExtra("open") }}" }
        assertEquals("""the prayer's note: today
the reminder: today
the prayer's backup: today
the alarm's note: null
the alarm's own note: null
the alarm's backup: null
the snoozed alarm: null
the Adhan: the ringing screen
the alarm: the ringing screen""", seen)
    }

    @Test fun anUpcomingAlarm() {
        val before = PendingIntent.getActivity(app, 5, app.alarmsIntent(app).addFlags(old), how)
        val day = LocalDate.of(2027, 3, 1)
        val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
        val phone = SimPhone(SimPhone.at(day, 3, 0, "Asia/Dubai"))
        phone.keepNotifications = true
        phone.app.config = SimPhone.DUBAI.copy(official = SimPhone.table((-3L..30L).map { day.plusDays(it) }) { times },
            alerts = AlertSettings(enabled = false, alarms = listOf(PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up"))))
        phone.arm()
        phone.run(SimPhone.at(day, 4, 30, "Asia/Dubai"))
        val n = app.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.id == AlertNotifications.upcomingId(1) }
        assertNotNull("the notice is there", n)
        val i = shadowOf(n!!.notification.contentIntent).savedIntent
        assertEquals("it opens the alarms", app.alarmsIntent(app).action, i.action)
        assertEquals("it goes back to the home screen that is there", want, i.flags and want)
        assertEquals(old, shadowOf(before).savedIntent.flags and want)
    }
}
