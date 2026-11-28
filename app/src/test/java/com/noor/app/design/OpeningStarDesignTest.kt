package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.opening.Opening
import com.noor.app.ui.opening.OpeningMode
import com.noor.app.ui.opening.OpeningState
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The opening's star (0.27), frame by frame: the launch screen's spark, the star born out of it (one square parting
 * into the khatam's two, its points sharpening, its glint), the mark whole with the dawn risen under it, its light
 * leaving for the Sun and the dusk opening onto the home screen. Then the brief opening (a start while Minhad was
 * running, and the welcome's) and the fade of "Remove animations". Frames to build/design/opening027_*.png.
 * Software renders of single frames (no GPU here), not a measure of smoothness on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class OpeningStarDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theStarIsBorn() {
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
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.ambient = true
        val opening = OpeningState()
        h.opening = opening
        rule.mainClock.autoAdvance = false
        h.start()

        fun film(mode: OpeningMode, name: String, times: List<Int>) {
            rule.runOnUiThread { opening.begin(mode, veil = true, now = true) }
            rule.mainClock.advanceTimeByFrame()
            for (ms in times) {
                // (Frame by frame to the opening's own clock: the frame h.frame draws is one frame, 16 ms, later.)
                while (opening.elapsedMs + 16f < ms) rule.mainClock.advanceTimeByFrame()
                h.frame("opening027_${name}_%04dms".format(ms))
            }
            rule.mainClock.advanceTimeBy(2500)
            assertFalse("$name is over", opening.active)
        }
        film(OpeningMode.FULL, "full", listOf(0, 60, 120, 180, 240, 300, 360, 420, 480, 560, 640, 760, 880, 1040, 1240, 1440))
        film(OpeningMode.BRIEF, "brief", listOf(0, 60, 120, 180, 240, 320, 400, 480))
        film(OpeningMode.FADE, "fade", listOf(0, 120, 240))
        assertTrue(Opening.VEIL_END < Opening.FULL_MS)
    }
}
