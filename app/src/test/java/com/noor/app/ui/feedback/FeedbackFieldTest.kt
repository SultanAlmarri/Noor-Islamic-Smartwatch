package com.noor.app.ui.feedback

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.noor.app.data.AppSettings
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Journeys, 25 December 2026) The message's box is 160 dp high and only its first line answered a finger (seen on the
 * emulator): a tap in the middle of the empty box, where a hand goes, brought no keyboard and no cursor.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class FeedbackFieldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aTapAnywhereInTheBoxStartsTheMessage() {
        rule.setContent { NoorTheme(ThemeMode.DARK) { FeedbackContent(PaddingValues(0.dp), AppSettings(), {}) { _, _ -> true } } }
        rule.waitForIdle()
        val field = rule.onNodeWithTag("feedback_text")
        field.assertIsNotFocused()
        val line = field.getUnclippedBoundsInRoot()
        // 100 dp under the top of the first line: still well inside the box as it is drawn.
        rule.onRoot().performTouchInput { click(Offset((line.left + 60.dp).toPx(), (line.top + 100.dp).toPx())) }
        rule.waitForIdle()
        field.assertIsFocused()
    }
}
