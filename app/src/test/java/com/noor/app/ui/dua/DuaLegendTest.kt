package com.noor.app.ui.dua

import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.app.ui.today.DayCache
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.Locale

/**
 * (Journeys, 25 December 2026) The night's four moments under the du'a dial, seen on the emulator at the usual text
 * size: "Letztes Drit…" (German), "Последняя…" (Russian), "Tengah mal…" and "Sepertiga a…" (Malay, Indonesian). Each
 * name is whole in every language, on the narrow phone (360 dp) as well, and with the phone's text at its largest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class DuaLegendTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theFourNamesAreWholeInEveryLanguage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val days = DayCache(app.container.timetables)
        val s = RenderHarness.DUBAI
        val place = PrayerProvider.place(s)!!
        val now = Instant.parse("2026-12-24T21:52:00Z")
        val ui = DuaUi.of(s, place.zone, now) { days.get(s, place, PrayerProvider.profile(s, place), it) }
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT; clock = now }
        h.screen = { pad -> key(h.language) { DuaContent(pad, ui, clock = { now }, onBack = {}) } }
        h.start()
        val cut = mutableListOf<String>()
        for (scale in listOf(1f, 2f)) for (tag in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val words = rule.activity.createConfigurationContext(
                android.content.res.Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
            h.language = tag; h.fontScale = scale
            h.shot(if (scale == 1f) "dua_legend_$tag" else "dua_legend_${tag}_200", words.getString(R.string.dua_last_third_short))
            for (name in listOf(R.string.dua_midnight, R.string.dua_last_third_short).map(words::getString)) {
                val nodes = rule.onAllNodes(hasText(name), useUnmergedTree = true).fetchSemanticsNodes()
                assertEquals("$tag at $scale: \"$name\" stands under the dial once", 1, nodes.size)
                val lines = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { nodes.single().config[SemanticsActions.GetTextLayoutResult].action!!(lines) }
                if (lines.first().isLineEllipsized(lines.first().lineCount - 1)) cut += "$tag at $scale: $name"
            }
            // And every other text of the page as it stands by night, with a time under way: "Verbleibende Zeit" (German) and
            // "Оставшееся время" (Russian) lost their second word over the countdown, at the largest text size.
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val lines = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(lines) }
                val l = lines.firstOrNull() ?: continue
                if (l.multiParagraph.didExceedMaxLines || l.isLineEllipsized(l.lineCount - 1)) cut += "$tag at $scale: \"${l.layoutInput.text.text}\""
            }
        }
        assertEquals("cut short:\n" + cut.joinToString("\n"), 0, cut.size)
    }
}
