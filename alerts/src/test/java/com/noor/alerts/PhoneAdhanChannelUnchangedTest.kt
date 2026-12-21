package com.noor.alerts

import android.app.NotificationManager
import android.os.Vibrator
import com.noor.prayer.Prayer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowVibrator
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (Wear alerts audit, 16 December 2026) The watch's playing notification now vibrates through a channel of its own
 * ([AlertNotifications.CHANNEL_ADHAN_BUZZ], [AlertHost.buzzingNotice]), since Wear OS 6 brings up only a notification that
 * vibrates. The phone is untouched: no such channel, the quiet Adhan channel, and the player's own single vibration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class PhoneAdhanChannelUnchangedTest {
    @Test fun thePhoneKeepsTheQuietChannelAndThePlayersVibration() {
        val app = RuntimeEnvironment.getApplication()
        AlertNotifications.ensureChannels(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        assertNull("no vibrating Adhan channel on the phone", nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN_BUZZ))
        assertFalse(AlertNotifications.canBuzz(app))

        val f = File("/data/ok/adhan_asr.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        val req = PlayRequest(notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "3:16 PM · Dubai", atMs = 0L,
            detail = null, stopLabel = "Stop", source = SoundSource.LocalFile(f), volumePercent = 60, gradualSeconds = 0, maxSeconds = 0,
            vibrate = true, keepNotification = true, logId = 0L, fallback = null, fallbackNote = null, failedNote = null)
        ShadowVibrator.reset()
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(req.toIntent(app), 0, 1); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        val n = shadowOf(c.get()).lastForegroundNotification
        assertEquals(AlertNotifications.CHANNEL_ADHAN, n.channelId)
        // (Both devices may sound for the same prayer: the phone's notice is never bridged to the watch as a second
        // heads-up, nor the watch's to the phone.)
        assertTrue("local only: not bridged to the watch", n.flags and android.app.Notification.FLAG_LOCAL_ONLY != 0)
        assertArrayEquals("the player vibrates, once, as before", AlertNotifications.BUZZ_PATTERN,
            shadowOf(app.getSystemService(Vibrator::class.java)).pattern)
        c.destroy()
    }
}
