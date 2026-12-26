package com.noor.app.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.design.drawnLayout
import com.noor.app.ui.weather.Detail
import com.noor.app.ui.weather.DetailPage
import com.noor.app.ui.weather.Opened
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (26 December 2026) The UV tile said "Strong 10:00 AM – 4:00 PM", the page it opens "Protect your skin from 9:30 AM to 3:30 PM", of a day in Dubai
 * whose index reaches 5 (the World Health Organization calls that moderate), and both an hour or half an hour late: Open-Meteo writes at an hour the
 * MEAN of the hour before it (open-meteo.com/en/docs, hourly table, "Valid time": "Preceding hour mean"), read here as the moment's own. Held:
 * - on a clear day the index is as high so long before the Sun's highest point as after it;
 * - the tile, the page's sentence and its figures give the same hours in the same words, and none calls a moderate index strong;
 * - "Low for the rest of the day" does not stand under a figure of 3;
 * - the words are whole in every language, 320 dp wide, with large text.
 * Dubai's row as the service gave it on 26 December 2026 (sunrise 7:02 AM, sunset 5:36 PM). Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class UvHoursPageTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private data class Look(val hour: Int, val minute: Int, val lang: String = "en", val wide: Int = 412, val font: Float = 1f, val page: Boolean = true)
    private var look by mutableStateOf(Look(9, 48))
    private lateinit var res: android.content.res.Resources
    private val x = WxFixture().also { x ->
        x.uv.fill(0f)
        listOf(0.0f, 0.25f, 1.3f, 2.65f, 3.95f, 4.8f, 5.0f, 4.55f, 3.55f, 2.15f, 0.85f, 0.1f).forEachIndexed { i, v -> x.set(x.uv, x.today(7 + i), 1, v) }
    }
    private fun r(l: Look) = x.reading(x.today(l.hour, l.minute))

    private fun nodes() = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun texts(l: Look): List<String> {
        rule.runOnUiThread { look = l }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_200); rule.waitForIdle()
        return nodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text.replace('\u202f', ' ').replace('\u00A0', ' ') } }
    }

    @Test fun theTileAndThePageGiveTheSameHours() {
        // Dubai's solar noon that day: 12:19 PM.
        fun uvAround(minutes: Long) = WeatherReading(x.forecast(x.today(12)), x.today(12, 19).plusSeconds(minutes * 60), x.zone, x.prayers()).uv
        for (d in listOf(60L, 90L, 120L, 180L)) assertEquals("the UV $d minutes before the Sun's highest point and after it", uvAround(-d), uvAround(d), 0.25f)

        rule.setContent {
            val l = look; val base = LocalContext.current; val locale = Locale.forLanguageTag(l.lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val own = base.createConfigurationContext(config).also { res = it.resources }
            CompositionLocalProvider(LocalContext provides own, LocalConfiguration provides config, LocalDensity provides Density(LocalDensity.current.density, l.font),
                LocalLayoutDirection provides if (l.lang == "ar" || l.lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(l) {
                    val r = r(l); val units = WxUnits(Formatter(l.lang == "ar", Numerals.WESTERN, TimeFormat.H12), false); val point = GeoPoint(25.2048, 55.2708)
                    Box(Modifier.width(l.wide.dp)) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            WeatherCards(r, units, r.now, point, 255.0, "", null)
                            if (l.page) DetailPage(Opened(Detail.UV, r.today), r, units, point, 255.0, 0, {}, {}, null, scroll = false)
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        fun expect(l: Look, once: List<String>, never: List<String>) {
            val t = texts(l); val about = t.filter { s -> listOf("skin", "Strong", "Low", "Moderate", "12:30", "PM – ").any { it in s } }
            for (s in once) if (t.count { it == s } != 1) wrong += "${l.hour}:${l.minute}: \"$s\" stands ${t.count { it == s }} times; there is $about"
            for (s in never) if (t.any { s in it }) wrong += "${l.hour}:${l.minute}: \"$s\" stands in ${t.filter { s in it }}"
        }
        val page = listOf("Protect your skin from 9:00 AM to 3:00 PM, while the index is moderate or higher.", "9:00 AM – 3:00 PM", "at 12:30 PM")
        expect(Look(8, 10), page + "Protect your skin from 9:00 AM to 3:00 PM", listOf("Strong"))
        expect(Look(9, 48), page + "Protect your skin until 3:00 PM", listOf("Strong"))
        // The hour from 3 to 4 PM is below 3 on the whole, its first minutes are not.
        expect(Look(15, 5), page + "Moderate now", listOf("Strong", "Low for the rest of the day"))
        expect(Look(15, 20), page + "Low now" + "Low for the rest of the day", listOf("Strong"))

        for (lang in listOf("en", "ar", "ur", "de", "fr", "es", "ru", "tr", "bn", "in", "ms")) for ((wide, font) in listOf(360 to 1f, 320 to 1f, 320 to 1.3f)) for ((h, id) in listOf(8 to R.string.wx_uv_from_to, 10 to R.string.wx_uv_until)) {
            texts(Look(h, 10, lang, wide, font, page = false))
            // (The note begins or ends as the sentence does without its hours.)
            val bare = res.getString(id, "", "").trim().split("  ").maxBy { it.length }.trim()
            val n = nodes().filter { n -> n.config[SemanticsProperties.Text].any { bare in it.text } }
            if (n.isEmpty()) { wrong += "$lang, $wide dp, text $font: no \"$bare\""; continue }
            for (k in n) { val text = k.config[SemanticsProperties.Text].joinToString(""); val d = k.drawnLayout()!!; val last = d.lineCount - 1
                println("$lang, $wide dp, text $font: \"$text\", ${d.lineCount} lines of ${d.layoutInput.style.fontSize}")
                if (d.multiParagraph.didExceedMaxLines || d.getLineEnd(last) != text.length || (0..last).any { d.isLineEllipsized(it) }) wrong += "$lang, $wide dp, text $font: \"$text\" is cut" }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
