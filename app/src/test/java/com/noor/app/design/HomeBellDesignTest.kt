package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.Bell
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.27) The home screen's bells, each saying what its prayer will do (a ringing bell: its sound; a bell: a
 * notification; struck through in gold: silent; grey: switched off), and one bell touched three times going round
 * Sound → Notification → Silent → Sound. The home screen's own [TodayContent], given a settings holder in place of
 * the app's (the touch's saving and its line on the screen are the app's: `TodayScreen`'s `rememberBellCycle`).
 * Software renders (build/design/bell027_*), not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class HomeBellDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun bells() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val on = h.settings.alerts.copy(enabled = true)
        h.settings = h.settings.copy(alerts = on
            .with(Prayer.DHUHR, on.alert(Prayer.DHUHR).copy(mode = AlertMode.NOTIFICATION))
            .with(Prayer.ASR, on.alert(Prayer.ASR).copy(mode = AlertMode.SILENT)))
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {},
                onToggleAlert = { p, _ -> h.settings = h.settings.copy(alerts = h.settings.alerts.bellNext(p)) })
        }
        h.start()
        h.shot("bell027_kinds_en", "Maghrib")
        h.arabic = true; h.shot("bell027_kinds_ar", "المغرب"); h.arabic = false
        h.theme = com.noor.app.data.ThemeMode.LIGHT; h.shot("bell027_kinds_light_en", "Maghrib"); h.theme = com.noor.app.data.ThemeMode.DARK
        // Maghrib's bell, touched three times: Notification, Silent, and its Adhan again.
        val seen = mutableListOf<Bell>()
        repeat(3) { i ->
            // (Every row's bell is named for what it does now, "Alert: …"; the other days' rows are not placed on the
            // screen: Maghrib's is the fifth of those that are.)
            val bells = rule.onAllNodes(hasContentDescription("Alert:", substring = true))
            val width = rule.activity.window.decorView.width
            val onScreen = bells.fetchSemanticsNodes().withIndex().filter { (_, n) -> n.boundsInRoot.width > 0f && n.boundsInRoot.left >= 0f && n.boundsInRoot.right <= width }.map { it.index }
            bells[onScreen[4]].performClick()
            rule.waitForIdle()
            seen += h.settings.alerts.bell(Prayer.MAGHRIB)
            h.shot("bell027_maghrib_${i + 1}_en", "Maghrib")
        }
        assertEquals(listOf(Bell.NOTIFICATION, Bell.SILENT, Bell.SOUND), seen)
        assertEquals("its sound comes back as it was", on.alert(Prayer.MAGHRIB), h.settings.alerts.alert(Prayer.MAGHRIB))
    }
}
