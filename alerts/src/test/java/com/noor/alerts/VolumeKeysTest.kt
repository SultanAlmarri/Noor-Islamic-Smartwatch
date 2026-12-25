package com.noor.alerts

import android.content.pm.PackageManager
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/** (Trial, 25 December 2026) A volume key given to Minhad by Android, no window of its own having it ([VolumeKeys]). */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class VolumeKeysTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    private fun request(alarm: Int, snooze: Int): PlayRequest {
        val f = File("/data/ok/sound.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        return PlayRequest(notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Asr", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop",
            source = SoundSource.LocalFile(f), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true, logId = 0L,
            fallback = null, fallbackNote = null, failedNote = null, alarmId = alarm, snoozeMinutes = snooze, snoozeLabel = if (snooze > 0) "Snooze" else null)
    }

    private fun ring(req: PlayRequest): ServiceController<AdhanService> =
        Robolectric.buildService(AdhanService::class.java, req.toIntent(app)).create().startCommand(0, 1).also { ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); asked() }

    private fun asked(): List<String?> = generateSequence { shadowOf(app).nextStartedService }.map { it.action }.toList()

    @Test fun aKeyStopsTheAdhanAndTheSessionGoesWithTheSound() {
        val c = ring(request(alarm = 0, snooze = 0)); val s = c.get()
        val keys = s.keys
        assertNotNull("it listens while the Adhan rings", keys)
        keys!!.provider.onAdjustVolume(0)
        assertEquals("a key's release asks nothing", emptyList<String?>(), asked())
        keys.provider.onAdjustVolume(-1)
        assertEquals(listOf<String?>(AdhanService.ACTION_STOP), asked())
        s.onStartCommand(android.content.Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_STOP), 0, 2)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertNull("and no longer once it is stopped", s.keys)
        keys.provider.onAdjustVolume(1)
        assertEquals("a late key asks nothing", emptyList<String?>(), asked())
        c.destroy()
    }

    @Test fun anAlarmSnoozesOrStopsAsOnItsScreen() {
        var c = ring(request(alarm = 1, snooze = 5))
        c.get().keys!!.provider.onAdjustVolume(1)
        assertEquals(listOf<String?>(AdhanService.ACTION_SNOOZE), asked())
        c.destroy(); assertNull(c.get().keys)
        c = ring(request(alarm = 1, snooze = 0))
        c.get().keys!!.provider.onAdjustVolume(-1)
        assertEquals(listOf<String?>(AdhanService.ACTION_STOP), asked())
        c.destroy()
    }

    @Test fun neverOnAWatch() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)
        val c = ring(request(alarm = 0, snooze = 0))
        assertNull(c.get().keys)
        c.destroy()
    }
}
