package com.noor.app.ui.qibla

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) "Hold your phone flat" on the compass, seen on the emulator with text at 2.0: the plate stood
 * out of the dial on both sides and hid W, E and the Kaaba's marker on the rim. In every language, on a small and a large
 * dial, it keeps to the dial's middle, on two lines at most, with no word broken.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class FlatPlateTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePlateKeepsToTheDialsMiddle() {
        var side by mutableIntStateOf(324)
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        h.screen = { Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) { FlatWarning() } }
        h.start()
        val wrong = mutableListOf<String>()
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f, 2f)) for (d in listOf(220, 260, 324)) {
            h.language = l; h.fontScale = scale; side = d; rule.waitForIdle()
            val n = rule.onNode(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNode()
            val laid = mutableListOf<TextLayoutResult>()
            rule.runOnUiThread { n.config[SemanticsActions.GetTextLayoutResult].action!!(laid) }
            val r = laid.first(); val s = r.layoutInput.text.text; val px = rule.density.density
            val name = "$l at $scale on $d dp"
            // (The plate reaches 22 dp past its words on each side; W and E begin 0.72 of the way out from the middle.)
            val plate = n.size.width / px + 44
            if (plate > 0.72f * d) wrong += "$name: ${plate.toInt()} dp wide"
            if (r.lineCount > 2) wrong += "$name: ${r.lineCount} lines"
            if ((0 until r.lineCount - 1).any { i -> r.getLineEnd(i).let { e -> e in 1 until s.length && !s[e - 1].isWhitespace() } }) wrong += "$name: a word broken"
            if (r.multiParagraph.didExceedMaxLines || (0 until r.lineCount).any { r.isLineEllipsized(it) }) wrong += "$name: cut"
        }
        assertEquals("the plate on the dial:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
