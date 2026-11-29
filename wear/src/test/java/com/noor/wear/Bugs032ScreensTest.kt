package com.noor.wear

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import com.noor.prayer.LocalSetup
import com.noor.wear.ui.AlertSection
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Numeral
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 0.32, the watch's bug hunt (docs/BUGS_032_WATCH.md): what was seen on a Wear OS 6 emulator, held here so it stays
 * mended. On the 450 px round display of the owner's Galaxy Watch 5 Pro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class Bugs032ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun has(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * With Arabic-Indic digits the home screen's countdown lost its last figure ("١٠:٣١:٥١" drawn "١٠:٣١:٥"): the quiet
     * colons were drawn closer with a negative letter spacing, the line was measured narrower than it is drawn, and the
     * last figure went to a second line that one line does not show.
     */
    @Test fun aCountdownIsDrawnWhole() {
        // The cause, held: a colon is made quieter by its colour alone, never by a weight or a letter spacing of its own
        // (each changes how the line is measured).
        for (s in listOf("١٠:٣١:٥١", "٢٣:٠٧")) {
            val styled = com.noor.wear.ui.numeralText(s, androidx.compose.ui.graphics.Color.White, softColons = true)
            assertEquals(s, styled.text)
            assertTrue("colons are styled", styled.spanStyles.isNotEmpty())
            for (span in styled.spanStyles) {
                assertEquals("no letter spacing on a colon", androidx.compose.ui.unit.TextUnit.Unspecified, span.item.letterSpacing)
                assertEquals("no weight of its own on a colon", null, span.item.fontWeight)
                assertEquals("no size of its own on a colon", androidx.compose.ui.unit.TextUnit.Unspecified, span.item.fontSize)
            }
        }
        // And every figure is laid out on the one line, at the home screen's sizes for its length. (Robolectric's text
        // layout did not lose the figure before the fix either: the emulator is where it showed.)
        val layouts = mutableMapOf<String, TextLayoutResult>()
        val texts = listOf("١٠:٣١:٥١", "١:٠٧:٣٥", "٢٣:٠٧", "٧:٣٥", "10:31:51", "1:07:35", "7:35")
        fun sizes(s: String) = when { s.length <= 5 -> listOf(48f, 58f); s.length <= 7 -> listOf(40f, 48f); else -> listOf(35f, 42f) }
        rule.setContent {
            NoorWearTheme(TestConfigs.dubai("ar", arabicDigits = true)) { _ ->
                androidx.compose.foundation.layout.Column {
                    for ((i, s) in texts.withIndex()) for (size in sizes(s)) {
                        Numeral(s, size.sp, softColons = i < 4, onTextLayout = { layouts["$s@$size"] = it })
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(texts.size * 2, layouts.size)
        for ((key, r) in layouts) {
            val text = key.substringBefore('@')
            assertEquals("$key on one line", 1, r.lineCount)
            assertEquals("$key: every figure on the line", text.length, r.getLineEnd(0))
            assertFalse("$key: nothing cut", r.hasVisualOverflow)
        }
    }

    /** The countdown is the prayer's time less the clock's, rounded up to the second, as on the phone since 0.24. */
    @Test fun theCountdownMatchesTheClock() {
        // Half a second past 14:51:00: Asr (15:14:00) is 22:59.5 away, and the countdown says 23:00 (the phone's figure).
        val now = TestConfigs.afternoon.plusMillis(500)
        rule.setContent {
            NoorWearTheme(TestConfigs.dubai("en")) { t -> NoorScaffold { HomeScreen(TestConfigs.dubai("en"), t, { now }, HomeExtras()) } }
        }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        assertTrue("23:00 to Asr", has("23:00"))
        assertFalse("not a second short", has("22:59"))
    }

    /**
     * With English or Arabic chosen for Minhad the screens' context is the language's, not the activity: the activity
     * is still found, so a permission refused for good leads to the watch's page for the app instead of nothing.
     */
    @Test fun theActivityIsFoundInEitherLanguage() {
        var lang by androidx.compose.runtime.mutableStateOf("en")
        var seen: android.app.Activity? = null
        var contextIsActivity = false
        rule.setContent {
            NoorWearTheme(TestConfigs.dubai(lang)) { _ ->
                contextIsActivity = androidx.compose.ui.platform.LocalContext.current is android.app.Activity
                seen = com.noor.wear.ui.currentActivity()
            }
        }
        for (l in listOf("en", "ar", "")) {
            lang = l
            rule.waitForIdle()
            assertTrue("$l: the activity", seen === rule.activity)
            if (l.isNotEmpty()) assertFalse("$l: (the case that failed) the language's context is not the activity", contextIsActivity)
        }
    }

    /** The home screen's "Next:" line moves on once that alert's time has come, with the app open. */
    @Test fun theNextAlertMovesOnWithTheApp() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val zone = ZoneId.of("Asia/Dubai")
        val asr = ZonedDateTime.of(2026, 11, 4, 15, 14, 0, 0, zone).toInstant()
        var now: Instant = asr.minusSeconds(60)
        val c = TestConfigs.dubai("en").copy(alerts = LocalSetup(alertsOn = true).alertSettings())
        rule.setContent { NoorWearTheme(c) { t -> AlertSection(c, t) { now } } }
        rule.waitForIdle()
        assertTrue("before Asr: Asr", has("Next: Asr 3:14 PM"))
        now = asr.plusSeconds(30)
        rule.mainClock.advanceTimeBy(65_000); rule.waitForIdle()
        assertTrue("after Asr: Maghrib", has("Next: Maghrib 5:40 PM"))
        assertFalse("Asr no longer said to be next", has("Next: Asr 3:14 PM"))
    }
}
