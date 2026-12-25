package com.noor.app

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) Android gives an app 2 seconds from its first frame to take the launch screen over; later than that it
 * plays its own launch animation, which leaves the app too low on the screen (LaunchScreenStays). The first frame was one
 * with only the waiting circle, under the veil: the home screen, and the days either side of it, were made after it, inside
 * the 2 seconds. Now the first frame drawn is the home screen's own, and the days either side wait for the opening's end.
 * The real activity on a cold start; Android's part, handing the launch screen over, is played here.
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FirstFrameIsTheHomeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun View.roots(): List<RootForTest> =
        (if (this is RootForTest) listOf(this) else emptyList()) + (if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).roots() } else emptyList())

    private fun SemanticsNode.texts(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.texts() }

    private fun launchScreen(a: Activity): SplashScreenViewProvider {
        val builder = Class.forName("android.window.SplashScreenView\$Builder")
        val view = builder.getMethod("build").invoke(builder.getConstructor(android.content.Context::class.java).newInstance(a)) as android.window.SplashScreenView
        (a.window.decorView as ViewGroup).addView(view)
        return SplashScreenViewProvider::class.java.getConstructor(android.window.SplashScreenView::class.java, Activity::class.java).newInstance(view, a)
    }

    @Test fun theFirstFrameDrawnIsTheHomeScreens() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setNewsSeen(com.noor.app.ui.components.WhatsNew.EDITION) }
        val drawn = mutableListOf<List<String>>()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPostCreated(a: Activity, b: Bundle?) {
                val v = a.window.decorView
                v.viewTreeObserver.addOnDrawListener { if (drawn.size < 400) drawn += v.roots().flatMap { it.semanticsOwner.unmergedRootSemanticsNode.texts() } }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        rule.mainClock.autoAdvance = false
        fun days() = rule.onAllNodes(hasText("Maghrib"), useUnmergedTree = true).fetchSemanticsNodes().size
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { s ->
            val end = System.nanoTime() + 60_000_000_000L
            while (drawn.isEmpty() && System.nanoTime() < end) { rule.mainClock.advanceTimeByFrame(); Thread.sleep(5) }
            assertTrue("something is drawn", drawn.isNotEmpty())
            println("the first frame: ${drawn.first().take(40)}")
            assertTrue("the first frame drawn holds the day's times: ${drawn.first()}", "Maghrib" in drawn.first())

            // The launch screen is handed over, and the opening runs: only the day on show is made.
            repeat(4) { rule.mainClock.advanceTimeByFrame() }
            assertEquals("lists of times before the hand-over", 1, days())
            s.onActivity { it.launchScreenGone(launchScreen(it)) }
            rule.mainClock.advanceTimeBy(600)
            assertEquals("lists of times while the opening runs", 1, days())
            // It is over: the days either side stand ready, as before.
            rule.mainClock.advanceTimeBy(4_000)
            assertEquals("lists of times after the opening", 3, days())
        }
    }
}
