package com.noor.app.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (26 December 2026) At a text size of 2.0 the ringing screen's button read "Hide and kee…". Its words, whole, in every language,
 * at every text size, on a small and on a usual phone; and never larger than the text size makes them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class RingButtonWordsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Case(val lang: String, val width: Int, val text: Float)

    @Test fun whatAButtonDoesIsNeverCut() {
        val cases = listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur").flatMap { l -> listOf(320, 412).flatMap { w -> listOf(1f, 1.3f, 1.5f, 2f).map { Case(l, w, it) } } }
        var case by mutableStateOf(cases[0])
        val ui = RingUi(false, Prayer.FAJR, "Fajr", "Time for Fajr", listOf("Dubai"), "Makkah", null, RingSky.Unknown, adhan = true, dua = true)
        rule.setContent {
            key(case) {
                val c = case
                val locale = Locale(c.lang)
                val cfg = Configuration(LocalConfiguration.current).apply { setLocale(locale); setLayoutDirection(locale); fontScale = c.text; screenWidthDp = c.width }
                val ctx = LocalContext.current.createConfigurationContext(cfg)
                val rtl = c.lang == "ar" || c.lang == "ur"
                CompositionLocalProvider(LocalContext provides ctx, LocalConfiguration provides cfg, LocalDensity provides Density(ctx.resources.displayMetrics.density, c.text),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalAmbientMotion provides false) {
                    NoorTheme(ThemeMode.DARK) {
                        RingScreen(ui, RingPhase.RINGING, clock = { "5:39" to "AM" }, onStop = {}, onSnooze = {}, onHide = {}, onDone = {},
                            modifier = Modifier.requiredSize(c.width.dp, if (c.width == 320) 640.dp else 915.dp), insets = WindowInsets(0, 48, 0, 48))
                    }
                }
            }
        }
        val cut = ArrayList<String>(); val seen = HashSet<String>()
        for (c in cases) {
            case = c; rule.waitForIdle()
            val node = rule.onAllNodes((hasTestTag("ring_hide") or hasAnyAncestor(hasTestTag("ring_hide"))) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true).fetchSemanticsNodes().single()
            val out = ArrayList<TextLayoutResult>(); node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
            val t = out.single(); val words = node.config[SemanticsProperties.Text].joinToString("") { it.text }; seen += words
            val px = with(t.layoutInput.density) { t.layoutInput.style.fontSize.toPx() } / t.layoutInput.density.density
            // (Cut: a line ends in dots, the last letters are on no line, or a line is wider or the whole taller than its room.)
            val ends = (0 until t.lineCount).any { t.isLineEllipsized(it) || t.getLineRight(it) - t.getLineLeft(it) > t.size.width + 1f } ||
                t.getLineEnd(t.lineCount - 1) < words.length || t.multiParagraph.height > t.size.height + 1f
            if (ends) cut += "$c: \"$words\" is cut (${t.lineCount} lines of $px dp)"
            if (px > 14.5f * minOf(c.text, 1.3f) + 0.2f) cut += "$c: \"$words\" is set at $px dp, larger than its own size"
        }
        assertTrue("each language's own words (${seen.size})", seen.size == 11)
        assertTrue(cut.joinToString("\n", prefix = "${cut.size} of ${cases.size}:\n"), cut.isEmpty())
    }
}
