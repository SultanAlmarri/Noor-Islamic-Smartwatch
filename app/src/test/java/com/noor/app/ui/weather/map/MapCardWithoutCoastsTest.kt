package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.noor.app.R
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger

/**
 * (26 December 2026, seen on the emulator) Without the service that draws the ground, the weather page's map card stayed an empty dark box without a word,
 * though the weather for it was there. It shows the weather, says what is missing, asks again a minute later, and the word goes when the coasts come.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardWithoutCoastsTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theCardShowsItsWeatherAndSaysThatTheCoastsAreMissing() {
        val asked = AtomicInteger()
        CardMap.draw = { _, _, _, _, _, _ -> if (asked.incrementAndGet() == 1) null else Bitmap.createBitmap(800, 500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }.asImageBitmap() }
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { _, form -> CardWeather.answer(form) }
        rule.setContent { Box(Modifier.testTag("card")) { WeatherMapCard(DUBAI, CardWeather.units, {}) } }
        val said = rule.activity.getString(R.string.wx_map_no_ground)
        rule.waitUntil(20_000) { asked.get() == 1 }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(said, substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNodeWithText(said, substring = true).assertIsDisplayed()
        // (The name of what the card shows, the way to the map and the word are read together.)
        rule.onNodeWithText(rule.activity.getString(R.string.wx_map_open), substring = true).assertIsDisplayed()
        val b = CardWeather.box(rule); val x = (b.left + b.width * 0.8f).toInt(); val y = (b.top + b.height * 0.2f).toInt()
        assertNotEquals("the weather's colours stand", Color.rgb(0x14, 0x1E, 0x30), CardWeather.shot(rule).getPixel(x, y))
        assertEquals("not asked again at once", 1, asked.get())
        rule.mainClock.advanceTimeBy(61_000)
        rule.waitUntil(20_000) { asked.get() == 2 }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(said, substring = true).fetchSemanticsNodes().isEmpty() }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertEquals("the whole map", Color.WHITE, CardWeather.shot(rule).getPixel(x, y))
    }
}
