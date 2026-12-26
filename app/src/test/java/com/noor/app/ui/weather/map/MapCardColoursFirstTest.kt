package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithText
import com.noor.app.R
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/**
 * (26 December 2026) The weather page's map card was a dark, empty box until all of its map had come: the weather for it, and then the ground from another
 * service. The weather's colours stand as soon as they are there, each where the whole map has it, and the coasts come over them softly.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardColoursFirstTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    /** What the whole map shows at [x], [y] of the box: the weather at that place, as strong as the style lays it over the bare ground. */
    private fun due(b: Rect, x: Float, y: Float): Int {
        val world = 512.0 * 2.0.pow(5.6) * rule.activity.resources.displayMetrics.density
        val lon = DUBAI.longitude + (x - b.center.x) / world * 360
        val lat = MapLayer.latOfMercY(MapLayer.mercY(DUBAI.latitude) - (y - b.center.y) / world * 2 * PI)
        val c = MapLayer.TEMP.color(CardWeather.even(lat, lon).toFloat()); val a = Color.alpha(c) / 255f * 0.9f
        fun over(top: Int, under: Int) = (top * a + under * (1 - a)).toInt()
        return Color.rgb(over(Color.red(c), 0x14), over(Color.green(c), 0x1E), over(Color.blue(c), 0x30))
    }
    private fun off(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))

    @Test fun theWeatherStandsBeforeItsCoastsWhichComeSoftly() {
        val ground = CompletableDeferred<ImageBitmap?>()
        CardMap.draw = { _, _, _, _, _, _ -> ground.await() }
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { _, form -> CardWeather.answer(form) }
        rule.setContent { Box(Modifier.testTag("card")) { WeatherMapCard(DUBAI, CardWeather.units, {}) } }
        val b = CardWeather.box(rule); val dark = Color.rgb(0x14, 0x1E, 0x30)
        val px = (b.left + b.width * 0.8f).toInt(); val py = (b.top + b.height * 0.2f).toInt()
        // The weather has come, the coasts are on their way.
        val until = System.currentTimeMillis() + 20_000
        while (off(CardWeather.shot(rule).getPixel(px, py), dark) < 40 && System.currentTimeMillis() < until) { Thread.sleep(50); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val s = CardWeather.shot(rule)
        // (Five rows of six places, none under the pin in the middle.)
        for (i in 0..5) for (j in 0..4) {
            val x = b.left + b.width * (0.06f + 0.176f * i); val y = b.top + b.height * (0.08f + 0.21f * j)
            val is_ = s.getPixel(x.toInt(), y.toInt()); val want = due(b, x, y)
            assertTrue("at ${(x - b.left).toInt()}, ${(y - b.top).toInt()} of ${b.size} it is ${Integer.toHexString(is_)}, the weather there is ${Integer.toHexString(want)}", off(is_, want) <= 5)
        }
        // Nothing is missing yet: no word.
        for (w in listOf(R.string.wx_map_no_ground, R.string.wx_map_failed, R.string.wx_busy)) rule.onNodeWithText(rule.activity.getString(w), substring = true).assertDoesNotExist()
        // The whole map comes (white here): over the colours, step by step, not at a stroke.
        val before = Color.blue(s.getPixel(px, py))
        rule.mainClock.autoAdvance = false
        ground.complete(Bitmap.createBitmap(800, 500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }.asImageBitmap())
        val way = ArrayList<Int>()
        repeat(60) { Thread.sleep(5); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); way += Color.blue(CardWeather.shot(rule).getPixel(px, py)) }
        assertEquals("the whole map stands in the end: $way", 255, way.last())
        assertTrue("it never goes back: $way", (listOf(before) + way).zipWithNext().all { (a, c) -> c >= a })
        val between = way.count { it > before + 3 && it < 252 }
        assertTrue("it comes softly, over a fifth of a second and more: $between pictures between, $way", between in 10..24)
        val step = (listOf(before) + way).zipWithNext().maxOf { (a, c) -> c - a }
        assertTrue("no jump: the longest step is $step of ${255 - before}", step <= (255 - before) / 5)
    }
}
