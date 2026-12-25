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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * (Journeys, 25 December 2026.) The next prayer under the welcome's place is worked out beside the screen, and begun
 * again when the settings change meanwhile. The calculation given up then still wrote its "nothing known": "Dubai"
 * without "Asr, 3:09 PM" until the new one was ready; and for as long as the welcome was open where the new one had its
 * answer at once (a setting changed and changed back), because one already running ends only when it is through, last.
 * The notification's preview in Settings had the same line, and went. A slow phone is made here in two ways: by holding
 * [DailyConfig]'s turn (it works out one configuration at a time), and by holding the timetables, which stops a
 * calculation while it runs. One test method: DataStore is one instance per process.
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
    /** A setting that no time depends on, changed ([n] not used before: settings nothing has been worked out for yet). */
    private fun change(n: Int) { runBlocking { app.container.settings.updateAlerts { it.copy(gradualSeconds = n) } }; settle() }
    private fun previewHeight() = rule.onNodeWithTag("preview").fetchSemanticsNode().size.height

    /** [body] while no calculation gets its turn. */
    private fun onASlowPhone(body: () -> Unit) {
        until("the turn free") { turn.tryLock() }
        try { body() } finally { turn.unlock() }
        settle()
    }

    /** [begin] starts a calculation, which is stopped while it runs; [body] meanwhile; then it runs on to its end. */
    private fun whileOneRuns(begin: () -> Unit, body: () -> Unit) {
        val held = CountDownLatch(1); val go = CountDownLatch(1); val tables = app.container.timetables
        val holder = thread { synchronized(tables) { held.countDown(); go.await(60, TimeUnit.SECONDS) } }
        held.await()
        try {
            begin()
            until("a calculation running") {
                Thread.getAllStackTraces().any { (t, at) -> t.state == Thread.State.BLOCKED && at.any { it.className.endsWith("OfficialTimetables") } }
            }
            body()
        } finally { go.countDown(); holder.join() }
        repeat(8) { settle() }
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

        // On show, and the settings change twice before a calculation is through: what is known stays.
        onASlowPhone { change(1); change(2); if (found?.prayer != "Asr") problems += "on show, meanwhile: $found" }
        until("the prayer after it") { found?.prayer == "Asr" }
        // Changed and changed back while one runs: the answer is there at once, and stays. (More than once: the app
        // itself works the same settings out, and may be the one stopped.)
        for (n in 1..4) {
            whileOneRuns({ change(10 + n) }) { change(if (n == 1) 2 else 20 + n - 1) }
            if (found?.prayer != "Asr") problems += "on show, for good ($n): $found"
            change(20 + n); until("the prayer again ($n)") { found?.prayer == "Asr" }
        }

        // Not on show yet (a first start: the place comes, then its name): the place comes with its prayer, never alone.
        onASlowPhone {
            change(30); rule.runOnUiThread { fresh++ }; settle(); change(31); change(32)
            if (found != null && found?.prayer == null) problems += "not yet known: $found"
        }
        until("the prayer after it, a new welcome") { found?.prayer == "Asr" }

        // The notification's preview in Settings.
        val s = runBlocking { app.container.settings.current() }
        fun preview(n: Int) { rule.runOnUiThread { previewed = s.copy(alerts = s.alerts.copy(gradualSeconds = n)) }; settle() }
        preview(40); until("the preview") { previewHeight() > 0 }
        whileOneRuns({ preview(41) }) { preview(40) }
        if (previewHeight() == 0) problems += "the notification's preview is gone for good"
        preview(42); until("the preview again") { previewHeight() > 0 }
        onASlowPhone { preview(43); preview(44); if (previewHeight() == 0) problems += "the notification's preview is gone meanwhile" }
        until("the preview after it") { previewHeight() > 0 }
        WelcomeDay.clockForTests = null
        assertEquals("", problems.joinToString("\n"))
    }
}
