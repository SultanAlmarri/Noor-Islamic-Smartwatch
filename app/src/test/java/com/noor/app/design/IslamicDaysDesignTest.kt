package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.CalendarPicker
import com.noor.app.ui.today.ComingContent
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.EventSheetContent
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.util.Formatter
import com.noor.prayer.Schedule
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.calendar.IslamicEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private typealias DaysRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

/** (0.30) The Islamic days in a [RenderHarness], Dubai's own days. Software renders in build/design, named "days_*". */
private class DaysScene(val rule: DaysRule) {
    val h = RenderHarness(rule)
    val zone: ZoneId = ZoneId.of("Asia/Dubai")
    private val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
    fun f() = Formatter(h.arabic, h.settings.numerals, h.settings.timeFormat)
    fun at(d: LocalDate, hh: Int, mm: Int): Instant = ZonedDateTime.of(d, LocalTime.of(hh, mm), zone).toInstant()

    /** The home screen at [h]'s clock, the date sheet closed. [duaOpened] counts touches of the du'a sign. */
    fun home(onDua: () -> Unit = {}) {
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            key(h.clock, h.arabic) { TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, onOpenDua = onDua) }
        }
    }

    /** Content as a sheet shows it, over a dimmed page. */
    fun sheet(content: @androidx.compose.runtime.Composable () -> Unit) {
        h.tabRoute = null
        h.screen = {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(NoorTheme.colors.surface)) { content() }
            }
        }
    }

    // ScreenshotTest's language check (not for the evidence, which is Arabic in both languages).
    val problems = mutableListOf<String>()
    fun checkLanguage(name: String) {
        val texts = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }.distinct()
        texts.forEach { t ->
            if (h.arabic) { if (Regex("[A-Za-z]").containsMatchIn(t)) problems += "$name (Arabic): \"$t\"" }
            else if (Regex("[؀-ۿ]").containsMatchIn(t.replace(Regex("[٠-٩]+"), ""))) problems += "$name (English): \"$t\""
        }
    }

    fun shot(name: String, waitFor: String, check: Boolean = true) {
        h.shot("days_$name", waitFor)
        if (check) checkLanguage(name)
    }

    fun count(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size
}

