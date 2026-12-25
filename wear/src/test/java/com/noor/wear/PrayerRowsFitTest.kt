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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.text.Langs
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.PrayerRow
import com.noor.wear.ui.rememberRowFit
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * 0.37 (night of 25 December 2026): the day's times on the watch's home say each prayer's whole name, in every language,
 * with 12-hour times, on the smallest and the largest round watch, at the watch's normal, large and largest text (1.24),
 * whether the prayer is to come, the next or the one we are in ("Now" beside its name). Until 0.36 the name gave way to
 * the time: "Jumu…", "Magh…" in English at normal text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class PrayerRowsFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Case(val config: WatchConfig, val screen: Int, val text: Float, val friday: LocalDate = LocalDate.of(2026, 11, 6))

    @Test fun everyPrayersNameIsWhole() {
        var case by mutableStateOf(Case(TestConfigs.dubai("en"), 225, 1f))
        rule.setContent {
            val now = case
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                    NoorWearTheme(now.config) { t ->
                        // (The list's rows are the screen less 12 dp each side.)
                        Column(Modifier.width((now.screen - 24).dp).wrapContentHeight(unbounded = true)) {
                            for (day in listOf(now.friday, now.friday.plusDays(1))) {
                                val rows = Prayer.entries.map { p -> t.name(p, day) to t.time(now.config.day(day).instant(p)!!, now.config.zone) }
                                val fit = rememberRowFit(rows, (now.screen - 24).dp)
                                for (p in Prayer.entries) for (state in 0..2)
                                    PrayerRow(p, rows[p.ordinal].first, rows[p.ordinal].second, fit, isCurrent = state == 1, isNext = state == 2, isPast = false)
                            }
                        }
                    }
                }
            }
        }
        val cut = mutableListOf<String>()
        var seen = 0; var least = 99f; var leastAt = ""
        val smallest = sortedMapOf<String, Float>()
        // London's midsummer has two-digit hours in the evening too (Isha near 11 PM): the widest times beside the names.
        val london = listOf(TestConfigs.dubai(), TestConfigs.dubai().copy(point = GeoPoint(51.5074, -0.1278, 11.0), zoneId = "Europe/London", countryCode = "GB"))
        for (l in Langs.shipped) for (digits in listOf(false, true)) for (screen in listOf(192, 208, 225, 240)) for (text in listOf(1f, 1.12f, 1.24f)) for (place in london) {
            if (digits && l != Langs.AR && l != Langs.UR && l != Langs.BN) continue
            case = Case(place.copy(language = l.tag, arabicDigits = digits), screen, text, if (place == london[0]) LocalDate.of(2026, 11, 6) else LocalDate.of(2026, 6, 19))
            rule.waitForIdle()
            val names = WearText(case.config).let { t -> Prayer.entries.flatMap { p -> listOf(t.name(p, case.friday), t.name(p, case.friday.plusDays(1))) } }.toSet()
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val results = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                val r = results.singleOrNull() ?: continue
                seen++
                val size = with(r.layoutInput) { density.run { style.fontSize.toPx() / 2f } }
                if (r.layoutInput.text.text in names && size < least) { least = size; leastAt = "${l.tag} $screen dp, text $text: \"${r.layoutInput.text}\" ($size dp)" }
                if (r.layoutInput.text.text in names) "$screen dp, text $text, ${l.tag}".let { smallest[it] = minOf(smallest[it] ?: 99f, size) }
                if (r.hasVisualOverflow || r.isLineEllipsized(0) || r.getLineRight(0) - r.getLineLeft(0) > r.size.width + 1f) cut += "${l.tag} $screen dp, text $text: \"${r.layoutInput.text}\" (${"%.1f".format(size)} dp)"
            }
        }
        File("build/screenshots").apply { mkdirs() }.resolve("names_rows.txt").writeText(cut.joinToString("\n", "$seen texts, ${cut.size} cut, the smallest name $leastAt\n") + "\nThe names' size, dp:\n" + smallest.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(it.value)}" })
        assertEquals("cut:\n" + cut.take(60).joinToString("\n") + "\n", 0, cut.size)
        assertEquals("a name smaller than 12 dp: $leastAt\n", true, least >= 11.95f)
        // Whoever asked for the largest letters gets no smaller ones than at the normal size (16 dp).
        val shrunk = smallest.filter { "text 1.24" in it.key && it.value < 15.95f }
        assertEquals("small letters at the largest text: $shrunk\n", 0, shrunk.size)
    }
}
