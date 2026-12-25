package com.noor.app

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) A widget's tap opens its page; Back leaves the app, and Android ends the screen (it keeps
 * it only when the app was opened from its icon). Opened again from Android's recent apps, hours later, the app went to
 * the page the old tap had asked for: Android starts it with the tap's own intent, marked as coming from that list.
 * The real activity, no phone. One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RecentAppsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun onTab(name: String) = rule.onAllNodes(
        hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and isSelected()).fetchSemanticsNodes().isNotEmpty()

    @Test fun anOldTapOnAWidgetIsNotFollowedAgain() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val tap = Intent(app, MainActivity::class.java).putExtra(Widgets.EXTRA_OPEN, "QIBLA")
        ActivityScenario.launch<MainActivity>(tap).use { rule.waitUntil(60_000) { onTab("Qibla") } }
        ActivityScenario.launch<MainActivity>(Intent(tap).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)).use {
            rule.waitUntil(60_000) { onTab("Today") || onTab("Qibla") }
            rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            assertTrue("opened again from the recent apps: Today, not the page of the old tap", onTab("Today"))
        }
    }
}
