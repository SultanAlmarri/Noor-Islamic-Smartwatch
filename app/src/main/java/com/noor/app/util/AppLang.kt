package com.noor.app.util

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Words
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 0.34 step E (docs/LANGUAGES_PLAN.md 2.12 point 1): the one place the phone app asks which language it is in. Until
 * 0.33 each screen asked `isArabicUi()` (the configuration's language is "ar") and carried the Boolean along; now it
 * asks for a [Lang] here and puts the question it means to it: `rtl` (direction, order), `cased` (capitals), `joined`
 * (letter-spacing, cutting words short), `script` (fonts and sizes), and the [Formatter]'s words and digits.
 *
 * Every answer goes through [Langs.of] among the languages Minhad ships (today English and Arabic), so it answers
 * exactly as `isArabicUi()` did: Arabic for a configuration in Arabic ("ar", "ar-AE"...), English for any other.
 * (The widgets and the countdown notification still take the Boolean: plan step F.)
 */
object AppLang {
    /**
     * The language a screen is in: the one Android resolved the app's resources in ([config]'s first locale: the
     * app's language setting, applied with `AppCompatDelegate.setApplicationLocales`, or the phone's own when the
     * setting follows the phone), so that its words and the [Formatter]'s are always in one language.
     */
    fun of(config: Configuration): Lang = of(config.locales[0])

    fun of(locale: Locale?): Lang = Langs.of(locale?.language, locale ?: Locale.ROOT)

    /**
     * Outside a screen (a view model's message): the app's language setting as `AppCompatDelegate` holds it, else
     * (the setting follows the phone) the process's default locale.
     */
    fun current(): Lang {
        val app = AppCompatDelegate.getApplicationLocales()
        return Langs.of(if (app.isEmpty) null else app[0]?.language, Locale.getDefault())
    }

    private val words = ConcurrentHashMap<String, Words>()

    /** The words the app shows in [lang] (see [PlatformCalendarWords]). */
    fun words(lang: Lang): Words = words.getOrPut(lang.tag) { PlatformCalendarWords(Words.builtIn(lang), lang.locale) }
}

/** The [Locale] of a language, for the platform's own tables (week, collation, time-zone and country names). */
val Lang.locale: Locale get() = if (this == Langs.EN) Locale.ENGLISH else Locale.forLanguageTag(tag)

/**
 * Data that exists in English and Arabic only (place names, the methods' and authorities' names, the sound library's
 * titles, the Hijri months' and Islamic days' fields of `core`'s data...): true when the Arabic field is the one to
 * show. A language added later shows the English field until its data has a field of its own (plan 2.11).
 */
val Lang.readsArabicData: Boolean get() = this == Langs.AR

/** The English or the Arabic form of data held in those two only (see [readsArabicData]): `place.nameAr ?: place.nameEn`. */
fun <T> Lang.pick(en: T, ar: T?): T = if (readsArabicData && ar != null) ar else en

/**
 * Only for the code not yet moved onto [Lang] (plan step F: the widgets, the countdown notification), which still
 * takes 0.33's Boolean `arabic`: the same answer `isArabicUi()` gave.
 */
val Lang.legacyArabic: Boolean get() = this == Langs.AR

/**
 * The words the phone shows: `core`'s built-in ones for [lang] ([base]), with the names of the Gregorian months and
 * the weekdays taken from the platform's tables in [locale], exactly as 0.33's `Formatter` took them
 * (`getDisplayName`): on a phone those are Android's ICU tables, which can differ from the JDK's that the tests see,
 * and English and Arabic must read on every phone as they read in 0.33 (step A's caution). What is taken from where:
 *
 * - a weekday: the platform's full name; short, the language's own short name where it has one ("Mon": 0.33 took the
 *   platform's and cut it to three letters, which leaves the same three letters), else the full name (Arabic);
 * - a month alone: the platform's stand-alone name (its format name if a table writes the stand-alone one as a number);
 *   in a date, the platform's format name; short, the platform's short name where the language has short names
 *   ("Nov"), else as above (Arabic).
 *
 * A language added later gets its names from its resources instead (plan 2.12 point 2); switching English and Arabic
 * to the built-in tables too is one line here, once an emulator photograph shows them equal on a phone.
 */
class PlatformCalendarWords(private val base: Words, private val locale: Locale) : Words by base {
    private val shortWeekdays = DayOfWeek.entries.any { base.weekday(it, short = true) != base.weekday(it, short = false) }
    private val shortMonths = Month.entries.any { base.month(it, inDate = false, short = true) != base.month(it, inDate = false, short = false) }

    override fun weekday(d: DayOfWeek, short: Boolean): String =
        if (short && shortWeekdays) base.weekday(d, short = true) else d.getDisplayName(TextStyle.FULL, locale)

    override fun month(m: Month, inDate: Boolean, short: Boolean): String = when {
        short && shortMonths -> m.getDisplayName(TextStyle.SHORT, locale)
        inDate && !short -> m.getDisplayName(TextStyle.FULL, locale)
        else -> m.getDisplayName(TextStyle.FULL_STANDALONE, locale).let { if (it.firstOrNull()?.isDigit() == true) m.getDisplayName(TextStyle.FULL, locale) else it }
    }

    override fun equals(other: Any?): Boolean = other is PlatformCalendarWords && other.base == base && other.locale == locale
    override fun hashCode(): Int = base.hashCode() * 31 + locale.hashCode()
}
