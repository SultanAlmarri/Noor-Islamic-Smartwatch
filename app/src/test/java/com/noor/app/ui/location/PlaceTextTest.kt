package com.noor.app.ui.location

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * 0.25, second review: how place names and time zones are written on the location pages. Names romanised from the
 * Arabic script are shown in plain letters in English, and every other name exactly as it is (its marks are its own
 * language's letters); a typed filter matches a name in both forms. The time zone is its name and "UTC+4".
 */
class PlaceTextTest {
    @Test fun romanisedNamesAreShownInPlainLetters() {
        assertEquals("Harat al Bab wa ash Shamiyah", PlaceText.en("Ḩārat al Bāb wa ash Shāmīyah", "SA"))
        assertEquals("Abu Hayl", PlaceText.en("Abū Hayl", "AE"))
        assertEquals("Ad Daghayah", PlaceText.en("Aḑ Ḑaghāyah", "AE"))
        assertEquals("Al Baharnah", PlaceText.en("Al Baḩārnah", "AE"))
        assertEquals("Al Usbij", PlaceText.en("Al ‘Usbij", "AE"))
        assertEquals("Ras al Khaymah", PlaceText.en("Ra’s al Khaymah", "AE"))
        assertEquals("Fes", PlaceText.en("Fès", "MA"))
        assertEquals("Al Bada'a", PlaceText.en("Al Bada'a", "AE")) // a plain apostrophe is the name's own spelling
        assertEquals("Dubai Marina", PlaceText.en("Dubai Marina", "AE"))
    }

    @Test fun otherLanguagesKeepTheirLetters() {
        for ((name, cc) in listOf("São Paulo" to "BR", "Zürich" to "CH", "İstanbul" to "TR", "Kraków" to "PL", "Mar’yanovka" to "RU",
            "Yong’an" to "CN", "Malmö" to "SE", "Ḩārat" to null)) assertEquals(name, PlaceText.en(name, cc))
    }

    @Test fun aFilterMatchesBothForms() {
        assertEquals(PlaceText.key("Al Usbij"), PlaceText.key("Al ‘Usbij"))
        assertTrue(PlaceText.key("Abū Hayl").contains(PlaceText.key("abu hayl")))
        assertTrue(PlaceText.key("Ra’s al Khaymah").contains(PlaceText.key("Ras al")))
    }

    @Test fun theTimeZoneAsPeopleWriteIt() {
        val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val lrm = "‎"
        assertEquals("+4", utcOffset(4 * 3600, en))
        assertEquals("+5:30", utcOffset(5 * 3600 + 1800, en))
        assertEquals("+5:45", utcOffset(5 * 3600 + 2700, en))
        assertEquals("-3:30", utcOffset(-(3 * 3600 + 1800), en))
        assertEquals("", utcOffset(0, en))
        assertEquals("$lrm+٣$lrm", utcOffset(3 * 3600, Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)))
        // (In Arabic the offset is kept left to right; in English it needs no mark.) The name without the database's id.
        val (name, offset) = zoneText("Asia/Riyadh", com.noor.prayer.text.Langs.EN, en, Instant.parse("2026-11-22T12:00:00Z"))
        assertEquals("Arabian Standard Time", name)
        assertEquals("+3", offset)
        val (dubai, _) = zoneText("Asia/Dubai", com.noor.prayer.text.Langs.EN, en, Instant.parse("2026-11-22T12:00:00Z"))
        assertTrue(dubai!!, '/' !in dubai && "Dubai" !in dubai)
    }

    /** (0.32 bug hunt) Coordinates in Arabic: with Arabic-Indic digits the Arabic decimal separator, never a point. */
    @Test fun arabicCoordinatesUseTheArabicDecimalSeparator() {
        val p = com.noor.prayer.GeoPoint(25.2048, 55.2708)
        val indic = arabicCoords(p, Numerals.ARABIC_INDIC)
        assertTrue(indic, "٢٥٫٢٠٤٨٠‎°" in indic && "٥٥٫٢٧٠٨٠‎°" in indic && '.' !in indic)
        // The degree sign to the right of each number as laid out (a sentence read right to left).
        assertTrue(com.noor.app.FormatterTest.visualRtl(indic), "٢٥٫٢٠٤٨٠°" in com.noor.app.FormatterTest.visualRtl(indic))
        val western = arabicCoords(p, Numerals.WESTERN)
        assertTrue(western, "25.20480°" in western && "55.27080°" in western)
    }
    /**
     * (0.33) The lists' filters make their patterns once and fold the typed filter once for a list, instead of at every
     * call: the same answers as 0.32's code, which is written out here again, for names of every kind (Arabic script,
     * romanised Arabic, other languages' letters, apostrophes of every sort, runs of spaces) against filters of every
     * kind.
     */
    @Test fun theFiltersAnswerAs032Did() {
        fun oldEn(name: String, countryCode: String?): String {
            val romanised = setOf("AE", "SA", "QA", "BH", "KW", "OM", "YE", "IQ", "SY", "JO", "LB", "PS", "IL", "EG", "LY", "TN", "DZ", "MA", "MR", "SD", "SO", "DJ", "KM", "IR", "AF")
            if (countryCode?.uppercase() !in romanised || name.all { it.code < 128 }) return name
            val marks = charArrayOf('‘', '’', 'ʿ', 'ʾ', 'ʼ', 'ʻ', '`', '´')
            val plain = Regex("\\p{M}+").replace(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD), "")
                .filterNot { it in marks }.replace(Regex(" {2,}"), " ").trim()
            return java.text.Normalizer.normalize(plain, java.text.Normalizer.Form.NFC).ifBlank { name }
        }
        fun oldKey(t: String): String = com.noor.prayer.geo.WorldPlaces.fold(t).replace("'", "").replace(Regex(" {2,}"), " ")
        fun oldMatches(p: com.noor.prayer.geo.WorldPlaces.Place, filter: String): Boolean {
            val f = oldKey(filter.trim())
            if (f.isEmpty()) return true
            return oldKey(p.name).contains(f) || oldKey(oldEn(p.name, p.countryCode)).contains(f) || p.nameAr?.let { oldKey(it).contains(f) } == true
        }
        val names = listOf(
            "Ḩārat al Bāb wa ash Shāmīyah" to "حارة الباب والشامية", "Abū Hayl" to "أبو هيل", "Al ‘Usbij" to "العصبج", "Ra’s al Khaymah" to "رأس الخيمة",
            "Dubai  Marina" to "مرسى دبي", "Al Bada'a" to "البدع", "São Paulo" to null, "Zürich" to null, "İstanbul" to "إسطنبول", "Mar’yanovka" to null,
            "Al  ‘Ayn   al Fāyḑah" to "العين الفايضة", "Makkah al Mukarramah" to "مكة المكرمة", "‘Ajmān" to "عجمان", "Umm al Qaywayn" to "أمّ القيوين", "A" to "ا", "" to null,
        )
        val countries = listOf("AE", "SA", "BR", "CH", "TR", "RU", "ae", "XX")
        val filters = listOf("", " ", "al", "Al Usbij", "al ‘usbij", "al 'usbij", "ras al", "Ra’s", "abu  hayl", "ABU HAYL", "sao", "são", "zur", "ist", "مكه", "مكة", "أبو", "ابو هيل",
            "العين", "al ayn al", "al  ayn", "x", "'", "  marina ", "ajman", "‘ajmān", "qaywayn", "القيوين")
        var compared = 0
        for ((i, n) in names.withIndex()) for (cc in countries) {
            val (name, ar) = n
            assertEquals("en($name, $cc)", oldEn(name, cc), PlaceText.en(name, cc))
            assertEquals("key($name)", oldKey(name), PlaceText.key(name))
            val place = com.noor.prayer.geo.WorldPlaces.Place(i, name, ar, com.noor.prayer.GeoPoint(0.0, 0.0), cc, "01", "", null, 0, "UTC", false)
            for (f in filters) {
                assertEquals("matches($name, $cc, \"$f\")", oldMatches(place, f), PlaceText.matches(place, f))
                // (As the areas' list now asks: the filter folded once for the whole list.)
                if (f.isNotBlank()) assertEquals("matchesKey($name, $cc, \"$f\")", oldMatches(place, f), PlaceText.matchesKey(place, PlaceText.key(f.trim())))
                compared++
            }
        }
        assertTrue(compared > 3000)
    }
}
