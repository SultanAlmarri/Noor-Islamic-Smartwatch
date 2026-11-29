package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.DayCache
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

/**
 * (0.32) The sign of the times of du'a stands in the home screen's own column, not against the edge (the owner, 29
 * November 2026: "The place is good, but the alignment ... it's too close to the side"). Its disc (36 dp in a 48 dp box,
 * as the day's arrows below) stands over the next-day arrow, 22 dp from the screen's edge, and level with the place's
 * capsule; in English (top right) and Arabic (top left). On the owner's size of phone (360 dp). Software renders
 * (build/design/dua_align_*), not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class HomeDuaAlignDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun bounds(tag: String): Rect = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot

    @Test fun theSignStandsInTheColumnOfTheDaysArrows() {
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
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, onOpenDua = {})
        }
        h.start()
        val density = rule.activity.resources.displayMetrics.density
        val width = rule.activity.window.decorView.width.toFloat()
        for (arabic in listOf(false, true)) {
            h.arabic = arabic
            rule.mainClock.advanceTimeBy(1500)
            rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("dua_sign") or hasTestTag("dua_sign_quiet"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val sign = rule.onAllNodes(hasTestTag("dua_sign") or hasTestTag("dua_sign_quiet"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
            val next = bounds("day_next")
            val pill = bounds("place_pill")
            val lang = if (arabic) "ar" else "en"
            println("$lang: sign $sign, next-day arrow $next, place $pill (density $density, width $width)")
            assertEquals("$lang: the sign over the next-day arrow", next.center.x, sign.center.x, 1f)
            assertEquals("$lang: the sign level with the place", pill.center.y, sign.center.y, 1.5f)
            // Its disc (36 dp) 22 dp from the edge on its side.
            val edge = if (arabic) sign.center.x - 18 * density else width - (sign.center.x + 18 * density)
            assertEquals("$lang: the disc's edge from the screen's", 22 * density, edge, 1.5f)
            h.shot("dua_align_$lang")
        }
        h.arabic = false
    }
}
