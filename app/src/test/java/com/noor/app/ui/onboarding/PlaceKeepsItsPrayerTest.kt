package com.noor.app.ui.onboarding

import android.Manifest
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.DailyConfig
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.settings.StatusPreview
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.TimeZone

/**
 * (Journeys, 25 December 2026; WelcomeDesignTest on a slow GitHub machine: the place stood without its prayer for good.)
 * The next prayer under the welcome's place is worked out beside the screen, and begun again when the settings change
 * meanwhile. The calculation given up then still wrote its "nothing known": "Dubai" without "Asr · 3:09 PM", and, where
 * it ended after the new one, for as long as the welcome was open. The notification's preview in Settings had the same
 * line, and went. A slow phone is made here by holding [DailyConfig]'s turn: it works out one configuration at a time.
 * One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class PlaceKeepsItsPrayerTest {
    // (What the screens work out comes back to the main thread, as on a phone: WelcomeDesignTest says why.)
    private val effects = StandardTestDispatcher()
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(effects)
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val turn = DailyConfig::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(DailyConfig) as Mutex

    private var fresh by mutableIntStateOf(0)
    /** The settings the preview is drawn for; null: the welcome is on show. */
    private var previewed by mutableStateOf<AppSettings?>(null)
    private val problems = mutableListOf<String>()

    private fun settle() {
        for (i in 0 until 12) { shadowOf(Looper.getMainLooper()).idle(); effects.scheduler.runCurrent(); rule.waitForIdle(); Thread.sleep(8) }
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
    }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 200) { if (ok()) return; settle() }
        throw AssertionError("never: $what")
    }
    private val found get() = shownForTests?.found
    private fun alerts(on: Boolean) { runBlocking { app.container.settings.updateAlerts { it.copy(enabled = on) } }; settle() }
    private fun previewHeight() = rule.onNodeWithTag("preview").fetchSemanticsNode().size.height

    /** [body] while a calculation takes its time. */
    private fun onASlowPhone(body: () -> Unit) {
        until("the turn free") { turn.tryLock() }
        try { body() } finally { turn.unlock() }
    }

    @Test fun aCalculationGivenUpWritesNothing() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        WelcomeDay.clockForTests = { Instant.parse("2026-11-30T09:20:00Z") }
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        runBlocking {
            app.container.settings.saveLocation(KnownLocation(GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "AE", null, System.currentTimeMillis(), placeNameAr = "دبي"))
            app.container.settings.setLocationMode(LocationMode.AUTO)
        }
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) {
                    val s = previewed
                    if (s != null) Box(Modifier.testTag("preview")) { StatusPreview(s, on = true) }
                    else key(fresh) { OnboardingScreen(PaddingValues(top = 28.dp, bottom = 16.dp), onChooseCity = {}, onFinished = {}) }
                }
            }
        }
        until("the place and its prayer") { found?.prayer != null }
        assertEquals("Dubai" to "Asr", found?.name to found?.prayer)

        // On show, and the settings change twice while a calculation runs: what is known stays.
        onASlowPhone {
            alerts(true); alerts(false)
            if (found?.prayer != "Asr") problems += "on show: $found"
        }
        until("the prayer after it") { found?.prayer == "Asr" }

        // Not on show yet (a first start: the place comes, then its name): the place comes with its prayer, never alone.
        onASlowPhone {
            alerts(true); rule.runOnUiThread { fresh++ }; settle(); alerts(false); alerts(true)
            if (found != null && found?.prayer == null) problems += "not yet known: $found"
        }
        until("the prayer after it, a new welcome") { found?.prayer == "Asr" }

        // The notification's preview in Settings.
        val s = runBlocking { app.container.settings.current() }
        rule.runOnUiThread { previewed = s }
        until("the preview") { previewHeight() > 0 }
        onASlowPhone {
            for (on in listOf(false, true, false)) { rule.runOnUiThread { previewed = s.copy(elapsedAfterPrayer = on) }; settle() }
            if (previewHeight() == 0) problems += "the notification's preview is gone"
        }
        until("the preview after it") { previewHeight() > 0 }
        WelcomeDay.clockForTests = null
        assertEquals("", problems.joinToString("\n"))
    }
}
