package com.noor.app.ui.weather.map

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.util.Formatter
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * (26 December 2026) On an Urdu page the weather map named its countries, cities and seas in English, in Latin letters. The map's own data has Urdu's names:
 * they stand first, and Arabic's where a place has none, as everywhere in the app. Read from what the weather page's small map asks to be drawn; the big map
 * takes its names from the same place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapNamesInUrduTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theMapNamesItsPlacesInUrdu() {
        val asked = ConcurrentHashMap<String, String>(); var now by mutableStateOf("en")
        CardMap.draw = { _, _, _, _, _, style -> asked.putIfAbsent(now, style); null }
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { _, form -> CardWeather.answer(form) }
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(now)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config) {
                key(now) { WeatherMapCard(DUBAI, WxUnits(Formatter(isArabicUi(), Numerals.WESTERN, TimeFormat.H12, uiWords()), false), {}) }
            }
        }
        /** What each layer of names writes: the countries' apart. */
        fun names(lang: String): Pair<Set<String>, String> {
            rule.runOnUiThread { now = lang }; rule.waitUntil(20_000) { asked.containsKey(lang) }
            val layers = JSONObject(asked.getValue(lang)).getJSONArray("layers").let { a -> (0 until a.length()).map(a::getJSONObject) }
                .filter { it.getString("type") == "symbol" && it.getString("id") != MapStyle.CLEAR_ID }
            fun of(l: JSONObject) = l.getJSONObject("layout").get("text-field").toString().replace("\\/", "/")
            return layers.filter { it.getString("id") != "countries" }.map(::of).toSet() to of(layers.single { it.getString("id") == "countries" })
        }
        // English and Arabic as they were.
        val en = """["coalesce",["get","name:en"],["get","name:latin"],["get","name"]]"""; val ar = """["coalesce",["get","name:ar"],["get","name"]]"""
        fun country(palestine: String, name: String) = """["case",["==",["get","iso_a2"],"IL"],"$palestine",$name]"""
        assertEquals(setOf(en) to country("Palestine", en), names("en"))
        assertEquals(setOf(ar) to country("فلسطين", ar), names("ar"))
        // Urdu: its own name, else Arabic's, never English's; and Palestine as Urdu writes it.
        val (ur, countries) = names("ur")
        for (n in ur + countries) assertTrue("on an Urdu page the map writes $n", "name:en" !in n && "name:latin" !in n && n.indexOf("\"name:ur\"").let { it >= 0 && it < n.indexOf("\"name:ar\"") })
        assertTrue(countries, "\"IL\"],\"فلسطین\"" in countries && "Palestine" !in countries && "فلسطين" !in countries)
    }
}
