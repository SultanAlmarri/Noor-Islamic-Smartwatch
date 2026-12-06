package com.noor.alerts

import android.content.Intent
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * (0.33 review) The ringing screen's "Stop alarm" on a snoozed alarm: through the service, after the Snooze it follows,
 * the snooze is cancelled as its note's Dismiss cancels it (nothing armed, nothing kept for a restart, the note gone),
 * and the alarm does not ring again. A cancel that comes before the snooze's note is posted leaves no note behind.
 * Whatever is sounding meanwhile is not touched.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class CancelSnoozeTest {
    /** The services a test started: stopped after it, so nothing still sounds (a static [AdhanService.nowPlaying]) in the next test. */
    private val started = ArrayList<org.robolectric.android.controller.ServiceController<AdhanService>>()

    @After fun reset() {
        started.asReversed().forEach { runCatching { it.destroy() } }
        SimPhone.reset()
    }

    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val dates = (-2L..5L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")
    private fun snoozeArmed(phone: SimPhone) = phone.armed.any { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) }
    private fun snoozedNotes(phone: SimPhone) = phone.notes.filter { it.text.startsWith("Snoozed until") }

    @Test fun stopAlarmOnASnoozedAlarmCancelsItsSnooze() {
        val alarm = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 10)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings(enabled = true, alarms = listOf(alarm)))
        phone.arm()
        phone.run(at(0, 5, 0))
        val req = phone.rang.single { it.alarmId == 1 }.request

        // It rings; the screen is told which snooze it would make.
        val ring = File("/data/ok/ring.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(ring.absolutePath), ShadowMediaPlayer.MediaInfo(9_000, 0))
        val service = Robolectric.buildService(AdhanService::class.java, req.copy(source = SoundSource.LocalFile(ring)).toIntent(phone.app)).create().startCommand(0, 1).also { started += it }.get()
        val slot = AdhanService.nowPlaying.value!!.snoozeSlot
        assertEquals("a saved alarm's snooze is its own", 1, slot)

        // Snooze at 05:01, then, from the screen, Stop alarm.
        phone.nowMs = at(0, 5, 1)
        service.onStartCommand(Intent(phone.app, AdhanService::class.java).setAction(AdhanService.ACTION_SNOOZE), 0, 2)
        phone.settle()
        assertTrue("snoozed: armed again", snoozeArmed(phone))
        assertEquals("with its note", 1, snoozedNotes(phone).size)
        AdhanService.cancelSnooze(phone.app, slot)
        val cancel = shadowOf(phone.app).nextStartedService
        assertNotNull(cancel)
        assertEquals(AdhanService.ACTION_CANCEL_SNOOZE, cancel.action)
        started += Robolectric.buildService(AdhanService::class.java, cancel).create().startCommand(0, 3)
        phone.notes.clear()
        phone.settle()
        assertTrue("nothing armed for the snooze", !snoozeArmed(phone))
        assertTrue("no note left", snoozedNotes(phone).isEmpty())
        // A restart does not bring it back, and it does not ring at 05:11.
        phone.nowMs = at(0, 5, 5); phone.restart()
        phone.run(at(0, 5, 30))
        assertEquals(listOf(at(0, 5, 0)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })

        // Cancelled before the snooze's note could be posted (its settings read off the main thread): no note behind.
        phone.nowMs = at(1, 5, 1)
        AlertScheduler.snooze(phone.app, req)
        AlertScheduler.cancelSnooze(phone.app, AlertScheduler.snoozeSlot(req))
        phone.notes.clear()
        phone.settle()
        assertTrue("no note left by a snooze cancelled at once", snoozedNotes(phone).isEmpty())
        assertTrue(!snoozeArmed(phone))
    }

    @Test fun cancellingASnoozeTouchesNothingThatSounds() {
        val file = File("/data/ok/adhan.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        val app = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
        val adhan = PlayRequest(AlertNotifications.idFor(Prayer.MAGHRIB), "Time for Maghrib", "6:20 PM · Dubai", 1_000L, null, "Stop",
            SoundSource.LocalFile(file), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true)
        val service = Robolectric.buildService(AdhanService::class.java, adhan.toIntent(app)).create().startCommand(0, 1).also { started += it }.get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        service.onStartCommand(Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_CANCEL_SNOOZE).putExtra("slot", 1), 0, 2)
        assertEquals(Prayer.MAGHRIB, AdhanService.nowPlaying.value?.prayer)
        assertNotNull("the Adhan plays on", AdhanService.progress)
    }
}
