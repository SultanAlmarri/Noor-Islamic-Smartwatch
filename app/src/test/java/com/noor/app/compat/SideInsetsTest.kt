package com.noor.app.compat

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33) A phone held sideways: its camera cut-out is at one side of the screen and, with three-button navigation, its
 * navigation bar at the other. The page stays clear of both (until 0.32 only the top and the foot of the screen were
 * kept clear, and a page's edge ran under them); upright, with nothing at the sides, the page fills the width as
 * before. Robolectric with the insets a phone would report, no phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w915dp-h412dp-land-xxhdpi")
class SideInsetsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePageStaysClearOfTheCutoutAndTheNavigationBarAtTheSides() {
        rule.setContent {
            com.noor.app.AppFrame(topLevel = false, tabBar = {}) { _ -> Box(Modifier.fillMaxSize().testTag("page")) }
        }
        rule.waitForIdle()
        // (Compose's own view: what the phone reports is handed to it directly, past the test window's frame.)
        val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        fun page() = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        fun report(cutoutLeft: Int, navRight: Int) {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutoutLeft, 0, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, navRight, 0))
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
                .build()
            rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(root, insets) }
            rule.waitForIdle()
        }

        // Upright, or with gesture navigation and no cut-out at a side: the whole width, as before.
        report(cutoutLeft = 0, navRight = 0)
        assertEquals(0f, page().left, 0.5f); assertEquals(root.width.toFloat(), page().right, 0.5f)

        // Sideways: a cut-out of 96 px at the left, the navigation bar's 144 px at the right.
        report(cutoutLeft = 96, navRight = 144)
        assertEquals("the page starts after the cut-out", 96f, page().left, 0.5f)
        assertEquals("the page ends before the navigation bar", root.width - 144f, page().right, 0.5f)
    }
}
