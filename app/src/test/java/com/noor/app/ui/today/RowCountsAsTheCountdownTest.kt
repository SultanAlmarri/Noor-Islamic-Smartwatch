package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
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
 * (26 December 2026) The home screen tells the time left to the next prayer twice, in the countdown and in the prayer's own
 * row, and both say the same hours and minutes: under 2:19:43 the row said "in 2 h 20 min". The row leaves the seconds
 * out, as the countdown's own minutes do; in the last minute it says one minute, never none.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RowCountsAsTheCountdownTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun theRowSaysTheCountdownsHoursAndMinutes() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        fun at(hour: Int, minute: Int, second: Int) = ZonedDateTime.of(2026, 12, 25, hour, minute, second, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.settings = RenderHarness.DUBAI; h.clock = at(12, 58, 17); h.tabRoute = com.noor.app.Routes.PRAYERS; h.ambient = false
        h.screen = { pad ->
            val s = h.settings; val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            TodayContent(TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null),
                pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.start()
        fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        val wrong = ArrayList<String>(); val seen = LinkedHashSet<String>()
        // (Asr is at 15:18, Maghrib at 17:40, Isha at 18:59; the first half hour after a prayer the countdown tells the time since it.)
        for (now in listOf(at(12, 58, 17), at(12, 58, 0), at(12, 57, 59), at(14, 18, 0), at(14, 18, 1), at(14, 17, 59), at(15, 15, 30), at(15, 16, 59), at(15, 17, 1), at(15, 17, 59), at(16, 1, 1), at(18, 10, 40))) {
            h.clock = now; settle()
            val count = rule.onAllNodes(hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().single().config[SemanticsProperties.ContentDescription].single()
            val rows = rule.onAllNodes(SemanticsMatcher("a text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
                .flatMap { it.config[SemanticsProperties.Text].map { t -> t.text.replace('\u00a0', ' ') } }.filter { Regex("in (\\d+ h)?( ?\\d+ min)?").matches(it) }
            val parts = count.drop(1).split(':').map { it.toInt() }
            val (hours, minutes) = if (parts.size == 3) parts[0] to parts[1] else 0 to parts[0]
            val right = when { hours == 0 -> "in ${maxOf(minutes, 1)} min"; minutes == 0 -> "in $hours h"; else -> "in $hours h $minutes min" }
            seen += "$count $rows"
            if (rows != listOf(right)) wrong += "under $count the row says $rows, not $right"
        }
        println("ROW $seen")
        assertEquals("the countdown stood still", 12, seen.size)
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
