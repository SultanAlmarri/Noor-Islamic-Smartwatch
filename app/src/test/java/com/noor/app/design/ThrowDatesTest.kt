package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.*
import com.noor.app.util.Formatter
import com.noor.prayer.Schedule
import com.noor.prayer.calendar.IslamicCalendar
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class ThrowDatesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun draw() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val h = RenderHarness(rule); val zone = ZoneId.of("Asia/Dubai")
        var page by mutableStateOf("home"); var lang by mutableStateOf(Langs.DE)
        val day = LocalDate.of(2027, 2, 10)
        h.clock = ZonedDateTime.of(day, LocalTime.of(21, 0), zone).toInstant()
        h.screen = { pad ->
            key(page, lang) {
                val f = Formatter(lang == Langs.AR, h.settings.numerals, h.settings.timeFormat, CoreWords.of(app, lang))
                when (page) {
                    "home" -> {
                        val s = h.settings; val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(app.container.timetables)
                        val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
                        TodayContent(TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, day, refreshing = false, lastRefresh = null), pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
                    }
                    "calendar" -> Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) {
                        CalendarPicker(IslamicCalendar.gregorian(1448, 9, 10)!!, day, 0, f, {}, Modifier.padding(horizontal = 12.dp, vertical = 40.dp), startHijri = true, onTimetable = {}, onOpenDay = {}, onComing = {})
                    }
                    else -> Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) { ComingContent(day, 0, f, onOpen = {}, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 28.dp)) }
                }
            }
        }
        h.start()
        val out = File("build/screenshots").apply { mkdirs() }
        for (l in listOf(Langs.DE, Langs.ES, Langs.RU, Langs.TR, Langs.BN)) for (p in listOf("home", "calendar", "coming")) {
            lang = l; h.language = l.tag; page = p
            h.shot("throw_dates_${p}_${l.tag}")
            File("build/design/throw_dates_${p}_${l.tag}.png").copyTo(File(out, "throw_dates_${p}_${l.tag}.png"), overwrite = true)
        }
    }
}
