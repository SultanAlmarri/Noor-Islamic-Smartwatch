package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.30) The home screen's large numbers stand still (the owner, 29 November 2026: "when I interact with it, like
 * scrolling through the day, for some reason the timer shifts to the left"):
 * - the time the Sun is dragged to (the readout's clock time) keeps its left and right edges wherever the Sun is taken,
 *   through 9:59 → 10:00, noon (AM → PM) and 12:59 → 1:00, in English and Arabic, Western and Arabic-Indic digits;
 * - the countdown keeps its edges from one second to the next (the Arabic-Indic digits are not tabular in Plex).
 * Measured on the laid-out text with the real font (Robolectric's native graphics); a few frames are saved for review
 * (build/design/steady_*). Software renders, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HomeSteadyDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var scrub by mutableStateOf<Double?>(null)

    private fun harness(): RenderHarness {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, previewScrub = scrub)
        }
        return h
    }

    private fun edges(tag: String): Pair<Float, Float> {
        rule.mainClock.advanceTimeBy(700)
        rule.waitForIdle()
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return b.left to b.right
    }

    private fun assertSteady(what: String, seen: List<Pair<String, Pair<Float, Float>>>) {
        val lefts = seen.map { it.second.first }; val rights = seen.map { it.second.second }
        val report = seen.joinToString { (k, e) -> "$k: ${"%.1f".format(e.first)}..${"%.1f".format(e.second)}" }
        println("$what: $report")
        assertTrue("$what moves sideways: $report", lefts.max() - lefts.min() <= 1f && rights.max() - rights.min() <= 1f)
    }

    @Test fun theNumbersStandStill() {
        val h = harness()
        h.start()
        rule.waitUntil(20_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // Dragging the Sun through the day: 6:30 to 18:30, across 9:59 → 10:00, 11:59 → 12:00 and 12:59 → 13:00.
        val minutes = listOf(6 * 60 + 30, 9 * 60 + 14, 9 * 60 + 59, 10 * 60, 11 * 60 + 41, 11 * 60 + 59, 12 * 60, 12 * 60 + 59, 13 * 60, 15 * 60 + 11, 17 * 60 + 47, 18 * 60 + 30)
        for ((name, s) in listOf(
            "en" to RenderHarness.DUBAI,
            "en_arabic_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC),
            "en_24h" to RenderHarness.DUBAI.copy(timeFormat = TimeFormat.H24),
            "ar" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC),
        )) {
            h.arabic = name == "ar"
            h.settings = s
            val seen = minutes.map { m ->
                scrub = m / 1440.0
                "%02d:%02d".format(m / 60, m % 60) to edges("scrub_time")
            }
            assertSteady("The dragged-to time ($name)", seen)
            scrub = 9 * 60.0 / 1440 + 59.0 / 1440; h.shot("steady_scrub_0959_$name")
            scrub = 10 * 60.0 / 1440; h.shot("steady_scrub_1000_$name")
            scrub = null
            rule.mainClock.advanceTimeBy(1000)
        }
        // The countdown, second by second (each digit's own width differs in Arabic-Indic).
        for ((name, s) in listOf("en" to RenderHarness.DUBAI, "en_arabic_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC), "ar" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC))) {
            h.arabic = name == "ar"
            h.settings = s
            val seen = (0 until 12).map { i ->
                h.clock = RenderHarness.DEFAULT_NOW.plusSeconds(i * 7L)
                "+${i * 7}s" to edges("countdown")
            }
            assertSteady("The countdown ($name)", seen)
            h.shot("steady_countdown_$name")
        }
        h.arabic = false
        h.clock = RenderHarness.DEFAULT_NOW
    }
}
