package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.prayer.WatchConfig
import com.noor.prayer.text.Langs
import com.noor.wear.ui.NoorChip
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.PrimaryButton
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 0.37 (night of 25 December 2026): the words of the watch app's rows and buttons stand whole, in every language, on the
 * smallest round watch and a Galaxy Watch 5 Pro's, at the watch's normal, large and largest text (1.24).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class LabelsFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Case(val config: WatchConfig, val screen: Int, val text: Float)

    /** The watch app's rows and buttons, by their words. */
    private val rows = listOf(R.string.alert_prayers, R.string.alert_sound, R.string.alerts_title, R.string.asr, R.string.calendar, R.string.choose_city,
        R.string.display_clock, R.string.display_digits, R.string.display_language, R.string.get_phone_app, R.string.hijri_adjust, R.string.location,
        R.string.search_city, R.string.settings_display, R.string.settings_face, R.string.settings_times, R.string.tasbih_reset)
    private val buttons = listOf(R.string.alerts_allow, R.string.health_allow, R.string.studio_show, R.string.try_again, R.string.upd_allow, R.string.upd_install, R.string.upd_try_again)

    /** A label may take two lines, but no word of it is broken in the middle ("Hidschri-Kalen" over "der" until 0.36), and none is cut. */
    @Test fun noLabelBreaksInsideAWord() {
        var case by mutableStateOf(Case(TestConfigs.dubai("en"), 225, 1f))
        rule.setContent {
            val now = case
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                    NoorWearTheme(now.config) { _ ->
                        Column(Modifier.width((now.screen - 24).dp).wrapContentHeight(unbounded = true)) {
                            for (id in rows) NoorChip(stringResource(id), R.drawable.ic_calendar, {})
                            for (id in buttons) PrimaryButton(stringResource(id), {})
                        }
                    }
                }
            }
        }
        val broken = mutableListOf<String>()
        var seen = 0
        for (l in Langs.shipped) for (screen in listOf(225, 192)) for (text in listOf(1f, 1.12f, 1.24f)) {
            case = Case(TestConfigs.dubai(l.tag), screen, text)
            rule.waitForIdle()
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val results = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                val r = results.singleOrNull() ?: continue
                seen++
                val words = r.layoutInput.text.text
                val lines = (0 until r.lineCount).map { words.substring(r.getLineStart(it), r.getLineEnd(it)) }
                val inside = lines.dropLast(1).any { it.isNotEmpty() && !it.last().isWhitespace() && it.last() !in "-\u200B\u2010\u00AD" }
                if (inside || r.hasVisualOverflow || r.isLineEllipsized(r.lineCount - 1)) broken += "${l.tag} $screen dp, text $text: ${lines.joinToString(" | ")}"
            }
        }
        File("build/screenshots").apply { mkdirs() }.resolve("labels.txt").writeText(broken.joinToString("\n", "$seen labels, ${broken.size} broken\n"))
        assertEquals("broken:\n" + broken.take(60).joinToString("\n") + "\n", 0, broken.size)
    }
}
