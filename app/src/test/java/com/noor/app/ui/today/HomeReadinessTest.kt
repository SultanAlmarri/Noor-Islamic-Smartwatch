package com.noor.app.ui.today

import android.app.NotificationManager
import android.os.Looper
import com.noor.app.NoorApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (25 December 2026) The home screen asks Android anew each time it is taken up ([TodayViewModel.checkAlerts]) whether
 * its alerts can sound, so its bells tell the truth after a visit to Android's settings, either way.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeReadinessTest {
    @Test fun homeKnowsWhatAndroidAllows() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val notices = shadowOf(app.getSystemService(NotificationManager::class.java))
        val vm = TodayViewModel(app)
        val screen = CoroutineScope(Dispatchers.Default).launch { vm.ui.collect { } }
        fun becomes(allowed: Boolean): Boolean {
            val end = System.nanoTime() + 15_000_000_000L
            while (System.nanoTime() < end) {
                shadowOf(Looper.getMainLooper()).idle()
                if (vm.ui.value?.readiness?.notificationsAllowed == allowed) return true
                Thread.sleep(20)
            }
            return false
        }
        try {
            notices.setNotificationsEnabled(true); vm.checkAlerts()
            assertTrue("allowed", becomes(true))
            notices.setNotificationsEnabled(false)
            assertFalse("the Adhan tab's own answer", com.noor.app.ui.adhan.AdhanViewModel.readinessOf(app).notificationsAllowed)
            vm.checkAlerts()
            assertTrue("refused in Android's settings", becomes(false))
            notices.setNotificationsEnabled(true); vm.checkAlerts()
            assertTrue("allowed again", becomes(true))
        } finally { screen.cancel() }
    }
}
