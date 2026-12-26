package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) Until the next ring is worked out, the alarms' page holds the heading's place with an empty line at full size.
 * Within the hour before a ring the heading ("Alarm in 28 minutes") is too wide at 360 dp for full size: its letters went a
 * step smaller, its line with them, and the list under it jumped up by a pixel as the time came (NotKnownYetTest, red
 * between about 4:15 and 5:14 in the morning). One line is as tall at every size.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
class HeadingKeepsItsHeightTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun oneLineIsAsTallAtEverySize() {
        var words by mutableStateOf(""); var wide by mutableStateOf(300); var density by mutableStateOf(1f); var large by mutableStateOf(1f)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, large)) {
                NoorTheme(ThemeMode.DARK) {
                    // (The letters of the alarms' page, whose own room round a line counts too.)
                    val style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 33.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
                    key(words, wide, density, large) { Column { for (w in listOf("\u00A0", words)) Box(Modifier.width(wide.dp)) { OneLineHeading(w, style, Color.White) } } }
                }
            }
        }
        fun of(text: String): TextLayoutResult {
            val l = mutableListOf<TextLayoutResult>()
            rule.onNode(hasText(text)).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(l); return l[0]
        }
        val sizes = sortedSetOf<Float>(); var wrapped = 0; val wrong = mutableListOf<String>()
        for (d in listOf(1.5f, 2f, 2.625f, 3f)) for (l in listOf(1f, 1.3f)) for (w in listOf("Alarm in 28 minutes", "Does not ring in the next week", "المنبه بعد 28 دقيقة")) for (x in listOf(120, 160, 180, 190, 200, 210, 220, 228, 240, 260, 280, 300)) {
            density = d; large = l; words = w; wide = x; rule.waitForIdle()
            val held = of("\u00A0"); val said = of(w)
            if (said.lineCount == 1) {
                sizes += said.layoutInput.style.fontSize.value
                if (said.size.height != held.size.height) wrong += "\"$w\" in $x dp at $d, text $l, ${said.layoutInput.style.fontSize}: ${said.size.height} px, held ${held.size.height}"
            } else {
                // (Broken over lines, its smaller letters keep their closer lines.)
                wrapped++
                val pitch = said.getLineTop(1) - said.getLineTop(0)
                if (pitch > held.size.height * 0.9f) wrong += "\"$w\" in $x dp at $d, text $l: its lines $pitch px apart, one held ${held.size.height}"
            }
        }
        assertTrue("one line at several sizes: $sizes, and $wrapped broken over lines", sizes.size >= 5 && wrapped > 5)
        assertEquals("${wrong.size}: ${wrong.take(12)}", 0, wrong.size)
    }
}
