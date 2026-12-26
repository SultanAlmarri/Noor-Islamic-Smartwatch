package com.noor.alerts

import android.app.AlarmManager
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * (0.33, battery) How often the prayer alerts wake the phone in a day: once per alert the user has on, once per
 * reminder, nothing else. Each alarm, as it fires, re-arms the rest at the same times (no extra wakeup); nothing is
 * armed while the alerts are off. Robolectric's AlarmManager, and the planner walked through a whole day.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlertWakeupsTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )

    /** The alarms the planner fires in the 24 hours from [from], each delivered on its time and then re-planned. */
    private fun day(config: WatchConfig, alerts: AlertSettings, from: Instant): List<Pair<Instant, String>> {
        val handled = HashSet<Pair<Prayer, LocalDate>>()
        val reminded = HashSet<Pair<Instant, Boolean>>()
        val fired = ArrayList<Pair<Instant, String>>()
        var now = from
        val end = from.plusSeconds(86_400)
        while (true) {
            val plan = AlertPlanner.plan(config, alerts, AlertDevice.PHONE, now, { p, d -> (p to d) in handled })
            val rem = (AlertPlanner.reminders(config, alerts, AlertDevice.PHONE, now) + AlertPlanner.afterReminders(config, alerts, AlertDevice.PHONE, now))
                .filter { (it.remindAt to it.after) !in reminded && !it.remindAt.isBefore(now) }
            val a = plan.minByOrNull { it.at }
            val r = rem.minByOrNull { it.remindAt }
            val next = listOfNotNull(a?.at, r?.remindAt).minOrNull() ?: break
            if (next.isAfter(end)) break
            if (a != null && a.at == next) { handled += a.prayer to a.date; fired += next to a.prayer.name }
            else { reminded += r!!.remindAt to r.after; fired += next to "reminder ${r.prayer}${if (r.after) " after" else ""}" }
            now = next.plusSeconds(1)
        }
        return fired
    }

    @Test fun onePerAlertAndReminderAndNothingElse() = runBlocking {
        app.alarmClock = true
        // (0.36) With exact alarms (Robolectric's default is without); without, below.
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        val midnight = ZonedDateTime.of(2026, 12, 1, 0, 0, 0, 0, java.time.ZoneId.of("Asia/Dubai")).toInstant()

        // The defaults: the five prayers, Shuruq off.
        val on = AlertSettings(enabled = true)
        assertEquals(5, day(dubai, on, midnight).size)
        app.config = dubai.copy(alerts = on)
        AlertScheduler.reschedule(app)
        assertEquals(5, am.scheduledAlarms.size)
        // All of them alarm-clock alarms (they wake the phone; Robolectric records them as RTC_WAKEUP).
        assertTrue(am.scheduledAlarms.all { it.type == AlarmManager.RTC_WAKEUP })
        // Re-arming again (each alarm re-arms the rest as it fires) adds none.
        AlertScheduler.reschedule(app)
        assertEquals(5, am.scheduledAlarms.size)

        // A reminder 15 minutes before each: ten wakeups a day.
        val reminders = on.copy(reminderMinutes = 15)
        assertEquals(10, day(dubai, reminders, midnight).size)
        app.config = dubai.copy(alerts = reminders)
        AlertScheduler.reschedule(app)
        assertEquals(10, am.scheduledAlarms.size)

        // Shuruq too: six, and its reminder.
        val shuruq = reminders.with(Prayer.SHURUQ, reminders.alert(Prayer.SHURUQ).copy(enabled = true))
        assertEquals(12, day(dubai, shuruq, midnight).size)

        // Off: nothing armed, nothing wakes the phone.
        app.config = dubai.copy(alerts = on.copy(enabled = false))
        AlertScheduler.reschedule(app)
        assertEquals(0, am.scheduledAlarms.size)
        assertEquals(0, day(dubai, on.copy(enabled = false), midnight).size)

        // (0.36) Without exact alarms: one wake-up more at a time, which re-arms the rest shortly before the next is due
        // (the price of not missing them; `AlertPlanner.wakeAt`), and none once the alerts are off.
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        app.config = dubai.copy(alerts = on)
        AlertScheduler.reschedule(app)
        AlertScheduler.reschedule(app)
        assertEquals(6, am.scheduledAlarms.size)
        assertEquals(1, am.scheduledAlarms.count { shadowOf(it.operation).savedIntent.action == AlertScheduler.ACTION_REARM })
        app.config = dubai.copy(alerts = on.copy(enabled = false))
        AlertScheduler.reschedule(app)
        assertEquals(0, am.scheduledAlarms.size)
    }

    /**
     * (25 December 2026) The spare alarm under a ring ([RingNet]) wakes nothing in a ring that goes as it should: it is
     * moved on before it is due, every time, and gone when the ring ends.
     */
    @Test fun aRingsSpareAlarmNeverComesDue() = runBlocking {
        // (26 December 2026) As in a new process: every test's clock begins at the same moment, so the Stop of an earlier test, which
        // [RingNet] remembers, could be this ring's, and it then had no spare at all (seen once, by the order the classes ran in).
        RingNet.forgetProcess()
        app.alarmClock = true
        org.robolectric.shadows.ShadowAlarmManager.setAutoSchedule(false)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        app.config = dubai.copy(alerts = AlertSettings(enabled = true))
        AlertScheduler.reschedule(app)
        assertEquals(5, am.scheduledAlarms.size)
        val file = java.io.File("/data/ok/adhan_four_minutes.ogg")
        org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(file.absolutePath),
            org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(240_000, 0))
        val req = PlayRequest(notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Asr", body = "", atMs = 0L, detail = null, stopLabel = "Stop",
            source = SoundSource.LocalFile(file), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true)
        val service = org.robolectric.Robolectric.buildService(AdhanService::class.java).create()
        service.get().onStartCommand(req.toIntent(app), 0, 1)
        fun spares() = am.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == RingNet.ACTION }
        var seen = 0
        repeat(238) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            for (a in spares()) { seen++; assertTrue("due ${it} s in", a.triggerAtTime > android.os.SystemClock.elapsedRealtime()) }
        }
        assertTrue("it stood there ($seen)", seen > 200)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(10, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("nothing of it left", 0, spares().size)
        assertEquals(5, am.scheduledAlarms.size)
        service.destroy(); Unit
    }
}
