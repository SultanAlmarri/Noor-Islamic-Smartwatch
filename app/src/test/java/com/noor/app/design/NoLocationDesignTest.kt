package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.32) With no place yet (location refused in the welcome), the home screen's "Set location" button stands wholly above
 * the floating tab bar (found by the phone's bug hunt: it lay under the bar). English and Arabic, normal and large text,
 * on the owner's size of phone. Software renders (build/design/no_location_*), not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class NoLocationDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theButtonStandsAboveTheTabBar() {
        val h = RenderHarness(rule)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val u = TodayUi(h.settings.copy(theme = h.theme), null, null, null, h.clock, null, null, refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { null }, {}, {}, {})
        }
        h.start()
        val density = rule.activity.resources.displayMetrics.density
        for (arabic in listOf(false, true)) for (scale in listOf(1f, 1.3f)) {
            h.arabic = arabic; h.fontScale = scale
            rule.mainClock.advanceTimeBy(1000)
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("set_location"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val b = rule.onAllNodes(hasTestTag("set_location"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
            // (The harness draws the tab bar in the page's bottom padding: 112 dp.)
            val bar = rule.activity.window.decorView.height - 112 * density
            val name = "no_location_${if (arabic) "ar" else "en"}_${(scale * 100).toInt()}"
            h.shot(name)
            assertTrue("$name: the button's foot at ${b.bottom.toInt()} px, the tab bar from ${bar.toInt()} px", b.bottom <= bar)
        }
        h.arabic = false; h.fontScale = 1f
    }
}
