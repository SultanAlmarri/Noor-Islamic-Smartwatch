package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
 * (Night hunt, 25 December 2026) Between the sky's sunset and Maghrib, a few minutes, the first card said "Sunny, 25° around
 * Maghrib." while the word for now was "Clear" and the hours had their Moon. The sentence turns to the night with them. In the
 * morning it speaks of the day from Fajr on, before the Sun is up, as before. Minute by minute, in English and in Arabic (sunset
 * 5:35 PM, Maghrib 5:38, Fajr 5:31 AM, sunrise 6:50). Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class SentenceAtSunsetTest {
    // (On the main thread, as a phone: by default what the page works out goes on in a background thread now and then, and the view
    // refuses it, as once in 51847074672. The same cure as RainEndsTest's.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    private val x = WxFixture().apply { set(temperature, tomorrow(14), 1, 28f) }
    private var now by mutableStateOf(x.today(12))
    private var lang by mutableStateOf("en")

    /** The word for now, and the first card's sentence. */
    private fun seen(): Pair<String, String> {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
        val all = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f }   // (not the hours beyond the edge of the row)
            .sortedBy { it.boundsInRoot.top }.map { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text } }
        return all[0] to all[1]
    }

    @Test fun theSentenceTurnsToTheNightWithTheSky() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val r = WeatherReading(x.forecast(now), now, x.zone, x.prayers())
                    Text(kindWord(r.kindNow, r.isNight(now)))
                    WeatherCards(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, GeoPoint(0.0, -140.0), 0.0, "", null)
                }
            }
        }
        val wrong = mutableListOf<String>()
        fun at(t: Instant, word: String, sentence: String) {
            now = t; val (w, s) = seen(); val clock = t.atZone(x.zone).toLocalTime()
            println("$lang $clock: $w / $s")
            if (w != word || s != sentence) wrong += "$lang $clock: \"$w\" and \"$s\", not \"$word\" and \"$sentence\""
        }
        for (l in listOf("en", "ar")) {
            lang = l
            val (sunny, clear) = if (l == "en") "Sunny" to "Clear" else "مشمس" to "صافٍ"
            val evening = if (l == "en") "Sunny, 25° around Maghrib." else "مشمس، ونحو 25° قرب المغرب."
            val day = if (l == "en") "Sunny, 28° around Asr." else "مشمس، ونحو 28° قرب العصر."
            now = x.today(22); val night = seen().second
            if (night.startsWith(sunny)) wrong += "$l: at 10 PM \"$night\""
            at(x.today(17, 30), sunny, evening); at(x.today(17, 34), sunny, evening)
            for (m in 35..41) at(x.today(17, m), clear, night)
            at(x.today(18, 0), clear, night)
            at(x.tomorrow(5, 25), clear, night)
            for (m in listOf(31, 45)) at(x.tomorrow(5, m), clear, day)
            for (m in listOf(48, 49)) at(x.tomorrow(6, m), clear, day)
            for (m in listOf(50, 51, 55)) at(x.tomorrow(6, m), sunny, day)
        }
        assertEquals("the sentence and the sky", emptyList<String>(), wrong)
    }
}
