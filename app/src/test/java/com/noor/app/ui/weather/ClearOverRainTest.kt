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
import androidx.compose.runtime.snapshots.Snapshot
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
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) "Clear tonight, 13° by Fajr." stood over an evening with 70% of rain at 9 and 10 PM. The kind that rules
 * the night is the clear one, two hours of eleven; that rain comes was left out of the sentence because a note under it says it, and so
 * the sentence promised a clear night. Where it says clear or sunny it says the rain too; elsewhere it still leaves it to the note.
 * Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class ClearOverRainTest {
    // (On the main thread, as a phone: by default what the page works out goes on in a background thread now and then,
    // and a step taken there is not drawn, or the view refuses it. LocationFlowTest had the same.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    private val rainy = WxFixture().apply { set(rainChance, today(22), 2, 70f); set(rainChance, tomorrow(14), 2, 70f) }   // (From 9 PM, and from 1 PM: a value is of the hour before it.)
    private val cloudy = WxFixture().apply { set(rainChance, today(22), 2, 70f); set(cloud, today(0), 48, 95f); set(code, today(0), 48, 3); set(cloudHigh, today(0), 48, 100f) }
    private val dry = WxFixture()
    private var x by mutableStateOf(rainy)
    private var now by mutableStateOf(rainy.today(12))
    private var lang by mutableStateOf("en")

    /** The first card's sentence. */
    private fun sentence(): String {
        Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f }.minByOrNull { it.boundsInRoot.top }!!.config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test fun theSentenceDoesNotPromiseAClearNightOverRain() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WeatherCards(WeatherReading(x.forecast(now), now, x.zone, x.prayers()), WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, GeoPoint(0.0, -140.0), 0.0, "", null)
                }
            }
        }
        val wrong = mutableListOf<String>()
        fun says(what: String, want: String) { val s = sentence(); println("$lang, $what: $s"); if (s != want) wrong += "$lang, $what: \"$s\", not \"$want\"" }
        now = rainy.today(20)
        says("rain from 9 PM", "Clear tonight, 25° by Fajr. Rain likely from 9:00 PM.")
        lang = "ar"; says("rain from 9 PM", "صافٍ الليلة، ونحو 25° عند الفجر. مطر محتمل ابتداءً من 9:00 م.")
        lang = "en"; now = rainy.tomorrow(9); says("rain from 1 PM", "Sunny, 25° around Dhuhr. Rain likely after Dhuhr.")
        now = rainy.today(20); x = dry; says("no rain", "Clear tonight, 25° by Fajr.")
        // (A cloudy night promises nothing: the rain is the note's to say, as before.)
        x = cloudy; val s = sentence(); println("cloudy: $s"); if ("Rain" in s || "Clear" in s) wrong += "cloudy, rain from 9 PM: \"$s\""
        assertEquals("the sentence over rain", emptyList<String>(), wrong)
    }
}
