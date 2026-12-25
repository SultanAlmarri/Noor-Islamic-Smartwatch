package com.noor.app

import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.TimeFormat
import com.noor.app.widget.Built
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.Widgets
import com.noor.prayer.text.Langs
import com.noor.app.weather.Forecast
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Night hunt, 25 December 2026) A widget's own language can be any of the app's eleven (until then English or Arabic
 * only), and the widget is then the very one the app in that language shows: the same words, sizes and places, the same
 * bytes handed to the home screen ([com.noor.app.widget.Fingerprint]), for every kind, by day and at night. Nothing is
 * translated for it. What was saved before reads as before; a language this version does not know is "as the app".
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetOwnLanguageTest {
    @After fun restore() { WeatherWidgets.source = null }

    @Test fun anyOfTheElevenAndTheSameWidgetAsTheAppInIt() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        repo.setTimeFormat(TimeFormat.H12) // (Chosen: a clock not chosen follows the app's language, not the widget's.)
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        WeatherWidgets.source = { fc }
        repo.setRealWeather(true)
        val moments = listOf(14 to 10, 21 to 0).map { (h, m) -> ZonedDateTime.of(2026, 12, 9, h, m, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val problems = ArrayList<String>()
        val said = HashMap<String, MutableSet<String>>()
        for (l in Langs.shipped) {
            val name = Language.entries.first { it.lang == l }.name
            val own = WidgetOptions.decode("lg=$name", WidgetOptions())
            assertEquals("$name: kept as chosen", own, WidgetOptions.decode(own.encode(), WidgetOptions()))
            for (kind in WidgetKind.entries) for (at in moments) {
                val size = kind.previewDp
                val case = "${l.tag} ${kind.name.lowercase()} ${if (at == moments[0]) "day" else "night"}"
                suspend fun drawn(o: WidgetOptions): Pair<List<String>, Long> {
                    var built: Built? = null
                    Widgets.previewBuilt(app, kind, o, size.first, size.second, at) { built = it }
                    return built!!.design.drawn.map { "${it.role} \"${it.text}\" %.2f".format(it.size) } to Widgets.printSized(app, kind, o, listOf(size), at)!!.second
                }
                repo.setLanguage(Language.entries.first { it.lang == l })
                val inApp = drawn(kind.defaults)
                repo.setLanguage(if (l == Langs.EN) Language.ARABIC else Language.ENGLISH)
                val byItself = drawn(kind.defaults.copy(language = own.language))
                if (inApp.first != byItself.first) problems += "$case: the app's ${inApp.first - byItself.first.toSet()}, its own ${byItself.first - inApp.first.toSet()}"
                else if (inApp.second != byItself.second) problems += "$case: the same words, another picture"
                said.getOrPut(kind.name) { HashSet() } += inApp.first.joinToString()
            }
        }
        assertTrue("${problems.size} widgets are not the app's own in that language:\n" + problems.joinToString("\n"), problems.isEmpty())
        // (The comparison sees a language: no two of the eleven draw every widget alike.)
        for ((kind, all) in said) assertTrue("$kind: ${all.size} different", all.size >= Langs.shipped.size)
        // What earlier versions saved, and what a later one might.
        val any = WidgetOptions()
        assertEquals("ENGLISH", WidgetOptions.decode("bg=DARK;lg=ENGLISH", any).language.name)
        assertEquals("ARABIC", WidgetOptions.decode("bg=DARK;lg=ARABIC", any).language.name)
        for (saved in listOf("lg=APP", "lg=SYSTEM", "lg=PERSIAN", "lg=", "bg=DARK")) assertEquals(saved, "APP", WidgetOptions.decode(saved, any).language.name)
    }
}
