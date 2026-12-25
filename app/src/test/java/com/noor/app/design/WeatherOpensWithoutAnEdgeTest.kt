package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.today.WxMotion
import com.noor.app.ui.weather.WeatherNav
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * (25 December 2026) From the prayers to the weather and back, over a light page at night: the land's foot stays melted into
 * what stands beneath it in every picture of the way. Two melts, one thinning out as the other came in, left the land half
 * covered in between, and its foot stood against the page as a straight edge across the screen (seen on an Android 16
 * emulator with the passage slowed: 53 of 255 levels from one row to the next; no picture at rest shows it). Nor is its last
 * row left uncovered between two rows of the screen: on the painted lands that was a dark hairline across it, up to 92 of 255.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class WeatherOpensWithoutAnEdgeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLandsFootNeverStandsAgainstThePage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val cache = DayCache(app.container.timetables)
        fun ui(g: SkyGraphics, land: Scenery, hour: Int): TodayUi {
            val night = ZonedDateTime.of(2026, 12, 9, hour, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
            val s = RenderHarness.DUBAI.copy(realWeather = true, skyGraphics = g, scenery = land)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(SkyGraphics.MEDIUM, Scenery.DUNES, 22))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start()
        rule.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        kept.value = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()

        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); val canvas = Canvas(bmp)
        val dp = root.width / 412f
        val line = IntArray(bmp.width)
        /** The screen as it is now: light (0..255) at [ACROSS] places of every row about the land. */
        fun picture(): Array<DoubleArray> {
            root.draw(canvas)
            val about = bmp.height * 30 / 100..bmp.height * 57 / 100
            return Array(bmp.height) { y ->
                if (y in about) bmp.getPixels(line, 0, bmp.width, 0, y, bmp.width, 1)
                DoubleArray(ACROSS) { i -> val c = line[(i * 2 + 1) * bmp.width / (2 * ACROSS)]; if (y in about) 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c) else 0.0 }
            }
        }
        fun middle(v: DoubleArray) = v.sorted()[v.size / 2]
        /** What seven of ten places across the screen have at least: a line of the Sun's path or a word is no edge. */
        fun wide(v: DoubleArray) = v.sorted()[v.size * 3 / 10]
        val seen = ArrayList<String>(); val wrong = ArrayList<String>()
        var foot = 0
        // (A dark page by day too: there the land is the lighter of the two, and the painted one's hairline up to 21 of 255.)
        for ((name, now, theme) in listOf(
            Triple("medium, dunes", ui(SkyGraphics.MEDIUM, Scenery.DUNES, 22), ThemeMode.LIGHT), Triple("medium, a painted land", ui(SkyGraphics.MEDIUM, Scenery.HILLS, 22), ThemeMode.LIGHT),
            Triple("low, dunes", ui(SkyGraphics.LOW, Scenery.DUNES, 22), ThemeMode.LIGHT), Triple("medium, a painted land over a dark page", ui(SkyGraphics.MEDIUM, Scenery.HILLS, 15), ThemeMode.DARK))) {
            rule.mainClock.autoAdvance = true
            u = now; h.theme = theme
            rule.mainClock.advanceTimeBy(3_000); rule.waitForIdle()
            val home = picture()
            // The land's foot at home: the first row that is the page alone, as those under it are.
            if (theme == ThemeMode.LIGHT) foot = (bmp.height * 42 / 100..bmp.height * 55 / 100).first { y -> (1..8).all { abs(middle(home[y]) - middle(home[y + it])) < 1.0 } && middle(home[y]) > 200 }
            val lift = foot - ((bmp.height / dp * 0.385f - 20f) * dp).toInt()
            assertTrue("$name: the header's foot at $foot, $lift rows higher in the weather", lift in (60 * dp).toInt()..(130 * dp).toInt())
            fun look(moment: String, risen: Float): Array<DoubleArray> {
                val p = picture()
                val at = foot - risen.roundToInt()
                // (To 2 dp under it: the top edge of the weather's own cards comes to within 4 dp on the way.)
                val rows = at - (36 * dp).toInt()..at + (2 * dp).toInt()
                val (step, row) = rows.map { y -> wide(DoubleArray(ACROSS) { abs(p[y + 2][it] - p[y][it]) }) to y }.maxByOrNull { it.first }!!
                // (One row alone, darker or lighter than the one over it and the one under it: the last of the land between two rows.)
                val (hair, thin) = rows.map { y ->
                    wide(DoubleArray(ACROSS) { val over = p[y][it] - p[y - 1][it]; val under = p[y][it] - p[y + 1][it]; if (over * under > 0) minOf(abs(over), abs(under)) else 0.0 }) to y
                }.maxByOrNull { it.first }!!
                val told = "$name, $moment: a step of ${step.toInt()} of 255 at row $row, a hairline of ${hair.toInt()} at row $thin, the land's foot at $at"
                seen += told
                if (step > LIMIT || hair > HAIR) wrong += told
                if (moment.endsWith(" 192 ms")) File("build/design/weather_opens_${name}_$moment.png".replace(", ", "_").replace(' ', '_')).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                return p
            }
            look("the prayers", 0f)
            rule.mainClock.autoAdvance = false
            for (way in listOf("opening", "closing")) {
                rule.onNode(hasContentDescription(if (way == "opening") "Opens the weather" else "Back to the prayer times", substring = true)).performClick()
                for (i in 1..PICTURES) {
                    rule.mainClock.advanceTimeBy(32)
                    if (i !in 2..14) continue // (At rest before and after.)
                    val o = WxMotion.Ease.transform(((i * 32 - BEGINS) / WxMotion.MS.toFloat()).coerceIn(0f, 1f))
                    val p = look("$way, ${i * 32} ms", lift * (if (way == "opening") o else 1f - o))
                    // (The passage begins when it is thought to: else the land's foot would be looked for in the wrong place.)
                    if (way == "opening" && i in 2..4) {
                        val moved = (foot - (28 * dp).toInt()..foot).maxOf { y -> abs(middle(p[y]) - middle(home[y])) }
                        assertTrue("$name: ${i * 32} ms after the touch the land's foot has changed by $moved", if (i == 2) moved < 4.0 else i == 3 || moved > 8.0)
                    }
                }
                assertTrue("$way done", WeatherNav.open.value == (way == "opening"))
            }
        }
        File("build/design/weather_opens.txt").writeText(seen.joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private companion object {
        /** Of 255, over two rows: at rest 5 to 6, on the way at most 9; two melts of which neither covers the land: 88 (42 over the dark page). */
        const val LIMIT = 12.0
        /** Of 255: at most 2; a melt that ends where the land does: 88 (42 over the dark page). */
        const val HAIR = 5.0
        const val ACROSS = 42
        /** The passage's first own frame, in ms after the touch on the test's clock (found by where the edge stood in the old way's pictures). */
        const val BEGINS = 80
        const val PICTURES = 18
    }
}
