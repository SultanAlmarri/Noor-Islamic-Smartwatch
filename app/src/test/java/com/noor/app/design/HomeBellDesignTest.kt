package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.getOrNull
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
 * hollow struck-through bell, in faint grey: Isha here).
 *
 * (0.35, the owner: the toast at the screen's foot covered the times) The touched row answers itself: its status line
 * gives way for two seconds to the new kind's sign and word (`rememberBellWord`), then comes back. Checked here: the
 * word is the new kind's, nothing moves (every bell stays where it was: no row grows), the answer leaves by itself,
 * a row without a line (Dhuhr, passed) answers too, its name lifted to make room, and the bells are polite live regions for TalkBack. Rendered in
 * English and Arabic, dark and light, mid-answer (build/design/bell035_*). Software renders, not photos of a phone.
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

        // (Every row's bell, in English and Arabic; the other days' rows are not placed on the screen. In order:
        // Fajr, Shuruq, Dhuhr, Asr, Maghrib, Isha. Each is named for what it does now, "Alert: …".)
        fun bellsOnScreen(): List<androidx.compose.ui.semantics.SemanticsNode> {
            val width = rule.activity.window.decorView.width
            return rule.onAllNodes(androidx.compose.ui.test.hasTestTag("row_bell")).fetchSemanticsNodes()
                .filter { n -> n.boundsInRoot.width > 0f && n.boundsInRoot.left >= 0f && n.boundsInRoot.right <= width }
        }
        fun touch(index: Int) {
            val target = bellsOnScreen()[index]
            rule.onAllNodes(androidx.compose.ui.test.hasTestTag("row_bell")).fetchSemanticsNodes().indexOfFirst { it.id == target.id }
                .let { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("row_bell"))[it].performClick() }
            rule.waitForIdle()
            // Well inside the answer's two seconds: the movement has settled.
            rule.mainClock.advanceTimeBy(700)
        }
        fun answers(): List<String> = rule.onAllNodes(androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("bell_answer")), useUnmergedTree = true)
            .fetchSemanticsNodes().mapNotNull { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString { it.text } }
        val tops = bellsOnScreen().map { it.boundsInRoot.top }
        assertEquals("six bells on the screen", 6, tops.size)
        assertTrue("the bells are polite live regions (TalkBack says their new name)", bellsOnScreen().all {
            it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.LiveRegion) == androidx.compose.ui.semantics.LiveRegionMode.Polite })

        // Maghrib's bell, touched three times: Notification, Silent, and its Adhan again; each said in its row.
        val seen = mutableListOf<Bell>()
        val said = mutableListOf<String>()
        repeat(3) { i ->
            touch(4)
            seen += h.settings.alerts.bell(Prayer.MAGHRIB)
            said += answers().joinToString()
            assertEquals("no row grew: every bell where it was", tops, bellsOnScreen().map { it.boundsInRoot.top })
            h.frame("bell035_maghrib_${i + 1}_en")
        }
        assertEquals(listOf(Bell.NOTIFICATION, Bell.SILENT, Bell.SOUND), seen)
        assertEquals("the word after each touch, in Maghrib's row", listOf("Notification", "Silent", "Adhan"), said)
        assertEquals("the bell's name for TalkBack", "Alert: Adhan", bellsOnScreen()[4].config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first())
        // The answer goes by itself, and the line it stood in for comes back.
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        assertTrue("the answer has gone", answers().isEmpty())
        h.frame("bell035_after_en")

        // A row without a line (Dhuhr, passed): its name moves up to make room; the row keeps its height. In Arabic.
        h.arabic = true; h.shot("bell035_before_ar", "المغرب")
        val topsAr = bellsOnScreen().map { it.boundsInRoot.top }
        touch(2)
        assertEquals(Bell.SILENT, h.settings.alerts.bell(Prayer.DHUHR))
        assertEquals("one answer, in Dhuhr's row", 1, answers().size)
        assertEquals("no row grew (Arabic)", topsAr, bellsOnScreen().map { it.boundsInRoot.top })
        h.frame("bell035_dhuhr_ar")
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()

        // Light, both languages: Asr (Silent → its sound, gold) in Arabic; Fajr (Adhan → Notification) in English.
        h.theme = com.noor.app.data.ThemeMode.LIGHT; h.shot("bell035_before_light_ar", "المغرب")
        touch(3)
        assertEquals(Bell.SOUND, h.settings.alerts.bell(Prayer.ASR))
        h.frame("bell035_asr_light_ar")
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        h.arabic = false; h.shot("bell035_before_light_en", "Maghrib")
        touch(0)
        assertEquals(Bell.NOTIFICATION, h.settings.alerts.bell(Prayer.FAJR))
        assertEquals("Fajr's word", listOf("Notification"), answers())
        h.frame("bell035_fajr_light_en")
        // A quick second touch: the word changes in place (Silent), and its two seconds start again.
        rule.mainClock.advanceTimeBy(500)
        touch(0)
        assertEquals("one answer, changed in place", listOf("Silent"), answers())
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertEquals("still there: its time started again", listOf("Silent"), answers())
        h.frame("bell035_fajr_again_light_en")
        rule.mainClock.advanceTimeBy(2_500); rule.waitForIdle()
        assertTrue(answers().isEmpty())
        h.theme = com.noor.app.data.ThemeMode.DARK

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
        assertEquals("Fajr's sound kept through Notification and Silent", on.alert(Prayer.FAJR).soundId, h.settings.alerts.alert(Prayer.FAJR).soundId)
    }
}
