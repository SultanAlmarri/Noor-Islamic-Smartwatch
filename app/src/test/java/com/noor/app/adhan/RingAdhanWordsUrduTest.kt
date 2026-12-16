package com.noor.app.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.R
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
import java.util.Locale

/**
 * (15 December 2026) The Adhan's words on an Urdu screen: as on an Arabic one, never a Latin spelling. The phrase in
 * Arabic, under it its Urdu meaning where HadeethEnc publishes one (the two calls) and nothing where it does not (the
 * takbir); once said, «کہیے» and the reply in Arabic, «لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ» at the calls. No Latin letter
 * anywhere in the words. (English keeps its Latin reply.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingAdhanWordsUrduTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theAdhansWordsInUrdu() {
        var lang by mutableStateOf("ur")
        var unit by mutableStateOf("H1")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            key(lang, unit) {
                CompositionLocalProvider(
                    LocalAmbientMotion provides false,
                    LocalContext provides base.createConfigurationContext(config),
                    LocalConfiguration provides config,
                    LocalLayoutDirection provides if (lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    NoorTheme(ThemeMode.DARK) {
                        // One breath, 1-2 s into the sound; the player at 3 s: said, and the reply shown (16 December 2026: a reply
                        // stays its reading time, at least 2.5 s, after the phrase; at 5 s, with no next phrase, it had gone).
                        LiveAdhanWords(AdhanPhrases.parse("1000 2000 $unit")!!, { 3000L }, lang)
                    }
                }
            }
        }
        fun settle() { repeat(6) { rule.mainClock.advanceTimeBy(200); rule.waitForIdle() } }
        fun tagged(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        fun text(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
        val latin = Regex("\\p{IsLatin}")
        fun noLatin(what: String) {
            val texts = rule.onAllNodes(hasAnyAncestor(hasTestTag("ring_live_words")), useUnmergedTree = true).fetchSemanticsNodes()
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            assertTrue("$what: the words are there ($texts)", texts.size >= 3)
            assertTrue("$what: no Latin letter in the Adhan's words: ${texts.filter { latin.containsMatchIn(it) }}", texts.none { latin.containsMatchIn(it) })
        }
        val say = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag("ur")) })
            .resources.getString(R.string.ring_say)
        assertEquals("Urdu has its own word for Say", "کہیے", say)

        // «حي على الصلاة»: its Urdu meaning; the reply in Arabic.
        settle()
        assertEquals(AdhanWords.units.getValue("H1").ar, text("ring_live_ar"))
        assertEquals("نماز کی طرف آؤ", text("ring_live_meaning"))
        assertTrue("«$say» on the reply's pane", rule.onAllNodes(hasText(say) and hasAnyAncestor(hasTestTag("ring_say")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(AdhanWords.HAWL.ar, text("ring_say_reply"))
        assertTrue("no published Urdu meaning of the reply: none shown", tagged("ring_say_meaning").isEmpty())
        noLatin("ur, H1")

        // The takbir: no published Urdu meaning, so nothing under the Arabic (never its Latin spelling).
        unit = "T"; settle()
        assertEquals(AdhanWords.units.getValue("T").ar, text("ring_live_ar"))
        assertTrue("no meaning, and no Latin spelling in its place", tagged("ring_live_meaning").isEmpty())
        assertEquals(AdhanWords.units.getValue("T").ar, text("ring_say_reply"))
        noLatin("ur, T")

        // English is as it was: the Latin reply and its meaning.
        lang = "en"; unit = "H1"; settle()
        assertEquals(AdhanWords.HAWL.latin, text("ring_say_reply"))
        assertEquals("There is no might nor power except with Allah", text("ring_say_meaning"))
        assertEquals("Come to prayer", text("ring_live_meaning"))
    }
}
