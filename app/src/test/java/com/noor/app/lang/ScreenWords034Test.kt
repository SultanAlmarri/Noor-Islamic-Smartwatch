package com.noor.app.lang

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.data.WorldStore
import com.noor.app.ui.location.arabicCoords
import com.noor.app.ui.location.zoneText
import com.noor.app.ui.timetable.MonthWords
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.util.Formatter
import com.noor.app.util.legacyArabic
import com.noor.app.util.pick
import com.noor.app.util.readsArabicData
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriMonth
import com.noor.prayer.text.Langs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

/**
 * 0.34 step E: the texts the phone's screens built by hand from `arabic` until 0.33 are now asked of the language
 * ([com.noor.prayer.text.Lang], its words and the [Formatter]); in English and Arabic they must read exactly as before.
 * Each is held here to a frozen copy of its 0.33 code, over every case it can meet (all the months of the timetable's
 * years, every country, every time zone, the places' names, coordinates). The picture tests (ScreenshotTest and the
 * design renders) were also compared before and after, pixel by pixel (docs/LANG_034_NOTES.md, step E).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenWords034Test {
    private var compared = 0
    private fun same(expected: Any?, actual: Any?, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: 0.33 wrote <$expected>, 0.34 <$actual>")
    }

    @Test fun theScreensWordsAreAs033() {
        for (arabic in listOf(false, true)) for (numerals in Numerals.entries) {
            val old = Formatter033(arabic, numerals, TimeFormat.H12)
            val f = Formatter(if (arabic) Langs.AR else Langs.EN, numerals, TimeFormat.H12)
            val tag = "ar=$arabic $numerals"
            // The timetable's titles and spans (MonthWords), every Gregorian month of 2024-2032 and Hijri month of 1445-1455.
            for (adjust in listOf(-1, 0, 1)) {
                for (y in 2024..2032) for (m in 1..12) {
                    val tm = TableMonth.Gregorian(YearMonth.of(y, m))
                    same(MonthWords033.title(tm, old), MonthWords.title(tm, f)) { "$tag title $tm" }
                    same(MonthWords033.span(tm, adjust, old), MonthWords.span(tm, adjust, f)) { "$tag span $tm $adjust" }
                }
                for (y in 1445..1455) for (m in 1..12) {
                    val tm = TableMonth.Hijri(HijriMonth(y, m))
                    same(MonthWords033.title(tm, old), MonthWords.title(tm, f)) { "$tag title $tm" }
                    same(MonthWords033.span(tm, adjust, old), MonthWords.span(tm, adjust, f)) { "$tag span $tm $adjust" }
                }
            }
            for (y in 1445..1455) for (m in 1..12) HijriMonth(y, m).let { hm -> same(MonthWords033.hijri(hm, old), MonthWords.hijri(hm, f)) { "$tag hijri $hm" } }
            // The Moon's size: arcminutes with the language's decimal mark after Arabic-Indic digits.
            var m = 28.0
            while (m < 36.0) {
                val s033 = old.digits(String.format(Locale.US, "%.1f", m)).let { if (arabic && it.any { ch -> ch in '٠'..'٩' }) it.replace('.', '٫') else it }
                val s034 = f.digits(String.format(Locale.US, "%.1f", m)).let { if (it.any { ch -> ch in '٠'..'٩' }) it.replace('.', f.words.decimalMark) else it }
                same(s033, s034) { "$tag arcminutes $m" }
                m += 0.05
            }
        }
        // Countries: every ISO code, and Israel and Palestine named Palestine (rule 9).
        for (cc in Locale.getISOCountries().toList() + listOf("IL", "PS", "XK", "")) for (arabic in listOf(false, true)) {
            same(countryName033(cc, arabic), WorldStore.countryName(cc, if (arabic) Langs.AR else Langs.EN)) { "country $cc ar=$arabic" }
        }
        // Time zones: every zone the JVM knows, the name in the language (or none), and the offset.
        val now = Instant.parse("2026-11-22T12:00:00Z")
        val summer = Instant.parse("2026-07-01T12:00:00Z")
        for (z in ZoneId.getAvailableZoneIds().sorted()) for (arabic in listOf(false, true)) for (at in listOf(now, summer)) {
            val f = Formatter(if (arabic) Langs.AR else Langs.EN, Numerals.ARABIC_INDIC, TimeFormat.H12)
            same(zoneName033(z, arabic, at), zoneText(z, f.lang, f, at).first) { "zone $z ar=$arabic $at" }
        }
        // Coordinates in Arabic, both digits.
        for (lat in listOf(-89.99999, -33.5, 0.0, 25.2048, 89.0)) for (lon in listOf(-179.5, -0.00001, 0.0, 55.2708, 179.99)) for (numerals in Numerals.entries) {
            val p = GeoPoint(lat, lon)
            same(arabicCoords033(p, numerals), arabicCoords(p, numerals)) { "coords $p $numerals" }
        }
        // Data held in English and Arabic only (places, methods, sounds): `place.nameAr ?: place.nameEn` in Arabic, the
        // English otherwise, as 0.33's `if (ar) x.nameAr ?: x.nameEn else x.nameEn` (and `if (ar) x.nameAr else x.nameEn`).
        for (ar in listOf<String?>(null, "دبي")) for (en in listOf<String?>(null, "Dubai")) {
            same(ar ?: en, Langs.AR.pick(en, ar)) { "pick AR $en $ar" }
            same(en, Langs.EN.pick(en, ar)) { "pick EN $en $ar" }
        }
        assertTrue(Langs.AR.readsArabicData && !Langs.EN.readsArabicData && Langs.AR.legacyArabic && !Langs.EN.legacyArabic)
        println("ScreenWords034Test: $compared cases compared")
        assertTrue(compared > 10_000)
    }

    /** 0.33's MonthWords (ui/timetable/Timetable.kt), frozen. */
    private object MonthWords033 {
        private const val DASH = " – "
        fun title(m: TableMonth, f: Formatter033): String = when (m) {
            is TableMonth.Gregorian -> f.monthYear(m.month)
            is TableMonth.Hijri -> hijri(m.month, f)
        }
        fun hijri(m: HijriMonth, f: Formatter033): String = "${if (f.arabic) m.nameAr else m.nameEn} ${f.number(m.year)} ${era(f)}"
        fun era(f: Formatter033): String = if (f.arabic) "هـ" else "AH"
        fun span(m: TableMonth, adjust: Int, f: Formatter033): String {
            val dates = m.dates(adjust)
            if (dates.isEmpty()) return ""
            val a = dates.first(); val b = dates.last()
            return when (m) {
                is TableMonth.Gregorian -> {
                    val ha = HijriMonth.of(a, adjust); val hb = HijriMonth.of(b, adjust)
                    fun name(h: HijriMonth) = if (f.arabic) h.nameAr else h.nameEn
                    when {
                        ha == hb -> hijri(ha, f)
                        ha.year == hb.year -> name(ha) + DASH + hijri(hb, f)
                        else -> "${name(ha)} ${f.number(ha.year)}" + DASH + hijri(hb, f)
                    }
                }
                is TableMonth.Hijri -> {
                    fun dayMonth(d: LocalDate) = "${f.number(d.dayOfMonth)} ${f.monthName(d.month)}"
                    if (a.year == b.year) dayMonth(a) + DASH + f.gregorianDate(b) else f.gregorianDate(a) + DASH + f.gregorianDate(b)
                }
            }
        }
    }

    /** 0.33's WorldStore.countryName, frozen. */
    private fun countryName033(code: String, arabic: Boolean): String {
        val cc = com.noor.prayer.geo.Flags.displayCountry(code) ?: code
        if (cc == "PS") return if (arabic) "فلسطين" else "Palestine"
        return Locale("", cc).getDisplayCountry(if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH).ifBlank { code }
    }

    /** 0.33's zoneText's name, frozen. */
    private fun zoneName033(zoneId: String, ar: Boolean, now: Instant): String? {
        val zone = ZoneId.of(zoneId)
        val tz = java.util.TimeZone.getTimeZone(zone)
        return tz.getDisplayName(zone.rules.isDaylightSavings(now), java.util.TimeZone.LONG, if (ar) Locale.forLanguageTag("ar") else Locale.ENGLISH)
            .takeIf { it.isNotBlank() && !it.startsWith("GMT") && !(ar && it.any { c -> c in 'A'..'z' }) }
    }

    /** 0.33's arabicCoords, frozen. */
    private fun arabicCoords033(p: GeoPoint, numerals: Numerals): String {
        val f = Formatter033(true, numerals, TimeFormat.H24)
        fun sep(s: String) = if (numerals == Numerals.ARABIC_INDIC) s.replace('.', '٫') else s
        fun n(v: Double) = "‎" + sep(f.digits("%.5f".format(Locale.ROOT, kotlin.math.abs(v)))) + f.bidiJoin + "°‎"
        return n(p.latitude) + " " + (if (p.latitude >= 0) "ش" else "ج") + "، " + n(p.longitude) + " " + (if (p.longitude >= 0) "ق" else "غ")
    }
}
