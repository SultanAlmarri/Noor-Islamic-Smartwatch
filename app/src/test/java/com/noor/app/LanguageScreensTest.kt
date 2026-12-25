package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.settings.SettingsScreen
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.CalendarPicker
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.qibla.CompassAssessor
import com.noor.prayer.qibla.Qibla
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import com.noor.shared.compass.CompassReading
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * 0.34: the main screens in each of the languages added in 0.34 (docs/LANGUAGES_PLAN.md), drawn as [ScreenshotTest]
 * draws English and Arabic, to `build/screenshots-lang/<tag>/` for looking at: text cut off, overlapping, the wrong
 * direction, letters missing from the font. Which languages: `-Pnoor.langs=tr,ur` (or `all`); by default one per
 * kind of writing, the worst case of each (German for length, Russian, Urdu, Bengali). Software renders on a simulated
 * 412 dp phone, not photographs of a device.
 *
 * Also checked, in each language: no text of another of the app's alphabets (an Arabic word on a Turkish screen, a
 * Russian one on an Urdu screen...), apart from what is not language (the logo's name, the language list's names).
 * Latin letters are allowed everywhere: the texts not yet translated (and the hadith, which are never translated by
 * us: rule 7) fall back to their published English.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LanguageScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private enum class Screen { TODAY, TODAY_OTHER_DATE, CALENDAR, SETTINGS, QIBLA, ADHAN, ADHAN_FAJR, ALARM_EDIT, ALARM_RING, ADHAN_RING, ONBOARDING, CITIES, SHELL, SCENERY, PRIVACY }

    /** Wednesday 4 November 2026, 15:29:21 in Dubai: Asr is in progress, Maghrib is next (as [ScreenshotTest]). */
    private val now = ZonedDateTime.of(2026, 11, 4, 15, 29, 21, 0, ZoneId.of("Asia/Dubai")).toInstant()

    private fun todayUi(s: AppSettings, tables: com.noor.shared.geo.OfficialTimetables?, now: java.time.Instant): TodayUi {
        val place = PrayerProvider.place(s)!!
        val profile = PrayerProvider.profile(s, place)
        val cache = DayCache(tables)
        val state = Schedule.state(now, place.zone) { cache.get(s, place, profile, it) }
        return TodayUi(s, place, profile, PrayerProvider.authority(s, place), now, state, now.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
    }

    private fun reading(heading: Double) = CompassReading(
        trueHeadingDeg = heading, declinationDeg = 1.95, headingAccuracyDeg = 6.0, magnetometerStatus = 3,
        fieldMicroTesla = 44.0, expectedFieldMicroTesla = 44.0, tiltDeg = 2.0,
        assessment = CompassAssessor.assess(6.0, 3, 44.0, 44.0, 2.0), source = CompassReading.Source.ROTATION_VECTOR,
    )

    private fun languages(): List<Lang> {
        val asked = System.getProperty("noor.langs")?.trim().orEmpty()
        val news = Langs.shipped.filter { it != Langs.EN && it != Langs.AR }
        return when {
            asked.isEmpty() -> listOf(Langs.DE, Langs.RU, Langs.UR, Langs.BN)
            asked == "all" -> news
            else -> asked.split(',').mapNotNull { Langs.byTag(it) }
        }
    }

    @Test fun renderEveryLanguage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking {
            app.container.settings.setManualCity("dxb")
            app.container.settings.setOnboardingDone()
        }
        val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        var screen by mutableStateOf(Screen.TODAY)
        var theme by mutableStateOf(ThemeMode.DARK)
        var lang by mutableStateOf(Langs.EN)
        var clock by mutableStateOf(now)
        var hijriCalendar by mutableStateOf(false)
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val ctxBase = LocalContext.current
            val locale = Locale.forLanguageTag(lang.tag)
            val config = Configuration(ctxBase.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val ctx = ctxBase.createConfigurationContext(config)
            CompositionLocalProvider(
                com.noor.app.ui.components.LocalAmbientMotion provides false,
                LocalContext provides ctx,
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
            ) {
                val s = base.copy(theme = theme)
                val tables = app.container.timetables
                val u = todayUi(s, tables, clock)
                val cache = DayCache(tables)
                val sun = PrayerProvider.place(s)?.let { p ->
                    val e = com.noor.prayer.astro.SunPath.elevation(clock, p.point)
                    e to (com.noor.prayer.astro.SunPath.elevation(clock.plusSeconds(600), p.point) < e)
                }
                val words = com.noor.app.ui.components.uiWords()
                val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12, words)
                NoorTheme(theme, sun = sun) {
                    NoorBackground {
                        val pad = PaddingValues(top = 28.dp, bottom = 16.dp)
                        when (screen) {
                            Screen.TODAY -> TodayContent(u, pad, { cache.resolved(s, u.place!!, u.profile!!, it) }, {}, {}, {})
                            Screen.TODAY_OTHER_DATE -> TodayContent(u, pad, { cache.resolved(s, u.place!!, u.profile!!, it) }, {}, {}, {},
                                initialDate = LocalDate.of(2026, 12, 18))
                            Screen.CALENDAR -> androidx.compose.runtime.key(hijriCalendar) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(NoorTheme.colors.surface)) {
                                    CalendarPicker(LocalDate.of(2026, 12, 18), u.today!!, s.hijriAdjust, f, {}, Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                                        startHijri = hijriCalendar, moonAt = u.place?.let { it.point to it.zone })
                                }
                            } }
                            Screen.SETTINGS -> SettingsScreen(pad, {})
                            Screen.QIBLA -> {
                                val place = PrayerProvider.place(s)
                                val q = place?.let { Qibla.from(it.point) }
                                com.noor.app.ui.qibla.QiblaContent(PaddingValues(top = 28.dp, bottom = 24.dp + 82.dp + 16.dp),
                                    com.noor.app.ui.qibla.QiblaPlace(s, place, q), reading((q?.bearingDeg ?: 0.0) - 1.2), false, {})
                            }
                            Screen.ADHAN -> com.noor.app.ui.adhan.AdhanScreen(pad, {}, {}, {})
                            Screen.ADHAN_FAJR -> com.noor.app.ui.adhan.PrayerAlertScreen(pad, Prayer.FAJR, {}, {})
                            Screen.ALARM_EDIT -> com.noor.app.ui.adhan.AlarmScreen(pad, 0, {})
                            Screen.ALARM_RING -> {
                                // The alarm's words as the alerts write them, in this language.
                                val r = ctx.resources
                                val fajr = f.prayerName(Prayer.FAJR)
                                val minutes = r.getQuantityString(com.noor.alerts.R.plurals.noor_remind_minutes, 25, f.number(25))
                                com.noor.app.adhan.AdhanScreen(com.noor.alerts.AdhanService.Playing(
                                    r.getString(com.noor.alerts.R.string.noor_alarm_before, minutes, fajr), "$fajr ${f.timeText(5 * 60 + 12)} · Dubai",
                                    clock.toEpochMilli(), 2, r.getQuantityString(com.noor.alerts.R.plurals.noor_alarm_snooze_for, 10, f.number(10)),
                                    loop = true, snoozeMinutes = 10), {}, {}, {},
                                    clock = f.time(4 * 60 + 47), sun = -23.5 to false)
                            }
                            Screen.ADHAN_RING -> com.noor.app.adhan.AdhanScreen(com.noor.alerts.AdhanService.Playing(
                                ctx.getString(com.noor.alerts.R.string.noor_alert_title, f.prayerName(Prayer.MAGHRIB)), "${f.timeText(17 * 60 + 40)} · Dubai",
                                clock.toEpochMilli(), prayer = Prayer.MAGHRIB), {}, {}, {},
                                clock = f.time(17 * 60 + 40), sun = -1.0 to true)
                            Screen.ONBOARDING -> com.noor.app.ui.onboarding.OnboardingScreen(pad, {}, {})
                            Screen.CITIES -> com.noor.app.ui.location.LocationScreen(pad, {})
                            Screen.SCENERY -> com.noor.app.ui.settings.SceneryScreen(pad, {})
                            Screen.PRIVACY -> com.noor.app.ui.settings.PrivacyScreen(pad, {})
                            Screen.SHELL -> Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) { TodayContent(u, PaddingValues(top = 28.dp), { cache.resolved(s, u.place!!, u.profile!!, it) }, {}, {}, {}) }
                                NoorTabBar(Routes.PRAYERS, {}, fade = false)
                            }
                        }
                    }
                }
            }
        }
        val out = File("build/screenshots-lang")
        fun shot(name: String) {
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1500)
            rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            val dir = File(out, lang.tag).apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            checkLanguage("${lang.tag}/$name", lang)
        }
        for (l in languages()) {
            lang = l; theme = ThemeMode.DARK; clock = now; screen = Screen.TODAY
            // (The words core writes come from the language's resources: the prayer's name must be its own, not English,
            // once the language's strings_core.xml exists.)
            val w = CoreWords.of(app, l)
            translated[l.tag] = w.weekday(java.time.DayOfWeek.MONDAY) != "Monday" || l == Langs.EN
            shot("01_today_night")
            screen = Screen.TODAY_OTHER_DATE; shot("02_other_date_night")
            screen = Screen.CALENDAR; hijriCalendar = false; shot("03_calendar_night")
            hijriCalendar = true; shot("04_calendar_hijri_night"); hijriCalendar = false
            screen = Screen.TODAY; theme = ThemeMode.LIGHT; clock = now.plusSeconds(-6 * 3600L); shot("05_today_morning_day")
            clock = now; theme = ThemeMode.DARK
            screen = Screen.SHELL; shot("06_shell_night")
            screen = Screen.SETTINGS; shot("07_settings_night")
            screen = Screen.QIBLA; shot("08_qibla_night")
            screen = Screen.ADHAN; shot("09_adhan_night")
            screen = Screen.ADHAN_FAJR; shot("10_adhan_fajr_night")
            screen = Screen.ALARM_EDIT; rule.waitForIdle(); shot("11_alarm_new_night")
            screen = Screen.ALARM_RING; shot("12_alarm_ringing_night")
            screen = Screen.ADHAN_RING; shot("13_adhan_ringing_maghrib")
            screen = Screen.ONBOARDING; shot("14_onboarding")
            screen = Screen.CITIES; shot("15_cities_night")
            screen = Screen.SCENERY; shot("16_scenery_night")
            screen = Screen.PRIVACY; shot("17_privacy_night")
        }
        File(out, "translated.txt").writeText(translated.entries.joinToString("\n") { "${it.key}: core words ${if (it.value) "translated" else "NOT translated (English fallback)"}" })
        assertTrue("Text of another alphabet:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private val translated = linkedMapOf<String, Boolean>()
    private val problems = mutableListOf<String>()

    private val scripts = mapOf(
        "Arabic" to Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]"),
        "Cyrillic" to Regex("[\\u0400-\\u04FF]"),
        "Bengali" to Regex("[\\u0980-\\u09FF]"),
    )

    /** What may stand in another alphabet on any screen: the app's name in Arabic (the logo), the language list's names. */
    private val allowed = listOf("منهاد", "العربية", "٠١٢٣") + Langs.shipped.map { it.autonym }

    private fun checkLanguage(name: String, l: Lang) {
        val own = when (l.script) {
            com.noor.prayer.text.Script.ARABIC -> "Arabic"; com.noor.prayer.text.Script.CYRILLIC -> "Cyrillic"
            com.noor.prayer.text.Script.BENGALI -> "Bengali"; else -> null
        }
        val texts = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)
        }.distinct()
        for (t in texts) {
            val cleaned = allowed.fold(t) { acc, w -> acc.replace(w, "") }
            for ((script, re) in scripts) if (script != own && re.containsMatchIn(cleaned)) problems += "$name: $script in \"$t\""
        }
    }
}
