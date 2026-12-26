package com.noor.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.opening.Opening
import com.noor.app.ui.weather.WeatherNav
import com.noor.testing.steadyEmptyComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * (26 December 2026) The countdown or a prayer's notice touched while the app was left on another page: Today stands there, not that
 * page; what was half written on it is there again under its tab; and where the weather was left open over Today, it closes, as when
 * Today's tab is tapped. The app itself, without a network. One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NoticeOpensTodayTest {
    @get:Rule val rule = steadyEmptyComposeRule()

    private val proxy = listOf("https.proxyHost" to "127.0.0.1", "https.proxyPort" to "9")
    private val before = proxy.map { (k, _) -> k to System.getProperty(k) }
    @Before fun noNetwork() { proxy.forEach { (k, v) -> System.setProperty(k, v) } }
    @After fun networkBack() { before.forEach { (k, v) -> if (v == null) System.clearProperty(k) else System.setProperty(k, v) } }

    @Test fun todayStandsThereAndWhatWasHalfWrittenIsKept() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val now = Instant.now()
        val countdown = StatusNotification.build(app, app, StatusNotification.Content(prayer = "Asr", time = "3:18 PM", line = "", nextAt = now.plusSeconds(8_000),
            refreshAt = now.plusSeconds(86_400), place = null, hijri = "", elapsed = false, countAt = now.plusSeconds(8_000)), now).contentIntent
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            fun settle() { rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle() }
            fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            fun until(what: String, there: () -> Boolean) { runCatching { rule.waitUntil(20_000) { there() } }.onFailure { throw AssertionError(what, it) }; settle() }
            val aTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            fun tab(name: String) { rule.onAllNodes(hasText(name) and aTab).onFirst().performClick(); settle() }
            fun touch(i: android.content.Intent) { s.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, android.content.Intent(i)) }; settle() }

            until("the app never stood there") { rule.onAllNodes(hasText("Settings") and aTab).fetchSemanticsNodes().isNotEmpty() }
            for ((name, notice) in listOf("the countdown" to shadowOf(countdown).savedIntent, "a prayer's notice" to app.todayIntent(app))) {
                tab("Settings"); until("Settings never opened") { seen("Send feedback") }
                rule.onAllNodes(hasText("Send feedback")).onFirst().scrollClearOfTabBar(rule).performClick(); settle()
                until("the feedback page never opened") { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() && !seen("About Minhad") }
                rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("half written")
                touch(notice)
                until("$name touched: Today does not stand there") { seen("Shuruq") && !seen("half written") }
                tab("Settings"); until("$name touched: what was half written is gone") { seen("half written") }
                tab("Settings"); until("Settings' first page is not back") { seen("About Minhad") && !seen("half written") }
                tab("Today"); until("Today never opened") { seen("Shuruq") }

                s.onActivity { WeatherNav.requestOpen() }
                until("the weather never opened") { WeatherNav.open.value }
                touch(notice)
                until("$name touched: the weather still stands over Today") { !WeatherNav.open.value }
                assertTrue(seen("Shuruq"))
            }
        }
    }
}
