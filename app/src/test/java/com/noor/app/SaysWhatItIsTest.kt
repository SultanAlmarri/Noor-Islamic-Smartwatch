package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) What TalkBack says of the things one touches, beside their names: the day's arrows, the date, the
 * sounds of the library and the places of a list did not say that they are buttons; the wheels of an alarm did not say
 * which of their rows is the chosen one; and a sound being played was still offered as "Preview" while the touch stops it.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h3000dp-hdpi")
class SaysWhatItIsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)

    @Test fun whatIsTouchedSaysWhatItIs() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        com.noor.app.ui.location.TileCache.networkAllowed = false
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE).withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent { CompositionLocalProvider(LocalAmbientMotion provides false) { NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { key(page) { page?.invoke() } } } } }
        fun settle() {
            for (i in 0 until 40) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun open(p: @Composable () -> Unit) { page = p; settle(); Thread.sleep(300); settle() }
        fun name(n: SemanticsNode): String = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" | ") { it.text }.orEmpty()
        fun touched(): List<SemanticsNode> = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            // (A field to write in is named as one by itself.)
            .filter { it.config.getOrNull(SemanticsActions.SetText) == null }
        val wrong = mutableListOf<String>()
        fun roles(where: String, atLeast: Int) {
            val all = touched()
            if (all.size < atLeast) wrong += "$where: only ${all.size} things to touch"
            all.filter { it.config.getOrNull(SemanticsProperties.Role) == null }.forEach { wrong += "$where: \"${name(it)}\" does not say what it is" }
        }
        val z = PaddingValues()

        open { com.noor.app.ui.today.TodayScreen(z, {}, {}, onOpenTimetable = {}, onOpenDua = {}) }
        roles("Home", 10)
        open { com.noor.app.ui.adhan.SoundLibraryScreen(z, {}) }
        roles("the library", 20)
        open { com.noor.app.ui.location.LocationScreen(z, {}) }
        touched().first { "Browse by country" in name(it) }.let { n -> rule.runOnIdle { n.config[SemanticsActions.OnClick].action!!.invoke() } }
        rule.waitUntil(30_000) { touched().any { "Afghanistan" in name(it) } }; settle()
        roles("the countries", 10)

        val wake = runBlocking { repo.current().alerts.alarms.first { it.label == "Wake" }.id }
        open { com.noor.app.ui.adhan.AlarmScreen(z, wake, {}) }
        // The rows of its wheels in sight: 0 hours, 25 minutes, before, Fajr are the chosen ones, and only they.
        val rows = touched().associate { name(it) to it.config.getOrNull(SemanticsProperties.Selected) }
        for (on in listOf("0", "25", "before", "Fajr")) if (rows[on] != true) wrong += "an alarm's wheels: \"$on\" does not say that it is chosen (${rows[on]})"
        for (off in listOf("1", "24", "26", "after", "Shuruq")) if (rows[off] != false) wrong += "an alarm's wheels: \"$off\" does not say that it is not chosen (${rows[off]})"

        // A preview: what the touch does now.
        open { com.noor.app.ui.adhan.PreviewButton(playing = false, label = "Preview") {} }
        if (touched().map(::name) != listOf("Preview")) wrong += "a sound that is not playing: ${touched().map(::name)}"
        open { com.noor.app.ui.adhan.PreviewButton(playing = true, label = "Preview") {} }
        if (touched().map(::name) != listOf("Stop")) wrong += "a sound that is playing is offered as ${touched().map(::name)}"
        assertEquals("", wrong.joinToString("\n"))
    }
}
