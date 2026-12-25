package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.app.NoorApplication
import com.noor.app.R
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
 * (25 December 2026) At 00:00, with the home screen open, every picture belongs to one day. The new day's path came a frame
 * before the moment shown and the day's list: for that frame the sky stood at the end of the new day (the Moon hopped to
 * the next night's place and back), and the line under the countdown read "Today, now" as if another day were listed (seen
 * on an Android 14 emulator).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MidnightTurnsWholeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyPictureBelongsToOneDay() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val s = RenderHarness.DUBAI
        val place = PrayerProvider.place(s)!!
        val profile = PrayerProvider.profile(s, place)
        val cache = DayCache(app.container.timetables)
        val dubai = ZoneId.of("Asia/Dubai")
        val midnight = ZonedDateTime.of(2026, 12, 26, 0, 0, 0, 0, dubai).toInstant()
        var clockNow by mutableStateOf(midnight.minusSeconds(3))
        fun ui(at: Instant): TodayUi {
            val minute = at.truncatedTo(ChronoUnit.MINUTES)
            val state = Schedule.state(minute, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), minute, state, minute.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(clockNow))
        val h = RenderHarness(rule)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, clock = { clockNow }) }
        h.ambient = true
        rule.mainClock.autoAdvance = false
        h.start()
        rule.mainClock.advanceTimeBy(1_000)
        val otherDay = app.getString(R.string.cd_today_now)
        val wrong = ArrayList<String>()
        for (second in -2..2) {
            val now = midnight.plusSeconds(second.toLong())
            rule.runOnUiThread { clockNow = now; if (now.truncatedTo(ChronoUnit.MINUTES) != u.now) u = ui(now) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            for (frame in 1..8) {
                rule.mainClock.advanceTimeByFrame()
                val shown = OpeningSky.shownForTests
                val right = if (second < 0) shown > 0.999 else shown < 0.001
                if (!right) wrong += "second $second, frame $frame: the sky shows $shown of the day"
                if (rule.onAllNodesWithText(otherDay).fetchSemanticsNodes().isNotEmpty()) wrong += "second $second, frame $frame: \"$otherDay\""
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        val path = SunPaths.of(midnight.atZone(dubai).toLocalDate(), place.point, dubai)
        assertEquals("and goes on with the new day's clock", path.fraction(midnight.plusSeconds(2)), OpeningSky.shownForTests, 2e-7)
    }
}
