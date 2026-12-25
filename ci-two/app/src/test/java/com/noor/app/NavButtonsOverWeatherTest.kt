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
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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
 *
 * Without a network: the app asked Open-Meteo for real here, and in the runs where the answer came in time the weather's map card
 * was made too, whose map library has no part for a computer (run 51742106554: UnsatisfiedLinkError; four others passed).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NavButtonsOverWeatherTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun darkButtons(a: Activity) = WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightNavigationBars
    private fun darkClock(a: Activity) = WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars
    private fun settle() { rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle() }

    private val proxy = listOf("https.proxyHost" to "127.0.0.1", "https.proxyPort" to "9")
    private val before = proxy.map { (k, _) -> k to System.getProperty(k) }
    @Before fun noNetwork() { proxy.forEach { (k, v) -> System.setProperty(k, v) } }
    @After fun networkBack() { before.forEach { (k, v) -> if (v == null) System.clearProperty(k) else System.setProperty(k, v) } }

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
            try { rule.waitUntil(30_000) { WeatherNav.open.value } } catch (e: Throwable) { throw AssertionError("NAV pending=${WeatherNav.pending.value} closing=${WeatherNav.closing.value} open=${WeatherNav.open.value} real=${runBlocking { app.container.settings.current().realWeather }} state=${s.state} main=${android.os.Looper.getMainLooper().thread.state}", e) }
            settle()
            s.onActivity { assertFalse("over the weather: light buttons", darkButtons(it)); assertFalse("and a light clock", darkClock(it)) }
            s.onActivity { WeatherNav.requestClose() }
            rule.waitUntil(30_000) { !WeatherNav.open.value }
            settle()
            s.onActivity { assertTrue("closed again: dark buttons", darkButtons(it)) }
            assertNull("no forecast came: this test stands on no network", app.container.weather.forecast.value)
        }
    }
}
