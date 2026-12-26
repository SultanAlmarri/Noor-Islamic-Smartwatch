package com.noor.app.ui.settings

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) A first-time user found "Real weather" by Settings' search, touched it, and stood at the top of a page
 * without a word of weather: its switch was four screens' length of pictures further down. Opened for the weather, the page
 * stands at the switch; opened for the scenery, at its top.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class SceneryAtWeatherTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun openedForTheWeatherItStandsAtItsSwitch() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val how = mutableStateOf(false to 0)
        val pad = PaddingValues(top = 28.dp, bottom = 112.dp)
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        h.screen = { key(how.value) { SceneryScreen(pad, {}, atWeather = how.value.first) } }
        h.start()
        fun settle() { repeat(8) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }; rule.mainClock.advanceTimeBy(1200); rule.waitForIdle() }
        val wrong = mutableListOf<String>(); var turn = 0
        for (scale in listOf(1f, 1.3f)) for (on in listOf(false, true)) for (atWeather in listOf(false, true)) {
            runBlocking { app.container.settings.setRealWeather(on) }
            h.fontScale = scale; how.value = atWeather to ++turn; settle()
            val name = "text $scale, real weather ${if (on) "on" else "off"}, opened for ${if (atWeather) "the weather" else "the scenery"}"
            val row = rule.onNode(hasText(app.getString(R.string.wx_switch)) and hasClickAction()).fetchSemanticsNode()
            val density = row.layoutInfo.density.density; val high = rule.onRoot().fetchSemanticsNode().size.height
            // In sight: whole between the page's bar and the tab bar.
            val top = row.positionInRoot.y; val end = top + row.size.height
            val seen = top >= (28 + 48) * density && end <= high - 80 * density
            println("$name: the switch from ${top / density} to ${end / density} dp of ${high / density}")
            if (seen != atWeather) wrong += "$name: the switch of Real weather stands from ${top / density} to ${end / density} dp, the page is ${high / density} dp high"
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
