package com.noor.alerts

import android.app.NotificationManager
import android.content.Intent
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * (0.32 bug hunt) Stop pressed in the moment between the Adhan's notification and its sound (the service waits up to a
 * second for Android to count it as in the foreground) ends the alert as a stop by the user: the prayer's notification
 * stays in the shade and its history entry is closed. Until 0.31 the notification went and the history said
 * "starting" for good.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class StopBeforeSoundTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    @Test fun stopBeforeTheSoundKeepsTheNotificationAndClosesTheHistory() {
        AlertLog.clear(app)
        AlertLog.add(app, AlertRecord(7L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val req = PlayRequest(
            notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "3:24 PM · Dubai", atMs = 0L,
            detail = null, stopLabel = "Stop", source = SoundSource.LocalFile(File("/data/ok/adhan.ogg")), volumePercent = 80,
            gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true, logId = 7L, fallback = null,
            fallbackNote = null, failedNote = null,
        )
        val controller = Robolectric.buildService(AdhanService::class.java).create()
        val service = controller.get()
        // The service has taken the request and shows its notification; the player has not been started yet.
        AdhanService::class.java.getDeclaredField("current").apply { isAccessible = true }.set(service, req)

        service.onStartCommand(Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_STOP), 0, 2)

        val record = AlertLog.all(app).single { it.id == 7L }
        assertEquals(AlertOutcome.PLAYED, record.outcome)
        assertTrue(record.stoppedByUser)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val kept = nm.allNotifications.single()
        assertEquals(AlertNotifications.CHANNEL_SILENT, kept.channelId)
        assertEquals("Time for Asr", kept.extras.getString("android.title"))
    }
}
