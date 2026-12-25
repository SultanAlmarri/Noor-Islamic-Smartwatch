package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) An alarm's page while its wheels turn: the time and the line under it are of one ring in every frame. The
 * line followed the wheels at once and the time a moment later, so a film showed "6:57" over "1 min after" a sunrise at 6:58.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmTimeAndLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun words(tag: String): String? = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrElse(SemanticsProperties.Text) { emptyList() }?.joinToString(" ") { it.text }

    /** The minute of the day the time and its line together say Fajr is at, and the minutes before it; null with no time yet. */
    private fun fajr(): Pair<Int, Int>? {
        val (h, m) = Regex("([0-9]+):([0-9]+)").find(words("alarm_time") ?: return null)?.destructured ?: return null
        val before = Regex("([0-9]+) min before").find(words("alarm_line") ?: return null)?.groupValues?.get(1)?.toInt() ?: return null
        return (h.toInt() * 60 + m.toInt() + before) to before
    }

    private fun idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle() }

    @Test fun theTimeAndItsLineAreOfOneRingInEveryFrame() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { AlarmScreen(PaddingValues(top = 28.dp, bottom = 112.dp), 0, {}) }
            }
        }
        for (i in 0 until 500) { idle(); if (fajr() != null) break; Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); idle()
        val (true0, first) = checkNotNull(fajr()) { "no ring shown: ${words("alarm_time")} / ${words("alarm_line")}" }
        assertEquals("a new alarm is 15 minutes before Fajr", 15, first)

        rule.mainClock.autoAdvance = false
        val seen = ArrayList<Pair<Int, Int>>()
        for (minute in listOf("16", "17", "18")) {
            rule.onAllNodes(hasText(minute)).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            for (i in 0 until 45) { rule.mainClock.advanceTimeByFrame(); idle(); fajr()?.let(seen::add); Thread.sleep(4) }
        }
        assertTrue("the wheel turned: ${seen.map { it.second }.distinct()}", seen.last().second == 18)
        val apart = seen.filter { it.first != true0 }
        assertTrue("${apart.size} of ${seen.size} frames show a time and a line of two rings: ${apart.distinct()}, not $true0", apart.isEmpty())
    }
}
