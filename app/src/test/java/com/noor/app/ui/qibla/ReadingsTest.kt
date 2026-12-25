package com.noor.app.ui.qibla

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassAssessor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) The Qibla page's three readings, seen on the emulator in German with text at 2.0: the third
 * name read "Genauigk / eit". In every language, on a small, an ordinary and a large phone, each name stands whole, the three
 * in one size, never under 10 dp; and the card keeps its height whatever the accuracy (the compass above it must not move).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ReadingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyNameIsWhole() {
        fun assess(status: Int, field: Double) = CompassAssessor.assess(4.0, status, field, 45.0, 3.0)
        val levels = listOf("good" to assess(CompassAssessor.STATUS_HIGH, 45.0), "fair" to assess(CompassAssessor.STATUS_HIGH, 54.0),
            "poor" to assess(CompassAssessor.STATUS_HIGH, 63.0), "unreliable" to assess(CompassAssessor.STATUS_UNRELIABLE, 45.0))
        var phone by mutableIntStateOf(411)
        var level by mutableStateOf<CompassAssessment?>(levels[0].second)
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        // (The page's margins are 16 dp on each side.)
        h.screen = { Box(Modifier.width((phone - 32).dp)) { Readings("258°", "120°", false, level) {} } }
        h.start()
        val wrong = sortedSetOf<String>()
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f, 2f)) for (w in listOf(320, 360, 411)) {
            val heights = mutableSetOf<Int>(); val sizes = mutableSetOf<Float>()
            for ((name, a) in levels) {
                h.language = l; h.fontScale = scale; phone = w; level = a; rule.waitForIdle()
                rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filterIndexed { i, _ -> i % 2 == 0 }.forEach { n -> // (a name, its value, a name, …)
                    val laid = mutableListOf<TextLayoutResult>()
                    rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
                    val r = laid.first(); val s = r.layoutInput.text.text; val at = "$l at $scale on $w dp: \"$s\""
                    if ((0 until r.lineCount - 1).any { k -> r.getLineEnd(k).let { e -> e in 1 until s.length && !s[e - 1].isWhitespace() } }) wrong += "$at broken"
                    if (r.multiParagraph.didExceedMaxLines || (0 until r.lineCount).any { r.isLineEllipsized(it) }) wrong += "$at cut"
                    val dp = with(r.layoutInput.density) { r.layoutInput.style.fontSize.toPx() / density }
                    sizes += dp; if (dp < 9.99f) wrong += "$at only $dp dp high"
                }
                heights += rule.onNode(hasTestTag("accuracyMeter"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top.toInt()
            }
            if (w == 360) h.shot("readings_${l}_${(scale * 100).toInt()}")
            if (heights.size > 1) wrong += "$l at $scale on $w dp: the meter moves $heights"
            if (sizes.size > 1) wrong += "$l at $scale on $w dp: the names in sizes $sizes"
        }
        assertEquals("the readings:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
