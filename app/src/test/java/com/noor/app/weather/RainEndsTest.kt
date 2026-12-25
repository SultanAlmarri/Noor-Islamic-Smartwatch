package com.noor.app.weather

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.uiWords
import com.noor.app.ui.weather.Detail
import com.noor.app.ui.weather.DetailPage
import com.noor.app.ui.weather.Opened
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter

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

/** The weather page and its Rain page, for a reading and a language of one's own, and what they say of the rain's time. */
abstract class RainOnThePage {
    // (On the main thread, as a phone: by default what the page works out goes on in a background thread now and then,
    // and a step taken there is not drawn, or the view refuses it. LocationFlowTest had the same.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    protected var reading by mutableStateOf<WeatherReading?>(null)
    protected var lang by mutableStateOf("en")
    protected val made = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    /** The units and words on show. */
    protected lateinit var shown: WxUnits

    protected fun show() = rule.setContent {
        val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
        CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
            LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
            val r = reading ?: return@CompositionLocalProvider
            made.computeIfAbsent(if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) "main" else "other") { java.util.concurrent.atomic.AtomicInteger() }.incrementAndGet()
            key(lang, r) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val units = WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12, uiWords()), false).also { shown = it }; val point = GeoPoint(0.0, -140.0)
                    WeatherCards(r, units, r.now, point, 0.0, "", null)
                    DetailPage(Opened(Detail.RAIN, r.today), r, units, point, 0.0, 0, {}, {}, null, scroll = false)
                }
            }
        }
    }
    /** The texts for which [of] holds (a space that does not break read as a space), and whether each is shown whole, none of [times] over two lines. */
    protected fun texts(vararg times: String, of: (String) -> Boolean): List<Pair<String, Boolean>> {
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
            val t = n.config[SemanticsProperties.Text].joinToString("") { it.text }.replace('\u00A0', ' ')
            if (!of(t)) return@mapNotNull null
            val lay = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(lay)
            val l = lay.firstOrNull() ?: return@mapNotNull t to false
            // Whole: to its last letter, no line left out or ended with dots, each line inside its box. (Not hasVisualOverflow: a
            // text of one line is measured in the whole width it might have had, and says so of itself though nothing is cut.)
            val last = l.lineCount - 1
            val whole = !l.multiParagraph.didExceedMaxLines && !l.didOverflowHeight && l.getLineEnd(last) == t.length &&
                (0..last).all { !l.isLineEllipsized(it) && l.getLineRight(it) - l.getLineLeft(it) <= l.size.width + 1f }
            t to (whole && times.all { c -> t.indexOf(c).let { i -> i < 0 || l.getLineForOffset(i) == l.getLineForOffset(i + c.length - 1) } })
        }
    }
}

