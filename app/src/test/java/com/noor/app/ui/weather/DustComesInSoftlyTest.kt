package com.noor.app.ui.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (26 December 2026) On a slow line the air's answer comes last, and the dust's card with it: it pushed the days, and all under them,
 * down at one stroke. Held here: the page gives way little by little and is at rest within 400 ms; the card closes so too; known from
 * the start it stands in the first frame; with "Remove animations" it is there at once; and another place never shows this one's dust,
 * not for a moment. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-420dpi")
class DustComesInSoftlyTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val x = WxFixture().apply { set(dust, today(9), 4, 120f) }
    private val now = x.today(8, 10)
    private val whole = x.forecast(now)
    /** The same forecast before the air's answer. */
    private val airless = whole.run { Forecast(25.2, 55.3, x.zone, now.epochSecond, hourly, daily, null, null) }
    private var fc by mutableStateOf(airless); private var moves by mutableStateOf(true); private var visit by mutableIntStateOf(0)
    private var point by mutableStateOf(GeoPoint(0.0, -140.0))

    private fun top(text: Int) = rule.onAllNodes(hasText(rule.activity.getString(text)), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
    private fun days() = top(R.string.wx_yesterday) ?: error("the days are not on the page")
    private fun frame() { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    /** [change] is known to the page before the next frame (or the first frame seen would be the one before it). */
    private fun tell(change: () -> Unit) { rule.runOnUiThread(change); rule.waitForIdle() }
    /** Where the days stand in each of the next 40 frames after [change]. */
    private fun after(change: () -> Unit): List<Float> { tell(change); return List(40) { frame(); days() } }

    @Test fun theDustsCardOpensAndThePageGivesWay() {
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides moves) {
                key(visit) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        WeatherCards(WeatherReading(fc, now, x.zone, x.prayers()), WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false), now, point, 0.0, "", null)
                    }
                }
            }
        }
        rule.waitForIdle(); rule.mainClock.autoAdvance = false; repeat(40) { frame() }
        val wrong = mutableListOf<String>()
        val shut = days(); if (top(R.string.wx_hl_dust) != null) wrong += "dust before the air's answer"

        /** From [a] on the days go [way] px little by little, and are at rest after 400 ms. */
        fun soft(name: String, a: Float, at: List<Float>): Float {
            val way = at.last() - a
            if (abs(way) < 100f) wrong += "$name: the days moved by $way px only"
            val steps = (listOf(a) + at).zipWithNext { p, q -> abs(q - p) }
            if (steps.max() > abs(way) * 0.3f) wrong += "$name: ${steps.max()} of ${abs(way)} px in one frame"
            if (at.drop(25).any { it != at.last() }) wrong += "$name: not at rest after 400 ms"
            return at.last()
        }
        val open = soft("the card comes", shut, after { fc = whole })
        if (top(R.string.wx_hl_dust) == null) wrong += "no dust after the air's answer"
        val again = soft("the card goes", open, after { fc = airless })
        if (again != shut) wrong += "the page without dust: $again, before it $shut"
        if (top(R.string.wx_hl_dust) != null) wrong += "the card is still there"

        // Known when the page is opened.
        val known = after { fc = whole; visit++ }
        if (known.any { it != open }) wrong += "known from the start: the days at ${known.distinct()}, not $open"
        // Another place, without dust: nothing of the first one's stays.
        tell { fc = airless; point = GeoPoint(10.0, -140.0) }; frame()
        if (top(R.string.wx_hl_dust) != null || days() != shut) wrong += "another place: the first one's dust is still there"
        // "Remove animations".
        tell { moves = false }; repeat(3) { frame() }
        val still = after { fc = whole }
        if (still.any { it != open }) wrong += "without animations: the days at ${still.distinct()}, not $open"
        println("DUST shut $shut open $open")
        assertEquals("(shut $shut, open $open)", "", wrong.joinToString("\n"))
    }
}
