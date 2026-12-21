package com.noor.app.design

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.weather.Detail
import com.noor.app.ui.weather.DetailPage
import com.noor.app.ui.weather.Opened
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WeatherHero
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.weatherMood
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * (Polish hunt, 16 December 2026) The weather's page (its head and its cards) and every page a card opens, with the
 * phone's text at 1.3 and 2.0, in English, Arabic and Urdu, on a 360 dp phone ([TextFindings]): renders to
 * build/design/largetext_weather and the findings to findings.txt there. The forecast is WeatherDetailsDesignTest's
 * (Dubai, 9 December 2026). Software renders, not a device test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h3200dp-hdpi")
class LargeTextWeatherDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var lang by mutableStateOf("en")
    private var fontScale by mutableStateOf(1f)
    private var page by mutableStateOf<(@Composable (WxUnits) -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
    private val zone = ZoneId.of("Asia/Dubai")
    private val today = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayersOf(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19),
        Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    private val reading = WeatherReading(fc, Instant.ofEpochSecond(1796785632L + 8 * 3600L), zone, prayersOf(today) + prayersOf(today.plusDays(1)))
    private val dubai = GeoPoint(25.2048, 55.2708)
    private val dir = "build/design/largetext_weather"

    @Test fun largeText() {
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@LargeTextWeatherDesignTest.fontScale; setLayoutDirection(locale) }
            val ctx = base.createConfigurationContext(config)
            CompositionLocalProvider(
                LocalAmbientMotion provides false,
                LocalContext provides ctx,
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl,
                // (As Android 14+ grows text: large text less than small.)
                LocalDensity provides Density(ctx),
            ) {
                // (As the app: Arabic-Indic digits in Arabic; Urdu's words from its resources.)
                val arabic = isArabicUi()
                val units = WxUnits(Formatter(arabic, if (arabic) Numerals.ARABIC_INDIC else Numerals.WESTERN, TimeFormat.H12, uiWords()), false)
                NoorTheme(ThemeMode.DARK) {
                    key(fresh) { Box(Modifier.width(360.dp)) { page?.invoke(units) } }
                }
            }
        }
        fun settle() {
            for (i in 0 until 12) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(5) }
            rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        }
        val findings = mutableListOf<String>()
        fun look(name: String) {
            val root = rule.activity.window.decorView
            TextFindings.save(root, dir, name)
            findings += TextFindings.of(rule, name, root.width.toFloat())
        }
        fun open(p: @Composable (WxUnits) -> Unit) { page = p; fresh++; settle() }
        for (l in listOf("en", "ar", "ur")) for (scale in listOf(1.3f, 2f)) {
            lang = l; fontScale = scale
            val tag = "${l}_${(scale * 100).toInt()}"
            open { u ->
                val mood = weatherMood(reading, reading.now)
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(mood[1], mood[2], mood[3]))).padding(16.dp)) {
                    WeatherHero(reading, u, reading.now, away = false, onNow = {})
                    WeatherCards(reading, u, reading.now, dubai, 255.0, com.noor.app.ui.weather.hijriText(u.f, today, 0), {}, onOpenMap = null)
                }
            }
            look("weather_$tag")
            for (d in Detail.entries) {
                open { u -> DetailPage(Opened(d, today), reading, u, dubai, 255.0, 0, {}, {}, {}, scroll = false) }
                look("${d.name.lowercase()}_$tag")
            }
        }
        File(File(dir).apply { mkdirs() }, "findings.txt").writeText(findings.joinToString("\n"))
        println("Large text on the weather's pages (${findings.size}):\n" + findings.joinToString("\n"))
        // (Polish hunt, 16 December 2026) At 1.3 and at 2.0, nothing is cut on any weather page in any of the three
        // languages, and no word is broken across two lines. (Boxes that touch are listed in findings.txt: at 2.0 the
        // tall figures' line boxes meet the words around them without their letters touching.)
        val bad = findings.filter { "cut short" in it || "broken inside a word" in it }
        org.junit.Assert.assertTrue("Cut or broken at font 1.3 or 2.0:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
