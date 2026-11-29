package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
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
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * (0.32) The Sun moves on with the clock, second by second, not in a step at each new minute (the owner, 29 November
 * 2026: "When the sun is rising and setting, for some reason it keeps jittering a little bit and then goes back to
 * normal"). The home screen's state changes once a minute; the moment the sky shows follows the clock the countdown
 * reads (TodayScreen, `nowShown`). Over the minutes round Maghrib in Dubai, the moment shown moves on every second, by a
 * second, never back, and across the turn of a minute by a second too; with animations off it keeps to the minute.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SunSecondsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSunFollowsTheClockSecondBySecond() {
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val s = RenderHarness.DUBAI
        val place = PrayerProvider.place(s)!!
        val profile = PrayerProvider.profile(s, place)
        val cache = DayCache(tables)
        val dubai = ZoneId.of("Asia/Dubai")
        val start = ZonedDateTime.of(2026, 11, 29, 17, 28, 50, 0, dubai).toInstant()
        var clockNow by mutableStateOf(start)
        fun ui(at: Instant): TodayUi {
            val minute = at.truncatedTo(ChronoUnit.MINUTES)
            val state = Schedule.state(minute, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), minute, state, minute.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        // (As the app gives it: the state to the minute, the clock to the second.)
        var u by mutableStateOf(ui(start))
        val h = RenderHarness(rule)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, clock = { clockNow }) }
        h.ambient = true
        rule.mainClock.autoAdvance = false
        h.start()
        rule.mainClock.advanceTimeBy(1_000)
        val path = SunPaths.of(start.atZone(dubai).toLocalDate(), place.point, dubai)
        val second = path.fraction(start.plusSeconds(1)) - path.fraction(start)
        var last = Double.NaN
        for (i in 0..30) {
            val now = start.plusSeconds(i.toLong())
            rule.runOnUiThread { clockNow = now; if (now.truncatedTo(ChronoUnit.MINUTES) != u.now) u = ui(now) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(100)
            val shown = OpeningSky.shownForTests
            // (The moment shown is a Float: a second of the day is 1.2e-5, its last place 6e-8.)
            assertEquals("at +$i s the sky shows the clock's second", path.fraction(now), shown, 2e-7)
            if (!last.isNaN()) assertTrue("at +$i s it moved on by a second (${(shown - last) / second} s)", kotlin.math.abs(shown - last - second) < 0.05 * second + 2e-7)
            last = shown
        }
        // Without animations the sky keeps to the minute, as before.
        h.ambient = false
        rule.mainClock.advanceTimeBy(1_000)
        rule.runOnUiThread { clockNow = start.plusSeconds(95); u = ui(start.plusSeconds(95)) }
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals("without animations, the minute", path.fraction(start.plusSeconds(95).truncatedTo(ChronoUnit.MINUTES)), OpeningSky.shownForTests, 2e-7)
    }
}
