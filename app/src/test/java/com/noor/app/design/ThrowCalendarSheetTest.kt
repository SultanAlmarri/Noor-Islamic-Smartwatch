package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.*
import com.noor.app.util.Formatter
import com.noor.prayer.Schedule
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.*

private val DAY = LocalDate.of(2027, 2, 10)
private fun out(name: String, text: String) { File("build/screenshots").apply { mkdirs() }; File("build/screenshots/$name.txt.png").writeText(text); println(text) }

/** The home screen with the calendar's real sheet open. (Robolectric has no status or navigation bar: a phone has less room.) */
abstract class ThrowCalendarSheet {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    fun run(name: String) {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val zone = ZoneId.of("Asia/Dubai"); val s = RenderHarness.DUBAI
        val clock = ZonedDateTime.of(DAY, LocalTime.of(21, 0), zone).toInstant()
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(app.container.timetables)
        val state = Schedule.state(clock, place.zone) { cache.get(s, place, profile, it) }
        SkyCompute.synchronous = true
        rule.setContent { com.noor.app.ui.theme.NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground {
            TodayContent(TodayUi(s, place, profile, PrayerProvider.authority(s, place), clock, state, DAY, refreshing = false, lastRefresh = null), PaddingValues(top = 28.dp, bottom = 112.dp),
                { cache.resolved(s, place, profile, it) }, {}, {}, {}, calendarOpenInitially = true, onOpenTimetable = {})
        } } }
        rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        val px = rule.activity.resources.displayMetrics.density
        val e = rule.onAllNodes(hasTestTag("coming_entry"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        val texts = rule.onAllNodes(hasAnyAncestor(hasTestTag("coming_entry")) and hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        val scroll = rule.onAllNodes(hasScrollToIndexAction() or hasScrollAction()).fetchSemanticsNodes().size
        out("throw_sheet_$name", "$name: entry ${e?.let { "${it.size.height / px} dp high at ${it.positionInWindow.y / px}" } ?: "not there"}, texts ${texts.map { it.size.height / px }}, things that scroll $scroll")
        val roots = rule.onAllNodes(isRoot()); val n = roots.fetchSemanticsNodes().size
        runCatching { roots[n - 1].captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, File("build/screenshots/throw_sheet_$name.png").outputStream()) }.onFailure { println("no picture: $it") }
    }
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class ThrowSheetEn640Test : ThrowCalendarSheet() { @Test fun t() = run("en_640") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
class ThrowSheetEn740Test : ThrowCalendarSheet() { @Test fun t() = run("en_740") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "ru-w360dp-h740dp-xhdpi")
class ThrowSheetRu740Test : ThrowCalendarSheet() { @Test fun t() = run("ru_740") }

/** How high the calendar wants to be, in every language. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class ThrowCalendarHeightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun t() {
        val app = RuntimeEnvironment.getApplication(); val h = RenderHarness(rule); val said = StringBuilder()
        h.language = "en"
        h.screen = { key(h.language, h.fontScale) { Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val l = Langs.byTag(h.language)!!
            CalendarPicker(DAY, DAY, 0, Formatter(l == Langs.AR, h.settings.numerals, h.settings.timeFormat, CoreWords.of(app, l)), {}, Modifier.testTag("cal").padding(start = 12.dp, end = 12.dp, bottom = 16.dp), startHijri = false, onTimetable = {}, onOpenDay = {}, onComing = {})
        } } }
        h.start()
        for (scale in listOf(1f, 1.3f, 1.5f)) for (l in Langs.all.filter { it.offered }) {
            h.fontScale = scale; h.language = l.tag; rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
            said.append("x$scale ${l.tag}: ${rule.onNode(hasTestTag("cal")).fetchSemanticsNode().size.height / 2} dp\n")
        }
        out("throw_calendar_heights", said.toString())
    }
}
