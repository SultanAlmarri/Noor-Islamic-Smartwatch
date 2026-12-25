package com.noor.app

import android.content.Intent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) The place map in the light theme: the satellite picture is dark up to the screen's top edge,
 * and the clock and battery on it were black. They are white over it, dark over the street map and on the pages before and after.
 * So are Android's own buttons at the foot, and all of it in the dark theme too, where the street map is just as light.
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class PlaceMapBarsTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theClockIsReadableOnTheMap() {
        val wrong = mutableListOf<String>()
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) { runBlocking { app.container.settings.setTheme(theme) }; val page = theme == ThemeMode.LIGHT
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "cities")).use { s ->
            fun bars(what: String, dark: Boolean) {
                rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
                s.onActivity {
                    val c = WindowCompat.getInsetsController(it.window, it.window.decorView)
                    if (c.isAppearanceLightStatusBars != dark) wrong += "$theme, $what: the clock is ${if (dark) "white" else "black"}"
                    if (c.isAppearanceLightNavigationBars != dark) wrong += "$theme, $what: Android's buttons are ${if (dark) "white" else "black"}"
                }
            }
            val map = hasText("Choose on the map") and hasClickAction()
            rule.waitUntil(60_000) { rule.onAllNodes(map).fetchSemanticsNodes().isNotEmpty() }
            bars("the location page", page)
            rule.onAllNodes(map).onFirst().performClick()
            val streets = hasContentDescription("Map") and hasClickAction(); val satellite = hasContentDescription("Satellite") and hasClickAction()
            rule.waitUntil(60_000) { rule.onAllNodes(streets).fetchSemanticsNodes().isNotEmpty() }
            bars("the satellite picture", false)
            rule.onAllNodes(streets).onFirst().performClick()
            rule.waitUntil(10_000) { rule.onAllNodes(satellite).fetchSemanticsNodes().isNotEmpty() }
            bars("the street map", true)
            rule.onAllNodes(satellite).onFirst().performClick(); bars("the satellite picture again", false)
            s.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(60_000) { rule.onAllNodes(map).fetchSemanticsNodes().isNotEmpty() }
            bars("back on the location page", page)
        } }
        assertEquals("over the wrong ground:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
