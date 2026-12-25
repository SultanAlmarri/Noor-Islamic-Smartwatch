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
import kotlin.math.sqrt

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
        kept.value = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), u.now.epochSecond - 1_800)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()

        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); val canvas = Canvas(bmp)
        val dp = root.width / 412f
        val line = IntArray(bmp.width)
        fun light(c: Int) = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)
        /** Of a picture, how far the screen's own side stands off from the page 8 dp further in, where no card has begun, under the land. */
        val sides = java.util.IdentityHashMap<Array<DoubleArray>, Double>()
        /** The screen as it is now: light (0..255) at [ACROSS] places of every row about the land. */
        fun picture(): Array<DoubleArray> {
            root.draw(canvas)
            val about = bmp.height * 26 / 100..bmp.height * 60 / 100
            val beside = ArrayList<Double>()
            val p = Array(bmp.height) { y ->
                if (y in about) bmp.getPixels(line, 0, bmp.width, 0, y, bmp.width, 1)
                if (y in bmp.height * 52 / 100..about.last) beside += maxOf(abs(light(line[1]) - light(line[(8 * dp).toInt()])), abs(light(line[bmp.width - 2]) - light(line[bmp.width - 1 - (8 * dp).toInt()])))
                DoubleArray(ACROSS) { i -> if (y in about) light(line[(i * 2 + 1) * bmp.width / (2 * ACROSS)]) else 0.0 }
            }
            sides[p] = beside.sorted()[beside.size / 2]
            return p
        }
        fun middle(v: DoubleArray) = v.sorted()[v.size / 2]
        /** What seven of ten places across the screen have at least: the flat line of the Sun's path and the pill over the land, which together cross half of it, are no edge. */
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
            val onTheWay = ArrayList<Pair<Double, String>>()
            fun look(moment: String, p: Array<DoubleArray>, risen: Int) {
                val at = foot - risen
                // (To 2 dp under it: the top edge of the weather's own cards comes to within 4 dp on the way.)
                val rows = at - (36 * dp).toInt()..at + (2 * dp).toInt()
                val (step, row) = rows.map { y -> wide(DoubleArray(ACROSS) { abs(p[y + 2][it] - p[y][it]) }) to y }.maxByOrNull { it.first }!!
                // (One row alone, darker or lighter than the one over it and the one under it: the last of the land between two rows.)
                val (hair, thin) = rows.map { y ->
                    wide(DoubleArray(ACROSS) { val over = p[y][it] - p[y - 1][it]; val under = p[y][it] - p[y + 1][it]; if (over * under > 0) minOf(abs(over), abs(under)) else 0.0 }) to y
                }.maxByOrNull { it.first }!!
                // (The prayers' light page, still seen between the land and the cards when the cards are whole: a pale band across the screen.)
                val pale = (at - (8 * dp).toInt()..at + (2 * dp).toInt()).maxOf { y -> middle(p[y]) }
                // Under the foot, to 103 dp under where it is at home (the weather's own bars and curves stand lower): five rows
                // against five others a little further down, so that thin lines do not count.
                val (shelf, under) = (at + (2 * dp).toInt() + 8..foot + (103 * dp).toInt() step 2).map { y ->
                    wide(DoubleArray(ACROSS) { i -> abs((4..8).sumOf { p[y + it][i] - p[y - it][i] }) / 5 }) to y
                }.maxByOrNull { it.first }!!
                val told = "$name, $moment: a step of ${step.toInt()} of 255 at row $row, a hairline of ${hair.toInt()} at row $thin, light ${pale.toInt()} at the land's foot, row $at, an edge of ${shelf.toInt()} under it at row $under, the screen's sides off by ${sides.getValue(p).toInt()}"
                seen += told
                if (step > LIMIT || hair > HAIR || shelf > SHELF || sides.getValue(p) > SIDE) wrong += told
                if (risen >= lift * 0.4) onTheWay += pale to told
            }
            look("the prayers", home, 0)
            /** How alike the land's outlines are to those at home, [risen] rows higher (1: the same); at the sides, for the pill between them does not rise. */
            fun alike(p: Array<DoubleArray>, risen: Int): Double {
                var both = 0.0; var a = 0.0; var b = 0.0
                for (y in foot - (84 * dp).toInt()..foot - (32 * dp).toInt() step 2) for (i in 0 until ACROSS) if (i < ACROSS * 3 / 10 || i >= ACROSS - ACROSS * 3 / 10) {
                    val g = home[y + 4][i] - home[y][i]; val q = p[y - risen + 4][i] - p[y - risen][i]; both += g * q; a += g * g; b += q * q
                }
                return if (a > 0 && b > 0) both / sqrt(a * b) else 0.0
            }
            var ground = 0.0
            rule.mainClock.autoAdvance = false
            for (way in listOf("opening", "closing")) {
                rule.onNode(hasContentDescription(if (way == "opening") "Opens the weather" else "Back to the prayer times", substring = true)).performClick()
                val seenOnTheWay = ArrayList<Pair<Int, Array<DoubleArray>>>()
                for (i in 1..PICTURES) {
                    rule.mainClock.advanceTimeBy(32)
                    if (i !in 2..17) continue // (At rest before and after.)
                    seenOnTheWay += i * 32 to picture()
                    if (i == 7) File(File("build/design").apply { mkdirs() }, "weather_opens_${name}_$way.png".replace(", ", "_").replace(' ', '_')).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                // The passage follows its own curve; when it began (some frames after the touch, by what is drawn first) the land's outlines tell.
                fun risen(ms: Int, begun: Int): Int { val o = WxMotion.Ease.transform(((ms - begun) / WxMotion.MS.toFloat()).coerceIn(0f, 1f)); return (lift * (if (way == "opening") o else 1f - o)).roundToInt() }
                val (ms, p) = seenOnTheWay.first { it.first == 224 }
                val (like, begun) = (40..180).map { alike(p, risen(ms, it)) to it }.maxByOrNull { it.first }!!
                assertTrue("$name, $way: the land is not where it is looked for (alike by $like, begun after $begun ms)", like > 0.6)
                for ((at, q) in seenOnTheWay) look("$way, $at ms", q, risen(at, begun))
                // (Weather whole, as the opening ends: the ground's own light.)
                if (way == "opening") ground = onTheWay.last().first
                wrong += onTheWay.filter { it.first > ground + PALE }.map { "a pale band (${ground.toInt()} when the weather is open): " + it.second }; onTheWay.clear()
                assertTrue("$way done", WeatherNav.open.value == (way == "opening"))
            }
        }
        File(File("build/design").apply { mkdirs() }, "weather_opens.txt").writeText(seen.joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private companion object {
        /** Of 255, over two rows: at rest 5 to 6, on the way at most 7; two melts of which neither covers the land: 44 to 49 over the light page. */
        const val LIMIT = 12.0
        /** Of 255: at most 2; a melt that ends where the land does, on a scene that does not rise by whole pixels: 83 to 88 (42 over the dark page). */
        const val HAIR = 5.0
        /** Of 255, how much lighter than with the weather open the land's foot may be once the cards are whole (40% of the way). */
        const val PALE = 25.0
        /**
         * Of 255: the cards' own tops 21 to 25. With the layer they come in with no higher than their place, which cuts them
         * off: 44 to 48; with the weather's ground ending 100 dp under the header besides: 70 to 104.
         */
        const val SHELF = 30.0
        /** Of 255, at the screen's left and right: 1 at every moment; the sheet under the cards no wider than the page: 22 to 43. */
        const val SIDE = 10.0
        const val ACROSS = 42
        const val PICTURES = 20
    }
}
