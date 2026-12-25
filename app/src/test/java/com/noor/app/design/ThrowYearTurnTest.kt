package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.*
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.timetable.*
import com.noor.app.ui.today.CalendarPicker
import com.noor.app.ui.today.ComingContent
import com.noor.app.ui.today.DayCache
import com.noor.app.util.Formatter
import com.noor.prayer.*
import com.noor.prayer.calendar.*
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

/** Throwaway (never committed). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ThrowYearTurnTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun all() {
        val out = StringBuilder()
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        File("build/design").mkdirs()
        // 1. The days ahead against a plain walk through the days.
        var checked = 0; var wrong = 0
        for (adj in -2..2) {
            val runs = HashMap<IslamicEvent, ArrayList<Pair<LocalDate, LocalDate>>>()
            var d = LocalDate.of(2025, 6, 1)
            while (d < LocalDate.of(2038, 1, 1)) {
                val h = HijriDate.of(d, adj)
                IslamicEvent.on(h.month, h.day)?.let { e ->
                    val l = runs.getOrPut(e) { ArrayList() }
                    if (l.lastOrNull()?.second == d.minusDays(1)) l[l.size - 1] = l.last().first to d else l.add(d to d)
                }
                d = d.plusDays(1)
            }
            d = LocalDate.of(2026, 1, 1)
            while (d < LocalDate.of(2036, 1, 1)) {
                val up = IslamicCalendar.upcoming(d, adj)
                for (e in IslamicEvent.entries) {
                    val u = up.singleOrNull { it.event == e }
                    val r = runs.getValue(e).first { it.second >= d }
                    checked++
                    val days = maxOf(0L, java.time.temporal.ChronoUnit.DAYS.between(d, r.first))
                    if (u == null || u.date != r.first || u.endDate != r.second || u.daysUntil != days || u.hijri != HijriDate.of(u.date, adj)) { if (wrong++ < 20) out.appendLine("WRONG $adj $d $e $u walk $r") }
                }
                d = d.plusDays(1)
            }
        }
        out.appendLine("days ahead: $checked checked, $wrong wrong")
        for (adj in -1..1) for (t in listOf(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1))) out.appendLine("coming on $t, correction $adj: " + IslamicCalendar.coming(t, adj).joinToString { "${it.event} ${it.date} ${it.hijri.day}/${it.hijri.month}/${it.hijri.year} in ${it.daysUntil}" })
        // 2. The words of the months round the year's turn.
        for (lang in Langs.all.filter { it.offered }) {
            val f = Formatter(lang == Langs.AR, Numerals.WESTERN, TimeFormat.H24, CoreWords.of(app, lang))
            for (m in listOf(TableMonth.Gregorian(YearMonth.of(2026, 12)), TableMonth.Gregorian(YearMonth.of(2027, 1)), TableMonth.Gregorian(YearMonth.of(2027, 6)), TableMonth.Hijri(HijriMonth(1448, 7)), TableMonth.Hijri(HijriMonth(1448, 9)), TableMonth.Hijri(HijriMonth(1449, 1))))
                for (adj in listOf(0, -1)) {
                    val days = m.dates(adj).map { TableDay(it, HijriDate.of(it, adj), emptyMap(), false) }
                    val s = MonthWords.title(m, f) + " | " + MonthWords.span(m, adj, f) + " | " + days.drop(1).mapNotNull { MonthWords.section(m, it, f)?.let { w -> "${it.date}: $w" } }
                    out.appendLine("${lang.tag} $adj $s")
                }
        }
        // 3. The shared text, whole.
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val tables = app.container.timetables
        for (lang in listOf(Langs.EN, Langs.UR)) {
            val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, lang))
            out.appendLine(TimetableText.of(Timetables.build(TableMonth.Gregorian(YearMonth.of(2027, 1)), place, profile, s, tables), place.name(lang), profile.nameEn, 0, f, TimetableText.Words("T", "D", "M")))
        }
        File("build/design/throw_year.txt").writeText(out.toString())
        // 4. Pictures.
        val h = RenderHarness(rule)
        h.clock = ZonedDateTime.of(2026, 12, 31, 21, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        var month by androidx.compose.runtime.mutableStateOf<TableMonth?>(null)
        val table: @androidx.compose.runtime.Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { pad ->
            val state = Schedule.state(h.clock, place.zone) { d -> DayCache(tables).get(s, place, profile, d) }
            val source = object : TableSource {
                override val basis: Any = 1
                override fun cached(month: TableMonth) = Timetables.build(month, place, profile, s.copy(theme = h.theme, hijriAdjust = h.settings.hijriAdjust), tables)
                override suspend fun load(month: TableMonth) = cached(month)
            }
            key(month, h.settings, h.language) { TimetableContent(pad, h.settings, place, profile, PrayerProvider.authority(s, place), h.clock.atZone(place.zone).toLocalDate(), state.next.date to state.next.prayer, source, month, {}, { _, _ -> }) }
        }
        h.screen = table
        h.start()
        fun see(name: String) { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); h.shot("throw_$name") }
        see("table_dec31")
        month = TableMonth.Gregorian(YearMonth.of(2027, 1)); h.settings = h.settings.copy(hijriAdjust = 1); see("table_jan_plus1")
        month = TableMonth.Hijri(HijriMonth(1448, 7)); h.settings = h.settings.copy(hijriAdjust = -1); see("table_rajab_minus1")
        h.language = "ur"; see("table_rajab_minus1_ur")
        month = TableMonth.Gregorian(YearMonth.of(2027, 2)); see("table_feb_ur")
        h.language = "de"; see("table_feb_de")
        for ((lang, hijri) in listOf("en" to false, "en" to true, "ur" to true, "ru" to true, "bn" to false)) for (sel in listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 7))) {
            h.language = lang
            h.screen = {
                key(lang, hijri, sel) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().background(NoorTheme.colors.surface)) {
                            CalendarPicker(sel, LocalDate.of(2026, 12, 31), -1, Formatter(false, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, Langs.all.first { it.tag == lang })), {},
                                Modifier.padding(horizontal = 12.dp, vertical = 16.dp), startHijri = hijri, onTimetable = {}, onComing = {})
                        }
                    }
                }
            }
            see("cal_${lang}_${if (hijri) "h" else "g"}_${sel.monthValue}")
        }
        for (lang in listOf("en", "ur", "de")) {
            h.language = lang
            h.screen = { Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) { ComingContent(LocalDate.of(2026, 12, 31), 0, Formatter(false, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, Langs.all.first { it.tag == lang })), {}, Modifier.padding(20.dp)) } }
            see("coming_$lang")
        }
        File("build/screenshots").mkdirs()
        File("build/design").listFiles()!!.filter { it.name.startsWith("throw_") }.forEach { it.copyTo(File("build/screenshots", if (it.name.endsWith(".png")) it.name else it.name + ".png"), true) }
    }
}
