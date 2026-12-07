package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 0.35 bug hunt (D4): the counter takes up a state given from outside (a preset chosen, a reset, on the options page)
 * while it stays composed, as it does behind the options page. Until 0.34 it kept the first one: it went on showing the
 * old preset, and its next count wrote the old preset back over the choice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class TasbihPresetTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aPresetChosenElsewhereIsTheCountersAtOnce() {
        val today = LocalDate.of(2026, 11, 5)
        var state by mutableStateOf(TasbihState(preset = TasbihPreset.AFTER_PRAYER, stepIndex = 0, count = 20, day = today, today = 120, lifetime = 500))
        var saved: TasbihState? = null
        val config = TestConfigs.dubai("en")
        rule.setContent {
            NoorWearTheme(config) { t -> NoorScaffold { TasbihScreen(state, t, TasbihControls(today = { today }, onChange = { saved = it; state = it })) } }
        }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("SubhanAllah", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        // Chosen on the options page (the view model's state changes; the counter is not composed again from scratch).
        state = state.choose(TasbihPreset.ISTIGHFAR)
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Astaghfirullah", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        rule.onRoot().performClick()
        rule.waitForIdle()
        assertEquals(TasbihPreset.ISTIGHFAR, saved?.preset)
        assertEquals(1, saved?.count)
        // A reset likewise.
        state = state.reset()
        rule.waitForIdle()
        rule.onRoot().performClick()
        rule.waitForIdle()
        assertEquals(1, saved?.count)
        assertEquals(TasbihPreset.ISTIGHFAR, saved?.preset)
    }
}
