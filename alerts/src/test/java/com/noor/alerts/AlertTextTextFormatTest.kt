package com.noor.alerts

import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * 0.34 step A (docs/LANGUAGES_PLAN.md 2.13): core's new [TextFormat], with its built-in English and Arabic words and
 * [Langs.of] choosing the language, writes exactly what the alerts' 0.33 `AlertText` wrote for what it makes itself
 * (the prayer's name with Jumu'ah from the alerts' own resources, the time through java.time's patterns, numbers):
 * the app's language "en", "ar" or "" with the phone in English, Arabic or French, both digit sets, both clocks.
 *
 * Step C: `AlertText` is now on [Langs] and [TextFormat], so the comparison is with [AlertText033], a frozen copy of
 * 0.33's class, against both TextFormat and the new [AlertText] (every sentence it makes from the module's resources
 * too), plus the sound library's names and the notification categories' language. One method: Robolectric starts a
 * process per test class here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlertTextTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: 0.33's AlertText wrote <$expected>, now <$actual>")
    }

    @Test fun textFormatWritesWhatAlertTextWrites() {
        val app = RuntimeEnvironment.getApplication()
        for (device in listOf("en", "ar", "fr")) {
            val loc = Locale.forLanguageTag(device)
            val context: Context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(loc) })
            for (language in listOf("en", "ar", "")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(false, true)) {
                for (zone in listOf("Asia/Dubai", "America/New_York", "Asia/Kolkata")) {
                    val config = SimPhone.DUBAI.copy(zoneId = zone, language = language, arabicDigits = arabicDigits, use24h = h24)
                    val old = AlertText033(context, config)
                    val lang = Langs.of(config.language, context.resources.configuration.locales[0])
                    val new = TextFormat(lang, if (config.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, config.use24h, Words.builtIn(lang))
                    val tag = "device=$device lang=$language digits=$arabicDigits h24=$h24 $zone"
                    same(old.arabic, new.lang.rtl) { "$tag arabic" }
                    for (p in Prayer.entries) for (k in 0L..6L) {
                        val date = LocalDate.of(2026, 11, 2).plusDays(k)
                        same(old.prayer(p, date), new.prayer(p, date)) { "$tag prayer($p, $date)" }
                    }
                    val start = Instant.parse("2026-11-03T18:00:00Z")
                    for (k in 0 until 24 * 60) {
                        val at = start.plusSeconds(k * 60L + (k * 13) % 60)
                        same(old.time(at), new.clock(at, config.zone)) { "$tag time($at)" }
                    }
                    for (n in (-10..1500) + listOf(10_000, 123_456, Int.MAX_VALUE)) same(old.number(n), new.number(n)) { "$tag number($n)" }

                    // Step C: the new AlertText itself, every function.
                    faces(old, AlertText(context, config), config.zone, tag)
                    // A place with no Arabic name, and no place at all.
                    faces(AlertText033(context, config.copy(placeAr = null)), AlertText(context, config.copy(placeAr = null)), config.zone, "$tag no placeAr")
                    faces(AlertText033(context, config.copy(placeEn = "", placeAr = null)), AlertText(context, config.copy(placeEn = "", placeAr = null)), config.zone, "$tag no place")
                }
                // 0.34: a language this module does not ship ("tr" from a newer phone) reads as 0.33 read it: as "".
                for (later in listOf("tr", "ur", "in", "fa")) {
                    val config = SimPhone.DUBAI.copy(language = later, arabicDigits = arabicDigits, use24h = h24)
                    faces(AlertText033(context, config.copy(language = "")), AlertText(context, config), config.zone, "device=$device lang=$later")
                }
            }
        }
        sounds()
        channels()
        println("AlertTextTextFormatTest: 0.33's AlertText compared over $compared cases")
        assertTrue(compared > 300_000)
    }

    private fun faces(old: AlertText033, new: AlertText, zone: java.time.ZoneId, tag: String) {
        same(old.arabic, new.lang == Langs.AR) { "$tag lang" }
        same(old.ctx.resources.configuration.locales[0], new.ctx.resources.configuration.locales[0]) { "$tag ctx locale" }
        same(old.place, new.place) { "$tag place" }
        same(old.string(R.string.noor_alert_title_sunrise), new.string(R.string.noor_alert_title_sunrise)) { "$tag string" }
        val start = Instant.parse("2026-11-03T18:00:00Z")
        for (k in 0 until 24 * 60 step 17) {
            val at = start.plusSeconds(k * 60L)
            same(old.time(at), new.time(at)) { "$tag time($at)" }
            for (p in Prayer.entries) same(old.body(p, at), new.body(p, at)) { "$tag body($p, $at)" }
        }
        for (p in Prayer.entries) for (k in 0L..6L) {
            val date = LocalDate.of(2026, 11, 2).plusDays(k)
            same(old.prayer(p, date), new.prayer(p, date)) { "$tag prayer($p, $date)" }
            same(old.title(p, date), new.title(p, date)) { "$tag title($p, $date)" }
            for (m in listOf(0, 1, 2, 3, 5, 10, 11, 15, 20, 30, 45, 60, 99, 100, 101, 120)) {
                same(old.reminderTitle(p, date, m), new.reminderTitle(p, date, m)) { "$tag reminderTitle($p, $date, $m)" }
                same(old.afterTitle(p, date, m), new.afterTitle(p, date, m)) { "$tag afterTitle($p, $date, $m)" }
            }
            for (minutes in listOf(1, 2, 3, 10, 11, 25, 59, 60, 61, 90, 120, 125, 180, 600, 659, 1440)) for (after in listOf(false, true)) for (label in listOf("", "Wake up", "قيام")) {
                val a = PrayerAlarm(1, p, minutes, after, label = label)
                same(old.alarmRelation(a, date), new.alarmRelation(a, date)) { "$tag alarmRelation($a)" }
                same(old.alarmTitle(a, date), new.alarmTitle(a, date)) { "$tag alarmTitle($a)" }
                same(old.alarmBody(a, date, start), new.alarmBody(a, date, start)) { "$tag alarmBody($a)" }
            }
        }
        for (m in 0..130) same(old.snoozeLabel(m), new.snoozeLabel(m)) { "$tag snoozeLabel($m)" }
        for (n in -10..2000) same(old.number(n), new.number(n)) { "$tag number($n)" }
    }

    /** The sound library's names: by [com.noor.prayer.text.Lang] now, by the Boolean in 0.33 (kept for the phone), the same. */
    private fun sounds() {
        // The phone's and the watch's catalogues (this module bundles none).
        val entries = listOf("../app/src/main/assets/sounds/library.json", "../wear/src/main/assets/sounds/library.json")
            .flatMap { SoundLibrary.parse(java.io.File(it).readText()) }
        assertTrue(entries.size > 10)
        for (e in entries) for (arabic in listOf(false, true)) {
            val lang = if (arabic) Langs.AR else Langs.EN
            // 0.33's four functions, as they were written.
            same(if (arabic) e.titleAr else e.titleEn, e.title(lang)) { "${e.id} title($arabic)" }
            same(if (arabic) e.noteAr ?: e.noteEn else e.noteEn, e.note(lang)) { "${e.id} note($arabic)" }
            same(if (arabic) e.placeAr ?: e.placeEn else e.placeEn, e.place(lang)) { "${e.id} place($arabic)" }
            same(if (arabic) e.countryAr ?: e.countryEn else e.countryEn, e.country(lang)) { "${e.id} country($arabic)" }
            same(e.title(lang), e.title(arabic)) { "${e.id} title(Boolean)" }
            same(e.note(lang), e.note(arabic)) { "${e.id} note(Boolean)" }
            same(e.place(lang), e.place(arabic)) { "${e.id} place(Boolean)" }
            same(e.country(lang), e.country(arabic)) { "${e.id} country(Boolean)" }
        }
        // Any other language: the English (the library has only English and Arabic).
        for (e in entries) for (l in Langs.all - Langs.AR) same(e.titleEn, e.title(l)) { "${e.id} title($l)" }
    }

    /** The notification categories' names follow the app's language exactly as 0.33 chose it ("ar" and "en" only). */
    private fun channels() {
        val app = RuntimeEnvironment.getApplication() as TestHostApp
        val nm = app.getSystemService(NotificationManager::class.java)
        for (device in listOf("en", "ar", "fr")) {
            val loc = Locale.forLanguageTag(device)
            val context: Context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(loc) })
            // (The host gives Locale.getLanguage(): lower case, no region.)
            for (language in listOf(null, "", "en", "ar", "fr", "tr", "in", "id", "ur", "fa")) {
                app.language = language
                AlertNotifications.ensureChannels(context)
                // 0.33's choice, as written there.
                val t = language?.takeIf { it == "ar" || it == "en" }?.let { lang ->
                    context.applicationContext.createConfigurationContext(
                        Configuration(context.resources.configuration).also { it.setLocale(Locale(lang)) })
                } ?: context.applicationContext
                val expected = t.getString(R.string.noor_channel_adhan)
                same(expected, nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN).name.toString()) { "channel device=$device lang=$language" }
            }
        }
        app.language = null
    }
}
