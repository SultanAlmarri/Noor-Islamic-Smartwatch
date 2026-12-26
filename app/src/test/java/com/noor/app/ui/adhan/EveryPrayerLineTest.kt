package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * (26 December 2026) Fajr on a silent notice, then Madinah chosen under "Every prayer": Fajr stays silent, and the line at the foot said
 * "Set for every prayer" (the first-time user). It names the prayers that have the new sound; "every prayer" only where it is every one.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class EveryPrayerLineTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun theLineSaysWhoHasTheNewSound() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        val vm = AdhanViewModel(app); val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12); val host = SnackbarHostState()
        rule.setContent { NoorTheme(ThemeMode.DARK) { SnackbarHost(host); EveryPrayerUndo(vm, host) { f.prayerName(it) } } }
        fun now(): AlertSettings = runBlocking { repo.current() }.alerts
        fun settle() = repeat(20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        fun choose(p: Plays): List<String> {
            val before = now(); vm.choose(null, p)
            for (i in 0 until 200) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (now() != before) break; Thread.sleep(10) }
            settle()
            return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }
        }
        fun undo() { rule.onNodeWithText("Undo").performClick(); settle() }
        val all = now().copy(enabled = true).withEach(FIVE_PRAYERS) { _, a -> a.copy(enabled = true, mode = AlertMode.ADHAN, soundId = "adhan.makkah") }

        // Fajr silent, Maghrib a notification.
        val some = all.with(Prayer.FAJR, all.alert(Prayer.FAJR).copy(mode = AlertMode.SILENT)).with(Prayer.MAGHRIB, all.alert(Prayer.MAGHRIB).copy(mode = AlertMode.NOTIFICATION))
        runBlocking { repo.updateAlerts { some } }; settle()
        assertEquals(listOf("Dhuhr · Asr · Isha", "Undo"), choose(Plays.Adhan("adhan.madinah", opening = false)))
        assertEquals(AlertMode.SILENT, now().alert(Prayer.FAJR).mode)
        undo()
        for (p in Prayer.entries) assertEquals("$p has its own back", some.alert(p), now().alert(p))

        // A notification for every prayer is for every one.
        assertEquals(listOf("Set for every prayer", "Undo"), choose(Plays.Notification))
        undo()

        // All five heard, with voices of their own: every one has it.
        runBlocking { repo.updateAlerts { all.with(Prayer.ASR, all.alert(Prayer.ASR).copy(mode = AlertMode.ADHAN_SHORT)) } }; settle()
        assertEquals(listOf("Set for every prayer", "Undo"), choose(Plays.Adhan("adhan.madinah", opening = false)))
    }
}
