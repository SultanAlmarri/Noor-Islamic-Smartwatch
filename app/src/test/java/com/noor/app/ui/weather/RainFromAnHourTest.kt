package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.noor.app.ui.components.uiWords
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
 * (26 December 2026) At 9 AM, with rain from noon, the day's sentence said "Rain likely after Fajr.": noon comes before Dhuhr (12:17), and
 * Fajr was long over. Where the prayer is over the hour is named, in every language's own way; one still to come is named as before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class RainFromAnHourTest {
    // (On the main thread, as a phone: by default what the page works out goes on in a background thread now and then,
    // and a step taken there is not drawn, or the view refuses it. LocationFlowTest had the same.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    private val noon = WxFixture().apply { set(rainChance, today(13), 2, 70f) }
    private val one = WxFixture().apply { set(rainChance, today(14), 2, 70f) }
    private var x by mutableStateOf(noon)
    private var now by mutableStateOf(noon.today(9))
    private var lang by mutableStateOf("en")
    private lateinit var f: Formatter

    private fun sentence(): String {
        Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f }.minByOrNull { it.boundsInRoot.top }!!.config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test fun theHourIsNamedWhereThePrayerIsOver() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(lang) { Column(Modifier.verticalScroll(rememberScrollState())) {
                    f = Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12, uiWords())
                    WeatherCards(WeatherReading(x.forecast(now), now, x.zone, x.prayers()), WxUnits(f, false), now, GeoPoint(0.0, -140.0), 0.0, "", null)
                } }
            }
        }
        val wrong = mutableListOf<String>()
        fun ends(what: String, words: String) {
            // (Spanish writes "12:00 p. m.": one full stop is enough.)
            val want = words.replace("..", "."); val s = sentence(); println("$lang, $what: $s")
            if (".." in s) wrong += "$lang, $what: two full stops: \"$s\""
            if (!s.endsWith(want)) wrong += "$lang, $what: \"$s\", not \"… $want\""
        }
        for ((l, words) in listOf("en" to "Rain likely from %s.", "ar" to "مطر محتمل ابتداءً من %s.", "bn" to "%s থেকে বৃষ্টির সম্ভাবনা।", "de" to "Regen wahrscheinlich ab %s.",
            "es" to "Probable lluvia desde las %s.", "fr" to "Pluie probable dès %s.", "in" to "Kemungkinan hujan mulai %s.", "ms" to "Kemungkinan hujan mulai %s.",
            "ru" to "Вероятен дождь с %s.", "tr" to "%s itibarıyla yağmur bekleniyor.", "ur" to "بارش کا امکان %s سے۔")) {
            lang = l; x = noon; now = noon.today(9); sentence()
            ends("9 AM, rain from noon", words.format(f.timeAt(noon.today(12), noon.zone)))
            if ((l == "ar" || l == "ur") && Regex("[A-Za-z]").containsMatchIn(sentence())) wrong += "$l: Latin letters in \"${sentence()}\""
            // At 12:30 Dhuhr is over, and the hour is one.
            x = one; now = one.today(12, 30); sentence()
            ends("12:30, rain from 1 PM", words.replace("desde las", "desde la").format(f.timeAt(one.today(13), one.zone)))
        }
        // The prayer still to come is named.
        lang = "en"; x = one; now = one.today(9); ends("9 AM, rain from 1 PM", "Rain likely after Dhuhr.")
        // It rains already, and the note says until when: the hour that comes next is not when it begins.
        now = one.today(13, 30); ends("1:30 PM, rain until 3 PM", "Rain likely after Dhuhr.")
        assertEquals("the rain's hour", emptyList<String>(), wrong)
    }
}
