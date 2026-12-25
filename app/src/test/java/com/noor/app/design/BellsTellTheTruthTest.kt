package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.adhan.Readiness
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026, seen on an Android 14 phone emulator) With Minhad's notifications refused no alert can sound, and
 * the Adhan tab says so ("Will not sound"); the home screen's bells stayed gold, as if every Adhan would be heard. They
 * tell by the same rule now: an alert Android stops has the silent bell's look, TalkBack hears "Will not sound", and a
 * touch does not go round the sounds but leads to where it is put right, as the Adhan tab's own button does.
 * Rendered in English and Arabic, dark and light (build/design/bells_stopped_*). Software renders, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class BellsTellTheTruthTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun anAlertAndroidStopsIsNotShownAsOneThatWillSound() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val on = h.settings.alerts.copy(enabled = true)
        h.settings = h.settings.copy(alerts = on
            .with(Prayer.DHUHR, on.alert(Prayer.DHUHR).copy(mode = AlertMode.NOTIFICATION))
            .with(Prayer.ASR, on.alert(Prayer.ASR).copy(mode = AlertMode.SILENT))
            .with(Prayer.ISHA, on.alert(Prayer.ISHA).copy(enabled = false)))
        var ready by mutableStateOf(Readiness())
        var gap by mutableStateOf<com.noor.app.ui.adhan.WatchGap?>(null)
        var asked = 0
        var phoneInstead = 0
        var changed = 0
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null, readiness = ready, watchGap = gap)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {},
                onToggleAlert = { _, _ -> changed++ }, onAskNotifications = { asked++ }, onUsePhone = { phoneInstead++ })
        }
        h.start()
        h.shot("bells_ready_en", "Maghrib")
        // (In order: Fajr, Shuruq, Dhuhr, Asr, Maghrib, Isha; the other days' rows are off the screen.)
        fun bells(): List<SemanticsNode> {
            val width = rule.activity.window.decorView.width
            return rule.onAllNodes(hasTestTag("row_bell")).fetchSemanticsNodes().filter { n -> n.boundsInRoot.width > 0f && n.boundsInRoot.left >= 0f && n.boundsInRoot.right <= width }
        }
        fun said() = bells().map { it.config[SemanticsProperties.ContentDescription].first() }
        fun act(i: Int) = bells()[i].config[SemanticsActions.OnClick].label
        fun touch(i: Int) {
            val id = bells()[i].id
            val all = rule.onAllNodes(hasTestTag("row_bell"))
            all[all.fetchSemanticsNodes().indexOfFirst { it.id == id }].performClick()
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(700)
        }
        fun answer() = rule.onAllNodes(hasAnyAncestor(hasTestTag("bell_answer")), useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } }.joinToString()
        val shuruq = said()[1]
        assertEquals("ready: each says what it will do", listOf("Alert: Adhan", shuruq, "Alert: Notification", "Alert: Silent", "Alert: Adhan", "Alert: Off"), said())
        assertEquals("ready: a touch changes it", "Change", act(4))

        // Minhad's notifications refused: nothing of it is shown or heard, whatever the bell is set to.
        ready = Readiness(notificationsAllowed = false, canRequestNotifications = true)
        h.shot("bells_stopped_en", "Maghrib")
        assertEquals("refused", listOf("Alert: Will not sound", if (shuruq == "Alert: Off") shuruq else "Alert: Will not sound", "Alert: Will not sound", "Alert: Will not sound", "Alert: Will not sound", "Alert: Off"), said())
        assertEquals("a touch puts it right", "Turn on notifications", act(4))
        touch(4)
        assertEquals("asked for the notifications", 1, asked)
        assertEquals("what is chosen for the prayer is kept", 0, changed)
        assertEquals("the row says why", "Will not sound", answer())
        h.frame("bells_stopped_touched_en")
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        // One switched off by hand is off, not stopped: its touch turns it on, as ever.
        touch(5); assertEquals(1, asked); assertEquals(1, changed); changed = 0
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        h.arabic = true; h.shot("bells_stopped_ar", "المغرب"); h.arabic = false
        h.theme = com.noor.app.data.ThemeMode.LIGHT; h.shot("bells_stopped_light_en", "Maghrib"); h.theme = com.noor.app.data.ThemeMode.DARK

        // Refused for good (Android 12 and before, or off in its settings): Android's page for Minhad's notifications.
        ready = Readiness(notificationsAllowed = false); rule.waitForIdle()
        shadowOf(rule.activity).clearNextStartedActivities()
        touch(4)
        assertEquals("the notifications' page", android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, opened())
        assertEquals(1, asked); assertEquals(0, changed)
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()

        // Only the Adhan's own category off: what plays a sound is stopped, a plain notification still comes.
        ready = Readiness(adhanChannelBlocked = true); rule.waitForIdle()
        assertEquals("the category off", listOf("Alert: Will not sound", "Alert: Notification", "Alert: Silent", "Alert: Will not sound", "Alert: Off"), said().filterIndexed { i, _ -> i != 1 })
        touch(0)
        assertEquals("the category's page", android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, opened())
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()

        // The alerts are the watch's alone: this phone's notifications have no say.
        ready = Readiness(notificationsAllowed = false)
        h.settings = h.settings.copy(alerts = h.settings.alerts.copy(device = AlertDevice.WATCH)); rule.waitForIdle()
        assertEquals("the watch alerts", "Alert: Adhan", said()[4])

        // The watch's alone, and no watch will ring (none has Minhad, or it has no alerts set and is out of reach): the
        // Adhan tab says so and offers this phone; so do the bells. Until then they stayed gold.
        for (g in com.noor.app.ui.adhan.WatchGap.entries) {
            gap = g; rule.waitForIdle()
            assertEquals("$g", listOf("Alert: Will not sound", "Alert: Will not sound", "Alert: Will not sound", "Alert: Will not sound", "Alert: Off"), said().filterIndexed { i, _ -> i != 1 })
            assertEquals("$g: a touch puts it right", "Alert on this phone", act(4))
        }
        touch(4)
        assertEquals("this phone alerts instead", 1, phoneInstead)
        assertEquals("nothing else is asked or changed", 1 to 0, asked to changed)
        assertEquals("Minhad's notifications are refused too: the row does not promise a sound", "Will not sound", answer())
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        ready = Readiness(); rule.waitForIdle()
        touch(4)
        assertEquals("the row says what will be heard now", "Adhan", answer())
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        // Both devices, or this phone alone: the watch has no say in this phone's own bells.
        ready = Readiness()
        for (d in listOf(AlertDevice.PHONE, AlertDevice.BOTH)) {
            h.settings = h.settings.copy(alerts = h.settings.alerts.copy(device = d)); rule.waitForIdle()
            assertEquals("$d", "Alert: Adhan", said()[4])
        }
        gap = null
        h.settings = h.settings.copy(alerts = h.settings.alerts.copy(device = AlertDevice.PHONE))

        // Allowed again: as chosen.
        ready = Readiness(); rule.waitForIdle()
        assertEquals("allowed again", "Alert: Adhan", said()[4])
        touch(4)
        assertEquals("and a touch goes round the sounds again", 1, changed)
    }

    private fun opened(): String? {
        rule.waitForIdle()
        return (shadowOf(rule.activity).nextStartedActivity ?: shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)?.action
    }
}
