package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) "Sunny, 25° around Asr." stood over the hours whatever the forecast's age; that it was old
 * was said at the page's foot alone. Over six hours old, the first card says that instead, and since when; with new weather
 * the sentence is back at once, and the card's hours do not move. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class OldWeatherSaysSoTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val x = WxFixture()
    private val now = x.today(16, 10)
    private var fetched by mutableStateOf(now)
    private var lang by mutableStateOf("en")

    private class Seen(val text: String, val top: Float, val bottom: Float)
    /** The page's texts, from the top. */
    private fun seen(): List<Seen> {
        rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { n -> Seen(n.config[SemanticsProperties.Text].joinToString("") { it.text }, n.boundsInRoot.top, n.boundsInRoot.bottom) }.sortedBy { it.top }
    }

    @Test fun anOldForecastSaysSoInTheFirstCard() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val r = WeatherReading(x.forecast(fetched), now, x.zone, x.prayers())
                    WeatherCards(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, GeoPoint(0.0, -140.0), 0.0, "", null)
                }
            }
        }
        val wrong = mutableListOf<String>()
        fun first(name: String, at: Instant, want: String): Seen {
            fetched = at; val s = seen().first()
            if (s.text != want) wrong += "$name: \"${s.text}\", not \"$want\""
            return s
        }
        val day = "Sunny, 25° around Asr."
        val fresh = first("fetched now", now, day)
        first("six hours old", x.today(10, 10), day)
        val old = first("six hours and ten minutes old", x.today(10, 0), "Weather out of date · Updated 10:00 AM")
        val night = first("from yesterday evening", x.at(x.day.minusDays(1), 21, 40), "Weather out of date · Updated 9:40 PM (Tue)")
        for ((n, s) in listOf("today's" to old, "yesterday's" to night)) if (s.bottom != fresh.bottom) wrong += "the hours move by ${s.bottom - fresh.bottom} px with $n"
        first("new weather", now, day)
        lang = "ar"; fetched = x.at(x.day.minusDays(1), 21, 40)
        val ar = seen().first().text
        if (!ar.startsWith("الطقس غير محدَّث · ") || ar.any { it in 'a'..'z' || it in 'A'..'Z' }) wrong += "Arabic: \"$ar\""
        println("Arabic: $ar")
        assertEquals("the first card", emptyList<String>(), wrong)
    }
}
