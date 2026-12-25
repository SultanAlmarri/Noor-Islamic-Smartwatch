package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) The calendar that home's date opens, in its real sheet, on small phones, with large text and on a phone
 * held sideways: its last button ("Coming days") can be seen whole and touched. The sheet did not scroll: at 360 × 640 dp
 * nothing of that button was left. It scrolls only where the calendar does not fit, and a drag down from its top closes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class CalendarSheetReachTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val entry = hasTestTag("coming_entry")
    private val around = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(entry)

    private fun open(w: Int, h: Int, scale: Float, then: () -> Unit) {
        RuntimeEnvironment.setQualifiers("en-w${w}dp-h${h}dp-${if (w > h) "land" else "port"}-xhdpi"); RuntimeEnvironment.setFontScale(scale)
        val s = RenderHarness.DUBAI; val day = LocalDate.of(2027, 2, 10)
        val now = ZonedDateTime.of(day, LocalTime.of(21, 0), ZoneId.of("Asia/Dubai")).toInstant()
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(app.container.timetables)
        val state = Schedule.state(now, place.zone) { cache.get(s, place, profile, it) }
        val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), now, state, day, refreshing = false, lastRefresh = null)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { a ->
                a.setContent {
                    NoorTheme(ThemeMode.DARK) {
                        NoorBackground {
                            TodayContent(u, PaddingValues(top = 28.dp, bottom = 112.dp), { cache.resolved(s, place, profile, it) }, {}, {}, {}, calendarOpenInitially = true, onOpenTimetable = {})
                        }
                    }
                }
            }
            rule.waitUntil(30_000) { there(entry) }
            settle()
            then()
        }
    }

    private fun there(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun settle() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }

    @Test fun theLastButtonCanBeReached() {
        com.noor.app.sky.RealSky.forceOff = true
        SkyCompute.synchronous = true
        val wrong = ArrayList<String>()
        for ((w, h) in listOf(320 to 568, 360 to 640, 411 to 915, 891 to 411)) for (scale in listOf(1f, 1.3f, 2f)) {
            val where = "$w x $h dp, text $scale"
            open(w, h, scale) {
                val scrolls = rule.onAllNodes(around).fetchSemanticsNodes().firstOrNull()
                val far = scrolls?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f
                if (scrolls != null) rule.onNode(entry).performScrollTo()
                settle()
                val n = rule.onNode(entry).fetchSemanticsNode(); val px = n.layoutInfo.density.density
                val seen = n.boundsInRoot
                println("calendar $where: scrolls ${far / px} dp; the last button ${n.size.height / px} dp high, ${seen.height / px} dp of it seen")
                if (n.size.height < 48 * px || seen.height < n.size.height - 1) wrong += "$where: ${seen.height / px} dp of the last button seen, it is ${n.size.height / px} dp high"
                for (t in rule.onAllNodes(hasAnyAncestor(entry) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
                    val laid = ArrayList<TextLayoutResult>().also { t.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()
                    if (t.size.height < laid.multiParagraph.height - 1) wrong += "$where: \"${laid.layoutInput.text}\" is cut"
                }
                if (w == 411 && scale == 1f && far > 0f) wrong += "$where: scrolls by ${far / px} dp though everything fits"
                if (wrong.none { it.startsWith(where) }) {
                    rule.onNode(entry).performClick()
                    runCatching { rule.waitUntil(5_000) { there(hasTestTag("coming")) } }.onFailure { wrong += "$where: touched, the last button does nothing" }
                }
            }
            // A drag down from the calendar's top, and from the grabber above it, closes the sheet.
            for (above in listOf(0f, 14f)) open(w, h, scale) {
                val height = rule.onNode(entry).fetchSemanticsNode().layoutInfo.density.density * h
                rule.onAllNodes(hasText("Gregorian")).onFirst().performTouchInput {
                    down(androidx.compose.ui.geometry.Offset(centerX, if (above == 0f) centerY else -above * density))
                    repeat(16) { moveBy(androidx.compose.ui.geometry.Offset(0f, height / 20f)) }
                    up()
                }
                runCatching { rule.waitUntil(5_000) { !there(entry) } }.onFailure { wrong += "$where: a drag down from ${if (above == 0f) "the calendar's top" else "the grabber"} does not close it" }
            }
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
