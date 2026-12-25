package com.noor.app.ui.components

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.noor.app.AppFrame
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Journeys, 25 December 2026) The keyboard came up over the field being typed in: a new alarm's name was written unseen
 * (emulator, Android 14), and nothing under the keyboard could be scrolled clear of it. The app draws from edge to edge,
 * so Android moves nothing by itself: the page makes the room and brings the field into it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class KeyboardRoomTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scroll = ScrollState(0)

    private fun keyboard(height: Dp) {
        rule.runOnUiThread {
            val px = (height.value * rule.activity.resources.displayMetrics.density).toInt()
            val view = rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).setVisible(WindowInsetsCompat.Type.ime(), px > 0).build())
        }
        rule.waitForIdle()
    }

    /** A page of the app in its frame, over the tab bar, with a field [above] down it. */
    @Composable private fun page(above: Dp, fontScale: Float) {
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
            NoorTheme(ThemeMode.DARK) {
                AppFrame(true, tabBar = { Box(Modifier.fillMaxWidth().height(64.dp).testTag("bar")) }) { content ->
                    NoorPage("Page", content, onBack = {}, scroll = scroll) {
                        Spacer(Modifier.height(above))
                        BasicTextField("Up early", {}, Modifier.fillMaxWidth().testTag("field"))
                        Spacer(Modifier.height(700.dp))
                    }
                }
            }
        }
    }

    private fun typing(above: Dp, keyboard: Dp, fontScale: Float = 1f) {
        rule.setContent { page(above, fontScale) }
        val field = rule.onNodeWithTag("field")
        val bar = rule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val foot = rule.onRoot().getUnclippedBoundsInRoot().bottom
        field.performScrollTo(); field.performClick(); field.assertIsFocused()
        val at = scroll.value
        val hidden = field.getUnclippedBoundsInRoot().bottom > foot - keyboard
        keyboard(keyboard)
        val now = field.getUnclippedBoundsInRoot()
        assertTrue("the field stands from ${now.top} to ${now.bottom}, the keyboard begins at ${foot - keyboard}", now.bottom <= foot - keyboard && now.top >= Page.BarHeight)
        if (!hidden) assertEquals("a field already in sight stays where it is", at, scroll.value)
        assertEquals("the bar stays at the foot, under the keyboard", bar.top.value, rule.onNodeWithTag("bar").getUnclippedBoundsInRoot().top.value, 0.5f)
        keyboard(0.dp)
        assertTrue("on the screen once the keyboard has gone", field.getUnclippedBoundsInRoot().bottom < foot)
    }

    @Test fun aFieldLowOnThePageIsBroughtOverTheKeyboard() = typing(above = 600.dp, keyboard = 340.dp)
    @Test fun aFieldAtTheTopDoesNotJump() = typing(above = 40.dp, keyboard = 340.dp)
    @Test fun atTheLargestText() = typing(above = 600.dp, keyboard = 340.dp, fontScale = 2f)
    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun onItsSide() = typing(above = 200.dp, keyboard = 220.dp)
}
