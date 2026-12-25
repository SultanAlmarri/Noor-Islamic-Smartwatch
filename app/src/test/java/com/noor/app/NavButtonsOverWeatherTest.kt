package com.noor.app

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.ui.opening.Opening
import com.noor.app.ui.weather.WeatherNav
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
 * (Night hunt, 25 December 2026) In the light theme Android's back, home and recents were dark grey on the weather's dark
 * ground: they were coloured for the home screen's light foot, which the weather covers.
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NavButtonsOverWeatherTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun darkButtons(a: Activity) = WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightNavigationBars
    private fun darkClock(a: Activity) = WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars
    private fun settle() { rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle() }

    @Test fun lightOverTheWeatherAndDarkAgainOnTheHomeScreen() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setTheme(ThemeMode.LIGHT) }
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { s ->
            settle()
            s.onActivity { assertTrue("the home screen's light foot: dark buttons", darkButtons(it)); assertFalse("and a light clock over the sky", darkClock(it)) }
            s.onActivity { WeatherNav.requestOpen() }
            rule.waitUntil(30_000) { WeatherNav.open.value }
            settle()
            s.onActivity { assertFalse("over the weather: light buttons", darkButtons(it)); assertFalse("and a light clock", darkClock(it)) }
            s.onActivity { WeatherNav.requestClose() }
            rule.waitUntil(30_000) { !WeatherNav.open.value }
            settle()
            s.onActivity { assertTrue("closed again: dark buttons", darkButtons(it)) }
        }
    }
}
