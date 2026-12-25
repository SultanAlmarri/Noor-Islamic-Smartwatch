package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.ui.dua.DuaContent
import com.noor.app.ui.dua.DuaUi
import com.noor.app.ui.dua.EvidenceSheetContent
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.util.Formatter
import com.noor.prayer.Schedule
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.DuaTimes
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
import java.time.ZoneId
import java.time.ZonedDateTime

private typealias DuaRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

/** The page and its evidence in a [RenderHarness], Dubai's own days (the home screen's [DayCache]). */
private class DuaScene(val rule: DuaRule) {
    val h = RenderHarness(rule)
    val zone: ZoneId = ZoneId.of("Asia/Dubai")
    private val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
    fun settings() = h.settings.copy(theme = h.theme)
    fun cache() = settings().let { s -> PrayerProvider.place(s)!!.let { p -> DayCache(tables) to p } }
    fun day(d: LocalDate) = settings().let { s -> val (c, p) = cache(); c.get(s, p, PrayerProvider.profile(s, p), d) }

    fun page() {
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.tabFade = true
        h.screen = { pad ->
            val s = settings()
            val (c, p) = cache()
            val u = DuaUi.of(s, p.zone, h.clock) { c.get(s, p, PrayerProvider.profile(s, p), it) }
            key(h.clock, h.arabic, h.settings) { DuaContent(pad, u, clock = { h.clock }, onBack = {}) }
        }
    }

    fun sheet(item: DuaItem) {
        h.tabRoute = null
        h.screen = {
            key(item, h.arabic) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(NoorTheme.colors.surface)) {
                        EvidenceSheetContent(item, Formatter(h.arabic, h.settings.numerals, h.settings.timeFormat), Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp))
                    }
                }
            }
        }
    }

    fun at(y: Int, mo: Int, d: Int, hh: Int, mm: Int): Instant = ZonedDateTime.of(y, mo, d, hh, mm, 0, 0, zone).toInstant()

    // The language check of ScreenshotTest (the page only: the evidence is Arabic in both languages).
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
        h.shot("dua_$name", waitFor)
        if (check) checkLanguage(name)
    }
}

