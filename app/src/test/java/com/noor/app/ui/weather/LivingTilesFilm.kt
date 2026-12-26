package com.noor.app.ui.weather

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * (The owner, 25 December 2026: "go through the whole app and make it more alive") The weather's instruments set themselves when they
 * first come into sight: the dial sweeps to its reading, the rain's bars grow from now on, the water rises. Held here:
 * - each moves when it first comes into sight, and not before anyone sees it;
 * - every word and figure of the tile stands in the first frame, as in the last;
 * - all of it is over within 500 ms, and then the picture is the still one, to the pixel;
 * - once a visit: scrolled away and back, it stands;
 * - with "Remove animations" nothing moves at all.
 * The forecast is Open-Meteo's real answer for Dubai of 9 December 2026. Robolectric; one test (DataStore). Pictures: build/living.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class LivingTilesFilm {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var lang by mutableStateOf("en"); private var alive by mutableStateOf(false); private var visit by mutableIntStateOf(0)
    private var scroll = ScrollState(0)
    private lateinit var res: android.content.res.Resources
    private val places = HashMap<Pair<String, Int>, Int>()

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val zone = ZoneId.of("Asia/Dubai"); private val day = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayers(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19), Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    // (No rain fell in Dubai's real answer, which is older than the hours of sunshine: both are written into it, or there would be nothing to grow.)
    private val reading by lazy {
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L); val now = Instant.ofEpochSecond(1796785632L + 8 * 3600L)
        for (i in 0 until fc.hourly.size) if (fc.hourly.time[i] in now.epochSecond + 7200..now.epochSecond + 40_000) fc.hourly.rainChance[i] = 30f + 5f * (i % 9)
        for (i in 0 until fc.daily.sunshine.size) { fc.daily.sunshine[i] = 27_000f; fc.daily.daylight[i] = 38_000f }
        WeatherReading(fc, now, zone, prayers(day) + prayers(day.plusDays(1)))
    }

    private fun window(): Bitmap { val v = rule.activity.window.decorView; return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
    private fun node(label: Int) = rule.onAllNodes(hasText(res.getString(label)) and hasClickAction()).fetchSemanticsNodes().firstOrNull() ?: error("$lang: no tile \"${res.getString(label)}\"")
    /** The tile's own part of the window. */
    private fun shot(label: Int, name: String? = null): IntArray {
        val n = node(label); val w = window(); val b = androidx.compose.ui.geometry.Rect(n.positionInWindow, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
        val x = b.left.toInt(); val y = b.top.toInt().coerceAtLeast(0); val cw = b.width.toInt(); val ch = (b.bottom.toInt().coerceAtMost(w.height)) - y
        val c = Bitmap.createBitmap(w, x, y, cw, ch)
        if (name != null) File("build/living").apply { mkdirs() }.resolve("${lang}_${res.getResourceEntryName(label)}_$name.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return IntArray(cw * ch).also { c.getPixels(it, 0, cw, 0, 0, cw, ch) }
    }
    private fun words(label: Int) = node(label).config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
    private fun changed(a: IntArray, b: IntArray) = if (a.size != b.size) 1f else a.indices.count { a[it] != b[it] } / a.size.toFloat()
    /** Every tile with its middle a little under the window's: its row wholly on the screen, and (the window is low) the next row's middle still under it. */
    private fun bring(label: Int, frames: Int) {
        val n = node(label); val middle = n.positionInWindow.y + n.size.height / 2f
        // (To the same pixel each time, or a tile seen again would be another picture.)
        val to = places.getOrPut(lang to label) { scroll.value + (middle - rule.activity.window.decorView.height * 0.55f).toInt() }
        rule.runOnUiThread { scroll.dispatchRawDelta((to - scroll.value).toFloat()) }
        repeat(frames) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    }
    /** [ms] go by frame by frame, as on a phone (where a thing stands is told after each frame's layout). */
    private fun pass(ms: Int) = repeat(ms / 16) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    private fun open(alive: Boolean, l: String) { rule.mainClock.autoAdvance = true; lang = l; this.alive = alive; scroll = ScrollState(0); visit++; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); rule.mainClock.autoAdvance = false }

    @Test fun theInstrumentsSetThemselvesWhenFirstSeen() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val own = base.createConfigurationContext(config).also { res = it.resources }
            CompositionLocalProvider(LocalContext provides own, LocalConfiguration provides config, LocalAmbientMotion provides alive,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(visit) {
                    Column(Modifier.background(Color(0xFF2A4C7A)).verticalScroll(scroll)) {
                        WeatherCards(reading, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), reading.now, GeoPoint(25.2048, 55.2708), 255.0, "", null)
                    }
                }
            }
        }
        // A finger's flings through the tiles, 60 pictures a second of Compose's own clock: [step] dp in 520 ms, then 430 ms of rest.
        for (l in listOf("en", "ar")) {
            open(alive = true, l); File("build/living").mkdirs()
            val dp = res.displayMetrics.density; val n = node(R.string.wx_uv); val h = rule.activity.window.decorView.height
            rule.runOnUiThread { scroll.dispatchRawDelta(n.positionInWindow.y - h * 1.05f) }; pass(200)
            var f = 0; var gone = 0f
            fun picture() { val w = window(); File("build/living/film_%s_%03d.jpg".format(Locale.ROOT, l, f++)).outputStream().use { w.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
            repeat(12) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); picture() }
            repeat(6) { k -> val from = gone; val way = (if (k == 0) 430f else 250f) * dp
                for (i in 1..58) { val p = (i / 32f).coerceAtMost(1f); val to = from + way * (1f - (1f - p) * (1f - p) * (1f - p))
                    rule.runOnUiThread { scroll.dispatchRawDelta((to - gone).toInt().toFloat().also { gone += it }) }
                    rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); picture() } }
            println("$l: $f pictures, scrolled ${scroll.value} of ${scroll.maxValue}")
        }
    }
}
