package com.noor.app.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (26 December 2026) [FullSizeFirst] finds the size `TextAutoSize.StepBased` finds, whatever the room, the words, the steps and the text size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
class FullSizeFirstTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private data class Rules(val least: TextUnit, val most: TextUnit, val step: TextUnit)

    /** The size [inner] answers with, kept in [found]: a finished text's own layout does not tell it (its style still has none). */
    private class Heard(val inner: TextAutoSize, val found: MutableList<TextUnit>) : TextAutoSize {
        override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit = with(inner) { getFontSize(constraints, text) }.also { found += it }
        override fun equals(other: Any?) = other is Heard && other.inner == inner
        override fun hashCode() = inner.hashCode()
    }

    @Test fun sameSizeEverywhere() {
        val byCompose = mutableListOf<TextUnit>(); val byOurs = mutableListOf<TextUnit>()
        var room by mutableStateOf(DpSize(100.dp, 100.dp)); var r by mutableStateOf(Rules(9.sp, 12.sp, 0.5.sp)); var words by mutableStateOf(""); var scale by mutableStateOf(1f); var lines by mutableStateOf(1)
        rule.setContent {
            val c = androidx.compose.ui.platform.LocalContext.current
            // (As Android 14 grows its text: not in proportion.)
            val d = Density(LocalDensity.current.density, scale)
            CompositionLocalProvider(LocalDensity provides if (scale > 1.5f) nonlinear(c, scale) else d) { Column {
                androidx.compose.runtime.key(r, words, scale, lines, room) {
                    BasicText(words, Modifier.size(room), style = TextStyle(lineHeight = 14.sp), maxLines = lines, overflow = TextOverflow.Ellipsis, autoSize = Heard(TextAutoSize.StepBased(r.least, r.most, r.step), byCompose))
                    BasicText(words, Modifier.size(room), style = TextStyle(lineHeight = 14.sp), maxLines = lines, overflow = TextOverflow.Ellipsis, autoSize = Heard(FullSizeFirst(r.least, r.most, r.step), byOurs))
                }
            } }
        }
        val rules = listOf(Rules(9.sp, 12.sp, 0.5.sp), Rules(8.25.sp, 11.sp, 0.5.sp), Rules(15.sp, 21.sp, 0.5.sp), Rules((8f / 1.3f).sp, (10.5f * 1.3f / 1.3f).sp, (0.25f / 1.3f).sp), Rules(22.sp, 37.sp, 1.sp), Rules(12.sp, 12.sp, 0.5.sp))
        val sizes = sortedSetOf<Float>(); var n = 0; val differ = mutableListOf<String>()
        for (x in rules) for (w in listOf("Today", "in 12 h 58 min", "Mohammed Bin Zayed City", "بعد 12 ساعة و58 دقيقة")) for (s in listOf(1f, 1.3f, 2f)) for (l in listOf(1, 2)) for (wide in listOf(30, 47, 64, 90, 133, 190, 300)) {
            byCompose.clear(); byOurs.clear()
            r = x; words = w; scale = s; lines = l; room = DpSize(wide.dp, if (l == 2) 34.dp else 60.dp); rule.waitForIdle(); n++
            // (Asked at least once each, or nothing is compared.)
            if (byCompose.isEmpty() || byOurs.isEmpty()) differ += "$x \"$w\" text $s, $l lines, $wide dp: not asked ($byCompose, $byOurs)"
            else { sizes += byCompose.last().value; if (byCompose.last() != byOurs.last()) differ += "$x \"$w\" text $s, $l lines, $wide dp: ${byCompose.last()} by Compose, ${byOurs.last()} by ours" }
        }
        assertTrue("sizes really vary: $sizes", sizes.size > 20)
        assertEquals("of $n: ${differ.take(12)}", 0, differ.size)
    }

    private fun nonlinear(c: android.content.Context, scale: Float): Density =
        Density(c.createConfigurationContext(android.content.res.Configuration(c.resources.configuration).apply { fontScale = scale }))
}
