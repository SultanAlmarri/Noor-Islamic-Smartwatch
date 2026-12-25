package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.noor.app.NoorApplication
import com.noor.app.R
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.pow

/**
 * (Night hunt, 25 December 2026) On a phone of 360 x 640 dp the weather's word for the sky stood in the land's melt, laid over it: its letters
 * were 2.35 to 1 against the ground in English, 1.8 in Arabic, 1.6 in Urdu. Large words need 3 to 1 (WCAG 2, 1.4.3). Held here in every
 * language, at the word's head and at its foot, on the whole home screen with the weather open at night: a light and a dark page, a
 * medium and a low sky. Robolectric's own renders, not photographs (build/design/short_word_*.png); one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class SkyWordOnShortPhoneTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun light(c: Int): Double {
        fun f(v: Int): Double { val s = v / 255.0; return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255)
    }
    /** The letters (the lightest hundredth) against the ground (the middle of all) in [b]. */
    private fun reads(p: Bitmap, b: Rect): Double {
        val v = ArrayList<Double>()
        for (y in b.top.toInt() until b.bottom.toInt()) for (x in b.left.toInt() until b.right.toInt()) v += light(p.getPixel(x, y))
        v.sort(); val top = v.takeLast(maxOf(1, v.size / 100)).average()
        return (top + 0.05) / (v[v.size / 2] + 0.05)
    }

    @Test fun theSkysWordReadsOnAShortPhone() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val forecast = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        val cache = DayCache(app.container.timetables)
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        fun ui(g: SkyGraphics): TodayUi {
            val s = RenderHarness.DUBAI.copy(realWeather = true, skyGraphics = g)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(SkyGraphics.MEDIUM))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start(); rule.waitForIdle()
        // (The status bar and the three buttons as a phone of this size reports them, 24 and 48 dp: without them the header is higher and the
        // word stands clear of the ground.)
        fun bars() {
            val d = rule.activity.resources.displayMetrics.density
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * d).toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (48 * d).toInt())).build()
            val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(root, insets) }; rule.waitForIdle()
        }
        bars()
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        kept.value = forecast
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNode(hasContentDescription("Opens the weather", substring = true)).performClick()
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        assertTrue("the weather is open", WeatherNav.open.value)

        val poor = ArrayList<String>()
        for ((page, theme, sky) in listOf(Triple("light, medium", ThemeMode.LIGHT, SkyGraphics.MEDIUM), Triple("light, low", ThemeMode.LIGHT, SkyGraphics.LOW), Triple("dark, medium", ThemeMode.DARK, SkyGraphics.MEDIUM))) {
            h.theme = theme; u = ui(sky); bars()
            for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
                h.language = l
                rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
                val res = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) }).resources
                val word = res.getString(R.string.wx_k_partly)
                // (The header's own, over the cards: the topmost.)
                val b = rule.onAllNodesWithText(word, useUnmergedTree = true).fetchSemanticsNodes().minByOrNull { it.boundsInRoot.top }?.boundsInRoot
                if (b == null) { poor += "$page, $l: \"$word\" is not there"; continue }
                val root = rule.activity.window.decorView
                val p = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(p))
                File("build/design").apply { mkdirs() }.resolve("short_word_${page.replace(", ", "_")}_$l.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val head = reads(p, Rect(b.left, b.top, b.right, b.center.y)); val foot = reads(p, Rect(b.left, b.center.y, b.right, b.bottom))
                val said = "$page, $l, \"$word\": %.2f to 1 at its head, %.2f at its foot".format(Locale.ROOT, head, foot); println(said)
                if (minOf(head, foot) < 3.0) poor += said
            }
        }
        assertEquals("the sky's word on 360 x 640 dp", emptyList<String>(), poor)
    }
}
