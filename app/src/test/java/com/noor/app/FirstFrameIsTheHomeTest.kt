package com.noor.app

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeTestRule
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
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * From this view's first frame on, Android's frames come every 16 ms, as on a phone, in step with the composition's.
 * Robolectric's own way, a new frame at once whenever one is asked for, uses up the time the launch screen may stay
 * (STAYS_AT_MOST_MS) before the test's composition has moved at all.
 */
internal fun View.framesAsOnAPhone() = addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(v: View) { ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)) }
    override fun onViewDetachedFromWindow(v: View) {}
})

/**
 * (25 December 2026) Android gives an app 2 seconds from its first frame to take the launch screen over; later than that it
 * plays its own launch animation, which leaves the app too low on the screen (LaunchScreenStays). The first frame was one
 * with only the waiting circle, under the veil: the home screen, and the days either side of it, were made after it, inside
 * the 2 seconds. Now the first frame drawn is the home screen's own, and the days either side wait for the opening's end.
 * The real activity on a cold start. One test method in each class: DataStore is one per process.
 */
private fun coldStart(rule: ComposeTestRule, handOver: ((MainActivity) -> Unit)?) {
    fun View.roots(): List<RootForTest> =
        (if (this is RootForTest) listOf(this) else emptyList()) + (if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).roots() } else emptyList())
    fun SemanticsNode.texts(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.texts() }
    fun ViewTreeObserver.heldByTheLaunchScreen(): Boolean {
        val listeners = ViewTreeObserver::class.java.getDeclaredField("mOnPreDrawListeners").apply { isAccessible = true }.get(this)
        val now = listeners.javaClass.getDeclaredMethod("getArray").apply { isAccessible = true }.invoke(listeners) as List<*>
        return now.any { it!!.javaClass.name.startsWith("androidx.core.splashscreen") }
    }
    com.noor.app.sky.RealSky.forceOff = true
    com.noor.app.ui.today.SkyCompute.synchronous = true
    Opening.playedInThisProcess = false
    val app = RuntimeEnvironment.getApplication() as NoorApplication
    runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setNewsSeen(com.noor.app.ui.components.WhatsNew.EDITION) }
    val drawn = mutableListOf<List<String>>()
    lateinit var content: View
    fun shown(): List<String> = content.roots().flatMap { it.semanticsOwner.unmergedRootSemanticsNode.texts() }
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(a: Activity, b: Bundle?) {}
        override fun onActivityStarted(a: Activity) {
            // (After the library's own listener, which takes itself away when it lets the first frame onto the screen.)
            val v = a.findViewById<View>(android.R.id.content)
            content = v
            v.framesAsOnAPhone()
            v.viewTreeObserver.addOnPreDrawListener {
                if (drawn.isEmpty() && !v.viewTreeObserver.heldByTheLaunchScreen()) drawn += shown()
                true
            }
        }
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {}
    })
    rule.mainClock.autoAdvance = false
    val looper = shadowOf(Looper.getMainLooper())
    fun frames(ms: Long) { for (i in 0 until ms / 16) { rule.mainClock.advanceTimeByFrame(); looper.idleFor(Duration.ofMillis(16)) } }
    // (Read from the views themselves: the rule would wait for a frame, and here the test gives the frames.)
    // (The next prayer's name stands over the countdown too, so the name that is there least often counts the lists.)
    fun days() = shown().let { all -> listOf("Fajr", "Asr", "Maghrib", "Isha").minOf { name -> all.count { it == name } } }
    ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { s ->
        val end = System.nanoTime() + 60_000_000_000L
        while (drawn.isEmpty() && System.nanoTime() < end) { frames(16); Thread.sleep(5) }
        assertTrue("something is drawn", drawn.isNotEmpty())
        assertTrue("the first frame drawn holds the day's times: ${drawn.first()}", "Maghrib" in drawn.first())
        // The launch screen is handed over, and the opening runs: only the day on show is made.
        frames(64)
        assertEquals("lists of times before the hand-over", 1, days())
        if (handOver != null) s.onActivity(handOver)
        frames(600)
        assertEquals("lists of times while the opening runs", 1, days())
        // It is over: the days either side stand ready, as before.
        frames(4_000)
        assertEquals("lists of times after the opening", 3, days())
        s.onActivity { assertEquals("the library's launch screen has gone", null, it.findViewById<View>(androidx.core.splashscreen.R.id.splashscreen_icon_view)) }
    }
}

/** From Android 12: the launch screen is Android's own; its part, handing it over, is played here. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FirstFrameIsTheHomeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun launchScreen(a: Activity): SplashScreenViewProvider {
        val builder = Class.forName("android.window.SplashScreenView\$Builder")
        val view = builder.getMethod("build").invoke(builder.getConstructor(android.content.Context::class.java).newInstance(a)) as android.window.SplashScreenView
        (a.window.decorView as ViewGroup).addView(view)
        return SplashScreenViewProvider::class.java.getConstructor(android.window.SplashScreenView::class.java, Activity::class.java).newInstance(view, a)
    }

    @Test fun theFirstFrameDrawnIsTheHomeScreens() = coldStart(rule) { it.launchScreenGone(launchScreen(it)) }
}

/** Android 11 and older: the library draws the launch screen itself, over the app, and hands it over itself, with no time limit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w412dp-h915dp-xxhdpi")
class FirstFrameIsTheHomeAndroid11Test {
    @get:Rule val rule = createEmptyComposeRule()
    @Test fun theFirstFrameDrawnIsTheHomeScreens() = coldStart(rule, handOver = null)
}
