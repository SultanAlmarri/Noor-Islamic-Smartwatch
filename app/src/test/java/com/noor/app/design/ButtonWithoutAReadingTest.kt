package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.weather.WeatherNav
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import kotlin.math.abs
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) With Real weather on and no forecast on hand, Home had no way to the weather and no sign of it: the degrees' capsule
 * was simply not there (seen at a new place while the forecast was on its way). It stands with the weather's sign alone, says so to
 * a screen reader and opens the page; the degrees come into it. English and Arabic; Robolectric's renders are kept under
 * build/design/button_*.png. One test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class ButtonWithoutAReadingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWeathersButtonStandsBeforeItsDegrees() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val cache = DayCache(app.container.timetables)
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        // (Fetched half an hour ago: past half a day the button says no degrees, ButtonWithAnOldForecastTest.)
        val forecast = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), night.epochSecond - 1_800)
        fun ui(weather: Boolean): TodayUi {
            val s = RenderHarness.DUBAI.copy(realWeather = weather, skyGraphics = SkyGraphics.MEDIUM)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(weather = false))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start(); rule.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        fun pass(ms: Long) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
        fun button() = rule.onAllNodes(hasTestTag("wx_switch")).fetchSemanticsNodes()
        fun said() = button().single().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        fun shot(name: String) { val v = rule.activity.window.decorView; val p = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(p))
            File("build/design").apply { mkdirs() }.resolve("button_$name.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) } }

        fun line(words: String) = rule.onAllNodes(hasText(words), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        /** What is lit of the letters in [b] (over the night sky, whose stars are smaller than a letter's stem is long). */
        fun letters(b: Rect): Rect {
            val v = rule.activity.window.decorView; val p = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(p))
            fun lit(x: Int, y: Int) = (p.getPixel(x, y) shr 8 and 255) > 215
            val xs = (b.left.toInt() until b.right.toInt()); val ys = (b.top.toInt() until b.bottom.toInt())
            // (One line: the degrees' box reaches down over the sky's word.)
            val all = ys.filter { y -> xs.count { x -> lit(x, y) } >= 6 }; val rows = all.take(1 + all.zipWithNext().takeWhile { (a, c) -> c - a <= 8 }.size)
            val columns = xs.filter { x -> rows.count { y -> lit(x, y) } >= 6 }
            return Rect(columns.first().toFloat(), rows.first().toFloat(), columns.last().toFloat(), rows.last().toFloat())
        }
        pass(3_000); assertEquals("Real weather off: no button", 0, button().size)
        for ((l, waiting, known) in listOf(Triple("en", "Weather, Fetching the weather…", "Opens the weather"), Triple("ar", "الطقس، يجري جلب الطقس…", "يفتح الطقس"))) {
            u = ui(weather = false); kept.value = null; h.language = l; pass(1_000)
            u = ui(weather = true); rule.mainClock.autoAdvance = false; rule.waitForIdle(); rule.mainClock.advanceTimeBy(300); rule.waitForIdle()
            assertEquals("$l: while the kept forecast is read", 0, button().size)
            rule.mainClock.autoAdvance = true; pass(1_500)
            assertEquals("$l: the button with no forecast on hand", 1, button().size)
            assertEquals(l, waiting, said()); shot("${l}_none")
            val narrow = button().single().size.width
            rule.onNode(hasTestTag("wx_switch")).performClick(); pass(2_000)
            assertTrue("$l: it opens the weather", WeatherNav.open.value); shot("${l}_open")
            val words = letters(line(waiting.substringAfter(if (l == "ar") "، " else ", ")))
            rule.onNode(hasTestTag("wx_switch")).performClick(); pass(2_000)
            assertEquals("$l: and closes it", false, WeatherNav.open.value)
            kept.value = forecast; pass(1_000)
            assertTrue("$l: ${said()}", known in said()!!); shot("${l}_known")
            assertTrue("$l: the degrees beside the sign", button().single().size.width > narrow)
            // The words on the empty page stood where the degrees now are: the same edge, the same height.
            rule.onNode(hasTestTag("wx_switch")).performClick(); pass(2_000); shot("${l}_page")
            val box = rule.onAllNodes(SemanticsMatcher("degrees") { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.matches(Regex("\\D?\\d+°")) == true }, useUnmergedTree = true)
                .fetchSemanticsNodes().maxByOrNull { it.boundsInRoot.height }!!.boundsInRoot
            val digits = letters(box); val d = rule.activity.resources.displayMetrics.density
            println("$l: the words $words, the degrees $digits px"); val off = abs(words.center.y - digits.center.y) / d
            assertTrue("$l: the words' middle is $off dp from the degrees'", off <= 4f)
            val side = (if (l == "ar") abs(words.right - digits.right) else abs(words.left - digits.left)) / d
            assertTrue("$l: the words' edge is $side dp from the degrees'", side <= 6f)
            rule.onNode(hasTestTag("wx_switch")).performClick(); pass(2_000)
        }
    }
}
