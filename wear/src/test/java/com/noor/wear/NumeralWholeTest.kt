package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassQuality
import com.noor.shared.compass.CompassReading
import com.noor.wear.ui.CalendarScreen
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Numeral
import com.noor.wear.ui.QiblaContent
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * (26 December 2026) Every figure is drawn whole. Seen on a Wear OS 6 emulator in Arabic-Indic digits: ten to nineteen
 * counts all stood as "١". Android does not space Arabic digits, but from Android 15 on its line breaker takes the letter
 * spacing off a line's two ends all the same; the figures are drawn a little closer (a spacing below nothing), so it asked
 * for more room than the figure is wide, and the last digit fell to a second line that nobody sees. It cannot be seen on
 * Android 14, where the other tests run. Why the cure is where it is: [com.noor.prayer.text.Tight].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class NumeralWholeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)

    @Test fun everyFigureHasItsLastDigit() {
        val day = LocalDate.of(2026, 11, 4)
        val wrong = linkedSetOf<String>(); var seen = 0
        // The figures by themselves: one to five digits, a bearing, countdowns, at every size they are drawn in and between.
        val figures = listOf("1", "9", "10", "15", "33", "99", "100", "111", "258", "999", "1000", "9999", "12345", "0°", "7°", "45°", "120°", "258°", "7:35", "23:07", "1:07:35", "10:31:51")
        val indic = figures.map { s -> s.map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString("") }
        val sizes = listOf(11f, 14.5f, 17f, 19f, 20f, 22f, 35f, 38f, 44f, 46f, 52f, 56f, 62f, 76f)
        val pages = mutableListOf<Pair<String, @Composable () -> Unit>>()
        val alone = HashMap<String, TextLayoutResult>()
        for (soft in listOf(false, true)) for (size in sizes) pages += "alone at $size" to {
            Column { for (s in figures + indic) Numeral(s, size.sp, softColons = soft, onTextLayout = { alone["\"$s\" at $size${if (soft) ", quiet colons" else ""}"] = it }) }
        }
        // And on every page that has them.
        for (digits in listOf(true, false)) for (lang in listOf("ar", "en")) for (text in listOf(1f, 1.24f)) {
            val c = TestConfigs.dubai(lang, arabicDigits = digits)
            fun add(name: String, content: @Composable (WearText) -> Unit) {
                pages += "$name, $lang${if (digits) ", Arabic-Indic digits" else ""}, text $text" to {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) { NoorWearTheme(c) { t -> NoorScaffold { content(t) } } }
                }
            }
            for (n in listOf(1, 10, 15, 19, 33, 99, 100, 999, 1000, 12345)) add("counter at $n") { t -> TasbihScreen(TasbihState(preset = TasbihPreset.FREE, count = n, day = day, today = n), t, TasbihControls(today = { day })) }
            for (d in listOf(day, day.plusDays(9), day.plusDays(17))) add("calendar on $d") { t -> CalendarScreen(c, t, d) }
            for (n in listOf(5, 15, 150, 4321)) add("home, $n counted") { t -> HomeScreen(c, t, { TestConfigs.afternoon }, HomeExtras(tasbihToday = n)) }
            add("qibla, no compass") { t -> QiblaContent(c, t, null, false) }
            for (h in listOf(0.0, 100.0, 215.0, 250.0)) add("qibla, facing $h") { t -> QiblaContent(c, t, reading(h), true) }
        }
        rule.setContent { key(page) { pages[page].second() } }
        for (i in pages.indices) {
            page = i; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_200); rule.waitForIdle()
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                if (n.size.width == 0) continue
                val given = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
                val l = given.layoutInput
                // (As it is drawn: in the room the node has. The layout a Text gives a test is made anew across all the room there is.)
                val drawn = TextMeasurer(l.fontFamilyResolver, l.density, n.layoutInfo.layoutDirection, 0)
                    .measure(l.text, l.style, overflow = l.overflow, softWrap = l.softWrap, maxLines = l.maxLines, constraints = Constraints.fixedWidth(n.size.width))
                seen++
                lost(drawn)?.let { wrong += "${pages[i].first}: \"${l.text.text}\" is seen as \"$it\"" }
            }
        }
        for ((where, l) in alone) { seen++; lost(l)?.let { wrong += "alone, $where: seen as \"$it\"" } }
        File("build/screenshots").apply { mkdirs() }.let { File(it, "numerals_whole.txt").writeText("$seen texts on ${pages.size} pages, ${wrong.size} without their end:\n" + wrong.joinToString("\n")) }
        assertTrue("the figures were not looked at ($seen)", seen > 1000 && alone.size == figures.size * 2 * sizes.size * 2)
        assertTrue("Texts without their last digit or letter (${wrong.size}):\n" + wrong.take(80).joinToString("\n"), wrong.isEmpty())
    }

    /** What is seen of a text that has the room it asked for and is broken or cut all the same; null: all of it. */
    private fun lost(l: TextLayoutResult): String? {
        val t = l.layoutInput.text.text.trimEnd()
        if (t.isEmpty() || l.multiParagraph.maxIntrinsicWidth > l.size.width + 0.6f) return null
        val last = l.lineCount - 1
        if (l.lineCount <= t.count { it == '\n' } + 1 && l.getLineEnd(last, visibleEnd = true) >= t.length && !l.isLineEllipsized(last)) return null
        return (0..last).joinToString(" / ") { t.substring(l.getLineStart(it).coerceAtMost(t.length), l.getLineEnd(it, visibleEnd = true).coerceAtMost(t.length)) }
    }

    private fun reading(heading: Double) = CompassReading(heading, 1.6, 6.0, 3, 45.0, 45.0, 4.0,
        CompassAssessment(CompassQuality.GOOD, emptySet()), CompassReading.Source.ROTATION_VECTOR)
}
