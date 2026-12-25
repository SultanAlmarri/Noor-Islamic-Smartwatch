package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.dua.EvidenceSheetContent
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.EventSheetContent
import com.noor.app.util.Formatter
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.calendar.evidence
import com.noor.prayer.dua.DuaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) The published English translation under a hadith on an Urdu screen reads as English does, from the left:
 * every letter and mark of a line stands to the right of the one before it, in all the texts of the times of du'a and of the
 * Islamic days. It was laid out right to left: "rejected." had its full stop before the word, and "The Prophet (ﷺ) said:" stood as
 * "said: (ﷺ) The Prophet". (In German, as in every language written from the left, it was right and stays so.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi")
class EnglishOnUrduSheetsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theEnglishReadsFromTheLeft() {
        val h = RenderHarness(rule)
        var item by mutableStateOf<DuaItem?>(DuaItem.LAST_THIRD)
        var day by mutableStateOf<IslamicEvent?>(null)
        h.screen = {
            key(item, day, h.language) {
                val f = Formatter(h.language == "ar", h.settings.numerals, h.settings.timeFormat, uiWords())
                Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface).verticalScroll(rememberScrollState())) {
                    val pad = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp)
                    item?.let { EvidenceSheetContent(it, f, pad) }
                    day?.let { EventSheetContent(it, f, pad) }
                }
            }
        }
        h.language = "ur"
        h.start()
        val wrong = mutableListOf<String>()
        var looked = 0
        fun look(where: String, texts: Int) {
            rule.waitForIdle()
            val got = rule.onAllNodes(hasTestTag("dua_english"), useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("$where: every published translation is there", texts, got.size)
            for (n in got) {
                val t = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
                // (The layout a Text gives to a test is made again without the screen's direction: its English is from the left whatever
                // is drawn, and this test saw nothing wrong on the old sheet. So it is laid out here as Compose draws it.)
                val given = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.single()
                val laid = given.layoutInput.let { i ->
                    TextMeasurer(i.fontFamilyResolver, i.density, i.layoutDirection).measure(AnnotatedString(t), i.style, constraints = Constraints(maxWidth = n.size.width))
                }
                assertEquals("$where: laid out as it is drawn", n.size.height, laid.size.height)
                looked++
                for (l in 0 until laid.lineCount) {
                    val line = (laid.getLineStart(l) until laid.getLineEnd(l, visibleEnd = true)).filter { !t[it].isWhitespace() }
                    val at = line.zipWithNext().firstOrNull { (a, b) -> laid.getBoundingBox(b).center.x < laid.getBoundingBox(a).center.x - 0.5f } ?: continue
                    wrong += "$where: \"${t[at.second]}\" stands to the left of \"${t[at.first]}\" in \"${t.substring(laid.getLineStart(l), laid.getLineEnd(l)).trim()}\""
                }
            }
        }
        for (lang in listOf("ur", "de")) {
            h.language = lang
            for (i in DuaItem.entries) { item = i; day = null; look("$lang, $i", i.evidence.count { it.english != null }) }
            for (e in IslamicEvent.entries) { item = null; day = e; look("$lang, $e", e.evidence.count { it.english != null }) }
        }
        h.language = "ur"; day = null
        for (i in listOf(DuaItem.LAST_THIRD, DuaItem.ADHAN)) { item = i; h.shot("english_on_urdu_${i.name.lowercase()}") }
        assertTrue("looked at $looked translations", looked >= 60)
        assertTrue("${wrong.size} lines of $looked translations out of order:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
