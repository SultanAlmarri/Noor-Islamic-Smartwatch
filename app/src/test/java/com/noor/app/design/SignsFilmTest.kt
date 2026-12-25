package com.noor.app.design

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.Routes
import com.noor.app.data.ThemeMode
import com.noor.app.ui.adhan.AdhanScreen
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

abstract class SignsFilm(private val name: String, private val fajr: String = "Fajr", private val set: RenderHarness.() -> Unit) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun film() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.updateAlerts { it.copy(enabled = true) } }
        val h = RenderHarness(rule).apply { ambient = true; tabRoute = Routes.ADHAN; set() }
        val turn = mutableIntStateOf(0)
        h.screen = { key(turn.intValue) { if (turn.intValue > 0) AdhanScreen(androidx.compose.foundation.layout.PaddingValues(top = 28.dp, bottom = com.noor.app.TabBarSpace + com.noor.app.TabBarClear), {}, {}, {}) } }
        h.start()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        turn.intValue++
        var waited = 0
        while (rule.onAllNodesWithText(fajr).fetchSemanticsNodes().isEmpty() && waited++ < 400) {
            Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); Thread.sleep(8)
        }
        repeat(42) { h.frame("film_${name}_%02d".format(it)) }
        rule.mainClock.autoAdvance = true
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SignsFilmEnTest : SignsFilm("en", set = {  })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SignsFilmArTest : SignsFilm("ar", "الفجر", set = { arabic = true })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SignsFilmLightTest : SignsFilm("light", set = { theme = ThemeMode.LIGHT })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SignsFilmBigTest : SignsFilm("big", set = { fontScale = 1.3f })