/**
 * (Night hunt, 25 December 2026) The note, the Rain tile and the Rain page said when rain begins and not when it ends, though the
 * alert knew it. They say both now, by the alert's own rule (hour after hour with a chance of 40% or more; a pause of one hour gives none): with its day where
 * it falls on another; "until" when the rain's hour is the present one; and no end where the forecast's hours end first.
 * Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RainEndsTest : RainOnThePage() {
    @Test fun rainIsSaidWithItsEnd() {
        show(); val wrong = mutableListOf<String>()
        /** Rain in [hours] hours from the one starting at [from], looked at at [now]. (The forecast writes an hour's rain at its end.) */
        fun case(name: String, now: Instant, want: String, end: Instant?, vararg rain: Pair<Instant, Int>) {
            val x = WxFixture(); for ((from, hours) in rain) x.set(x.rainChance, from.plusSeconds(3600), hours, 70f)
            reading = x.reading(now)
            // (The Rain page's line: "Chance of rain · Likely ...".)
            val said = texts { "Likely " in it }.map { it.first.removePrefix("Chance of rain · ") }
            println("$name: $said")
            if (said != List(3) { want }) wrong += "$name: $said, not three times \"$want\""
            // What TalkBack reads: the dash as a word.
            val span = want.removePrefix("Likely ").split(" – ")
            val spoken = "Rain on the way, From ${span[0]} to ${span.last()}, 70%"
            if (span.size == 2 && rule.onAllNodesWithContentDescription(spoken).fetchSemanticsNodes().size != 1) wrong += "$name: TalkBack does not read \"$spoken\""
            // The alert's own end (it follows the rain to the last hour the forecast has, which is no end).
            val alert = WeatherAlerts.find(reading!!).single { it.kind == AlertKind.RAIN }.until
            if (end != null && alert != end) wrong += "$name: the alert ends at $alert, not $end"
        }
        val x = WxFixture(); val morning = x.today(9, 10)
        case("an afternoon", morning, "Likely 3:00 PM – 5:00 PM", x.today(17), x.today(15) to 2)
        case("one hour", morning, "Likely 3:00 PM – 4:00 PM", x.today(16), x.today(15) to 1)
        case("two showers, the first", morning, "Likely 3:00 PM – 5:00 PM", x.today(17), x.today(15) to 2, x.today(19) to 1)
        // (An hour's pause is no end, and a line for each half would be two: as before, without one.)
        case("an hour's pause", morning, "Likely from 3:00 PM", x.today(17), x.today(15) to 2, x.today(18) to 2)
        case("the present hour", x.today(15, 20), "Likely until 5:00 PM", x.today(17), x.today(15) to 2)
        case("over midnight", x.today(20, 10), "Likely 11:00 PM – 2:00 AM tomorrow", x.tomorrow(2), x.today(23) to 3)
        case("over midnight, begun", x.today(23, 40), "Likely until 2:00 AM tomorrow", x.tomorrow(2), x.today(23) to 3)
        case("after midnight", x.tomorrow(0, 30), "Likely until 2:00 AM", x.tomorrow(2), x.today(23) to 3)
        case("all of it tomorrow", x.today(16, 10), "Likely 1:00 PM tomorrow – 4:00 PM", x.tomorrow(16), x.tomorrow(13) to 3)
        case("into the day after", x.today(20, 10), "Likely 11:00 PM – Fri 2:00 AM", x.at(x.day.plusDays(2), 2), x.today(23) to 27)
        case("beyond the forecast's hours", x.tomorrow(22, 10), "Likely from 3:00 AM tomorrow", null, x.at(x.day.plusDays(2), 3) to 20)
        println("MADE $made");         assertEquals("the rain's time", emptyList<String>(), wrong)
    }
}

/**
 * Rain this evening, and the longest of these sentences (rain over midnight), in every language on a narrow phone: whole in the
 * note and the tile, and no clock time over two lines ("Likely 7:00 PM – 9:00 | PM" stood in the tile).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class RainEndFitsTest : RainOnThePage() {
    @Test fun theRainsTimeIsShownWholeInEveryLanguage() {
        val wrong = mutableListOf<String>(); show()
        // (This evening; over midnight; tomorrow and over midnight, so that both times have their day.)
        for ((from, hours) in listOf(19 to 2, 23 to 3, 45 to 6)) for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val x = WxFixture(); val start = x.today(0).plusSeconds(from * 3600L); x.set(x.rainChance, start.plusSeconds(3600), hours, 70f)
            lang = l; reading = x.reading(if (from > 24) x.today(23, 30) else x.today(16, 10)); rule.waitForIdle()
            val (a, b) = listOf(start, start.plusSeconds(hours * 3600L)).map { shown.time(it, x.zone).replace('\u00A0', ' ') }
            // (The whole sentence: both times in it. The hours' chart and the days have one at the most.)
            val said = texts(a, b) { a in it && b in it }
            println("$l: $said")
            if (said.size != 3 || said.map { it.first.substringAfter(" · ") }.distinct().size != 1) wrong += "$l: $said"
            if (said.any { !it.second }) wrong += "$l: cut off, or a time over two lines: ${said.first().first}"
            if ((l == "ar" || l == "ur") && said.any { s -> s.first.any { it in 'a'..'z' || it in 'A'..'Z' } }) wrong += "$l: Latin letters: ${said.first().first}"
        }
        println("MADE $made");         assertEquals("the rain's time", emptyList<String>(), wrong)
    }
}
