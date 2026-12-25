package com.noor.app.ui.adhan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.noor.app.R
import com.noor.app.design.RenderHarness
import com.noor.app.design.SheetSizes
import com.noor.app.design.textOf
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (25 December 2026) "Stop after" with a length of one's own, on low screens: its Done was squeezed to 35 dp at 320 × 568,
 * and nothing was left of it in a wide low window. Custom, touched, brings the wheels and Done into sight; a drag on a
 * wheel turns the wheel and leaves the sheet where it is, also at the wheel's end; one beside the wheels scrolls the sheet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class StopAfterReachTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun anOwnLengthCanBeSet() {
        val s = SheetSizes(rule); val done = textOf(R.string.a027_done)
        val f = Formatter(false, RenderHarness.DUBAI.numerals, RenderHarness.DUBAI.timeFormat)
        val minutes = hasContentDescription(RuntimeEnvironment.getApplication().getString(R.string.alarm_minutes_head))
        var open by mutableStateOf(true); var set = -1
        fun wheel() = rule.onAllNodes(minutes).fetchSemanticsNodes().first()
        fun turned() = wheel().config[SemanticsProperties.StateDescription]
        // (Where the wheel stands says where the sheet and what is in it stand.)
        fun at() = wheel().positionInRoot.y
        s.each({ if (open) StopAfterSheet(60, f, { set = it }, { open = false }) }) {
            set = -1
            rule.onAllNodes(textOf(R.string.a027_custom)).onFirst().let { runCatching { it.performScrollTo() }; it.performClick() }
            s.settle()
            s.whole("Done, as Custom is touched", done, 48, scrolled = false)
            val before = turned(); val stood = at(); val row = 46 * rule.density.density
            rule.onAllNodes(minutes).onFirst().performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, -row / 4)) }; up() }
            s.settle()
            if (turned() == before) s.wrong("a drag on the wheel does not turn it ($before)")
            if (abs(at() - stood) > 1f) s.wrong("a drag on the wheel moves the sheet by ${s.dp(at() - stood)} dp")
            // To its end and on: "0 min" is in the middle, and the finger goes further down.
            rule.onAllNodes(minutes).onFirst().performTouchInput { down(center); repeat(40) { moveBy(Offset(0f, row / 4)) } }
            rule.waitForIdle()
            if (abs(at() - stood) > 1f) s.wrong("a drag past the wheel's end moves the sheet by ${s.dp(at() - stood)} dp")
            rule.onAllNodes(minutes).onFirst().performTouchInput { up() }
            s.settle()
            if (!s.there(minutes)) { s.wrong("a drag past the wheel's end closes the sheet"); open = true; return@each }
            val zero = turned()
            if (!zero.startsWith("0")) s.wrong("the wheel is not at its end: $zero")
            // Beside the wheels: what is around them scrolls, where there is something to scroll.
            val scroll = s.scroll(done)
            if (scroll != null && scroll.first > 0f) {
                // (As far as there is to scroll, and the finger rests before it is lifted: further down a sheet is drawn closed.)
                rule.onAllNodes(minutes).onFirst().performTouchInput {
                    val far = viewConfiguration.touchSlop + minOf(scroll.second, row)
                    down(Offset(-20f * density, centerY)); repeat(8) { moveBy(Offset(0f, far / 8)) }; repeat(4) { moveBy(Offset.Zero, 100) }; up()
                }
                s.settle()
                if ((s.scroll(done) ?: return@each s.wrong("a drag beside the wheels closes the sheet").also { open = true }).second >= scroll.second) s.wrong("a drag beside the wheels does not scroll (${scroll.second} of ${scroll.first} px)")
                if (turned() != zero) s.wrong("a drag beside the wheels turns one: ${turned()}")
            }
            s.whole("Done, scrolled to", done, 48)
            rule.onAllNodes(done).onFirst().performClick(); s.settle()
            if (set != 30) s.wrong("Done sets $set seconds, the wheels said 0 min 30 s")
            open = true; s.settle()
            s.dragCloses("its title", textOf(R.string.adhan_stop_after)); open = true
        }
        assertEquals(s.wrong.joinToString("\n"), 0, s.wrong.size)
    }
}
