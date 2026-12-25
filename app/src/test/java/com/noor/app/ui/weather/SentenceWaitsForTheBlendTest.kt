package com.noor.app.ui.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/**
 * (25 December 2026) On a slow line the first forecast is shown while the models' blend is still on its way, and the blend moves the
 * temperatures a little. The day's sentence is not said twice for that: it waits for the blend, five seconds at most, its line kept
 * free. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class SentenceWaitsForTheBlendTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSentenceIsSaidOnce() {
        val x = WxFixture(); val now = x.today(20)
        fun forecast(warm: Float, coming: Boolean) = WxFixture().apply { temperature.fill(warm) }.forecast(now).askedFor(25.2, 55.3, "Asia/Dubai", partial = coming, blendComing = coming)
        var fc by mutableStateOf(forecast(24f, coming = true))
        fun texts() = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
            .map { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text } to n.boundsInRoot }
        fun said() = texts().map { it.first }.filter { "tonight" in it }
        fun nowTop() = texts().first { it.first == "Now" }.second.top
        fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
        rule.setContent { Column { WeatherCards(WeatherReading(fc, now, x.zone, x.prayers()), WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false), now, GeoPoint(0.0, -140.0), 0.0, "", null) } }
        rule.mainClock.autoAdvance = false; rule.waitForIdle()
        pass(2_000); assertEquals("while the blend is on its way", emptyList<String>(), said()); val hours = nowTop()
        fc = forecast(25f, coming = false); pass(500)
        assertEquals("with the blend", listOf("Clear tonight, 25° by Fajr."), said())
        assertEquals("the hours stand where they stood", hours, nowTop(), 0.5f)
        // A line so slow that the blend does not come: it is said all the same.
        fc = forecast(24f, coming = true); pass(3_000); assertEquals(emptyList<String>(), said())
        pass(2_600); assertEquals("after five seconds", listOf("Clear tonight, 24° by Fajr."), said())
    }
}
