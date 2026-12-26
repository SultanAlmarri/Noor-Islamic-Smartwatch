package com.noor.app.ui.settings

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.app.ui.today.CalendarPicker
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.first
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
import java.time.LocalDate

/**
 * (26 December 2026) A first-time user who set Fajr two minutes earlier, and one who chose another method, had to go to Today
 * and back to see what it did to the times. The Prayer times page shows today's six; the minutes' sheet shows beside each the
 * time that comes of it; and both are the very times the engine gives for the settings in force, before and after a change.
 * And the calendar's sentence on the month that "may start a day apart" carries the − and + that move it.
 * One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TimesInSightTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun aChangeIsSeenWhereItIsMade() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        var calendar by mutableStateOf(false); var unheld by mutableStateOf(false); var turn by mutableIntStateOf(0); var adjust by mutableIntStateOf(0)
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        val pad = PaddingValues(top = 28.dp, bottom = 112.dp)
        val today = LocalDate.now()
        h.screen = {
            if (unheld) androidx.compose.material3.Text("الفجر −2")
            else if (!calendar) androidx.compose.runtime.key(turn) { SettingsScreen(pad, {}) }
            else CalendarPicker(today, today, adjust, remember { Formatter(false, com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12) }, onPick = {}, startHijri = true, onHijriStep = { adjust += it })
        }
        h.start()
        fun settle() { repeat(12) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }; rule.mainClock.advanceTimeBy(1200); rule.waitForIdle() }
        fun expected(): Map<Prayer, String> = runBlocking {
            val s = repo.settings.first(); val place = PrayerProvider.place(s)!!; val f = Formatter(false, s.numerals, s.timeFormat)
            val day = PrayerProvider.resolve(LocalDate.now(place.zone), place, PrayerProvider.profile(s, place), s, app.container.timetables).day
            Prayer.entries.associateWith { f.timeText(day.clock[it]!!) }
        }
        fun seen(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size
        fun all(where: String) { val e = expected(); for ((p, t) in e) assertTrue("$where: ${p.en} $t is not in sight", seen(t) + seen(t.replace(' ', '\u00A0')) > 0) }
        settle()
        rule.onAllNodes(hasText(app.getString(R.string.settings_calculation)) and hasClickAction()).onFirst().performScrollTo().performClick(); settle()
        all("the page"); val before = expected()

        rule.onAllNodes(hasText(app.getString(R.string.adjustments)) and hasClickAction()).onFirst().performScrollTo().performClick(); settle()
        for (t in expected().values) assertTrue("the sheet does not say $t", seen(t.replace(' ', '\u00A0')) > 0)
        repeat(2) { rule.onNode(hasContentDescription("Fajr: " + app.getString(R.string.decrease))).performClick(); settle() }
        val after = expected()
        assertTrue("two minutes earlier: ${before[Prayer.FAJR]} to ${after[Prayer.FAJR]}", before[Prayer.FAJR] != after[Prayer.FAJR])
        for (t in after.values) assertTrue("after the change the sheet does not say $t", seen(t.replace(' ', '\u00A0')) > 0)
        all("the page after the change")
        rule.onAllNodes(hasText(app.getString(R.string.done)) and hasClickAction()).onFirst().performClick(); settle()

        // Fajr two minutes earlier, read from right to left too: the minus stands before its figure, on the figure's left, in
        // the row that sums the changes up and in the sheet. (Unheld, as a drawing of tonight had it, it stands behind: "2−".)
        fun minusBefore(where: String, right: Boolean = true) {
            val texts = rule.onAllNodes(hasText("−", substring = true), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
                val out = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(out); out.firstOrNull()
            }.filter { r -> r.layoutInput.text.text.let { t -> t.indexOf('−').let { i -> i >= 0 && t.drop(i + 1).any(Char::isDigit) } } }
            assertTrue("$where: no change shown", texts.isNotEmpty())
            for (r in texts) { val t = r.layoutInput.text.text; val i = t.indexOf('−'); val d = (i + 1 until t.length).first { t[it].isDigit() }
                assertEquals("$where: the minus before its figure in \"$t\"", right, r.getBoundingBox(i).left < r.getBoundingBox(d).left) }
        }
        h.language = "ar"; unheld = true; settle(); minusBefore("not held (so that this check is known to see it)", right = false); unheld = false
        for (lang in listOf("en", "ar", "ur")) {
            h.language = lang; turn++; settle()
            val res = rule.activity.createConfigurationContext(android.content.res.Configuration(rule.activity.resources.configuration)
                .apply { setLocale(java.util.Locale.forLanguageTag(lang)) }).resources
            rule.onAllNodes(hasText(res.getString(R.string.settings_calculation)) and hasClickAction()).onFirst().performScrollTo().performClick(); settle()
            minusBefore("$lang, the row")
            rule.onAllNodes(hasText(res.getString(R.string.adjustments), substring = true) and hasClickAction()).onFirst().performScrollTo().performClick(); settle()
            minusBefore("$lang, row and sheet")
            // (In this harness a sheet, a window of its own, keeps the test phone's English words; the figures are the page's.)
            rule.onAllNodes((hasText(res.getString(R.string.done)) or hasText(app.getString(R.string.done))) and hasClickAction()).onFirst().performClick(); settle()
        }
        h.language = null

        // The calendar: its sentence, with − and +; a step moves the days, and the buttons stay under the finger.
        calendar = true; settle()
        val note = hasAnyAncestor(hasTestTag("hijri_note"))
        assertTrue("no sentence", rule.onAllNodes(note and hasText(app.getString(R.string.calendar_hijri_note))).fetchSemanticsNodes().isNotEmpty())
        fun plus() = rule.onNode(note and hasContentDescription(app.getString(R.string.hijri_adjust) + ": " + app.getString(R.string.increase)))
        val at = plus().fetchSemanticsNode().positionInRoot
        repeat(2) { plus().performClick(); settle(); assertEquals("the button moved from under the finger", at, plus().fetchSemanticsNode().positionInRoot) }
        assertEquals(2, adjust)
    }
}
