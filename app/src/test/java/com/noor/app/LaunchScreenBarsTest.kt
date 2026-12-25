package com.noor.app

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) Android took the screen away in the background while the app went on running; the app opened
 * again on a light page had its clock and battery white on light grey until another page was opened. The launch screen's
 * library sets the theme's own icons when the launch screen goes, after the page has set its own. The real activity and
 * library; Android's part, making the launch screen and handing it over, is played here.
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LaunchScreenBarsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun onSettings() = rule.onAllNodes(
        hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and isSelected()).fetchSemanticsNodes().isNotEmpty()

    private fun darkIcons(a: Activity) = WindowCompat.getInsetsController(a.window, a.window.decorView)
        .let { it.isAppearanceLightStatusBars && it.isAppearanceLightNavigationBars }

    /** The library's own launch screen, as it hands it to the app from Android 12. */
    private fun launchScreen(a: Activity): SplashScreenViewProvider {
        val builder = Class.forName("android.window.SplashScreenView\$Builder")
        val view = builder.getMethod("build").invoke(builder.getConstructor(android.content.Context::class.java).newInstance(a)) as android.window.SplashScreenView
        (a.window.decorView as android.view.ViewGroup).addView(view)
        return SplashScreenViewProvider::class.java.getConstructor(android.window.SplashScreenView::class.java, Activity::class.java).newInstance(view, a)
    }

    @Test fun thePagesIconsStandAfterTheLaunchScreenHasGone() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setTheme(ThemeMode.LIGHT) }
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "settings")).use { s ->
            rule.waitUntil(60_000) { onSettings() }
            s.recreate()
            rule.waitUntil(60_000) { onSettings() }
            rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            s.onActivity { assertTrue("the light page's icons are dark before the launch screen goes", darkIcons(it)) }
            // (The cause: the library alone, without the page's answer.)
            s.onActivity { launchScreen(it).remove(); assertFalse("the library sets the theme's white icons", darkIcons(it)) }
            s.onActivity { it.launchScreenGone(launchScreen(it)) }
            rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            s.onActivity { assertTrue("and after it has gone", darkIcons(it)) }
        }
    }
}
