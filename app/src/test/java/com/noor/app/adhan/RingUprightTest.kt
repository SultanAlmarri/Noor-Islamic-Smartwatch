package com.noor.app.adhan

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) The Adhan's and the alarms' ringing screen stands upright on a phone, as the rest of the
 * app (PhoneUprightTest, the coordinator's decision: portrait only below 600 dp, the screen's smaller side), and turns
 * freely on a tablet or an opened foldable. And asking for upright never rebuilds the window: it opens on a pre-drawn
 * picture of its scene, and a window rebuilt on a phone held sideways would lose that first frame and could flash. The
 * real ringing window, the Adhan sounding: on a phone, turned on its side, then opened out to a foldable's size and closed
 * again, the same window throughout, made once. One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingUprightTest {
    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    @Test fun uprightOnAPhoneFreeOnALargeScreenNeverRebuilt() {
        val app = RuntimeEnvironment.getApplication()
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        sounding(Playing("Time for Asr", "3:14 PM · Dubai", System.currentTimeMillis(), prayer = Prayer.ASR))
        var made = 0
        val count = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) { if (a is AdhanAlertActivity) made++ }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        app.registerActivityLifecycleCallbacks(count)
        try {
            // The manifest asks for no orientation (a large screen is left to Android), and the window handles turning
            // and changes of size itself.
            val info = app.packageManager.getActivityInfo(android.content.ComponentName(app, AdhanAlertActivity::class.java), 0)
            assertEquals("the manifest's orientation", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, info.screenOrientation)
            val handled = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or ActivityInfo.CONFIG_SCREEN_LAYOUT or ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE
            assertEquals("the changes the window handles itself", handled, info.configChanges and handled)

            val controller = Robolectric.buildActivity(AdhanAlertActivity::class.java).setup()
            val window = controller.get()
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals("a phone (360 dp)", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, window.requestedOrientation)
            assertEquals("made once", 1, made)

            fun change(w: Int, h: Int) {
                controller.configurationChange(Configuration(window.resources.configuration).apply {
                    screenWidthDp = w; screenHeightDp = h; smallestScreenWidthDp = minOf(w, h)
                    orientation = if (w > h) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
                })
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            }
            // The phone held on its side as it rings: still upright asked for, and the same window, not made again.
            change(800, 360)
            assertSame("the same window after turning", window, controller.get())
            assertEquals("made once after turning", 1, made)
            assertEquals("a phone on its side", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, window.requestedOrientation)
            // A foldable opened out while it rings: free to turn; closed again: upright. The same window throughout.
            change(841, 900)
            assertEquals("an opened foldable (841 x 900 dp)", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, window.requestedOrientation)
            change(360, 800)
            assertEquals("the foldable closed again", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, window.requestedOrientation)
            assertSame("the same window throughout", window, controller.get())
            assertEquals("made once throughout", 1, made)
            controller.pause().stop().destroy()
        } finally {
            app.unregisterActivityLifecycleCallbacks(count)
            sounding(null)
        }
    }
}
