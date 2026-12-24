package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * (25 December 2026) Looking at another day's times leaves the sky where it is, on a phone with a short sky too (360 x
 * 780 dp, the commonest size there is). There the line under the countdown ("today, now") is there only while another
 * day is listed; it was measured with the header's words, and the Sun's arch, which stands under them, moved with it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class OtherDaySkyStillTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theArchStaysWhereItIs() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        var date by mutableStateOf<LocalDate?>(null)
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            key(date) { TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, initialDate = date) }
        }
        h.start()
        rule.waitUntil(20_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        h.shot("other_day_today")
        val today = MoonLook.viewForTests.toList()
        date = LocalDate.of(2026, 11, 6)
        h.shot("other_day_friday", waitFor = null)
        val other = MoonLook.viewForTests.toList()
        println("today $today, another day $other")
        assertEquals("the horizon", today[2], other[2], 0.5f)
        assertEquals("the top of the Sun's arch", today[3], other[3], 0.5f)
    }
}
