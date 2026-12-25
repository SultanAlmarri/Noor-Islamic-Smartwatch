package com.noor.app

import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.weather.Forecast
import com.noor.app.widget.Built
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) On the Weather widget the temperature stands clear of the place's name above it: the dots of "دبي" stood on
 * the degree sign, and "দুবাই" as close. What the two really draw, two dp apart at the layout's own size, in the app's eleven
 * languages, both layouts that name the place, three sizes, text 100 and 130 %; and the temperature is not pushed into the lines
 * under it. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherWidgetNameGapTest {
    @After fun restore() { WeatherWidgets.source = null }

    @Test fun theTemperatureStandsClearOfTheName() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb"); repo.setRealWeather(true)
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        WeatherWidgets.source = { fc }
        val at = ZonedDateTime.of(2026, 12, 9, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val problems = ArrayList<String>(); val report = StringBuilder(); var seen = 0
        for (lang in Language.entries.filter { it != Language.SYSTEM }) {
            repo.setLanguage(lang)
            for (layout in listOf(WidgetLayout.SQUARE, WidgetLayout.WIDE)) for (scale in listOf(100, 130))
                for ((w, h) in listOf(layout.baseW to layout.baseH, 188 to 228, 384 to 228)) {
                    val s = minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH)
                    if (s < 1f) continue
                    var built: Built? = null
                    Widgets.previewBuilt(app, WidgetKind.WEATHER, WidgetKind.WEATHER.defaults.copy(layout = layout, textScale = scale), w, h, at) { built = it }
                    val g = built!!.design
                    val case = "${layout.name.lowercase()} ${w}x$h ${lang.name.lowercase()} text $scale"
                    val place = g.drawn.firstOrNull { it.role == "wx_place" }; val temp = g.drawn.firstOrNull { it.role == "wx_temp" }
                    if (place == null || temp == null) { problems += "$case: no place or no temperature"; continue }
                    seen++
                    val gap = (temp.ink.top - place.ink.bottom) / s
                    report.append("$case: \"${place.text}\" %.1f dp over the temperature\n".format(gap))
                    if (gap < 1.95f) problems += "$case: \"${place.text}\" only %.1f dp over the temperature".format(gap)
                    for (d in g.drawn) if (d.role != "wx_place" && d.role != "wx_temp" && d.ink.top < temp.ink.bottom && d.ink.bottom > temp.ink.top &&
                        d.ink.left < temp.ink.right && d.ink.right > temp.ink.left) problems += "$case: the temperature over ${d.role}"
                }
        }
        File("build/widgets").mkdirs(); File("build/widgets/weather_gap.txt").writeText(report.toString())
        assertTrue("$seen widgets, ${problems.size} problems:\n" + problems.joinToString("\n"), seen > 80 && problems.isEmpty())
    }
}
