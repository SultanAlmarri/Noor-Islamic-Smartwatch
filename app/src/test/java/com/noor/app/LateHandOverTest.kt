package com.noor.app

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * (25 December 2026) The real activity, its launch screen handed over 2.1 s after the first frame, while Android plays its
 * own launch animation: it is taken away, and the opening begins, only after that ([com.noor.app.ui.opening.LaunchHandOver]).
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LateHandOverTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun launchScreen(a: Activity): Pair<View, SplashScreenViewProvider> {
        val builder = Class.forName("android.window.SplashScreenView\$Builder")
        val view = builder.getMethod("build").invoke(builder.getConstructor(android.content.Context::class.java).newInstance(a)) as android.window.SplashScreenView
        (a.window.decorView as ViewGroup).addView(view)
        return view to SplashScreenViewProvider::class.java.getConstructor(android.window.SplashScreenView::class.java, Activity::class.java).newInstance(view, a)
    }

    @Test fun aLateLaunchScreenGoesOnlyAfterAndroidsAnimation() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setNewsSeen(com.noor.app.ui.components.WhatsNew.EDITION) }
        rule.mainClock.autoAdvance = false
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) = a.findViewById<View>(android.R.id.content).framesAsOnAPhone()
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        val looper = shadowOf(Looper.getMainLooper())
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { s ->
            // The first real frame has been let onto the screen: the hand-over's clock runs.
            val end = System.nanoTime() + 60_000_000_000L
            var began = false
            while (!began && System.nanoTime() < end) {
                rule.mainClock.advanceTimeByFrame(); looper.idleFor(Duration.ofMillis(16)); Thread.sleep(5)
                s.onActivity { began = it.handOver.running }
            }
            assertTrue("the first frame has been drawn", began)
            looper.idleFor(Duration.ofMillis(2_100))
            lateinit var copy: View
            s.onActivity { a -> launchScreen(a).let { (view, provider) -> copy = view; a.launchScreenGone(provider) } }
            // (Android's own copy leaves the window; this one, which has none, only stops being shown.)
            assertEquals("still there while Android's animation runs", View.VISIBLE, copy.visibility)
            looper.idleFor(Duration.ofMillis(300))
            assertEquals("and a little later", View.VISIBLE, copy.visibility)
            looper.idleFor(Duration.ofMillis(700))
            assertEquals("gone after it", View.GONE, copy.visibility)
        }
    }
}
