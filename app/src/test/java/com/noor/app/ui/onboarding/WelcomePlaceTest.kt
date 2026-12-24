package com.noor.app.ui.onboarding

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager

/**
 * (Journeys, 25 December 2026) The welcome's sky, seen on the emulator:
 * - "Dubai International Financial …" was cut on a capsule with free sky on both sides of it: a long place's name is
 *   whole where the screen has the room;
 * - TalkBack was told "Drag to move the Sun" on every step, and the Sun can be dragged on the first alone.
 * One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class WelcomePlaceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val place = "Dubai International Financial Centre"

    private fun settle(ms: Long = 1700) {
        for (i in 0 until 10) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
        rule.mainClock.advanceTimeBy(ms); rule.waitForIdle()
    }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 300) { if (ok()) return; settle(60) }
        throw AssertionError("never: $what")
    }
    private fun shown(text: String) = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String) { until("\"$text\"") { shown(text) }; rule.onAllNodes(hasText(text)).onFirst().performClick() }
    private fun sky() = rule.onNodeWithTag(WELCOME_SKY).fetchSemanticsNode().config
    private fun skySays() = sky()[SemanticsProperties.ContentDescription].first()
    private fun canBeMoved() = sky().getOrNull(SemanticsActions.SetProgress) != null

    @Test fun aLongPlaceIsWholeAndTheSkySaysWhatItCanDo() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        runBlocking {
            app.container.settings.saveLocation(KnownLocation(GeoPoint(25.2115, 55.2820), "Asia/Dubai", place, "AE", null, System.currentTimeMillis()))
            app.container.settings.setLocationMode(LocationMode.AUTO)
        }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity, LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) { OnboardingScreen(PaddingValues(top = 28.dp(), bottom = 16.dp()), onChooseCity = {}, onFinished = {}) }
            }
        }
        until("the cover") { shown("Continue") }
        assertTrue("the cover's Sun can be moved, and the sky says so", canBeMoved() && "Drag" in skySays())
        click("Continue"); settle()
        assertFalse("the place's Sun cannot be moved, so the sky does not say it can: ${skySays()}", canBeMoved() || "Drag" in skySays())
        assertTrue("it still says what it is", "five prayers" in skySays())

        until("the place known") { shownForTests?.found?.name == place }
        click("Use my location"); settle(300)
        until("the place on show") { rule.onAllNodesWithTag(WELCOME_PLACE).fetchSemanticsNodes().isNotEmpty() && shown(place) }
        val lines = mutableListOf<TextLayoutResult>()
        val name = rule.onAllNodes(hasText(place), useUnmergedTree = true).onFirst().fetchSemanticsNode()
        rule.runOnUiThread { name.config[SemanticsActions.GetTextLayoutResult].action!!(lines) }
        assertEquals("one line", 1, lines.first().lineCount)
        assertFalse("the place's name is whole, with room on both sides of it (its capsule ${name.boundsInRoot})", lines.first().isLineEllipsized(0))
    }

    private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())
}
