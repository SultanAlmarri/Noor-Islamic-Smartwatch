package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * (0.37) The du'a after the Adhan in Arabic, with Arabic-Indic digits: the du'a, its two references as «صحيح البخاري ٦١٤»
 * and «صحيح مسلم ٣٨٤», no Latin letter anywhere on the card; and (the 11 December review) the time the Adhan has left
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
        rule.onNodeWithText("بقي", substring = true, useUnmergedTree = true).assertIsDisplayed()
        assertTrue("no minus before the time left", rule.onAllNodes(SemanticsMatcher("minus") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "−" in it.text } }, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        phase = RingPhase.ENDED; rule.waitForIdle()
        rule.onNodeWithTag("ring_dua").assertIsDisplayed()
        rule.onNodeWithText("الدعاء بعد الأذان", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assert(androidx.compose.ui.test.hasText(DuaEvidence.adhanDua))
        rule.onNodeWithTag("ring_dua_hadith_0").assert(hasText("صحيح البخاري ٦١٤"))
        rule.onNodeWithTag("ring_dua_hadith_1").assert(hasText("صحيح مسلم ٣٨٤"))
        rule.onNodeWithText("من السنة", useUnmergedTree = true).assertExists()
        // Opened, each hadith reads to its last words.
        rule.onNodeWithTag("ring_dua_hadith_0").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(bareText("حلت له شفاعتي يوم القيامة"), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("ring_dua_hadith_1").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(bareText("فمن سأل لي الوسيلة حلت له الشفاعة"), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        val latin = Regex("[A-Za-z]")
        val onCard = rule.onAllNodes(SemanticsMatcher("on the card") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        assertTrue("no Latin letter on the Arabic screen: ${onCard.filter { latin.containsMatchIn(it) }}", onCard.none { latin.containsMatchIn(it) })
    }
}
