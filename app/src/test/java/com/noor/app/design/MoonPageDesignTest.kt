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
        // The evening of 11 December 2026 in Dubai: a young crescent low in the south-west after sunset.
        val at = ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.clock = at
        h.screen = { pad ->
            if (page) MoonScreen(pad, onBack = {}, at = h.clock)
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
        for ((name, dark, arabic, scale) in listOf(
            Quad("en_dark", true, false, 1f), Quad("en_light", false, false, 1f), Quad("ar_dark", true, true, 1f),
            Quad("ar_light", false, true, 1f), Quad("en_dark_130", true, false, 1.3f), Quad("ar_dark_130", true, true, 1.3f),
        )) {
            h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            h.arabic = arabic; h.fontScale = scale
            h.shot("moonpage_$name", if (arabic) "القمر" else "Moon")
            // (0.27 review) And the rest of the page, below "Coming": scrolled to its last row.
            rule.onNodeWithText(if (arabic) "الشهر الهجري" else "Hijri month", useUnmergedTree = true).performScrollTo()
            h.shot("moonpage_${name}_end")
            // (Back to the top for the next: the page composed afresh.)
            page = false; rule.waitForIdle(); page = true; rule.waitForIdle()
        }
    }

    private data class Quad(val name: String, val dark: Boolean, val arabic: Boolean, val scale: Float)
}
