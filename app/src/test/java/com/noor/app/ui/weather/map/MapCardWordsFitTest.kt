package com.noor.app.ui.weather.map

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.util.Formatter
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** (26 December 2026) The small line at the foot of the weather page's map card is whole in all languages, also on the smallest phone with large text, and leaves the place's pin in sight. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardWordsFitTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theLineIsWholeAndLeavesThePinInSight() {
        val weather = AtomicBoolean(); var now by mutableStateOf(Triple("en", 411, 1f)); lateinit var res: android.content.res.Resources
        CardMap.draw = { _, _, _, _, _, _ -> null }
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { url, form -> if (weather.get()) CardWeather.answer(form) else throw UnknownHostException(url) }
        rule.setContent {
            val (lang, wide, font) = now; val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val own = base.createConfigurationContext(config).also { res = it.resources }
            CompositionLocalProvider(LocalContext provides own, LocalConfiguration provides config, LocalDensity provides Density(LocalDensity.current.density, font),
                LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                // (The page's own margins beside the card: 10 dp.)
                key(now, weather.get()) { Box(Modifier.width((wide - 20).dp).testTag("card")) { WeatherMapCard(DUBAI, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), {}) } }
            }
        }
        val wrong = ArrayList<String>(); val seen = ArrayList<String>()
        val begun = System.currentTimeMillis(); val times = ArrayList<Long>()
        for (there in listOf(false, true)) for ((wide, font) in listOf(411 to 1f, 320 to 1f, 320 to 1.3f)) for (lang in listOf("en", "ar", "ur", "de", "fr", "es", "ru", "tr", "bn", "in", "ms")) {
            times += System.currentTimeMillis() - begun
            weather.set(there); rule.runOnUiThread { now = Triple(lang, wide, font) }; rule.waitForIdle()
            val text = res.getString(if (there) R.string.wx_map_no_ground else R.string.wx_map_failed); val name = "$lang, $wide dp, text $font, \"$text\""
            runCatching { rule.waitUntil(20_000) { rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() } }.onFailure {
                val there = rule.onAllNodes(SemanticsMatcher("text") { n -> n.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().map { n -> n.config[SemanticsProperties.Text].joinToString("") { t -> t.text } }
                val spent = com.noor.app.weather.GridBudget::class.java.getDeclaredField("spent").apply { isAccessible = true }.get(com.noor.app.weather.GridBudget) as Map<*, *>
                val ages = spent.values.joinToString { q -> (q as Collection<*>).joinToString { e -> (e as LongArray).let { "${it[1]} taken ${(System.currentTimeMillis() - it[0]) / 1000.0} s ago" } } }
                fail("SPENT [$ages], test begun ${(System.currentTimeMillis() - begun) / 1000.0} s ago, looks at $times; $name does not come; on the card stands $there; the weather: ${WeatherGrids.shared?.failure}, at ${seen.size}; " + org.robolectric.shadows.ShadowLog.getLogs().filter { l -> l.tag.startsWith("Noor") }.takeLast(12).joinToString(" | ") { l -> l.msg })
            }
            rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            val n = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode(); val b: Rect = n.boundsInWindow; val box = CardWeather.box(rule); val dp = rule.activity.resources.displayMetrics.density
            val laid = ArrayList<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!(laid)
            // (Whole: to its last letter, no line left out, each inside its box. Not hasVisualOverflow: a line shorter than its room counts there as cut.)
            val l = laid.single(); val last = l.lineCount - 1
            if (l.multiParagraph.didExceedMaxLines || l.multiParagraph.height > l.size.height + 1.5f || l.getLineEnd(last) != text.length ||
                (0..last).any { l.isLineEllipsized(it) || l.getLineRight(it) - l.getLineLeft(it) > l.size.width + 1f }) wrong += "$name is cut"
            // (With the glass round it: 13 dp to the sides, 7.4 dp over and under it.)
            if (b.left - 13 * dp < box.left || b.right + 13 * dp > box.right || b.bottom + 7 * dp > box.bottom) wrong += "$name leaves the map: $b in $box"
            // (The pin with its light is 28 dp across, in the middle.)
            val room = (b.top - 7.4f * dp - (box.center.y + 14 * dp)) / dp
            if (room < 0) wrong += "$name covers the pin by ${-room} dp"
            seen += "$name: ${l.lineCount} lines, ${room.toInt()} dp under the pin"
        }
        println(seen.joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
