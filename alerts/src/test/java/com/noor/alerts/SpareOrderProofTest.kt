package com.noor.alerts

import android.app.AlarmManager
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** (A proof for one run, not to be kept.) */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class SpareOrderProofTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private fun seen(forget: Boolean): Int {
        RingNet.forgetProcess()
        RingNet.end(app, byUser = true) // an earlier test's Stop, at the moment this test's clock begins
        if (forget) RingNet.forgetProcess()
        app.alarmClock = true
        org.robolectric.shadows.ShadowAlarmManager.setAutoSchedule(false)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        app.config = WatchConfig(point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
            profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0,
            language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L).copy(alerts = AlertSettings(enabled = true))
        kotlinx.coroutines.runBlocking { AlertScheduler.reschedule(app) }
        val file = java.io.File("/data/ok/adhan_four_minutes.ogg")
        org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(file.absolutePath),
            org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(240_000, 0))
        val req = PlayRequest(notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Asr", body = "", atMs = 0L, detail = null, stopLabel = "Stop",
            source = SoundSource.LocalFile(file), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true)
        val service = org.robolectric.Robolectric.buildService(AdhanService::class.java).create()
        service.get().onStartCommand(req.toIntent(app), 0, 1)
        var seen = 0
        repeat(238) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            seen += am.scheduledAlarms.count { shadowOf(it.operation).savedIntent.action == RingNet.ACTION }
        }
        service.destroy()
        return seen
    }
    @Test fun withTheStopRemembered() = assertEquals("the red of 51905827653", 0, seen(forget = false))
    @Test fun asANewProcess() = seen(forget = true).let { assertTrue("$it", it > 200) }
}
