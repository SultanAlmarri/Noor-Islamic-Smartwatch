package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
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
 * (0.37) The du'a after the Adhan in Arabic, with Arabic-Indic digits: (the 11 December review) the one hadith, Sahih
 * al-Bukhari 614, its chain and its whole text with the du'a in it, then only its reference «البخاري ٦١٤»: no second
 * hadith, no Latin spelling, nothing to open; on the buttons, under half the screen, every word in sight without
 * scrolling, the prayer's words in sight above it; no Latin letter anywhere on the card; and (the 11 December review) the time the Adhan has left
 * read in words, «بقي ١:٤٠», not as a minus that right to left stood after the figures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w360dp-h800dp-xhdpi")
class RingDuaCardArabicTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A node whose text, its vowel marks set aside (their order differs between sources), holds [words]. */
    private fun bareText(words: String) = SemanticsMatcher("reads \"$words\"") { n ->
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { words in it.text.replace(Regex("[ً-ْ]"), "") } }

    @Test fun theDuaAfterTheAdhanInArabic() {
        val dubai = ZoneId.of("Asia/Dubai")
        val maghrib = ringUi(Playing("حان وقت صلاة المغرب", "٥:٤١ م · دبي", 0L, prayer = Prayer.MAGHRIB), true, dubai, RingSky.of(-2.0, true), "مكة", adhan = true)
        var phase by mutableStateOf(RingPhase.RINGING)
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) {
                    RingScreen(maghrib, phase, { "٥:٤٤" to "م" }, {}, {}, {}, {}, progress = { 0.5f }, remaining = { "١:٤٠" }, numerals = Numerals.ARABIC_INDIC)
                }
            }
        }
        rule.waitForIdle()
        // (0.38) The time left is said to a screen reader, in Arabic's words; no longer written.
        rule.onNodeWithContentDescription("بقي", substring = true, useUnmergedTree = true).assertExists()
        assertTrue("no minus before the time left", rule.onAllNodes(SemanticsMatcher("minus") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "−" in it.text } }, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        phase = RingPhase.ENDED; rule.waitForIdle()
        rule.onNodeWithTag("ring_dua").assertIsDisplayed()
        rule.onNodeWithText("الدعاء بعد الأذان", useUnmergedTree = true).assertIsDisplayed()
        val bukhari = com.noor.prayer.dua.DuaItem.AFTER_ADHAN.evidence[0]
        // (0.37, the owner's design: as in English, the Prophet's words alone, no narrator's line.)
        assertTrue("no narrator's line", rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "ring_dua_chain"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assert(hasText(DuaEvidence.adhanDua, substring = true)).assert(hasText(bukhari.arabic, substring = true))
        rule.onNode(bareText("من قال حين يسمع النداء"), useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(bareText("حلت له شفاعتي يوم القيامة"), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).assert(hasText("البخاري ٦١٤")) // (The owner, 25 December 2026: without the book's title, «صحيح».)
        // One hadith, nothing else under it.
        assertTrue("no second hadith", rule.onAllNodes(bareText("مسلم"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("no list of hadiths", rule.onAllNodes(bareText("من السنة"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("no Latin spelling", rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "ring_dua_latin"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("nothing to expand", rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.Expand), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // On the buttons, under half the screen; the prayer's words in sight above it; every word in sight without scrolling.
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val card = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
        val done = rule.onNodeWithText("تم").fetchSemanticsNode().boundsInRoot
        assertTrue("the card ($card) stands above Done ($done)", card.bottom <= done.top)
        assertTrue("the card (${card.height}) is half the screen at most (${screen.height})", card.height <= screen.height * 0.51f)
        val words = rule.onNodeWithTag("ring_words").fetchSemanticsNode().boundsInRoot
        assertTrue("the prayer's words ($words) stay in sight above the card ($card)", words.height > 0f && words.bottom <= card.top && words.top >= 0f)
        val last = rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("every word in sight without scrolling", last.positionInRoot.y + last.size.height <= card.bottom)
        val latin = Regex("[A-Za-z]")
        val onCard = rule.onAllNodes(SemanticsMatcher("on the card") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        assertTrue("no Latin letter on the Arabic screen: ${onCard.filter { latin.containsMatchIn(it) }}", onCard.none { latin.containsMatchIn(it) })
    }
}
