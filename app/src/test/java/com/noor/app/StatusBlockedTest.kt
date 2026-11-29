package com.noor.app

import android.app.NotificationManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusCountdownService
import com.noor.app.notify.StatusNotification
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (0.32 bug hunt) Where Android will not show the notification (Minhad's notifications refused, or the countdown's
 * category turned off in Android's settings), nothing holds the process or ticks for it: no foreground service, no
 * ticker. Until 0.31 the service kept running for a notification nobody could see. One test method (DataStore allows
 * one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusBlockedTest {
    @Test fun nothingTicksForANotificationAndroidHides() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        val settle = System.currentTimeMillis() + 15_000
        while (StatusNotification.latest == null && System.currentTimeMillis() < settle) kotlinx.coroutines.delay(50)
        kotlinx.coroutines.delay(800)
        val original = StatusNotification.systemZeroDigit
        try {
            // Minhad writes the countdown (the phone's digits differ), which is when it would hold the service.
            StatusNotification.systemZeroDigit = { '٠' }
            val nm = app.getSystemService(NotificationManager::class.java)

            // Every notification refused.
            shadowOf(nm).setNotificationsEnabled(false)
            while (shadowOf(app).nextStartedService != null) Unit
            StatusNotification.refresh(app)
            assertFalse("the service is not asked for", StatusCountdownService.wanted)
            assertNull(shadowOf(app).nextStartedService)
            assertFalse(com.noor.app.notify.StatusTicker.scheduled)

            // Allowed again: the service is asked for, as before.
            shadowOf(nm).setNotificationsEnabled(true)
            nm.deleteNotificationChannel(StatusNotification.CHANNEL)
            StatusNotification.refresh(app)
            assertTrue(StatusCountdownService.wanted)
            assertNotNull(shadowOf(app).nextStartedService)
        } finally {
            StatusNotification.systemZeroDigit = original
            com.noor.app.notify.StatusTicker.stop()
        }
    }
}
