package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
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
import org.junit.Assert.assertTrue
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsPaused
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.27) The home screen's bells, each saying what its prayer will do (a ringing bell: its sound; a bell: a
 * notification; struck through in grey: silent (0.31; gold until 0.30); hollow and fainter: switched off), and one bell touched three times going round
 * Sound → Notification → Silent → Sound. The home screen's own [TodayContent], given a settings holder in place of
 * the app's (the touch's saving is the app's: `TodayScreen`'s `rememberBellCycle`). (0.27 review) Each kind its own
 * shape (0.30, the owner: silent the solid struck-through bell again, as before the review's bell with a "z"; off the
 * hollow struck-through bell, in faint grey: Isha here), and the line said after each touch, in the words the app
 * shows (`rememberBellLine`), drawn here as a stand-in for Android's toast at the screen's foot (the toast itself is
 * a window of the system's, which a render does not hold). Software renders (build/design/bell027_*), not photos of a
 * phone.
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
            .with(Prayer.ASR, on.alert(Prayer.ASR).copy(mode = AlertMode.SILENT))
            .with(Prayer.ISHA, on.alert(Prayer.ISHA).copy(enabled = false)))
        assertEquals(listOf(Bell.SOUND, Bell.NOTIFICATION, Bell.SILENT, Bell.SOUND, Bell.OFF),
            listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).map { h.settings.alerts.bell(it) })
        h.tabRoute = com.noor.app.Routes.PRAYERS
        var line by androidx.compose.runtime.mutableStateOf<String?>(null)
        h.screen = { pad ->
            val lineOf = com.noor.app.ui.adhan.rememberBellLine()
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {},
                    onToggleAlert = { p, _ ->
                        val after = h.settings.alerts.bellNext(p)
                        h.settings = h.settings.copy(alerts = after)
                        line = lineOf(p, after)
                    })
                // (Android's toast, as Android 12+ draws it: a small rounded card at the foot, over the tab bar.)
                line?.let { t ->
                    androidx.compose.material3.Text(t, color = androidx.compose.ui.graphics.Color(0xFF1B1B1F),
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 132.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color(0xFFF1F1F4))
                            .padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
        h.start()
        h.shot("bell027_kinds_en", "Maghrib")
        h.arabic = true; h.shot("bell027_kinds_ar", "المغرب"); h.arabic = false
        h.theme = com.noor.app.data.ThemeMode.LIGHT; h.shot("bell027_kinds_light_en", "Maghrib"); h.theme = com.noor.app.data.ThemeMode.DARK
        // Maghrib's bell, touched three times: Notification, Silent, and its Adhan again.
        val seen = mutableListOf<Bell>()
        val said = mutableListOf<String?>()
        repeat(3) { i ->
            // (Every row's bell is named for what it does now, "Alert: …"; the other days' rows are not placed on the
            // screen: Maghrib's is the fifth of those that are.)
            val bells = rule.onAllNodes(hasContentDescription("Alert:", substring = true))
            val width = rule.activity.window.decorView.width
            val onScreen = bells.fetchSemanticsNodes().withIndex().filter { (_, n) -> n.boundsInRoot.width > 0f && n.boundsInRoot.left >= 0f && n.boundsInRoot.right <= width }.map { it.index }
            bells[onScreen[4]].performClick()
            rule.waitForIdle()
            seen += h.settings.alerts.bell(Prayer.MAGHRIB)
            said += line
            h.shot("bell027_maghrib_${i + 1}_en", "Maghrib")
        }
        assertEquals(listOf(Bell.NOTIFICATION, Bell.SILENT, Bell.SOUND), seen)
        assertEquals("the line after each touch", listOf("Maghrib: Notification", "Maghrib: Silent", "Maghrib: Adhan"), said)
        // Four kinds, four shapes (colour is not the only difference). (0.30) Silent is the struck-through bell of 0.27
        // (the owner's choice), Off its outline; no bell with a "z".
        assertEquals(4, Bell.entries.map { com.noor.app.ui.adhan.bellSign(it) }.toSet().size)
        assertEquals(androidx.compose.material.icons.Icons.Rounded.NotificationsOff, com.noor.app.ui.adhan.bellSign(Bell.SILENT))
        assertEquals(androidx.compose.material.icons.Icons.Outlined.NotificationsOff, com.noor.app.ui.adhan.bellSign(Bell.OFF))
        assertEquals(androidx.compose.material.icons.Icons.Rounded.NotificationsNone, com.noor.app.ui.adhan.bellSign(Bell.NOTIFICATION))
        assertEquals(androidx.compose.material.icons.Icons.Rounded.NotificationsActive, com.noor.app.ui.adhan.bellSign(Bell.SOUND))
        assertTrue(Bell.entries.none { com.noor.app.ui.adhan.bellSign(it) == androidx.compose.material.icons.Icons.Rounded.NotificationsPaused })
        // (0.31, the owner) Silent is grey as in 0.26, not gold; Off fainter still; Sound and Notification gold.
        val tone = com.noor.app.ui.adhan.BellTone.entries
        assertEquals(com.noor.app.ui.adhan.BellTone.GREY, com.noor.app.ui.adhan.bellTone(Bell.SILENT))
        assertEquals(com.noor.app.ui.adhan.BellTone.FAINT, com.noor.app.ui.adhan.bellTone(Bell.OFF))
        assertEquals(com.noor.app.ui.adhan.BellTone.GOLD, com.noor.app.ui.adhan.bellTone(Bell.SOUND))
        assertEquals(com.noor.app.ui.adhan.BellTone.GOLD, com.noor.app.ui.adhan.bellTone(Bell.NOTIFICATION))
        assertTrue("Off fainter than Silent", tone.first { it.name == "FAINT" }.alpha < tone.first { it.name == "GREY" }.alpha)
        assertEquals("its sound comes back as it was", on.alert(Prayer.MAGHRIB), h.settings.alerts.alert(Prayer.MAGHRIB))
    }
}
