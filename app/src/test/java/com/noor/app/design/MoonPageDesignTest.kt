package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.moon.LocalOpenMoon
import com.noor.app.ui.moon.MoonScreen
import com.noor.app.ui.moon.MoonTimeline
import com.noor.app.ui.moon.MOON_DRAG_DP_PER_DAY
import com.noor.app.ui.moon.TestCompass
import com.noor.prayer.astro.Moon
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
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

/**
 * (0.29) Also the travel through the month (scrubbed to the full moon and to a crescent, the "Now" button, a drag on the
 * Moon and on the scrubber) and "Find the Moon" (the Moon up, the phone pointing away and at it; the Moon down; a phone
 * without a compass), build/design/moonpage_full_*, _crescent_*, _dragged_*, _find_*.
 *
 * (0.27) The Moon page (ui/moon) in English and Arabic, dark and light, and at 1.3 times the text (build/design/moonpage_*),
 * and the home sky's tap: a tap on the Moon opens the page, a drag that starts on the Moon does not (it moves the Sun).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MoonPageDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun moonPage() {
        MoonFace.load(RuntimeEnvironment.getApplication().assets)
        // (The page reads the app's own settings: Dubai.)
        val repo = (RuntimeEnvironment.getApplication() as NoorApplication).container.settings
        kotlinx.coroutines.runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        var opened = 0
        var page by androidx.compose.runtime.mutableStateOf(false)
        var compass by androidx.compose.runtime.mutableStateOf<TestCompass?>(TestCompass(heading = null))
        // The evening of 11 December 2026 in Dubai: a young crescent low in the south-west after sunset.
        val at = ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.clock = at
        h.screen = { pad ->
            if (page) MoonScreen(pad, onBack = {}, at = h.clock, compass = compass)
            else CompositionLocalProvider(LocalOpenMoon provides { opened++ }) {
                val s = h.settings.copy(theme = h.theme)
                val place = PrayerProvider.place(s)!!
                val profile = PrayerProvider.profile(s, place)
                val cache = DayCache(tables)
                val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
                val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
                TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
            }
        }
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.LOW)
        h.start()
        h.shot("moonpage_home", "Fajr")
        // The tap: on the Moon's drawn disc (in the sky's own box, the one that says where the Sun is).
        val m = MoonLook.drawnForTests!!
        assertTrue("the Moon is up in this sky", m.visibility > 0f)
        val sky = rule.onAllNodesWithContentDescription("The sun is", substring = true, useUnmergedTree = true).onFirst()
        sky.performTouchInput { down(Offset(m.x + 4f, m.y - 3f)); up() }
        rule.waitForIdle()
        assertEquals("a tap on the Moon opens its page", 1, opened)
        // A drag that starts on the Moon moves the Sun, and does not open the page.
        sky.performTouchInput { down(Offset(m.x, m.y)); moveBy(Offset(60f, 0f)); moveBy(Offset(120f, 0f)); moveBy(Offset(120f, 0f)); up() }
        rule.waitForIdle()
        assertEquals("a drag does not open the page", 1, opened)
        // A tap well away from the Moon does not either.
        sky.performTouchInput { down(Offset(if (m.x > 500f) 80f else 1000f, m.y)); up() }
        rule.waitForIdle()
        assertEquals("a tap elsewhere does not open the page", 1, opened)

        page = true
        h.tabRoute = null
        // (0.29 review) To the very end of the page (the last card whole, and the room under it).
        fun toEnd() = rule.onAllNodes(hasScrollAction(), useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 20000f) }
        for ((name, dark, arabic, scale) in listOf(
            Quad("en_dark", true, false, 1f), Quad("en_light", false, false, 1f), Quad("ar_dark", true, true, 1f),
            Quad("ar_light", false, true, 1f), Quad("en_dark_130", true, false, 1.3f), Quad("ar_dark_130", true, true, 1.3f),
        )) {
            h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            h.arabic = arabic; h.fontScale = scale
            h.shot("moonpage_$name", if (arabic) "القمر" else "Moon")
            // (0.27 review) And the rest of the page, below "Coming": scrolled to its last row.
            toEnd()
            h.shot("moonpage_${name}_end")
            // (Back to the top for the next: the page composed afresh.)
            page = false; rule.waitForIdle(); page = true; rule.waitForIdle()
        }

        // ---- 0.29: travelling through the month. ----
        val zone = ZoneId.of("Asia/Dubai")
        val timeline = MoonTimeline.build(at, zone, PrayerProvider.place(RenderHarness.DUBAI)!!.point)
        val full = timeline.phases.first { it.kind == Moon.FULL && it.at > at }
        fun scrubber(ar: Boolean) = rule.onNodeWithContentDescription(if (ar) "التنقّل عبر أيام الشهر" else "Travel through the month", useUnmergedTree = true)
        fun fresh() { page = false; rule.waitForIdle(); page = true; rule.waitForIdle() }
        for ((name, dark, arabic, scale) in listOf(
            Quad("en_dark", true, false, 1f), Quad("en_light", false, false, 1f), Quad("ar_dark", true, true, 1f),
            Quad("ar_light", false, true, 1f), Quad("en_dark_130", true, false, 1.3f), Quad("ar_light_130", false, true, 1.3f),
        )) {
            h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            h.arabic = arabic; h.fontScale = scale
            fresh()
            // To the full moon (TalkBack's own action: the scrubber is an adjustable control), at its exact moment.
            scrubber(arabic).performSemanticsAction(SemanticsActions.SetProgress) { it(full.position.toFloat()) }
            h.shot("moonpage_full_$name", if (arabic) "البدر" else "Full Moon")
            assertTrue("the Now button shows off now", rule.onAllNodesWithContentDescription(if (arabic) "العودة إلى الآن" else "Back to now", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            // Six days back: a waning crescent.
            scrubber(arabic).performSemanticsAction(SemanticsActions.SetProgress) { it(-6f) }
            h.shot("moonpage_crescent_$name", if (arabic) "هلال متناقص" else "Waning Crescent")
        }

        // A finger on the Moon: dragged three days on (and held still before it lifts: no fling), then "Now" brings it back.
        h.theme = ThemeMode.DARK; h.arabic = false; h.fontScale = 1f
        fresh()
        val moonNode = rule.onAllNodesWithContentDescription("lit", substring = true, useUnmergedTree = true).onFirst()
        val perDay = MOON_DRAG_DP_PER_DAY * rule.activity.resources.displayMetrics.density
        moonNode.performTouchInput { down(center); repeat(10) { moveBy(Offset((3.3f * perDay + 24f) / 10f, 0f)) }; advanceEventTime(300); up() }
        rule.waitForIdle()
        h.shot("moonpage_dragged_en_dark", "Mon 14 Dec")
        // While a finger is on the scrubber: the offset over the thumb.
        scrubber(false).performTouchInput { down(center); repeat(6) { moveBy(Offset(-width / 40f, 0f)) } }
        rule.waitForIdle()
        h.shot("moonpage_dragging_en_dark")
        scrubber(false).performTouchInput { up() }
        rule.waitForIdle()
        // Off now, Find the Moon says it is about now, dimmed, with a way back.
        rule.onNodeWithText("Distance", useUnmergedTree = true).performScrollTo()
        h.shot("moonpage_find_offnow_en_dark", "THE MOON RIGHT NOW")
        rule.onNodeWithText("Now", useUnmergedTree = true).performScrollTo().performClick()
        rule.waitForIdle()
        h.shot("moonpage_back_en_dark", "Today")
        assertTrue("back to now: the Now button is gone", rule.onAllNodesWithContentDescription("Back to now", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // The Coming list: the next of each principal phase, in date order.
        toEnd()
        val rows = listOf("New Moon", "First Quarter", "Full Moon", "Last Quarter").map { n ->
            rule.onAllNodesWithText(n, useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.top } }
        // (11 Dec 2026: first quarter 18 Dec, full 24 Dec, last quarter 1 Jan, new 8 Jan.)
        assertTrue("Coming in date order: $rows", rows[1] < rows[2] && rows[2] < rows[3] && rows[3] < rows[0])
        h.shot("moonpage_coming_en_dark")
        rule.onAllNodes(hasScrollAction(), useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -20000f) }
        // A drag on the scrubber, from today to its end: thirty days on (Sun 10 Jan; the window is a lunation and a day
        // either side since the review of 11 Dec 2026), as far as it goes.
        scrubber(false).performTouchInput { down(center); repeat(10) { moveBy(Offset(width / 20f, 0f)) }; up() }
        rule.waitForIdle()
        h.shot("moonpage_scrubbed_end_en_dark", "Sun 10 Jan")
        // And in Arabic, light, a finger still on it (later is to the left).
        h.theme = ThemeMode.LIGHT; h.arabic = true
        fresh()
        scrubber(true).performTouchInput { down(center); repeat(6) { moveBy(Offset(-width / 40f, 0f)) } }
        rule.waitForIdle()
        h.shot("moonpage_dragging_ar_light")
        scrubber(true).performTouchInput { up() }
        rule.waitForIdle()

        // ---- 0.29: Find the Moon. The Moon 14° up in the south-west (azimuth 232°). ----
        fun findShot(name: String, dark: Boolean, arabic: Boolean, scale: Float, c: TestCompass?, wait: String?) {
            h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            h.arabic = arabic; h.fontScale = scale; compass = c
            fresh()
            rule.onNodeWithText(if (arabic) "المسافة" else "Distance", useUnmergedTree = true).performScrollTo()
            h.shot("moonpage_find_$name", wait)
        }
        findShot("away_en_dark", true, false, 1f, TestCompass(100.0), "Turn right")
        findShot("ahead_en_dark", true, false, 1f, TestCompass(231.0), "In front of you")
        findShot("away_en_light", false, false, 1f, TestCompass(300.0), "Turn left")
        findShot("ahead_ar_light", false, true, 1f, TestCompass(233.0), "أمامك")
        findShot("away_ar_dark", true, true, 1f, TestCompass(100.0), "استدر")
        findShot("away_en_dark_130", true, false, 1.3f, TestCompass(100.0), "Turn right")
        findShot("away_ar_dark_130", true, true, 1.3f, TestCompass(100.0), "استدر")
        findShot("nocompass_en_light", false, false, 1f, TestCompass(null, noSensor = true), "This phone has no compass")
        findShot("nocompass_ar_dark", true, true, 1f, TestCompass(null, noSensor = true), "لا توجد بوصلة")
        // The Moon down: 07:00 that morning, it rises at 08:49.
        h.clock = ZonedDateTime.of(2026, 12, 11, 7, 0, 0, 0, zone).toInstant()
        findShot("down_en_dark", true, false, 1f, TestCompass(100.0), "Rises at")
        findShot("down_en_light", false, false, 1f, TestCompass(100.0), "Rises at")
        findShot("down_ar_dark", true, true, 1f, TestCompass(100.0), "يطلع")
        findShot("down_ar_light_130", false, true, 1.3f, TestCompass(100.0), "يطلع")
        findShot("down_nocompass_en_dark", true, false, 1f, TestCompass(null, noSensor = true), "Rises at")
        h.clock = at
    }

    private data class Quad(val name: String, val dark: Boolean, val arabic: Boolean, val scale: Float)
}
