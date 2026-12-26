package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertSettings
import com.noor.testing.steadyComposeRule
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.WatchState
import com.noor.wear.ui.AlertSettingsScreen
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) A watch set up from the phone gives no sign at a prayer until the phone's alerts are for the watch too,
 * which at first they are not; and its page "Prayer alerts" said only "Set in Minhad on your phone.". Who read it thought that
 * the watch would call them. The page says that it gives none, where it gives none, and only there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class SilentWatchSaysSoTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private fun times(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun theAlertsPageSaysWhatTheWatchDoes() {
        var alerts by mutableStateOf<AlertSettings?>(null)
        rule.setContent {
            val c = TestConfigs.dubai("en").copy(alerts = alerts)
            NoorWearTheme(c) { t -> AlertSettingsScreen(SettingsUi(WatchState(c, ConfigSource.PHONE, null, true, null)), t, SettingsActions()) }
        }
        val silent = linkedMapOf(
            "the phone has sent none" to null,
            "all off on the phone" to AlertSettings(enabled = false, device = AlertDevice.BOTH),
            "for the phone only" to AlertSettings(enabled = true, device = AlertDevice.PHONE),
        )
        val calls = linkedMapOf(
            "for the watch" to AlertSettings(enabled = true, device = AlertDevice.WATCH),
            "for both" to AlertSettings(enabled = true, device = AlertDevice.BOTH),
        )
        val said = (silent + calls).mapValues { (_, a) -> alerts = a; rule.waitForIdle(); times("No prayer alerts on the watch.") to times("Set in Minhad on your phone.") }
        assertEquals(silent.mapValues { 1 to 1 } + calls.mapValues { 0 to 1 }, said)
    }
}
