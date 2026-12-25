package com.noor.app.ui.adhan

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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

/** (25 December 2026) The Adhan tab's things to fix, four at once, on low screens: the last one's row is whole and does what it says. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class FixListReachTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theLastThingCanBeFixed() {
        val s = SheetSizes(rule); val app = RuntimeEnvironment.getApplication()
        val f = Formatter(false, RenderHarness.DUBAI.numerals, RenderHarness.DUBAI.timeFormat)
        var done = 0
        fun issue(text: Int, action: Int, then: () -> Unit = {}) = Issue(app.getString(text), app.getString(action), then)
        val four = listOf(issue(R.string.adhan_warn_notifications, R.string.adhan_action_notifications), issue(R.string.adhan_warn_fullscreen, R.string.adhan_action_allow),
            issue(R.string.adhan_warn_exact, R.string.adhan_action_exact), issue(R.string.adhan_warn_volume, R.string.adhan_action_volume) { done++ })
        val last = textOf(R.string.adhan_warn_volume) and hasClickAction()
        s.each({ FixCard(four, null, f) }) {
            done = 0
            rule.onAllNodes(textOf(R.string.adhan_fix) and hasClickAction()).onFirst().performClick(); s.settle()
            // (A row: its sentence, 20 sp a line, and its button, 36 dp, with 8 between them and 12 above and below.)
            s.whole("the last thing to fix", last, 88)
            rule.onAllNodes(last).onFirst().performClick(); s.settle()
            if (done != 1) s.wrong("the last thing to fix, touched, does nothing")
        }
        assertEquals(s.wrong.joinToString("\n"), 0, s.wrong.size)
    }
}
