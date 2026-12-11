package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DuaEvidence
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
 * seconds and once it has ended, with the du'a's own Arabic (Bukhari 614's words), its meaning as the published
 * translation gives it, its Latin spelling a tap away, and the two hadiths, Sahih al-Bukhari 614 and Sahih Muslim 384,
 * each a section that opens to its whole text, reached to its last words; never on an alarm's screen.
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
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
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
        rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assert(androidx.compose.ui.test.hasText(DuaEvidence.adhanDua))
        rule.onNodeWithText("O Allah! Lord of this perfect call", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Sahih al-Bukhari 614 · tr. Muhsin Khan", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("From the Sunnah", useUnmergedTree = true).assertExists()
        // The transliteration, a tap away.
        assertTrue("the Latin spelling waits for a tap", rule.onAllNodesWithText("Allahumma Rabba", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("ring_dua_latin").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Allahumma Rabba", substring = true, useUnmergedTree = true).assertExists()
        // The two hadiths, each under its reference, opened to its whole text and read to its end.
        rule.onNodeWithTag("ring_dua_hadith_0").assert(androidx.compose.ui.test.hasText("Sahih al-Bukhari 614")).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag("ring_dua_hadith_1").assert(androidx.compose.ui.test.hasText("Sahih Muslim 384")).assertHeightIsAtLeast(48.dp)
        assertTrue("closed until asked", rule.onAllNodesWithText("my intercession for him", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("ring_dua_hadith_0").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("then my intercession for him will be allowed on the Day of Resurrection", substring = true, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("ring_dua_hadith_1").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("When you hear the Mu'adhdhin, repeat what he says", substring = true, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("he will be assured of my intercession", substring = true, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        assertTrue("Sahih Muslim 384's reference", rule.onAllNodesWithText("Sahih Muslim 384", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
        rule.onNodeWithText("Done").assertIsDisplayed()
        // The card stays in the sky, above the Earth's edge where Done stands.
        val card = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
        val done = rule.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot
        assertTrue("the card ($card) stands above Done ($done)", card.bottom <= done.top)
        // An alarm's screen has none.
        ui = alarm; phase = RingPhase.RINGING; rule.waitForIdle()
        assertTrue("never on an alarm's screen", rule.onAllNodesWithTag("ring_dua").fetchSemanticsNodes().isEmpty())
    }
}
