package com.noor.app.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.alerts.AdhanService.Playing
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DuaEvidence
import com.noor.prayer.dua.DuaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.util.Locale

/**
 * (15 December 2026) The du'a after the Adhan in each of Minhad's eleven languages: each shows either a published
 * translation of Sahih al-Bukhari 614, letter for letter, that says where it was read, or the documented fallback (the
 * Arabic, the du'a's Latin spelling and the reference, no meaning): never a translation of Minhad's own. English has its
 * own parts (Muhsin Khan's, sunnah.com: `RingDuaCardTest`), Arabic the hadith's Arabic (`RingDuaCardArabicTest`).
 * Which language has which is `RingDuaTranslationsTest`. Every card, the longest translation's too, stays on the buttons and under half the screen; what does not fit is made a
 * little smaller and then scrolls inside the card, read to the last, at the usual text size and at twice it. The Urdu
 * card has no Latin letter at all: no Latin spelling, and its reference in Urdu, «بخاری 614», digits as chosen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingDuaCardLanguagesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** No Latin letter (any, ā and ḥ too) in any text on the du'a card: the Urdu screen's rule, as the Arabic's. */
    private fun noLatinOnTheCard(what: String) {
        val texts = rule.onAllNodes(hasTestTag("ring_dua") or hasAnyAncestor(hasTestTag("ring_dua")), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        assertTrue("$what: the card has words", texts.size >= 4)
        val latin = Regex("\\p{IsLatin}")
        assertTrue("$what: no Latin letter on the card: ${texts.filter { latin.containsMatchIn(it) }}", texts.none { latin.containsMatchIn(it) })
    }

    @Test fun eachLanguageOnTheCard() {
        val dubai = ZoneId.of("Asia/Dubai")
        var lang by mutableStateOf("en")
        var textScale by mutableFloatStateOf(1f)
        var digits by mutableStateOf<Numerals?>(null)
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val rtl = lang == "ar" || lang == "ur"
            key(lang, digits) {
                CompositionLocalProvider(
                    LocalAmbientMotion provides false,
                    LocalContext provides base.createConfigurationContext(config),
                    LocalConfiguration provides config,
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalDensity provides Density(LocalDensity.current.density, textScale),
                ) {
                    NoorTheme(ThemeMode.DARK) {
                        val ui = ringUi(Playing("Maghrib", "5:41 PM · Dubai", 0L, prayer = Prayer.MAGHRIB), lang == "ar", dubai, RingSky.of(-2.0, true), "Makkah", adhan = true)
                        RingScreen(ui, RingPhase.ENDED, { "5:44" to "PM" }, {}, {}, {}, {}, progress = { 0.5f }, remaining = { "1:40" },
                            numerals = digits ?: if (lang == "ar") Numerals.ARABIC_INDIC else Numerals.WESTERN)
                    }
                }
            }
        }
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        fun reference() = rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
        fun tagged(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        fun check(l: String, what: String) {
            val res = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) }).resources
            rule.onNodeWithTag("ring_dua").assertIsDisplayed()
            val card = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
            val done = rule.onNodeWithText(res.getString(R.string.done)).fetchSemanticsNode().boundsInRoot
            assertTrue("$l, $what: the card ($card) stands above Done ($done)", card.bottom <= done.top)
            assertTrue("$l, $what: the card (${card.height}) is half the screen at most (${screen.height})", card.height <= screen.height * 0.51f)
            val published = RingDuaText.published(l)
            when {
                l == "en" -> rule.onNodeWithTag("ring_dua_meaning", useUnmergedTree = true).assert(hasText("[" + DuaEvidence.adhanDuaMeaning + "],"))
                l == "ar" -> assertTrue("$l: the Arabic alone, no Latin spelling", tagged("ring_dua_latin").isEmpty())
                // (15 December 2026) Urdu: the published Urdu, and no Latin spelling (the du'a is there in Arabic).
                l == "ur" -> {
                    rule.onNodeWithTag("ring_dua_translation", useUnmergedTree = true).assert(hasText(published!!.text)).performScrollTo().assertIsDisplayed()
                    assertTrue("$l: no Latin spelling", tagged("ring_dua_latin").isEmpty())
                }
                published != null -> {
                    // Letter for letter as published, read to its last word.
                    rule.onNodeWithTag("ring_dua_translation", useUnmergedTree = true).assert(hasText(published.text)).performScrollTo().assertIsDisplayed()
                    // (16 December 2026) The gold Latin spelling only where the language is written in Latin letters and
                    // its published hadith does not spell the du'a out itself (Turkish, German); not in Indonesian or
                    // Spanish (their own spelling is in the hadith), Russian or Bengali (not Latin letters).
                    if (l in setOf("tr", "de")) rule.onNodeWithTag("ring_dua_latin", useUnmergedTree = true).assert(hasText(RingDuaText.unbroken("'" + DuaEvidence.adhanDuaLatin + "'")))
                    else assertTrue("$l: no second spelling of the du'a", tagged("ring_dua_latin").isEmpty())
                }
                else -> {
                    // The fallback: the hadith's Arabic, the du'a's Latin spelling, the reference; no meaning.
                    assertTrue("$l: no meaning", tagged("ring_dua_translation").isEmpty() && tagged("ring_dua_meaning").isEmpty())
                    rule.onNodeWithTag("ring_dua_latin", useUnmergedTree = true).assert(hasText(RingDuaText.unbroken("'" + DuaEvidence.adhanDuaLatin + "'")))
                }
            }
            if (l != "en") rule.onNodeWithTag("ring_dua_text", useUnmergedTree = true).assert(hasText(DuaItem.AFTER_ADHAN.evidence[0].arabic, substring = true))
            // The reference, the card's last line, in reach.
            rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            val ref = rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).fetchSemanticsNode()
            assertTrue("$l, $what: the reference is read inside the card", ref.positionInRoot.y + ref.size.height <= card.bottom + 0.5f)
            if (l == "ur") noLatinOnTheCard("$l, $what")
        }
        for (l in RingDuaTranslationsTest.ALL) { lang = l; rule.waitForIdle(); check(l, "the usual text size") }
        // (15 December 2026) Urdu's reference in Urdu, its digits as chosen in Minhad (as the Arabic card's).
        lang = "ur"; digits = Numerals.WESTERN; rule.waitForIdle()
        assertEquals("بخاری 614", reference()) // (The owner, 25 December 2026: without the book's title, «صحیح».)
        digits = Numerals.ARABIC_INDIC; rule.waitForIdle()
        assertEquals("بخاری ٦١٤", reference())
        check("ur", "Arabic-Indic digits")
        digits = null
        // The longest published translation, at twice the text size: the card does not grow; its words scroll to the last.
        val longest = RingDuaTranslationsTest.ALL.filter { RingDuaText.published(it) != null }.maxBy { RingDuaText.published(it)!!.text.length }
        lang = longest; textScale = 2f; rule.waitForIdle()
        check(longest, "twice the text size")
    }
}
