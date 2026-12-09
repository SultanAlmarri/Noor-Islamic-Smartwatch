package com.noor.app

import android.app.NotificationManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.LivePromotion
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusTicker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (0.33 bug hunt) The status notification's rebuilds, one at a time. A rebuild that had read the settings just before
 * the notification was turned off, finishing after the rebuild that removed it, posted it again; it stayed until its
 * next rebuild (with Android's own timer, the next prayer). And the ticker's fine-tuned timing, kept in the same file as
 * the Live Update's refusal, is no longer wiped when that refusal is forgotten. One test method (DataStore allows one
 * instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusRaceTest {
    @Test fun aRebuildThatReadTheSettingsBeforeTheyChangedNeverFinishesLast() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        val nm = app.getSystemService(NotificationManager::class.java)
        fun showing() = nm.activeNotifications.any { it.id == StatusNotification.ID }
        // (Round 12) Until the notification is actually showing, not a fixed 0.8 s after it was built: with the whole PC
        // running tests (14 at once) it took longer, and the test failed before its race began (9 December 2026).
        val settle = System.currentTimeMillis() + 45_000
        while (!(StatusNotification.latest != null && showing()) && System.currentTimeMillis() < settle) kotlinx.coroutines.delay(50)
        kotlinx.coroutines.delay(800)
        assertTrue(showing())
        try {
            // A rebuild reads the settings (the notification on), and is slow to show it.
            val read = CompletableDeferred<Unit>(); val go = CompletableDeferred<Unit>()
            StatusNotification.afterRead = { if (!read.isCompleted) { read.complete(Unit); go.await() } }
            val slow = async(Dispatchers.Default) { StatusNotification.refresh(app) }
            withTimeout(10_000) { read.await() }
            // Meanwhile the notification is turned off, and the rebuild for that is asked for.
            repo.setStatusNotification(false)
            val off = async(Dispatchers.Default) { StatusNotification.refresh(app) }
            // (Long enough for the app's own rebuild after the setting, 300 ms after it, to have run as well.)
            kotlinx.coroutines.delay(1500)
            go.complete(Unit)
            withTimeout(15_000) { slow.await(); off.await() }
            StatusNotification.afterRead = null
            kotlinx.coroutines.delay(1000)   // the app's own rebuild after the setting, too
            assertFalse("the notification turned off stays off", showing())
            assertEquals(null, StatusNotification.latest)
        } finally {
            StatusNotification.afterRead = null
            StatusTicker.stop()
        }

        // The ticker's timing (fine-tuned on the phone) survives the Live Update's refusal being forgotten.
        val prefs = app.getSharedPreferences("noor_status_live", 0)
        prefs.edit().putLong("early_ms", 120L).putLong("refused_at", System.currentTimeMillis()).putString("refused_key", "x").commit()
        LivePromotion.retry(app)
        kotlinx.coroutines.delay(200)
        assertEquals(120L, prefs.getLong("early_ms", 0L))
        assertFalse(prefs.contains("refused_at"))
        assertFalse(prefs.contains("refused_key"))
    }
}