/**
 * The home screen on an Islamic day (360 × 780 dp): the date line under the sky carries the day's sign, its name and
 * an ⓘ, which opens its sheet; the day's times still fit above the tab bar. The White Days (13 Rajab 1448) by night
 * and the Day of Arafah 1448 by day; English and Arabic, Arabic-Indic digits, text at 1.3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class IslamicDaysHomeDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun home() {
        val t = DaysScene(rule)
        val h = t.h
        val white = IslamicCalendar.gregorian(1448, 7, 13)!!
        h.clock = t.at(white, 21, 0)
        t.home()
        h.start()
        t.shot("home_white_en", "White Days")
        assertEquals(1, t.count("day_chip"))
        h.assertPrayersFit(RenderHarness.PRAYERS_EN)
        h.arabic = true
        t.shot("home_white_ar", "الأيام البيض")
        h.assertPrayersFit(RenderHarness.PRAYERS_AR)
        h.settings = RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC)
        t.shot("home_white_ar_indic", "الأيام البيض")
        h.settings = RenderHarness.DUBAI
        h.arabic = false

        // The Day of Arafah, by day.
        val arafah = IslamicCalendar.gregorian(1448, 12, 9)!!
        h.clock = t.at(arafah, 10, 0)
        h.theme = ThemeMode.LIGHT
        t.shot("home_arafah_en_day", "Dhu al-Hijjah 1448 AH")
        // One chip (where its name does not fit, the sign and ⓘ alone), and the times exactly where a plain day has them.
        assertEquals(1, t.count("day_chip"))
        fun fajrTop() = rule.onAllNodes(androidx.compose.ui.test.hasText("Fajr"), useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.top }
        val withDay = fajrTop()
        h.clock = t.at(arafah.plusDays(5), 10, 0)
        t.shot("home_after_tashreeq_en_day", "Dhu al-Hijjah 1448 AH")
        assertEquals(0, t.count("day_chip"))
        assertEquals("the times move with the day's sign", withDay, fajrTop(), 0.5f)
        h.clock = t.at(arafah, 10, 0)
        h.arabic = true
        t.shot("home_arafah_ar_day", "ذو الحجة")
        h.arabic = false
        h.theme = ThemeMode.DARK

        // A day without one: no sign, and the date line keeps its place (the times start where they did).
        h.clock = t.at(white.plusDays(4), 21, 0)
        t.shot("home_none_en", "Isha")
        assertEquals(0, t.count("day_chip"))

        // Large text.
        h.clock = t.at(white, 21, 0)
        h.fontScale = 1.3f
        t.shot("home_white_large_en", "Rajab", check = false)
        h.arabic = true
        t.shot("home_white_large_ar", "رجب", check = false)
        h.fontScale = 1f
        h.arabic = false

        // Touched, the sign opens the day's sheet with its hadith.
        t.shot("home_white_en_again", "White Days")
        rule.onNode(hasTestTag("day_chip"), useUnmergedTree = true).performClick()
        rule.waitUntil(10_000) { t.count("day_evidence") > 0 }
        assertTrue(t.count("day_evidence") > 0)

        assertTrue("Text in the wrong language:\n" + t.problems.joinToString("\n"), t.problems.isEmpty())
    }
}

/**
 * The calendar (360 × 780 dp) with the Islamic days marked in its days, a colour for each kind, and the month's days in
 * one line of fixed height under them (no list that pushes the calendar up); the day on show stands out in it. Dhu
 * al-Hijjah 1448 (the first ten, Arafah, the Eid, Tashreeq) by either calendar, with Arafah on show; December 2026 (the
 * White Days of Jumada al-Akhirah and Rajab); English and Arabic, night and day, text at 1.3. The calendar keeps its
 * height from month to month (always six rows).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class IslamicDaysCalendarDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun calendar() {
        val t = DaysScene(rule)
        val h = t.h
        val today = LocalDate.of(2026, 11, 29)
        val arafah = IslamicCalendar.gregorian(1448, 12, 9)!!
        var selected by mutableStateOf(arafah)
        var hijri by mutableStateOf(false)
        var opened: IslamicEvent? = null
        var coming = 0
        t.sheet {
            key(hijri, h.arabic, selected) {
                CalendarPicker(selected, today, 0, t.f(), {}, Modifier.padding(horizontal = 12.dp, vertical = 16.dp), startHijri = hijri,
                    onTimetable = {}, onOpenDay = { opened = it }, onComing = { coming++ },
                    moonAt = com.noor.prayer.GeoPoint(25.2048, 55.2708) to java.time.ZoneId.of("Asia/Dubai"))
            }
        }
        h.start()
        t.shot("calendar_dhulhijjah_en", "Day of Arafah")
        assertEquals(1, t.count("month_days"))
        // No times of du'a in the date sheet any more (the owner); the coming days instead.
        assertEquals(0, rule.onAllNodes(SemanticsMatcher("dua") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "du’a" in it.text } }, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, t.count("coming_entry"))
        rule.onNode(hasTestTag("coming_entry"), useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(1, coming)
        h.arabic = true
        t.shot("calendar_dhulhijjah_ar", "يوم عرفة")
        hijri = true
        t.shot("calendar_dhulhijjah_hijri_ar", "يوم عرفة")
        h.arabic = false
        t.shot("calendar_dhulhijjah_hijri_en", "Day of Arafah")
        // A capsule opens its day's sheet.
        rule.onAllNodes(hasTestTag("day_capsule") and SemanticsMatcher("arafah") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { "Day of Arafah" in it } })[0].performClick()
        rule.waitForIdle()
        assertEquals(IslamicEvent.DAY_OF_ARAFAH, opened)
        hijri = false

        // December 2026 by day: the White Days of Jumada al-Akhirah and of Rajab.
        selected = LocalDate.of(2026, 12, 18)
        h.theme = ThemeMode.LIGHT
        t.shot("calendar_december_en_day", "White Days")
        h.arabic = true
        t.shot("calendar_december_ar_day", "الأيام البيض")
        h.arabic = false
        h.theme = ThemeMode.DARK

        // Ramadan 1448 by the Hijri calendar: its start and its last ten nights.
        selected = IslamicCalendar.gregorian(1448, 9, 27)!!
        hijri = true
        t.shot("calendar_ramadan_hijri_en", "The last ten nights")
        hijri = false

        // Large text.
        selected = arafah
        h.fontScale = 1.3f
        t.shot("calendar_large_en", "Day of Arafah", check = false)
        h.arabic = true
        t.shot("calendar_large_ar", "يوم عرفة", check = false)
        h.fontScale = 1f
        h.arabic = false
        assertTrue("Text in the wrong language:\n" + t.problems.joinToString("\n"), t.problems.isEmpty())
    }
}

/**
 * "Coming days" (360 × 780 dp) on 29 November 2026: the start of Ramadan, Eid al-Fitr, Arafah, Eid al-Adha and Ashura
 * with their dates and how far away they are, and the line on moon sighting; English and Arabic, Arabic-Indic digits,
 * night and day, text at 1.3. A row opens the day's sheet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class IslamicDaysComingDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun coming() {
        val t = DaysScene(rule)
        val h = t.h
        val today = LocalDate.of(2026, 11, 29)
        var opened: IslamicEvent? = null
        t.sheet {
            key(h.arabic, h.settings) {
                ComingContent(today, 0, t.f(), onOpen = { opened = it }, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp))
            }
        }
        h.start()
        t.shot("coming_en", "Ramadan begins")
        assertEquals(1, t.count("coming"))
        val ramadanDays = java.time.temporal.ChronoUnit.DAYS.between(today, IslamicCalendar.gregorian(1448, 9, 1)!!)
        rule.waitUntil(5_000) { rule.onAllNodes(SemanticsMatcher("in") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "in\u00A0$ramadanDays\u00A0days" } }, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(SemanticsMatcher("eid") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Eid al-Fitr" } }, useUnmergedTree = true)[0].performClick()
        rule.waitForIdle()
        assertEquals(IslamicEvent.EID_AL_FITR, opened)
        h.arabic = true
        t.shot("coming_ar", "بداية رمضان")
        h.settings = RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC)
        t.shot("coming_ar_indic", "بداية رمضان")
        h.settings = RenderHarness.DUBAI
        h.theme = ThemeMode.LIGHT
        t.shot("coming_ar_day", "بداية رمضان")
        h.arabic = false
        t.shot("coming_en_day", "Ramadan begins")
        h.theme = ThemeMode.DARK
        h.fontScale = 1.3f
        t.shot("coming_large_en", "Ramadan begins", check = false)
        h.arabic = true
        t.shot("coming_large_ar", "بداية رمضان", check = false)
        assertTrue("Text in the wrong language:\n" + t.problems.joinToString("\n"), t.problems.isEmpty())
    }
}

/** Every Islamic day's sheet, as it shows it, in English and in Arabic (a tall screen, so all of it is seen). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1900dp-xhdpi")
class IslamicDaysSheetDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun sheets() {
        val t = DaysScene(rule)
        val h = t.h
        var event by mutableStateOf(IslamicEvent.TASUA)
        t.sheet { key(event, h.arabic, h.settings) { EventSheetContent(event, t.f(), Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp)) } }
        h.start()
        for (e in IslamicEvent.entries) {
            event = e
            h.arabic = false
            t.shot("sheet_${e.name.lowercase()}_en", "tr. ", check = false)
            h.arabic = true
            t.shot("sheet_${e.name.lowercase()}_ar", "«", check = false)
            val latin = rule.onAllNodes(SemanticsMatcher("latin") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("[A-Za-z]").containsMatchIn(it.text) } }, useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("Latin letters in the Arabic sheet of $e", 0, latin.size)
        }
        h.theme = ThemeMode.LIGHT; h.arabic = false
        event = IslamicEvent.WHITE_DAYS
        t.shot("sheet_white_days_en_day", "tr. ", check = false)
        h.fontScale = 1.3f
        event = IslamicEvent.DAY_OF_ARAFAH
        t.shot("sheet_day_of_arafah_large_en_day", "tr. ", check = false)
        h.arabic = true
        t.shot("sheet_day_of_arafah_large_ar_day", "«", check = false)
    }
}
