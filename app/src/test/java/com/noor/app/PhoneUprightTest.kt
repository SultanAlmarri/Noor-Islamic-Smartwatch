package com.noor.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) The app stands upright on a phone and turns freely on a tablet or an opened foldable.
 * On its side a phone left the home screen too little height (seen on the emulator): the countdown stood on the Sun's
 * path, the tab bar covered Dhuhr's time and Isha's row. The coordinator's decision: portrait only below 600 dp (the
 * screen's smaller side), as Apple Weather and Muslim Pro; tablets and foldables rotate as before. The real activity,
 * a phone first, then the same activity opened out to a foldable's size and closed again (it handles changes of size
 * itself, so it is not rebuilt). One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class PhoneUprightTest {
    @Test fun uprightOnAPhoneFreeOnALargeScreen() {
        // The rule itself, at its edges.
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, orientationFor(320))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, orientationFor(599))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationFor(600))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationFor(840))
        // (Unknown, 0: nothing asked.)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationFor(0))

        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        // The manifest asks for nothing: a large screen is left free by Android itself.
        val declared = app.packageManager.getActivityInfo(android.content.ComponentName(app, MainActivity::class.java), 0).screenOrientation
        assertEquals("the manifest's orientation", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, declared)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("a phone (412 dp)", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation)

        fun resize(w: Int, h: Int) = controller.configurationChange(Configuration(activity.resources.configuration).apply {
            screenWidthDp = w; screenHeightDp = h; smallestScreenWidthDp = minOf(w, h)
        })
        resize(841, 900)
        assertEquals("a foldable opened out (841 x 900 dp)", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
        resize(412, 915)
        assertEquals("the foldable closed again", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation)
        controller.pause().stop().destroy()
    }
}
