package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DuaEvidence
import com.noor.prayer.dua.DuaItem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * (0.37) The du'a after the Adhan on the Adhan's ringing screen, in English: not while the Adhan plays, there in its last
 * seconds and once it has ended. (The 11 December review: compact, one hadith.) One hadith, Sahih al-Bukhari 614: its
 * translation's opening ("Narrated Jabir ... said,"), its chain's line and its whole Arabic text with the du'a in it,
 * then the du'a's Latin spelling shown at once (nothing to open), its meaning as the published translation gives it,
 * and the reference. No second hadith, nothing to expand. The card stands on the buttons, under half the screen, every
 * word in sight without scrolling, the prayer's words in sight above it; at twice the text size it does not grow, its
 * words scroll inside it, read to the last. Never on an alarm's screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingDuaCardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theDuaAfterTheAdhan() {
        val dubai = ZoneId.of("Asia/Dubai")
        val maghrib = ringUi(Playing("Time for Maghrib", "5:41 PM · Dubai", 0L, prayer = Prayer.MAGHRIB), false, dubai, RingSky.of(-2.0, true), "Makkah", adhan = true)
        val alarm = ringUi(Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), false, dubai, RingSky.of(-23.5, false))
        assertTrue("a prayer's Adhan brings its du'a", maghrib.dua)
        assertTrue("an alarm does not", !alarm.dua)
        assertTrue("nor Shuruq", !ringUi(Playing("Shuruq · Fajr time has ended", "6:31 AM · Dubai", 0L, prayer = Prayer.SHURUQ), false, dubai, RingSky.of(0.0, false), adhan = true).dua)
        assertTrue("nor a sound not known to be an Adhan", !ringUi(Playing("Time for Maghrib", "5:41 PM · Dubai", 0L, prayer = Prayer.MAGHRIB), false, dubai, RingSky.of(-2.0, true)).dua)

        var phase by mutableStateOf(RingPhase.RINGING)
        var ending by mutableStateOf(false)
        var ui by mutableStateOf(maghrib)
        var textScale by mutableFloatStateOf(1f)
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalDensity provides Density(d.density, textScale)) {
                NoorTheme(ThemeMode.DARK) {
                    RingScreen(ui, phase, { "5:44" to "PM" }, {}, {}, {}, {}, progress = { 0.5f }, remaining = { "1:40" }, numerals = Numerals.WESTERN, duaNow = ending)
                }
            }
        }
        rule.waitForIdle()
        assertTrue("not while the Adhan plays", rule.onAllNodesWithTag("ring_dua").fetchSemanticsNodes().isEmpty())
        // Its last seconds: it unfolds.
        ending = true; rule.waitForIdle()
        rule.onNodeWithTag("ring_dua").assertIsDisplayed()
        // (While it plays, the group of buttons at the foot stays, clear of the card: the card stands above it.)
        val hideB = rule.onNodeWithTag("ring_hide").fetchSemanticsNode().boundsInRoot
        val stopB = rule.onNodeWithTag("ring_stop").fetchSemanticsNode().boundsInRoot
        val cardB = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
        assertTrue("the card ($cardB) stands above the buttons (Hide $hideB, Stop $stopB)", cardB.bottom <= hideB.top && cardB.bottom <= stopB.top)
        // Ended: it stays, with Done.
        phase = RingPhase.ENDED; rule.waitForIdle()
        rule.onNodeWithText("Du’a after the Adhan", useUnmergedTree = true).assertIsDisplayed()
        // The one hadith, said to be the Prophet's words: the translation's own opening, its chain, its whole text with the du'a in it.
        rule.onNodeWithTag("ring_dua_said", useUnmergedTree = true).assert(hasText("Narrated Jabir bin ʿAbdullah: Allah's Messenger (ﷺ) said,"))
        val bukhari = DuaItem.AFTER_ADHAN.evidence[0]
        rule.onNodeWithTag("ring_dua_chain", useUnmergedTree = true).assert(hasText(bukhari.chainAr))
        rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assertIsDisplayed()
            .assert(hasText(bukhari.arabic, substring = true)).assert(hasText(DuaEvidence.adhanDua, substring = true))
        // Under it, shown at once: the Latin spelling, the meaning, the reference.
        rule.onNodeWithTag("ring_dua_latin", useUnmergedTree = true).assert(hasText("Allahumma Rabba", substring = true))
        rule.onNodeWithText("O Allah! Lord of this perfect call", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).assert(hasText("Sahih al-Bukhari 614 · tr. Muhsin Khan"))
        // One hadith, nothing to open.
        assertTrue("no second hadith", rule.onAllNodesWithText("Muslim", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("no list of hadiths", rule.onAllNodesWithText("From the Sunnah", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("nothing to expand", rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Done").assertIsDisplayed()
        // On the buttons, under half the screen; the prayer's words in sight above it; every word in sight without scrolling.
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        fun card() = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
        fun placed(what: String) {
            val card = card()
            val done = rule.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot
            assertTrue("$what: the card ($card) stands above Done ($done)", card.bottom <= done.top)
            assertTrue("$what: the card (${card.height}) is half the screen at most (${screen.height})", card.height <= screen.height * 0.51f)
        }
        placed("at the usual text size")
        val words = rule.onNodeWithTag("ring_words").fetchSemanticsNode().boundsInRoot
        assertTrue("the prayer's words ($words) stay in sight above the card (${card()})", words.height > 0f && words.bottom <= card().top && words.top >= 0f)
        val last = rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).fetchSemanticsNode()
        val lastFoot = last.positionInRoot.y + last.size.height
        assertTrue("every word in sight without scrolling (the reference's foot $lastFoot, the card's ${card().bottom})", lastFoot <= card().bottom)
        // Twice the text size: the card does not grow; its words scroll inside it, to the last.
        textScale = 2f; rule.waitForIdle()
        placed("at twice the text size")
        rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        textScale = 1f; rule.waitForIdle()
        // An alarm's screen has none.
        ui = alarm; phase = RingPhase.RINGING; rule.waitForIdle()
        assertTrue("never on an alarm's screen", rule.onAllNodesWithTag("ring_dua").fetchSemanticsNodes().isEmpty())
    }
}
