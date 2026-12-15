package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.weather.Detail
import com.noor.app.ui.weather.DetailPage
import com.noor.app.ui.weather.Opened
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.weatherMood
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.Assert.assertTrue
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
 * (0.36 round 13) Every page a weather card opens, whole, top to foot, on the owner's phone's width (360 dp), in English
 * (Western digits) and Arabic (Arabic-Indic digits): the conditions (today, tomorrow, and with a finger on the chart),
 * UV, wind, feels like, humidity, rain, sunshine, clouds, visibility, pressure, air, the Sun, the Moon (today, a first
 * quarter, a waxing gibbous, and one seen from Sydney, its lit side on the left), the sea; and the weather's cards
 * themselves. The weather is Open-Meteo's real answer for Dubai of 9 December 2026 (test resources), at 3 PM. Fails if a
 * page shows text in the other language, or if a card cannot be tapped. Software renders (build/design/details), not
 * photographs of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h3200dp-hdpi")
class WeatherDetailsDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var arabic by mutableStateOf(false)
    private var page by mutableStateOf<(@Composable (WxUnits) -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private var height = 0

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
    private val zone = ZoneId.of("Asia/Dubai")
    private val today = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayersOf(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19),
        Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    private val reading = WeatherReading(fc, Instant.ofEpochSecond(1796785632L + 8 * 3600L), zone, prayersOf(today) + prayersOf(today.plusDays(1)))
    private val dubai = GeoPoint(25.2048, 55.2708)

    @Test fun details() {
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val units = WxUnits(Formatter(arabic, if (arabic) Numerals.ARABIC_INDIC else Numerals.WESTERN, TimeFormat.H12), false)
            CompositionLocalProvider(
                LocalAmbientMotion provides false,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                NoorTheme(ThemeMode.DARK) {
                    key(fresh) { Box(Modifier.width(360.dp).onGloballyPositioned { height = it.size.height }) { page?.invoke(units) } }
                }
            }
        }
        fun settle() {
            for (i in 0 until 12) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(5) }
            rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        }
        fun open(p: @Composable (WxUnits) -> Unit) { page = p; fresh++; settle() }
        fun detail(d: Detail, day: LocalDate = today, point: GeoPoint = dubai, sel: Float? = null) = open { u ->
            DetailPage(Opened(d, day), reading, u, point, 255.0, 0, {}, {}, {}, scroll = false, previewSel = sel)
        }
        for (ar in listOf(false, true)) {
            arabic = ar
            val tag = if (ar) "ar" else "en"
            fun shot(name: String) { save("${name}_$tag"); checkLanguage("${name}_$tag") }
            detail(Detail.TEMP); shot("conditions")
            detail(Detail.TEMP, today.plusDays(1)); shot("conditions_tomorrow")
            detail(Detail.TEMP, sel = 0.62f); shot("conditions_finger")
            // (10 December 2026, the owner: "shuruq is not there, and when I scroll through the day ... the names just
            // disappear"; "I thought forecasts were for the future") With a finger on the chart at 2:53 PM, the page read at
            // 11 PM: all six names still over the chart, and the moment called earlier, not forecast.
            val names = if (ar) listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء") else listOf("Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha")
            names.forEach { n -> if (rule.onAllNodes(hasText(n), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) chartProblems += "$tag: \"$n\" not on the chart under a finger" }
            val earlier = if (ar) "في وقت سابق" else "Earlier"; val forecast = if (ar) "توقعات" else "Forecast"
            if (rule.onAllNodes(hasText(earlier, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) chartProblems += "$tag: a past moment is not called earlier"
            if (rule.onAllNodes(hasText("$forecast ·", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) chartProblems += "$tag: a past moment is called a forecast"
            detail(Detail.TEMP, today.plusDays(6)); shot("conditions_day6")
            for (d in listOf(Detail.UV, Detail.WIND, Detail.FEELS, Detail.HUMIDITY, Detail.RAIN, Detail.SUNSHINE, Detail.CLOUDS, Detail.VISIBILITY, Detail.PRESSURE, Detail.AIR, Detail.SUN, Detail.SEA)) {
                detail(d); shot(d.name.lowercase())
            }
            detail(Detail.CLOUDS, today.plusDays(1)); shot("clouds_tomorrow")
            // (11 December 2026, the owner: the wind compass "is not even showing the degrees ... doesn't even move") The
            // wind's card follows a finger on the chart and other days too, the direction in words and degrees under it.
            detail(Detail.WIND, sel = 0.25f); shot("wind_finger")
            detail(Detail.WIND, today.plusDays(2)); shot("wind_day2")
            val from = if (ar) "°" else "From the"
            if (rule.onAllNodes(hasText(from, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) chartProblems += "$tag: the wind's direction is not written on another day"
            // (Review, 11 Dec 2026: "°282 · من الغرب") The degrees are a left-to-right isolate, so they read "282°" in Arabic too.
            if (rule.onAllNodes(hasText("⁦", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) chartProblems += "$tag: the wind's degrees are not isolated left to right"
            detail(Detail.MOON); shot("moon")
            detail(Detail.MOON, LocalDate.of(2026, 12, 17)); shot("moon_dec17")
            detail(Detail.MOON, LocalDate.of(2026, 12, 21), sel = 0.9f); shot("moon_dec21")
            if (!ar) { detail(Detail.MOON, LocalDate.of(2026, 12, 17), GeoPoint(-33.8688, 151.2093)); shot("moon_dec17_sydney") }
            // The weather's cards, and every card can be tapped.
            open { u ->
                val mood = weatherMood(reading, reading.now)
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(mood[1], mood[2], mood[3]))).padding(16.dp)) {
                    WeatherCards(reading, u, reading.now, dubai, 255.0, com.noor.app.ui.weather.hijriText(u.f, today, 0), {}, onOpenMap = null)
                }
            }
            shot("cards")
            // (10 December 2026, Samsung's layout) The Sun and Moon cards carry no title, as Samsung's: they are found by their
            // sunrise and moonrise (named for TalkBack); the air's card is "Air quality index"; dew point has its own tile.
            val labels = if (ar) listOf("السحب", "شروق القمر", "البحر", "الشروق", "الرطوبة", "نقطة الندى", "مدى الرؤية", "الضغط", "مؤشر جودة الهواء", "الرياح", "المطر", "الحرارة المحسوسة", "ساعات الشمس", "اليوم")
                else listOf("Clouds", "Moonrise", "Sea", "Sunrise", "Humidity", "Dew point", "Visibility", "Pressure", "Air quality index", "Wind", "Rain", "UV index", "Feels like", "Sunshine", "Today")
            labels.forEach { l ->
                val n = rule.onAllNodes((hasText(l) or hasContentDescription(l)) and (hasClickAction() or hasAnyAncestor(hasClickAction())), useUnmergedTree = true).fetchSemanticsNodes().size
                if (n == 0) tapProblems += "$tag: \"$l\" cannot be tapped"
            }
        }
        assertTrue("Text in the wrong language:\n" + languageProblems.joinToString("\n"), languageProblems.isEmpty())
        assertTrue("Cards that do not open:\n" + tapProblems.joinToString("\n"), tapProblems.isEmpty())
        assertTrue("The day chart:\n" + chartProblems.joinToString("\n"), chartProblems.isEmpty())
    }

    private val tapProblems = mutableListOf<String>()
    private val chartProblems = mutableListOf<String>()

    private fun save(name: String) {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val h = height.coerceIn(1, root.height)
        val out = Bitmap.createBitmap(bmp, 0, 0, minOf(root.width, (360 * rule.activity.resources.displayMetrics.density).toInt()), h)
        File(File("build/design/details").apply { mkdirs() }, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val languageProblems = mutableListOf<String>()
    private val arabicLetters = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val latinLetters = Regex("[A-Za-z]")
    private val allowedInEnglish = listOf(Regex("منهاد"))
    // (The particles' names as they are written in every language; the forecasts' sources by their own names, as
    // ScreenshotTest allows them, "Open-Meteo Marine" being the name of Open-Meteo's sea forecast; the fog page's German
    // weather service, its MOSMIX forecast and the airports' METAR reports, as ScreenshotTest and PagesDesignTest allow.)
    private val allowedInArabic = listOf(Regex("PM2\\.5|PM10"),
        Regex("Open-Meteo Marine|Open-Meteo|Copernicus|\\bCAMS\\b|ECMWF|Deutscher Wetterdienst|\\bDWD\\b|MOSMIX|aviationweather\\.gov|\\bMETAR\\b|\\bWMO\\b|\\bWWIS\\b"))

    private fun checkLanguage(name: String) {
        val texts = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }.distinct()
        texts.forEach { t ->
            if (arabic) { if (latinLetters.containsMatchIn(allowedInArabic.fold(t) { a, r -> a.replace(r, "") })) languageProblems += "$name (Arabic): \"$t\"" }
            else if (arabicLetters.containsMatchIn(allowedInEnglish.fold(t) { a, r -> a.replace(r, "") })) languageProblems += "$name (English): \"$t\""
        }
    }
}
