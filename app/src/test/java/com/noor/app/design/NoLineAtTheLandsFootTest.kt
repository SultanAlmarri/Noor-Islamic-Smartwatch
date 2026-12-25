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

/**
 * (25 December 2026) With the weather open over the light page at night, no line one pixel high runs across the screen where the
 * land ends: the sky had risen by a part of a pixel, and the land's last row showed dark between two rows of the screen (Low, and
 * the painted lands of Medium, on an Android 14 and an Android 16 emulator: 17 to 18 of 255).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class NoLineAtTheLandsFootTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLandEndsWithoutALine() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val cache = DayCache(app.container.timetables)
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        fun ui(g: SkyGraphics, land: Scenery): TodayUi {
            val s = RenderHarness.DUBAI.copy(realWeather = true, skyGraphics = g, scenery = land)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(SkyGraphics.LOW, Scenery.DUNES))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start()
        rule.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        kept.value = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), night.epochSecond - 1_800)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNode(hasContentDescription("Opens the weather", substring = true)).performClick()
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        assertTrue("the weather is open", WeatherNav.open.value)

        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val seen = ArrayList<String>(); val wrong = ArrayList<String>()
        for ((name, now) in listOf("low, dunes" to ui(SkyGraphics.LOW, Scenery.DUNES), "medium, a painted land" to ui(SkyGraphics.MEDIUM, Scenery.HILLS), "medium, dunes" to ui(SkyGraphics.MEDIUM, Scenery.DUNES))) {
            u = now
            rule.mainClock.advanceTimeBy(3_000); rule.waitForIdle()
            root.draw(Canvas(bmp))
            // Light (0..255) at [ACROSS] places of the rows about the land's foot, over the first card.
            val rows = bmp.height * 30 / 100..bmp.height * 38 / 100
            val p = rows.map { y -> DoubleArray(ACROSS) { i -> val c = bmp.getPixel((i * 2 + 1) * bmp.width / (2 * ACROSS), y); 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c) } }
            // One row darker, or lighter, than the one over it and the one under it, at seven of ten places at least.
            val (line, row) = (1 until p.size - 1).map { y ->
                DoubleArray(ACROSS) { val over = p[y][it] - p[y - 1][it]; val under = p[y][it] - p[y + 1][it]; if (over * under > 0) minOf(abs(over), abs(under)) else 0.0 }.sorted()[ACROSS * 3 / 10] to y + rows.first
            }.maxByOrNull { it.first }!!
            val told = "$name: a line of ${"%.1f".format(java.util.Locale.US, line)} of 255 at row $row of ${bmp.height}"
            seen += told; if (line > LIMIT) wrong += told
        }
        File(File("build/design").apply { mkdirs() }, "lands_foot.txt").writeText(seen.joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private companion object {
        /** Of 255: 0.7 to 1.0; risen by parts of a pixel 3.3 to 4.1 here, 17 to 18 on the emulators. */
        const val LIMIT = 2.0
        const val ACROSS = 42
    }
}
