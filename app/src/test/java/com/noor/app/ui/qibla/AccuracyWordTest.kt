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
 * (Journeys, 25 December 2026) The word under the Qibla card's third name. "Calibrate first", the one a person must be able to
 * read, was cut with "…" at the usual text size: on a 411 dp phone in Bengali, German, French, Russian and Turkish, on 360 dp in
 * eight languages. In every language, on a small, an ordinary and a large phone, it stands whole on its one line, never under
 * 9 dp, and neither the meter over it nor the card moves when it changes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class AccuracyWordTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWordIsWholeAndNothingMoves() {
        fun assess(status: Int, field: Double) = CompassAssessor.assess(4.0, status, field, 45.0, 3.0)
        val levels = listOf("good" to assess(CompassAssessor.STATUS_HIGH, 45.0), "fair" to assess(CompassAssessor.STATUS_HIGH, 54.0),
            "poor" to assess(CompassAssessor.STATUS_HIGH, 63.0), "calibrate" to assess(CompassAssessor.STATUS_UNRELIABLE, 45.0))
        var phone by mutableIntStateOf(411)
        var level by mutableStateOf<CompassAssessment?>(levels[0].second)
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        // (The page's margins are 16 dp on each side.)
        h.screen = { Box(Modifier.width((phone - 32).dp)) { Readings("258°", "120°", false, level) {} } }
        h.start()
        val wrong = mutableListOf<String>(); val small = mutableListOf<String>()
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f, 2f)) for (w in listOf(320, 360, 411)) {
            val places = mutableSetOf<String>()
            for ((name, a) in levels) {
                h.language = l; h.fontScale = scale; phone = w; level = a; rule.waitForIdle()
                val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                // (A name, its value, a name, its value, a name and, last, the word.)
                assertEquals("the card's texts", 6, nodes.size)
                val laid = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { nodes.last().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
                val r = laid.first(); val at = "$l at $scale on $w dp, $name: \"${r.layoutInput.text.text}\""
                if (r.lineCount != 1 || r.multiParagraph.didExceedMaxLines || r.isLineEllipsized(0) || r.multiParagraph.intrinsics.maxIntrinsicWidth > r.size.width + 1) wrong += "$at cut"
                val dp = with(r.layoutInput.density) { r.layoutInput.style.fontSize.toPx() / density }
                if (dp < 8.99f) wrong += "$at only $dp dp high"
                if (dp < 10f) small += "$at $dp dp"
                val meter = rule.onNode(hasTestTag("accuracyMeter"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                places += "meter ${meter.left.toInt()},${meter.top.toInt()} values ${nodes[1].boundsInRoot.bottom.toInt()}"
            }
            if (places.size > 1) wrong += "$l at $scale on $w dp: moved $places"
            h.shot("word_${l}_${w}_${(scale * 100).toInt()}")
        }
        println("under 10 dp:\n" + small.joinToString("\n"))
        assertEquals("the accuracy's word:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
