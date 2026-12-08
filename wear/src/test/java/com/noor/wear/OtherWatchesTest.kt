package com.noor.wear

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchState
import com.noor.wear.ui.CalendarScreen
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.MainActivity
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Progress
import com.noor.wear.ui.QiblaContent
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsUi
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import com.noor.wear.ui.WelcomeActions
import com.noor.wear.ui.WelcomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

private fun saveWhole(bmp: Bitmap, name: String) {
    val dir = File("build/compat").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/**
 * (0.33, the owner: "all types of watches") A square watch (no round corners to hide in): the key screens are laid out
 * and say what they should, and the Qibla on a watch with no compass shows its bearing. The pictures
 * (`wear/build/compat/square-*.png`) are whole, not masked to a circle. Software renders, no watch.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w201dp-h238dp-notround-watch-xhdpi")
class SquareWatchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun keyScreensOnASquareWatch() {
        val c = TestConfigs.dubai("en")
        var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { NoorWearTheme(c) { _ -> NoorScaffold { screen?.invoke() } } }
        fun shot(name: String, wait: String) {
            rule.waitUntil(10_000) { rule.onAllNodesWithText(wait, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
            saveWhole(Shots.drawView(rule.activity.window.decorView), name)
            val wrong = wrongLanguageTexts(rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes(), false)
            assertTrue("$name shows text in the wrong language: $wrong", wrong.isEmpty())
        }
        screen = { NoorWearTheme(c) { t -> HomeScreen(c, t, { TestConfigs.afternoon }, HomeExtras()) } }
        shot("square-home", "Asr")
        val day = LocalDate.of(2026, 11, 5)
        screen = { NoorWearTheme(c) { t -> TasbihScreen(TasbihState(count = 32, day = day, today = 32), t, TasbihControls(today = { day })) } }
        shot("square-tasbih", "SubhanAllah")
        // A watch with no compass (TicWatch E3, say): the bearing as a number, and it says why.
        screen = { NoorWearTheme(c) { t -> QiblaContent(c, t, null, hasCompass = false) } }
        shot("square-qibla-no-compass", "No compass on this watch")
        screen = { NoorWearTheme(c) { t -> CalendarScreen(c, t, day) } }
        shot("square-calendar", "1448")
        screen = { NoorWearTheme(c) { t -> com.noor.wear.ui.SettingsScreen(SettingsUi(WatchState(c, ConfigSource.PHONE, null, true, System.currentTimeMillis() - 60_000L), PhoneLink.Phone.CONNECTED, Progress.IDLE, "0.7.0"), t, SettingsActions()) } }
        shot("square-settings", "Prayer times")
        screen = { NoorWearTheme(null) { _ -> WelcomeScreen(WelcomeActions()) } }
        shot("square-welcome", "Use my location")
    }
}

/**
 * The real watch app, end to end, on the oldest Wear OS it installs on (Wear OS 4, Android 13) and on Wear OS 5.1
 * (Android 15): it starts, is set up on the watch itself (no phone, no Google Play services in Robolectric), shows the
 * day and opens the tasbih. Robolectric runs the app's real code against that version's Android: a call to something
 * the version lacks would fail here. No watch.
 */
abstract class WatchAppRuns {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String, substring: Boolean = false) =
        rule.waitUntil(20_000) { rule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun theWatchAppStartsAndIsSetUpOnItsOwn() {
        waitFor("Use my location")
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(dubai)) }
        waitFor("Dubai", substring = true)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Fajr"))
        waitFor("Fajr")
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("Tasbih", substring = true))
        rule.onNode(hasContentDescription("Tasbih", substring = true)).performClick()
        waitFor("SubhanAllah")
        // The alerts armed as this Android arms them, and the tiles and complications told (none bound here).
        runBlocking { com.noor.alerts.AlertScheduler.reschedule(app) }
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class WearOs4AppTest : WatchAppRuns()

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WearOs5AppTest : WatchAppRuns()