/**
 * The page "Times of du'a" on a 360 dp phone (360 × 780 dp) in Dubai: in the last third of the night (its countdown),
 * on an afternoon with nothing under way (what comes next), on a Friday after Asr, on a night of Ramadan's last ten (two
 * at once); English and Arabic, night and day, Arabic-Indic digits, text at 1.3. Software renders (build/design).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class DuaDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun page() {
        val t = DuaScene(rule)
        val h = t.h
        t.page()
        // Sunday 29 November 2026, 03:30 in Dubai: the last third of the night is under way.
        h.clock = t.at(2026, 11, 29, 3, 30)
        h.start()
        t.shot("last_third_en", "The last third of the night")
        val n = DuaTimes.night(t.day(LocalDate.of(2026, 11, 28)), t.day(LocalDate.of(2026, 11, 29)))!!
        val f = Formatter(false, Numerals.WESTERN, h.settings.timeFormat)
        assertTrue("the countdown to Fajr", t.h.let { rule.onAllNodes(SemanticsMatcher("cd") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(f.timer(java.time.Duration.between(h.clock, n.fajr))) == true }).fetchSemanticsNodes().isNotEmpty() })
        h.arabic = true
        t.shot("last_third_ar", "الثلث الأخير من الليل")
        h.settings = RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC)
        t.shot("last_third_ar_indic", "الثلث الأخير من الليل")
        h.settings = RenderHarness.DUBAI
        h.arabic = false

        // Wednesday 4 November 2026, 15:29: nothing under way; what comes next. By day.
        h.clock = RenderHarness.DEFAULT_NOW
        h.theme = ThemeMode.LIGHT
        t.shot("next_en_day", "in 9 h 50 min")
        h.arabic = true
        t.shot("next_ar_day", "الثلث الأخير من الليل")
        h.arabic = false; h.theme = ThemeMode.DARK

        // Friday 4 December 2026, 16:30: the hour on Friday.
        h.clock = t.at(2026, 12, 4, 16, 30)
        t.shot("friday_en", "The hour on Friday")

        // The 27th night of Ramadan 1448, 03:00: the last ten and the last third at once.
        val r26 = IslamicCalendar.gregorian(1448, 9, 27)!!
        h.clock = ZonedDateTime.of(r26, java.time.LocalTime.of(3, 0), t.zone).toInstant()
        t.shot("ramadan_en", "Night 27 of Ramadan")

        // Large text.
        h.clock = t.at(2026, 11, 29, 3, 30)
        h.fontScale = 1.3f
        t.shot("large_en", "The last third of the night", check = false)
        h.arabic = true
        t.shot("large_ar", "الثلث الأخير من الليل", check = false)
        h.fontScale = 1f; h.arabic = false

        assertTrue("Text in the wrong language:\n" + t.problems.joinToString("\n"), t.problems.isEmpty())
    }
}

/** The whole page at once (a tall screen), to review every card; English and Arabic. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1640dp-xhdpi")
class DuaWholeDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun whole() {
        val t = DuaScene(rule)
        val h = t.h
        t.page()
        h.clock = t.at(2026, 11, 29, 3, 30)
        h.start()
        t.shot("whole_en", "In prostration")
        // (0.35) The prayer of Dawud counted from Isha.
        h.settings = h.settings.copy(dawudFromIsha = true)
        t.shot("whole_en_isha", "In prostration")
        h.settings = h.settings.copy(dawudFromIsha = false)
        // (0.35) The evening, before the last third: the night under way, the last third to come.
        h.clock = t.at(2026, 11, 28, 21, 10)
        t.shot("whole_en_evening", "In prostration")
        h.clock = t.at(2026, 11, 29, 3, 30)
        h.arabic = true
        t.shot("whole_ar", "في السجود")
        h.theme = ThemeMode.LIGHT
        t.shot("whole_ar_day", "في السجود")
        h.arabic = false
        h.clock = RenderHarness.DEFAULT_NOW
        t.shot("whole_en_day_next", "In prostration")
        assertTrue("Text in the wrong language:\n" + t.problems.joinToString("\n"), t.problems.isEmpty())
    }
}

/** Every item's evidence, as its sheet shows it, in English and in Arabic (a tall screen, so all of it is seen). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-xhdpi")
class DuaEvidenceDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun evidence() {
        val t = DuaScene(rule)
        val h = t.h
        t.sheet(DuaItem.LAST_THIRD)
        h.start()
        for (item in DuaItem.entries) {
            t.sheet(item)
            h.arabic = false
            // (The owner, 25 December 2026: the compiler's name, not the book's title; it was "Sahih al-Jami’ 3030".)
            h.shot("dua_evidence_${item.name.lowercase()}_en", if (item == DuaItem.FASTING) "Al-Albani 3030" else "tr. ")
            // English: the published translation and its translator; Arabic: none.
            val texts = rule.onAllNodes(hasTestTag("dua_evidence"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            assertTrue(texts)
            h.arabic = true
            h.shot("dua_evidence_${item.name.lowercase()}_ar", "«")
            val latin = rule.onAllNodes(SemanticsMatcher("latin") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("[A-Za-z]").containsMatchIn(it.text) } }, useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("Latin letters in the Arabic sheet of $item", 0, latin.size)
        }
        h.theme = ThemeMode.LIGHT; h.arabic = false
        t.sheet(DuaItem.FRIDAY)
        h.shot("dua_evidence_friday_en_day", "tr. ")
    }
}

/**
 * The home screen's sign (360 × 780 dp): lit while a time of du'a is under way (the last third, a Friday after Asr),
 * and only then; (0.30) otherwise there all the same, unlit, and it still opens the page (the owner: "I want that icon
 * to always remain there"). The day's times still fit above the tab bar with it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class DuaSignDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun sign() {
        val t = DuaScene(rule)
        val h = t.h
        var opened = 0
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val (cache, _) = t.cache()
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            key(h.clock) { TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, onOpenDua = { opened++ }) }
        }
        fun signs() = rule.onAllNodes(hasTestTag("dua_sign"), useUnmergedTree = true).fetchSemanticsNodes().size
        fun quiet() = rule.onAllNodes(hasTestTag("dua_sign_quiet"), useUnmergedTree = true).fetchSemanticsNodes().size
        fun quietDesc() = rule.onAllNodes(hasTestTag("dua_sign_quiet"), useUnmergedTree = true).fetchSemanticsNodes().single()
            .config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()

        // 15:29 on a Wednesday: nothing under way: the sign unlit, which says what comes next, and opens the page.
        h.start()
        h.shot("dua_home_none_en", "Maghrib")
        assertEquals(0, signs())
        assertEquals(1, quiet())
        assertTrue(quietDesc(), quietDesc().startsWith("Times of du’a. Next: The last third of the night, in "))
        rule.onNode(hasTestTag("dua_sign_quiet"), useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(1, opened)
        h.assertPrayersFit(RenderHarness.PRAYERS_EN)
        h.arabic = true
        h.shot("dua_home_none_ar", "المغرب")
        assertEquals(1, quiet())
        h.arabic = false
        h.theme = ThemeMode.LIGHT
        h.shot("dua_home_none_en_day", "Maghrib")
        assertEquals(1, quiet())
        h.theme = ThemeMode.DARK
        // 03:30: the last third of the night.
        h.clock = t.at(2026, 11, 29, 3, 30)
        h.shot("dua_home_last_third_en", "Fajr")
        assertEquals(1, signs())
        assertEquals(0, quiet())
        h.assertPrayersFit(RenderHarness.PRAYERS_EN)
        rule.onNode(hasTestTag("dua_sign"), useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(2, opened)
        h.arabic = true
        h.shot("dua_home_last_third_ar", "الفجر")
        assertEquals(1, signs())
        h.assertPrayersFit(RenderHarness.PRAYERS_AR)
        h.arabic = false
        // Just after Fajr: unlit again.
        val fajr = t.day(LocalDate.of(2026, 11, 29)).instant(com.noor.prayer.Prayer.FAJR)!!
        h.clock = fajr.plusSeconds(60)
        h.shot("dua_home_after_fajr_en", "Shuruq")
        assertEquals(0, signs())
        assertEquals(1, quiet())
        // A Friday after Asr; and before Asr, none.
        h.clock = t.at(2026, 12, 4, 16, 30)
        h.theme = ThemeMode.LIGHT
        h.shot("dua_home_friday_en_day", "Maghrib")
        assertEquals(1, signs())
        h.clock = t.at(2026, 12, 4, 11, 0)
        h.shot("dua_home_friday_morning_en_day", "Asr")
        assertEquals(0, signs())
        assertEquals(1, quiet())
        // Friday's hour is what comes next.
        assertTrue(quietDesc(), quietDesc().startsWith("Times of du’a. Next: The hour on Friday, in "))
    }
}
