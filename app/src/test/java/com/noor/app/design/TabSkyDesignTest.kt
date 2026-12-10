package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.LocalTabSky
import com.noor.app.ui.today.rememberTabSky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (10 December 2026) A tab's page under the sky of the moment (TabSky), in Robolectric (a software render, not a
 * phone): the large title and the page's content are there, and the head of the page is the sky, not the page's flat
 * colour (its pixels vary down the window). Picture in app/build/design/tab_sky.png. One @Test (one per class).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TabSkyDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aTabPageStandsUnderTheSky() {
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb", theme = ThemeMode.DARK)
        // (The sky's clock ticks each minute: with the test's clock advancing by itself the page is never idle.)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            NoorTheme(s.theme, Pair(30.0, false)) {
                CompositionLocalProvider(LocalTabSky provides rememberTabSky(s)) {
                    NoorPage("Alarms", PaddingValues(top = 24.dp, bottom = 80.dp)) { Text("The page's first card") }
                }
            }
        }
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, rule.onAllNodesWithText("Alarms").fetchSemanticsNodes().size)
        assertEquals(1, rule.onAllNodesWithText("The page's first card").fetchSemanticsNodes().size)
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File("build/design").mkdirs()
        File("build/design/tab_sky.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Down the middle of the sky's window (above the title), the colours change: a sky, not one flat colour.
        val x = bmp.width / 2
        val tops = (10 until (bmp.height * 0.22f).toInt() step 8).map { bmp.getPixel(x, it) }.toSet()
        assertTrue("the head of the page should be the sky, found ${tops.size} colours", tops.size > 6)
    }
}
