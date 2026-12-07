package com.noor.app.adhan

import com.noor.prayer.text.Langs
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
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
 * (0.33) What the hand can do on the ringing screen, and what it cannot do by mistake: Stop is slid to the end of its
 * track (a touch, a short pull, a pull that starts off the knob do nothing), in the direction the language reads; a
 * screen reader's plain click stops; an alarm has Snooze and no Hide, the Adhan Hide and no Snooze; an ended sound has
 * Done alone, and the controls that have gone cannot be touched or read out. The page is not composed again as time
 * passes, and its clock stands still while the screen is out of sight. One method: a single activity serves it all.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dubai = ZoneId.of("Asia/Dubai")
    private val fajr = ringUi(Playing("Time for Fajr", "5:12 AM · Dubai", 0L, prayer = Prayer.FAJR), Langs.EN, dubai, RingSky.of(-18.0, false), "Makkah", adhan = true)
    private val alarm = ringUi(Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), Langs.EN, dubai, RingSky.of(-23.5, false))

    private var case by mutableStateOf(0)
    private var ui by mutableStateOf(fajr)
    private var phase by mutableStateOf(RingPhase.RINGING)
    private var rtl by mutableStateOf(false)
    private var motion by mutableStateOf(false)
    private var enabled by mutableStateOf(true)
    private val progress = mutableFloatStateOf(0.1f)
    private var remaining by mutableStateOf<String?>("3:20")
    private var clock by mutableStateOf("5:12" to "AM")
    private var stops = 0; private var snoozes = 0; private var hides = 0; private var dones = 0; private var cancels = 0

    private fun slide() = rule.onNodeWithTag("slide_to_stop", useUnmergedTree = true)

    @Test fun theRingingScreen() {
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides motion, LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(ThemeMode.DARK) {
                    when (case) {
                        0 -> Box(Modifier.padding(20.dp).width(320.dp)) { SlideToStop("Slide to stop", "Stop", { stops++ }, enabled = enabled) }
                        else -> RingScreen(ui, phase, { clock }, { stops++ }, { snoozes++ }, { hides++ }, { dones++ },
                            progress = { progress.floatValue }, remaining = { remaining }, snoozedAt = "4:57" to "AM", onStopSnoozed = { cancels++ })
                    }
                }
            }
        }
        val d = rule.density.density
        fun knobToEnd(part: Float, fromKnob: Boolean = true) = slide().performTouchInput {
            // (The knob's middle is 32 dp from the end the language reads from; the track is 320 dp long.)
            val start = if (fromKnob) 32f * d else width / 2f
            val x0 = if (rtl) width - start else start
            val reach = (width - 64f * d) * part
            swipe(Offset(x0, height / 2f), Offset(if (rtl) x0 - reach else x0 + reach, height / 2f), 300L)
        }

        // ---- The slide alone ----
        slide().performClick(); rule.waitForIdle()
        assertEquals("a touch does not stop", 0, stops)
        knobToEnd(0.45f); rule.waitForIdle()
        assertEquals("a short pull does not stop (the knob goes back)", 0, stops)
        knobToEnd(1f, fromKnob = false); rule.waitForIdle()
        assertEquals("a pull that does not start on the knob does not stop", 0, stops)
        knobToEnd(1f); rule.waitForIdle()
        assertEquals("the knob drawn to the end stops", 1, stops)
        knobToEnd(1f); rule.waitForIdle()
        assertEquals("and only once", 1, stops)
        // Its name and its plain click, for a screen reader, a switch, a keyboard.
        case = 9; rule.waitForIdle(); case = 0; rule.waitForIdle(); stops = 0
        val node = rule.onNodeWithContentDescription("Stop").fetchSemanticsNode()
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        rule.onNodeWithContentDescription("Stop").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        assertEquals("a screen reader's click stops", 1, stops)
        // Right to left: the knob starts at the right and goes left.
        rtl = true; case = 9; rule.waitForIdle(); case = 0; rule.waitForIdle(); stops = 0
        knobToEnd(1f); rule.waitForIdle()
        assertEquals("in Arabic the knob is drawn from right to left", 1, stops)
        rtl = false; case = 9; rule.waitForIdle(); case = 0; rule.waitForIdle(); stops = 0
        slide().performTouchInput { swipe(Offset(width - 32f * d, height / 2f), Offset(32f * d, height / 2f), 300L) }; rule.waitForIdle()
        assertEquals("in English a pull from the far end does nothing", 0, stops)
        // (0.33 review) A keyboard or a D-pad reaches it, and Enter stops, once.
        case = 9; rule.waitForIdle(); case = 0; rule.waitForIdle(); stops = 0
        slide().requestFocus(); rule.waitForIdle()
        slide().assertIsFocused()
        slide().performKeyInput { pressKey(Key.Enter) }; rule.waitForIdle()
        assertEquals("Enter stops", 1, stops)
        slide().performKeyInput { pressKey(Key.DirectionCenter) }; rule.waitForIdle()
        assertEquals("and only once", 1, stops)
        case = 9; rule.waitForIdle(); case = 0; rule.waitForIdle(); stops = 0
        // Switched off (the controls have given way): nothing.
        enabled = false; rule.waitForIdle()
        knobToEnd(1f); rule.waitForIdle()
        assertEquals(0, stops)
        enabled = true

        // ---- The Adhan ----
        case = 1; ui = fajr; rule.waitForIdle()
        rule.onNodeWithText("Fajr").assertIsDisplayed()
        val title = rule.onNodeWithContentDescription("Time for Fajr").fetchSemanticsNode()
        assertTrue("the prayer's name is the page's heading", title.config.contains(SemanticsProperties.Heading))
        // What sounds leads: the prayer's name is larger than the time under it.
        val nameH = rule.onNodeWithText("Fajr", useUnmergedTree = true).getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val timeBox = rule.onNodeWithText("5:12", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the prayer's name leads ($nameH against the time's ${timeBox.bottom - timeBox.top})", nameH > timeBox.bottom - timeBox.top)
        assertTrue("the name stands over the time", rule.onNodeWithText("Fajr", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom <= timeBox.top + 0.5.dp)
        rule.onNodeWithContentDescription("3:20 left").assertIsDisplayed()
        // (0.33 review) The voice is named as a voice; the time left keeps the app's countdown minus (the lead's word).
        rule.onNodeWithText("Makkah Adhan", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("−3:20", substring = true, useUnmergedTree = true).assertIsDisplayed()
        assertTrue("the Adhan has no Snooze", rule.onAllNodes(SemanticsMatcher("snooze") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Snooze" in it.text } }).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Hide and keep playing").assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, hides)
        assertTrue("Hide is 48 dp high at least", rule.onNodeWithText("Hide and keep playing").getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 47.9.dp)
        assertTrue("the slide is 56 dp high at least", slide().getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 56.dp)
        knobToEnd(1f); rule.waitForIdle()
        assertEquals(1, stops)

        // ---- An alarm ----
        // (A screen of its own, as on the phone: the Adhan's slide above was drawn to its end and has done its work.)
        case = 0; rule.waitForIdle(); case = 1; ui = alarm; rule.waitForIdle()
        rule.onNodeWithText("25 minutes before Fajr").assertIsDisplayed()
        assertTrue("an alarm's name stands over its time", rule.onNodeWithText("25 minutes before Fajr", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom <=
            rule.onNodeWithText("5:12", useUnmergedTree = true).getUnclippedBoundsInRoot().top + 0.5.dp)
        assertTrue("an alarm has no Hide", rule.onAllNodes(SemanticsMatcher("hide") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Hide" in it.text } }).fetchSemanticsNodes().isEmpty())
        assertTrue("Snooze is 64 dp high", rule.onNodeWithText("Snooze 10 min").getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 64.dp)
        rule.onNodeWithText("Snooze 10 min").assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, snoozes)
        // Snoozed (0.33 review): the time it rings again is the large time, under "Snoozed until"; Snooze has gone; the
        // slide stays and now stops the alarm altogether.
        val wordsTop = rule.onNodeWithTag("ring_words").getUnclippedBoundsInRoot().top
        phase = RingPhase.SNOOZED; rule.waitForIdle()
        rule.onNodeWithContentDescription("Snoozed until 4:57 AM").assertIsDisplayed()
        assertTrue("the time now has given way to 4:57", rule.onAllNodes(SemanticsMatcher("5:12") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "5:12" } }, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertEquals("the words do not move when it is snoozed", wordsTop, rule.onNodeWithTag("ring_words").getUnclippedBoundsInRoot().top)
        assertTrue("Snooze has gone, to touch and to read", rule.onAllNodes(SemanticsMatcher("snooze") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Snooze 10 min" in it.text } }).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithContentDescription("Stop alarm").assertIsDisplayed()
        slide().performClick(); rule.waitForIdle()
        assertEquals("a touch does not cancel it", 0, cancels)
        knobToEnd(1f); rule.waitForIdle()
        assertEquals("the knob drawn to the end cancels the snooze", 1, cancels)
        assertEquals("and does not stop anything else", 1, stops)

        // ---- Ended: Done alone, under what has finished (0.33 review) ----
        ui = fajr; phase = RingPhase.ENDED; rule.waitForIdle()
        rule.onNodeWithText("Adhan finished · Makkah", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("Done is 56 dp high at least", rule.onNodeWithText("Done").getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 56.dp)
        rule.onNodeWithText("Done").assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, dones)
        assertTrue(rule.onAllNodes(SemanticsMatcher("stop or hide") { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains("Stop") || n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Hide" in it.text }
        }).fetchSemanticsNodes().isEmpty())
        val before = stops
        rule.onNodeWithTag("ring_foot").performTouchInput { swipe(Offset(56f * d, height * 0.55f), Offset(width - 30f * d, height * 0.55f), 300L) }; rule.waitForIdle()
        assertEquals("the slide that has gone cannot be pulled", before, stops)

        // ---- Time passing composes only the words that change ----
        rule.mainClock.autoAdvance = false
        phase = RingPhase.RINGING; motion = true
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        val pages = RingDebug.pageCompositions
        val ticks = RingDebug.ticks
        repeat(6) { i ->
            progress.floatValue = 0.1f + i * 0.01f; remaining = "3:${19 - i}"; if (i == 3) clock = "5:13" to "AM"
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        }
        assertEquals("the page was composed again as time passed", pages, RingDebug.pageCompositions)
        assertTrue("the picture is alive while in sight (${RingDebug.ticks - ticks} steps in 6 s)", RingDebug.ticks - ticks in 60..200)
        rule.onNodeWithText("5:13").assertIsDisplayed()
        rule.onNodeWithContentDescription("3:14 left").assertIsDisplayed()
        // Out of sight (the screen off, another app in front): the picture's clock stands still.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.mainClock.advanceTimeBy(500)
        val still = RingDebug.ticks
        rule.mainClock.advanceTimeBy(3000)
        assertEquals("the picture went on moving out of sight", still, RingDebug.ticks)
    }
}
