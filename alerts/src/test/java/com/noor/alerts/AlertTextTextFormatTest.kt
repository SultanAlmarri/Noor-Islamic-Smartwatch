package com.noor.alerts

import android.content.Context
import android.content.res.Configuration
import com.noor.prayer.Prayer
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
 * [Langs.of] choosing the language, writes exactly what the alerts' [AlertText] writes today for what it makes itself
 * (the prayer's name with Jumu'ah from the alerts' own resources, the time through java.time's patterns, numbers):
 * the app's language "en", "ar" or "" with the phone in English, Arabic or French, both digit sets, both clocks. The
 * sentences around them come from the alerts' resources and are not core's. Nothing uses TextFormat yet (step C will).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlertTextTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: AlertText wrote <$expected>, TextFormat <$actual>")
    }

    @Test fun textFormatWritesWhatAlertTextWrites() {
        val app = RuntimeEnvironment.getApplication()
        for (device in listOf("en", "ar", "fr")) {
            val loc = Locale.forLanguageTag(device)
            val context: Context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(loc) })
            for (language in listOf("en", "ar", "")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(false, true)) {
                for (zone in listOf("Asia/Dubai", "America/New_York", "Asia/Kolkata")) {
                    val config = SimPhone.DUBAI.copy(zoneId = zone, language = language, arabicDigits = arabicDigits, use24h = h24)
                    val old = AlertText(context, config)
                    val lang = Langs.of(config.language, context.resources.configuration.locales[0])
                    val new = TextFormat(lang, if (config.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, config.use24h, Words.of(lang)) // (0.34: Words.of: the built-in words for English and Arabic, the resources for the nine)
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
                }
            }
        }
        println("AlertTextTextFormatTest: AlertText compared over $compared cases")
        assertTrue(compared > 100_000)
    }
}
