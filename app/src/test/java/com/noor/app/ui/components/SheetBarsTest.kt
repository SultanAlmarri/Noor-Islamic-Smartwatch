package com.noor.app.ui.components

import android.app.Dialog
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * (Journeys, 25 December 2026) The month opened over the home screen's night sky, in the light theme: the clock and battery
 * turned black on the dark sky. A sheet leaves them as the page under it had them, and has its own navigation buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xhdpi")
class SheetBarsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aSheetLeavesTheStatusBarAsThePageHadIt() {
        val h = RenderHarness(rule)
        var open by mutableStateOf(false)
        h.screen = { if (open) NoorSheet({}, rememberModalBottomSheetState(skipPartiallyExpanded = true)) { Spacer(Modifier.height(300.dp)) } }
        h.start()
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) for (darkIcons in listOf(false, true)) {
            open = false; h.theme = theme; rule.waitForIdle()
            rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).isAppearanceLightStatusBars = darkIcons }
            open = true; rule.waitForIdle()
            val w = (ShadowDialog.getLatestDialog() as Dialog).window!!
            val bars = WindowCompat.getInsetsController(w, w.decorView)
            assertEquals("$theme: the clock over the sheet, as over the page (dark icons)", darkIcons, bars.isAppearanceLightStatusBars)
            assertEquals("$theme: the navigation buttons on the sheet (dark icons)", theme == ThemeMode.LIGHT, bars.isAppearanceLightNavigationBars)
        }
    }
}
