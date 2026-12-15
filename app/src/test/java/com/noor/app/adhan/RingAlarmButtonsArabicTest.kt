package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * (0.37) An alarm's ringing screen in Arabic: Stop («إيقاف») is the large gold button at the foot, Snooze the pane of
 * glass above it; both are buttons, read out by their words, at least 48 dp each way, and each does its own thing.
 * No alarm has the du'a after the Adhan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w360dp-h800dp-xhdpi")
class RingAlarmButtonsArabicTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun SemanticsNodeInteraction.box() = getUnclippedBoundsInRoot()

    @Test fun anAlarmsStopAndSnoozeInArabic() {
        val dubai = ZoneId.of("Asia/Dubai")
        val alarm = ringUi(Playing("قبل الفجر بـ ٢٥ دقيقة", "الفجر ٥:١٢ ص · دبي", 0L, 2, "غفوة ١٠ دقائق", loop = true, snoozeMinutes = 10), true, dubai, RingSky.of(-23.5, false))
        assertTrue("an alarm has no du'a", !alarm.dua)
        var stops = 0; var snoozes = 0
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) {
                    RingScreen(alarm, RingPhase.RINGING, { "٤:٤٧" to "ص" }, { stops++ }, { snoozes++ }, {}, {}, progress = { 0f }, remaining = { null })
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(PHASE_GUARD_MS + TAP_GUARD_MS + 500); rule.waitForIdle()
        val stop = rule.onNodeWithTag("ring_stop"); val snooze = rule.onNodeWithTag("ring_snooze")
        stop.assertIsDisplayed().assert(hasText("إيقاف")).assertHasClickAction()
        snooze.assertIsDisplayed().assert(hasText("غفوة ١٠ دقائق")).assertHasClickAction()
        for ((name, b) in listOf("Stop" to stop, "Snooze" to snooze)) {
            b.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            val r = b.box()
            assertTrue("$name is 48 dp each way at least ($r)", r.bottom - r.top >= 48.dp && r.right - r.left >= 48.dp)
        }
        assertTrue("Stop is the larger", stop.box().let { it.bottom - it.top } > snooze.box().let { it.bottom - it.top })
        assertTrue("Snooze stands above Stop, apart", stop.box().top - snooze.box().bottom >= 16.dp)
        assertTrue("there is no du'a card", rule.onAllNodes(SemanticsMatcher("dua") { it.config.getOrNull(SemanticsProperties.TestTag) == "ring_dua" }).fetchSemanticsNodes().isEmpty())
        snooze.performClick(); rule.waitForIdle()
        assertEquals(1, snoozes); assertEquals(0, stops)
    }
}
