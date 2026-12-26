package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.weather.WeatherNav
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.GeoPoint
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) The weather page's sky reaches both edges of the screen on the medium and the low graphics too. The
 * fade that takes the cards away under the pills and behind the tab bar took the sky with them, and at night in the light
 * theme the page's light grey stood under the white clock and behind the bar (seen on an Android 14 emulator).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class WeatherReachesBothEdgesTest {
    /** The page without its map's card: that one starts MapLibre (no such library on a computer) and asks for its lists over the network. */
    @Implements(className = "com.noor.app.ui.weather.map.WeatherMapCardKt", isInAndroidSdk = false)
    class NoMapCard {
        companion object {
            @Suppress("UNUSED_PARAMETER", "FunctionName")
            @Implementation @JvmStatic
            fun WeatherMapCard(point: GeoPoint, units: WxUnits, onOpen: () -> Unit, modifier: Modifier?, composer: Composer?, changed: Int, default: Int) = Unit
        }
    }

    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    /** Of 255. The page's light grey is far over it, the night sky far under it. */
    private fun luma(c: Int) = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)

    /**
     * (26 December 2026) The sky's horizon rose by a few dp, and one of the low sky's stars came to stand on the point looked at. A light
     * point is a star's if its light ends all round within a star's width, 2.6 dp at the most (SimpleStars; 8 px here, 10 with its soft
     * edge). The page's colour never ends so soon: a strip of it is long one way, however thin.
     */
    private fun aStar(bmp: Bitmap, x: Int, y: Int): Boolean {
        // A whole spot, not a line through one point of it: every light pixel that hangs together with this one.
        val spot = HashSet<Pair<Int, Int>>(); val next = ArrayDeque(listOf(x to y))
        while (next.isNotEmpty()) {
            val p = next.removeFirst(); val (px, py) = p
            if (px !in 0 until bmp.width || py !in 0 until bmp.height || p in spot || luma(bmp.getPixel(px, py)) <= STAR_ENDS) continue
            spot += p
            if (spot.size > STAR_PX * STAR_PX) return false
            next += px + 1 to py; next += px - 1 to py; next += px to py + 1; next += px to py - 1
        }
        return spot.maxOf { it.first } - spot.minOf { it.first } < STAR_PX && spot.maxOf { it.second } - spot.minOf { it.second } < STAR_PX
    }

    private companion object { const val STAR_PX = 10; const val STAR_ENDS = 60.0 }

    @Test fun noPageColourUnderTheClockOrBehindTheBar() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val cache = DayCache(app.container.timetables)
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val forecast = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), night.epochSecond - 1_800)
        fun ui(g: SkyGraphics): TodayUi {
            val s = RenderHarness.DUBAI.copy(realWeather = true, skyGraphics = g)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(SkyGraphics.MEDIUM))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start()
        rule.waitForIdle()
        val wrong = ArrayList<String>()
        /** The lightest of the page's bare edges: over the clock's line and under the tab bar, at the screen's two sides. */
        fun look(name: String) {
            h.shot("weather_edges_$name")
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(bmp))
            for ((where, y) in listOf("top" to 3, "top, 12 dp down" to 36, "foot, 40 dp up" to bmp.height - 120, "foot" to bmp.height - 4))
                for (x in listOf(6, bmp.width - 7)) {
                    val c = bmp.getPixel(x, y)
                    val luma = luma(c)
                    if (luma > 110 && !aStar(bmp, x, y)) wrong += "$name, $where, x $x: ${luma.toInt()} of 255 (#${Integer.toHexString(c)})"
                }
        }
        // (Opened as by a finger, on the degrees. The switch kept on the phone stays off, so nothing is asked of the network.)
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        kept.value = forecast
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNode(hasContentDescription("Opens the weather", substring = true)).performClick()
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        assertTrue("the weather is open", WeatherNav.open.value)
        fun scrolled(name: String) {
            look("${name}_top")
            for (part in 1..2) {
                rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { swipe(Offset(width * 0.5f, 1700f), Offset(width * 0.5f, 700f), 600) }
                rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
                look("${name}_scrolled_$part")
            }
        }
        scrolled("medium")
        u = ui(SkyGraphics.LOW)
        rule.waitForIdle()
        scrolled("low")
        // With no forecast on hand only the wait's words stand over the sky: it reaches the foot all the same.
        kept.value = null
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("the weather is still open", WeatherNav.open.value)
        look("low_waiting")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertTrue("the pictures are there", File("build/design/weather_edges_medium_scrolled_1.png").exists())
    }
}
