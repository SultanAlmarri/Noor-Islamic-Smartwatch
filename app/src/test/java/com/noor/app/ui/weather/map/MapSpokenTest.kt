package com.noor.app.ui.weather.map

import android.content.res.Configuration
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) TalkBack read MapLibre's own English sentence for the weather map, whatever the app's
 * language. The map has the app's name for it: "Weather map, Temperature, Now", with the layer and the moment as they change.
 * Robolectric; one test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapSpokenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theMapHasTheAppsNameInEveryLanguage() {
        var lang by mutableStateOf("en"); var layer by mutableStateOf(MapLayer.TEMP); var time by mutableStateOf("Now")
        val english = "Showing a Map created with MapLibre."
        val view = View(rule.activity).apply { contentDescription = english }
        rule.setContent {
            val base = LocalContext.current; val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config) {
                MapSpoken(view, layer, time, if (lang == "ar" || lang == "ur") "، " else ", ")
            }
        }
        fun said(): String { rule.waitForIdle(); return view.contentDescription.toString() }
        assertEquals("Weather map, Temperature, Now", said())
        layer = MapLayer.RAIN; time = "Sat 3 PM"
        assertEquals("Weather map, Rain, Sat 3 PM", said())
        val wrong = mutableListOf<String>()
        for (l in listOf("ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val res = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) }).resources
            lang = l; time = res.getString(R.string.wx_now); val s = said(); println("$l: $s")
            if (!s.startsWith(res.getString(R.string.wx_map_title)) || !s.endsWith(time) || res.getString(R.string.wx_layer_rain) !in s) wrong += "$l: $s"
            if ((l == "ar" || l == "ur") && s.any { it in 'a'..'z' || it in 'A'..'Z' }) wrong += "$l, Latin letters: $s"
        }
        assertEquals("the map's name", emptyList<String>(), wrong)
    }
}
