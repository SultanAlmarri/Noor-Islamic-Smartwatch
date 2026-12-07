package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.DateWindow
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DateNavigationTest {
    @Test fun windowCoversFifteenFullYears() {
        assertEquals(LocalDate.of(2021, 1, 1), DateWindow.dateOf(0))
        assertEquals(LocalDate.of(2035, 12, 31), DateWindow.dateOf(DateWindow.pageCount - 1))
        assertEquals(5478, DateWindow.pageCount) // 2021-2035 inclusive, with leap days 2024, 2028, 2032
    }

    @Test fun everyPageMapsToItsDateAndBack() {
        var d = DateWindow.FIRST
        var page = 0
        while (d <= DateWindow.LAST) {
            assertEquals(page, DateWindow.pageOf(d))
            assertEquals(d, DateWindow.dateOf(page))
            d = d.plusDays(1); page++
        }
    }

    @Test fun datesOutsideAreClamped() {
        assertEquals(0, DateWindow.pageOf(LocalDate.of(1999, 5, 5)))
        assertEquals(DateWindow.pageCount - 1, DateWindow.pageOf(LocalDate.of(2099, 1, 1)))
        assertFalse(LocalDate.of(2020, 12, 31) in DateWindow)
        assertTrue(LocalDate.of(2028, 2, 29) in DateWindow)
    }

    @Test fun fridayDhuhrIsJumuah() {
        val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val ar = Formatter(true, Numerals.WESTERN, TimeFormat.H12)
        val friday = LocalDate.of(2026, 11, 13); val thursday = friday.minusDays(1)
        assertEquals("Jumu’ah", en.prayerName(Prayer.DHUHR, friday))
        assertEquals("الجمعة", ar.prayerName(Prayer.DHUHR, friday))
        assertEquals("Dhuhr", en.prayerName(Prayer.DHUHR, thursday))
        assertEquals("Asr", en.prayerName(Prayer.ASR, friday))
        // Each language shows only its own names (0.9: the other language's name is no longer shown beside it).
        assertEquals("الظهر", ar.prayerName(Prayer.DHUHR, thursday))
    }

    @Test fun dateTexts() {
        val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("4 November 2026", en.gregorianDate(LocalDate.of(2026, 11, 4)))
        assertEquals("Wednesday", en.weekday(LocalDate.of(2026, 11, 4)))
        assertEquals("November 2026", en.monthYear(YearMonth.of(2026, 11)))
        val ar = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        assertEquals("٤ نوفمبر ٢٠٢٦", ar.gregorianDate(LocalDate.of(2026, 11, 4)))
        assertEquals("الأربعاء", ar.weekday(LocalDate.of(2026, 11, 4)))
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class BundledDataTest {
    /** The packaged assets load as the app loads them (catches asset renaming by the build, e.g. ".gz"). */
    @org.junit.Test fun gazetteerAndTimetablesLoadFromAssets() {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as NoorApplication
        val gaz = kotlinx.coroutines.runBlocking { app.container.gazetteer.get() }
        org.junit.Assert.assertTrue(gaz.places.size > 30_000)
        org.junit.Assert.assertEquals("Jebel Ali", gaz.nearest(com.noor.prayer.GeoPoint(25.01, 55.11))?.name)
        // (0.35) The gazetteer is the phone's only offline list of places: world.bin (7.8 MB) was removed (the owner).
        org.junit.Assert.assertTrue(gaz.places.size > 40_000)
        org.junit.Assert.assertFalse(app.assets.list("").orEmpty().contains("world.bin"))
        org.junit.Assert.assertTrue(kotlinx.coroutines.runBlocking { app.container.world.places() }.size == gaz.places.size)
        org.junit.Assert.assertEquals(1096, app.container.timetables.get("muis_singapore")?.size)
        org.junit.Assert.assertTrue((app.container.timetables.get("iacad_dubai")?.size ?: 0) >= 90)
    }

    /** Every sound the library lists is really packaged, credited and licensed for redistribution. */
    @org.junit.Test fun soundLibraryIsCompleteAndCredited() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val text = app.assets.open(com.noor.alerts.SoundLibrary.ASSET_PATH).bufferedReader().readText()
        val entries = com.noor.alerts.SoundLibrary.parse(text)
        fun exists(path: String) = runCatching { app.assets.open(path).close(); true }.getOrDefault(false)
        val allowed = setOf("CC0", "Public domain", "CC BY 3.0", "CC BY 4.0", "CC BY-SA 3.0", "CC BY-SA 4.0", "Owner's rights")
        // (0.18: the owner's set, exactly what must be there, rather than a count; 0.27: the five voices, each with its
        // Fajr version (Makkah, Madinah, Al-Quds and Egypt bought by the owner, Dubai his own), and the alert sounds that
        // replaced the earlier ones.)
        val voices = listOf("adhan.makkah", "adhan.madinah", "adhan.alquds", "adhan.egypt", "adhan.dubai")
        org.junit.Assert.assertEquals(entries.map { it.id }.toString(), (voices + voices.map { it + "_fajr" }).toSet(),
            entries.filter { it.kind == com.noor.alerts.SoundKind.ADHAN }.map { it.id }.toSet())
        org.junit.Assert.assertTrue(entries.map { it.id }.toString(), entries.map { it.id }.containsAll(com.noor.prayer.alerts.SoundIds.RENAMED.values))
        org.junit.Assert.assertTrue(voices.all { v -> entries.single { it.id == v + "_fajr" }.fajr && !entries.single { it.id == v }.fajr })
        for (e in entries) {
            e.file?.let { org.junit.Assert.assertTrue("missing ${e.id} full", exists(it)) }
            e.shortFile?.let { org.junit.Assert.assertTrue("missing ${e.id} short", exists(it)) }
            org.junit.Assert.assertTrue("no audio for ${e.id}", e.file != null || e.shortFile != null)
            val credit = e.credit
            org.junit.Assert.assertNotNull("no credit for ${e.id}", credit)
            org.junit.Assert.assertTrue("licence ${credit!!.licence}", credit.licence in allowed)
            if (e.kind == com.noor.alerts.SoundKind.ADHAN) {
                org.junit.Assert.assertTrue(credit.author.isNotBlank())
                // (0.18 and 0.27: the owner's own or purchased recordings, kept in the repository; until 0.26 also Commons
                // and Freesound recordings, which these rules still allow.)
                org.junit.Assert.assertTrue(credit.sourceUrl!!.startsWith("https://commons.wikimedia.org/") ||
                    (credit.licence == "Owner's rights" && credit.sourceUrl!!.startsWith("owner:")) ||
                    (credit.licence in setOf("CC0", "CC BY 4.0") && credit.sourceUrl!!.startsWith("https://freesound.org/")))
                org.junit.Assert.assertTrue(e.titleAr.isNotBlank() && e.placeAr != null)
                org.junit.Assert.assertNotNull(e.shortFile)
            }
        }
        val lib = com.noor.alerts.SoundLibrary.get(app)
        // The defaults exist, with their full recordings; Fajr has a Fajr Adhan; other prayers never get it.
        listOf(com.noor.prayer.alerts.SoundIds.DEFAULT_ADHAN, com.noor.prayer.alerts.SoundIds.DEFAULT_FAJR_ADHAN).forEach {
            org.junit.Assert.assertTrue(it, lib.byId(it)?.let(lib::hasFull) == true)
        }
        org.junit.Assert.assertTrue(lib.byId(com.noor.prayer.alerts.SoundIds.DEFAULT_FAJR_ADHAN)!!.fajr)
        org.junit.Assert.assertTrue(lib.adhansFor(com.noor.prayer.Prayer.ASR).none { it.fajr })
        // 0.16: no generated tones (no music, nothing that sounds like it); 0.18: real recordings of nature only; 0.26:
        // short real recordings; 0.27: five real recordings (birds, bells, a digital alarm), each with a full version
        // (about 8-20 s) and a short one (about 1.5-3 s) that starts as the full one does.
        org.junit.Assert.assertTrue(lib.sounds.isNotEmpty() && lib.sounds.all { it.id.startsWith("fx.") })
        org.junit.Assert.assertEquals(5, lib.sounds.size)
        for (s in lib.sounds) {
            org.junit.Assert.assertTrue("${s.id} full ${s.seconds}", s.seconds in 8.0..20.0)
            org.junit.Assert.assertTrue("${s.id} short ${s.shortSeconds}", s.shortFile != null && s.shortSeconds!! in 1.5..3.3)
            org.junit.Assert.assertTrue(s.id, exists(s.file!!) && exists(s.shortFile!!))
        }
        org.junit.Assert.assertNotNull(lib.byId(com.noor.prayer.alerts.SoundIds.DEFAULT_SOUND))
        // Every id of a replaced effect, still stored in someone's settings, finds its replacement in the library.
        for ((old, new) in com.noor.prayer.alerts.SoundIds.RENAMED) {
            org.junit.Assert.assertNull(old, entries.firstOrNull { it.id == old })
            org.junit.Assert.assertEquals(old, new, lib.byId(old)?.id)
        }
    }
}
