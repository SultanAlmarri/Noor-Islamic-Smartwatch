package com.noor.app.adhan

import android.content.pm.ActivityInfo
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) The Adhan's and the alarms' ringing screen stands upright on a phone, as the rest of the
 * app (PhoneUprightTest, the coordinator's decision: portrait only below 600 dp, the screen's smaller side), and turns
 * freely on a tablet or an opened foldable. The real ringing window, the Adhan sounding, on a phone and then on a large
 * screen. One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingUprightTest {
    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    @Test fun uprightOnAPhoneFreeOnALargeScreen() {
        val app = RuntimeEnvironment.getApplication()
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        sounding(Playing("Time for Asr", "3:14 PM · Dubai", System.currentTimeMillis(), prayer = Prayer.ASR))
        try {
            // The manifest asks for nothing: a large screen is left to Android.
            val declared = app.packageManager.getActivityInfo(android.content.ComponentName(app, AdhanAlertActivity::class.java), 0).screenOrientation
            assertEquals("the manifest's orientation", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, declared)

            ActivityScenario.launch(AdhanAlertActivity::class.java).use { s ->
                s.onActivity { a -> assertEquals("a phone (360 dp)", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.requestedOrientation) }
            }
            RuntimeEnvironment.setQualifiers("w841dp-h900dp")
            ActivityScenario.launch(AdhanAlertActivity::class.java).use { s ->
                s.onActivity { a -> assertEquals("an opened foldable (841 x 900 dp)", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.requestedOrientation) }
            }
        } finally {
            sounding(null)
        }
    }
}
