package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.Relocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.34) The locate button in the hand (software): a touch asks for the search; TalkBack's words, in English and Arabic,
 * and "Finding your location…" while it runs (since 10 December 2026 in the capsule's own menu); the answer is read as it comes (a polite
 * live region), "Turn on" opens the phone's location settings (here: the screen is told), and a touch puts the answer
 * away. Not a phone: Android's own permission dialog and location settings are not here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class RelocateTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theButtonInTheHand() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val rig = RelocateRig()
        h.start2(tables, rig)
        // (10 December 2026, the owner: "incorporate the refresh location feature inside when you press the location
        // name") No button beside the capsule any more: a touch on the capsule offers it, first in its menu.
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("place_pill"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("no button on the sky line", rule.onAllNodes(hasTestTag("locate"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        fun pill() = rule.onNodeWithTag("place_pill", useUnmergedTree = true)
        fun locate() = rule.onNodeWithTag("locate", useUnmergedTree = true)
        fun desc() = locate().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        fun openMenu() {
            pill().performClick(); rule.waitForIdle()
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("locate"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }

        openMenu()
        assertEquals("Update to my current location", desc())
        assertTrue("and the other place, beside it", rule.onAllNodes(hasTestTag("change_location"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        locate().performClick(); rule.waitForIdle()
        assertEquals("a touch asks for the search", 1, rig.taps)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("the menu goes once used", rule.onAllNodes(hasTestTag("locate"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rig.refreshing = true; rule.waitForIdle()
        assertEquals("the capsule says so while it runs", "Finding your location…", pill().fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        rig.refreshing = false; rule.waitForIdle()

        // The answer "Location is off": read as it comes; its "Turn on"; a touch on it puts it away.
        rig.event = Relocator.Event(1, Relocator.Outcome.ServicesOff)
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val answer = rule.onNodeWithTag("locate_answer", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("a live region", answer.config.contains(SemanticsProperties.LiveRegion))
        rule.onNodeWithTag("locate_turn_on", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertEquals(1, rig.turnOns)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("gone once used", rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rig.event = Relocator.Event(2, Relocator.Outcome.NoFix)
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("locate_answer", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("a touch puts it away", rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // It goes by itself too (3.5 s for one line).
        rig.event = Relocator.Event(3, Relocator.Outcome.NoFix)
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(4_500); rule.waitForIdle()
        assertTrue("gone after its few seconds", rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // The permission's own outcome has no words (the screen asks instead).
        rig.event = Relocator.Event(4, Relocator.Outcome.NoPermission)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        fun pillWords() = pill().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue("English joins the place and how it was chosen with a comma: ${pillWords()}", pillWords().contains(", "))
        h.arabic = true; rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        // (Bug hunt, 11 December 2026) TalkBack read "دبي, اخترتها أنت", a Latin comma in Arabic.
        assertTrue("Arabic's own comma: ${pillWords()}", pillWords().contains("، ") && !pillWords().contains(","))
        openMenu()
        assertEquals("تحديث موقعي الحالي", desc())
    }
}
