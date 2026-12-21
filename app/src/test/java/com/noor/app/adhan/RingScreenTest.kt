package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
 * (0.33; 0.35) What the hand can do on the ringing screen, and what it cannot do by mistake: Stop is one large button,
 * tapped (0.35: the slide could not be done half asleep), which acts when the finger lifts, not when it lands, does
 * nothing for a touch that began in the first moments the screen is up (nor shows a press), and only once; a screen
 * reader's click and a keyboard's Enter stop; an alarm that has Snooze has Stop as the large gold button and Snooze as glass
 * above it, apart, never taller than it even in the largest text (0.37; 0.35 had them the other way round), and no Hide; the Adhan Hide (at the top, far from Stop: 0.35 review) and no
 * Snooze; snoozed, nothing is left to touch (0.35 review: the screen says until when and goes); an ended sound has Done
 * alone, which takes no touch in its first moments either, and the controls that have gone cannot be touched or read out. The page is not composed again as time passes, and its clock stands still while the screen is
 * out of sight. One method: a single activity serves it all.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dubai = ZoneId.of("Asia/Dubai")
    private val fajr = ringUi(Playing("Time for Fajr", "5:12 AM · Dubai", 0L, prayer = Prayer.FAJR), false, dubai, RingSky.of(-18.0, false), "Makkah", adhan = true)
    private val alarm = ringUi(Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), false, dubai, RingSky.of(-23.5, false))

    private var case by mutableStateOf(1)
    private var ui by mutableStateOf(fajr)
    private var phase by mutableStateOf(RingPhase.RINGING)
    private var motion by mutableStateOf(false)
    private val progress = mutableFloatStateOf(0.1f)
    private var remaining by mutableStateOf<String?>("3:20")
    private var clock by mutableStateOf("5:12" to "AM")
    private var stops = 0; private var snoozes = 0; private var hides = 0; private var dones = 0
    private var fontScale by mutableStateOf(1f)

    private fun stop() = rule.onNodeWithTag("ring_stop")
    private var inputModes: androidx.compose.ui.input.InputModeManager? = null
    private fun height(n: SemanticsNodeInteraction) = n.getUnclippedBoundsInRoot().let { it.bottom - it.top }

    @Test fun theRingingScreen() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides motion) {
                NoorTheme(ThemeMode.DARK) {
                    inputModes = androidx.compose.ui.platform.LocalInputModeManager.current
                    val d = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                        if (case == 1) RingScreen(ui, phase, { clock }, { stops++ }, { snoozes++ }, { hides++ }, { dones++ },
                            progress = { progress.floatValue }, remaining = { remaining }, snoozedAt = "4:57" to "AM")
                    }
                }
            }
        }
        rule.waitForIdle()
        /** The screen comes up again, as a new alert's does, and its first moments pass. */
        fun again() { case = 9; rule.waitForIdle(); case = 1; rule.waitForIdle(); rule.mainClock.advanceTimeBy(TAP_GUARD_MS + 100); rule.waitForIdle() }
        /** The screen changes ([to]), and the first moments after the change pass. */
        fun becomes(to: RingPhase) { phase = to; rule.waitForIdle(); rule.mainClock.advanceTimeBy(PHASE_GUARD_MS + 100); rule.waitForIdle() }

        // ---- Stop ----
        // A touch in the first moments the screen is up (a hand that was already on the glass) does nothing, and shows no press.
        rule.mainClock.advanceTimeBy(200); rule.waitForIdle()
        stop().assertIsNotEnabled()
        stop().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("ring_hide").performClick(); rule.waitForIdle()
        assertEquals("a tap within the first moments does not stop", 0, stops)
        assertEquals("nor hide", 0, hides)
        // A finger that landed then and lifts after them does nothing either: the button stays off (and shows no press)
        // until that finger has lifted, and is there for the next.
        stop().performTouchInput { down(center) }; rule.waitForIdle()
        rule.mainClock.advanceTimeBy(TAP_GUARD_MS); rule.waitForIdle()
        stop().assertIsNotEnabled()
        stop().performTouchInput { up() }; rule.waitForIdle()
        assertEquals("a press that began in the first moments does not stop when it lifts after them", 0, stops)
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        stop().assertIsEnabled()
        // A press is not a tap: it stops when the finger lifts, and a finger that slides off before lifting does nothing.
        stop().performTouchInput { down(center) }; rule.waitForIdle()
        assertEquals("a finger that has landed has not stopped it yet", 0, stops)
        stop().performTouchInput { moveTo(Offset(center.x, -200f)); up() }; rule.waitForIdle()
        assertEquals("a finger that slid off before lifting does not stop", 0, stops)
        stop().performTouchInput { down(center) }; rule.waitForIdle()
        stop().performTouchInput { up() }; rule.waitForIdle()
        assertEquals("a tap stops", 1, stops)
        stop().performClick(); rule.waitForIdle()
        assertEquals("and only once", 1, stops)
        rule.mainClock.autoAdvance = true
        // Its name and its plain click, for a screen reader, a switch, a keyboard.
        again(); stops = 0
        val node = stop().fetchSemanticsNode()
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        stop().assert(hasText("Stop")).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        assertEquals("a screen reader's click stops", 1, stops)
        // A keyboard or a D-pad reaches it, and Enter stops, once.
        again(); stops = 0
        // (As with a keyboard or a D-pad: Android leaves touch mode, and the button takes the focus.)
        rule.runOnIdle { inputModes!!.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
        stop().requestFocus(); rule.waitForIdle()
        stop().assertIsFocused()
        stop().performKeyInput { pressKey(Key.Enter) }; rule.waitForIdle()
        assertEquals("Enter stops", 1, stops)
        stop().performKeyInput { pressKey(Key.DirectionCenter) }; rule.waitForIdle()
        assertEquals("and only once", 1, stops)
        again(); stops = 0
        // (0.35) Large: 72 dp high at the least, the foot's whole width (the screen less its margins).
        assertTrue("Stop is 72 dp high at least (${height(stop())})", height(stop()) >= 72.dp)
        assertTrue("Stop is the foot's width", stop().getUnclippedBoundsInRoot().let { it.right - it.left } >= 300.dp)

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
        // (0.33 review) The voice is named as a voice. (0.38) The time left is said ("3:20 left", above), not written: the
        // capsule says only what sounds, as Samsung's Clock and Apple's alarm screens show no countdown.
        rule.onNodeWithText("Makkah Adhan", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("no countdown is written", rule.onAllNodes(SemanticsMatcher("3:20") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "3:20" in it.text } }, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("the Adhan has no Snooze", rule.onAllNodes(SemanticsMatcher("snooze") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Snooze" in it.text } }).fetchSemanticsNodes().isEmpty())
        again(); stops = 0
        val hide = rule.onNodeWithTag("ring_hide")
        hide.assert(hasText("Hide and keep playing")).assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, hides)
        assertTrue("Hide is 48 dp high at least", height(hide) >= 47.9.dp)
        // (0.37, the owner: "why is one button on the top of the screen and the other is on the bottom?") The buttons are
        // one group at the foot: Hide, of glass, directly above the gold Stop and apart from it, smaller; nothing at the top.
        hide.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        val hideBox = hide.getUnclippedBoundsInRoot(); val stopBox = stop().getUnclippedBoundsInRoot()
        assertTrue("Hide stands under the words, in the foot", hideBox.top >= rule.onNodeWithTag("ring_words").getUnclippedBoundsInRoot().bottom)
        assertTrue("Hide is in the group at the foot", hideBox.top >= rule.onNodeWithTag("ring_foot").getUnclippedBoundsInRoot().top)
        assertTrue("Hide stands directly above Stop, 16 dp apart at least and no more than 40", stopBox.top - hideBox.bottom in 16.dp..40.dp)
        assertTrue("Stop is the larger", height(stop()) > height(hide) && stopBox.right - stopBox.left > hideBox.right - hideBox.left)
        stop().performClick(); rule.waitForIdle()
        assertEquals(1, stops)

        // ---- An alarm ----
        // (A screen of its own, as on the phone: the Adhan's Stop above has done its work.)
        ui = alarm; again()
        stops = 0
        rule.onNodeWithText("25 minutes before Fajr").assertIsDisplayed()
        assertTrue("an alarm's name stands over its time", rule.onNodeWithText("25 minutes before Fajr", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom <=
            rule.onNodeWithText("5:12", useUnmergedTree = true).getUnclippedBoundsInRoot().top + 0.5.dp)
        assertTrue("an alarm has no Hide", rule.onAllNodes(SemanticsMatcher("hide") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Hide" in it.text } }).fetchSemanticsNodes().isEmpty())
        // (0.37, the owner's coordinator: "Stop primary and Snooze secondary"; 0.35 had them the other way round) An alarm
        // that has Snooze: the large gold button at the foot stops; Snooze is the second button, of glass, above it and
        // apart, smaller, plainly "Snooze 10 min", 56 dp high at least.
        val snooze = rule.onNodeWithTag("ring_snooze")
        snooze.assert(hasText("Snooze 10 min"))
        stop().assert(hasText("Stop"))
        snooze.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        stop().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        assertTrue("Snooze is 56 dp high at least", height(snooze) >= 56.dp)
        assertTrue("Stop is the large one (72 dp, the foot's width)", height(stop()) >= 72.dp && stop().getUnclippedBoundsInRoot().let { it.right - it.left } >= 300.dp)
        assertTrue("Stop is the larger", height(stop()) > height(snooze) && stop().getUnclippedBoundsInRoot().let { it.right - it.left } > snooze.getUnclippedBoundsInRoot().let { it.right - it.left })
        assertTrue("Snooze stands above Stop, 16 dp apart at least", stop().getUnclippedBoundsInRoot().top - snooze.getUnclippedBoundsInRoot().bottom >= 16.dp)
        snooze.assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, snoozes)
        assertEquals("Snooze does not stop", 0, stops)
        // Snoozed (0.33 review): the time it rings again is the large time, under "Snoozed until"; (0.35 review) nothing
        // is left to touch: the screen goes in a moment (the activity), the notification keeps "Stop alarm".
        val wordsTop = rule.onNodeWithTag("ring_words").getUnclippedBoundsInRoot().top
        becomes(RingPhase.SNOOZED)
        rule.onNodeWithContentDescription("Snoozed until 4:57 AM").assertIsDisplayed()
        assertTrue("the time now has given way to 4:57", rule.onAllNodes(SemanticsMatcher("5:12") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "5:12" } }, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertEquals("the words do not move when it is snoozed", wordsTop, rule.onNodeWithTag("ring_words").getUnclippedBoundsInRoot().top)
        assertTrue("Snooze has gone, to touch and to read", rule.onAllNodes(SemanticsMatcher("snooze") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Snooze 10 min" in it.text } }).fetchSemanticsNodes().isEmpty())
        assertTrue("Stop has gone too, to touch and to read", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isEmpty())

        // ---- Ended: Done alone, under what has finished (0.33 review) ----
        // (0.35 review) Done takes no touch in the first moments after it comes where Stop was: a second tap does nothing.
        rule.mainClock.autoAdvance = false
        ui = fajr; phase = RingPhase.ENDED; rule.waitForIdle(); rule.mainClock.advanceTimeBy(300); rule.waitForIdle()
        rule.onNodeWithText("Done").performClick(); rule.waitForIdle()
        assertEquals("a tap in Done's first moments does nothing", 0, dones)
        rule.mainClock.advanceTimeBy(PHASE_GUARD_MS); rule.waitForIdle()
        rule.mainClock.autoAdvance = true
        // (0.37, the owner: no "Adhan finished": the du'a and Done are all there is once it has ended; the prayer's name stays.)
        assertTrue("no \"finished\" line", rule.onAllNodesWithText("finished", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("nor the sound's capsule", rule.onAllNodesWithTag("ring_pill", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Fajr", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("Done is 56 dp high at least", rule.onNodeWithText("Done").getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 56.dp)
        rule.onNodeWithText("Done").assertHasClickAction().performClick(); rule.waitForIdle()
        assertEquals(1, dones)
        assertTrue("Stop and Hide have gone, to touch and to read", rule.onAllNodes(SemanticsMatcher("stop or hide") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Stop" in it.text || "Hide" in it.text }
        }).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isEmpty())

        // ---- The largest text (0.35 review): the glass button is never taller than the gold one ----
        phase = RingPhase.RINGING; ui = alarm; fontScale = 2f; again()
        assertTrue("at 200% the glass Snooze (${height(rule.onNodeWithTag("ring_snooze"))}) is not taller than the gold Stop (${height(stop())})",
            height(rule.onNodeWithTag("ring_snooze")) <= height(stop()) + 0.5.dp)
        // The gold Stop stops, and does not snooze.
        stops = 0; snoozes = 0
        stop().performClick(); rule.waitForIdle()
        assertEquals(1, stops); assertEquals(0, snoozes)
        fontScale = 1f; ui = fajr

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
