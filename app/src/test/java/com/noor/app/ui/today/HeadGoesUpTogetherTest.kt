package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * (26 December 2026) Where the day does not fit the screen, Home's page scrolls by a little, and rests there. The degrees
 * stayed where they were, the place went up at seven tenths of the page and the du'a sign with it: at the end of the page the
 * degrees lay over the prayer's name, and the sign under the clock's line (seen on a screen 308 dp wide). They are one line:
 * they go up level, never over the words under them, and are whole or gone wherever the page rests, gone before the clock's
 * line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeadGoesUpTogetherTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test @Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi") fun onASmallPhone() = look("320x568", 1f)
    @Test @Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi") fun onASmallPhoneInArabic() = look("320x568_ar", 1f, arabic = true)
    @Test @Config(sdk = [34], qualifiers = "w308dp-h685dp-xhdpi") fun onANarrowPhoneWithLargeText() = look("308x685_13", 1.3f)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") fun onAShortPhoneWithLargeText() = look("360x640_13", 1.3f)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi") fun onACommonPhoneWithVeryLargeText() = look("360x780_20", 2f)

    private fun look(name: String, text: Float, arabic: Boolean = false) {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun json(n: String) = javaClass.getResource("/weather/$n")!!.readText()
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val cache = DayCache(app.container.timetables)
        val s = RenderHarness.DUBAI.copy(realWeather = true)
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        val h = RenderHarness(rule); h.fontScale = text; h.arabic = arabic; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}) }
        h.start(); rule.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        (WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>).value =
            Forecast.parse(json("forecast.json"), json("air.json"), json("sea.json"), night.epochSecond - 1_800)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()

        val dp = rule.activity.resources.displayMetrics.density
        val dua = hasTestTag("dua_sign") or hasTestTag("dua_sign_quiet")
        fun box(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { n -> androidx.compose.ui.geometry.Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat())) }
        // (The highest one is not it: the switch holds the way back's own word, unseen until the weather is open.)
        fun words() = rule.onAllNodesWithText(if (arabic) "الفجر" else "Fajr", useUnmergedTree = true).fetchSemanticsNodes().sortedBy { it.positionInRoot.y }[1].let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        val page = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().maxBy { it.size.height }
        val way = page.config[SemanticsProperties.VerticalScrollAxisRange]
        val far = way.maxValue()
        h.shot("head_${name}_rest")
        val line = box(hasTestTag("wx_switch"))
        assertTrue("$name: the page scrolls (${far / dp} dp)", far > 0f); assertTrue("$name: the degrees are there", line != null)
        val wrong = ArrayList<String>(); var gone = -1f
        val scroller = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))[rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().indexOfFirst { it.id == page.id }]
        var at = 0f
        while (at < minOf(far, 120 * dp)) {
            scroller.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2 * dp) }
            rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            val v = way.value(); if (v <= at) break; at = v
            val sw = box(hasTestTag("wx_switch")); val du = box(dua); val pl = box(hasTestTag("place_pill"))!!
            val said = "$name, ${"%.0f".format(at / dp)} dp of ${"%.0f".format(far / dp)}"
            if (sw == null) { if (gone < 0f) gone = at / dp; if (du != null) wrong += "$said: the degrees are gone, the du'a sign is not"; continue }
            if (gone >= 0f) wrong += "$said: the degrees are back"
            if (du == null) { wrong += "$said: the du'a sign is gone, the degrees are not"; continue }
            if (abs(sw.center.y - pl.center.y) > dp || abs(du.center.y - pl.center.y) > dp) wrong += "$said: not level: the degrees at %.0f dp, the place %.0f, the du'a sign %.0f".format(sw.center.y / dp, pl.center.y / dp, du.center.y / dp)
            // (What is seen of a control is 36 dp of its 48.)
            val w = words()
            if (sw.bottom - 6 * dp > w.top + 6 * dp && sw.left < w.right && sw.right > w.left) wrong += "$said: the degrees lie over the prayer's name (to %.0f dp; it begins at %.0f)".format(sw.bottom / dp - 6, w.top / dp)
            // The clock's line: its signs end 8 dp under the middle of the bar (28 dp here).
            if (sw.top + 6 * dp < 22 * dp) wrong += "$said: the degrees are under the clock's line (%.0f dp)".format(sw.top / dp + 6)
        }
        h.shot("head_${name}_end")
        println("HEAD $name: scrolls ${"%.0f".format(far / dp)} dp, the line gone at $gone dp; ${wrong.size} wrong: ${wrong.firstOrNull()} ... ${wrong.lastOrNull()}")
        // Back at the top all three are there as before.
        scroller.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -far - 10) }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("$name: back at the top: ${box(hasTestTag("wx_switch"))}, was $line", box(hasTestTag("wx_switch")) == line && box(dua) != null)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
