package com.noor.app

import android.graphics.RectF
import com.noor.app.data.KnownLocation
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.weather.Forecast
import com.noor.app.widget.Built
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import com.noor.prayer.Places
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
 * (Night hunt, 25 December 2026) The place's name on the Weather widget is never under 11 dp, however long: a neighbourhood's
 * ("Umm Suqeim Second", 10.6 dp until today) is whole at every size, the sign beside it giving up a little of its room; one no
 * widget can hold ends in "…". Never over the sign or outside the widget. With the weather, while it waits for a forecast, and at
 * the largest text, in English and Arabic, in each layout that names the place. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherWidgetPlaceNameTest {
    @After fun restore() { WeatherWidgets.source = null }

    @Test fun aLongNameReadsAndEndsInADot() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb"); repo.setRealWeather(true)
        val dxb = Places.byId("dxb")!!
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        val at = ZonedDateTime.of(2026, 12, 9, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val kind = WidgetKind.WEATHER
        val problems = ArrayList<String>(); val report = StringBuilder(); var seen = 0
        for ((en, ar) in listOf("Umm Suqeim Second" to "أم سقيم الثانية",
            "Mohammed bin Rashid Al Maktoum City District One" to "مدينة محمد بن راشد آل مكتوم الحي الأول")) {
            repo.setManualPlace(KnownLocation(dxb.point, dxb.zoneId, en, dxb.countryCode, dxb.region, 0L, ar, "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
            for (lang in listOf(Language.ENGLISH, Language.ARABIC)) for (waiting in listOf(false, true)) for (scale in listOf(100, 130)) {
                repo.setLanguage(lang)
                WeatherWidgets.source = { if (waiting) null else fc }
                val name = if (lang == Language.ARABIC) ar else en
                for (layout in listOf(WidgetLayout.SQUARE, WidgetLayout.WIDE)) for ((w, h) in listOf(layout.baseW to layout.baseH, 188 to 228, 286 to 228, 384 to 228, 384 to 346)) {
                    if (minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH) < WidgetRender.legibleFrom(kind, layout) - 0.001f) continue
                    var built: Built? = null
                    Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = layout, textScale = scale), w, h, at) { built = it }
                    val g = built!!.design
                    val case = "${layout.name.lowercase()} ${w}x$h ${lang.name.lowercase()}${if (waiting) " waiting" else ""} text $scale"
                    val place = g.drawn.firstOrNull { it.role == "wx_place" }
                    if (place == null) { problems += "$case: no place"; continue }
                    seen++
                    report.append("$case: \"${place.text}\" %.1f dp, sign %.0f dp\n".format(place.size, g.spots.first { it.role == "wx_sign" }.box.width()))
                    if (place.size < 10.95f) problems += "$case: \"${place.text}\" under 11 dp (%.1f)".format(place.size)
                    if (place.text != name && !(place.text.endsWith("…") && name.startsWith(place.text.dropLast(1)) && place.text.length >= 10)) problems += "$case: \"${place.text}\" for \"$name\""
                    if (place.text == "$name…") problems += "$case: \"${place.text}\" is the whole name, and still says there is more"
                    if (en == "Umm Suqeim Second" && place.text != name) problems += "$case: cut to \"${place.text}\""
                    if (place.ink.left < -0.5f || place.ink.right > w + 0.5f) problems += "$case: \"${place.text}\" outside the widget"
                    val sign = RectF(g.spots.first { it.role == "wx_sign" }.box)
                    if (RectF.intersects(sign, place.ink)) problems += "$case: \"${place.text}\" over the sign"
                    if (sign.width() < 24f * minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH) && layout == WidgetLayout.SQUARE) problems += "$case: the sign only %.0f dp".format(sign.width())
                }
            }
        }
        File("build/widgets").mkdirs(); File("build/widgets/weather_place.txt").writeText(report.toString())
        assertTrue("$seen widgets, ${problems.size} problems:\n" + problems.joinToString("\n"), seen > 40 && problems.isEmpty())
    }
}
