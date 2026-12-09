package com.noor.prayer

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * (0.36 alerts review, finding 3) Which evenings Umm al-Qura's Isha is 120 minutes after Maghrib, not 90: every
 * Gregorian day whose Umm al-Qura Hijri date is in Ramadan, the 1st to the last. So the evening before the 1st of
 * Ramadan (the first night of Taraweeh) is still 90, and the evening of Ramadan's last day (the eve of Eid) is still 120.
 * The review asked whether, the Islamic day beginning at Maghrib, the eve should count instead: the authority's own
 * published times settle it as the code has it.
 *
 * Source: KACST's Umm al-Qura service, the yearly table that www.ummulqura.org.sa shows, for Makkah (21.426666 N,
 * 39.831666 E, UTC+3): https://umqserv.kacst.gov.sa/api/v1/Prayer/GetPrayerHijriYear?lang=en&format=24&yh=1448&lat=21.426666&lon=39.831666&zone=3
 * (kept in `accuracy/data/ummalqura_makkah_1448.csv`): 2027-02-07 (30 Sha'ban) Maghrib 18:14, Isha 19:44; 2027-02-08
 * (1 Ramadan) 18:15 / 20:15; 2027-03-08 (29 Ramadan: 1448's has 29 days) 18:28 / 20:28; 2027-03-09 (1 Shawwal) 18:28 / 19:58. The same
 * service for 1447 (yh=1447, read 9 December 2026): 2026-02-17 (29 Sha'ban) 18:20 / 19:50; 2026-02-18 (1 Ramadan)
 * 18:20 / 20:20; 2026-03-19 (30 Ramadan) 18:32 / 20:32; 2026-03-20 (1 Shawwal) 18:32 / 20:02. docs/AUTHORITIES.md.
 *
 * Only the gap is held here (no time is written into the app); the times themselves are checked against the table in
 * `OfficialAgreementTest` and `accuracy/`.
 */
class RamadanIshaBoundaryTest {
    private val makkah = WatchConfig(
        point = GeoPoint(21.426666, 39.831666, 277.0), zoneId = "Asia/Riyadh", placeEn = "Makkah", placeAr = "مكة", fromGps = false,
        profileId = Profiles.UMM_AL_QURA.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = true, updatedAtEpochMs = 0L,
    )

    private fun gap(date: LocalDate): Int = makkah.day(date).minutes.let { it[Prayer.ISHA]!! - it[Prayer.MAGHRIB]!! }

    /** The official table's evenings: (date, Hijri month and day, minutes from Maghrib to Isha). */
    private val official = listOf(
        Triple(LocalDate.of(2026, 2, 17), 8 to 29, 90),    // the first night of Taraweeh: still 90
        Triple(LocalDate.of(2026, 2, 18), 9 to 1, 120),
        Triple(LocalDate.of(2026, 3, 19), 9 to 30, 120),   // the eve of Eid al-Fitr: still 120
        Triple(LocalDate.of(2026, 3, 20), 10 to 1, 90),
        Triple(LocalDate.of(2027, 2, 7), 8 to 30, 90),     // Sha'ban 1448 has 30 days
        Triple(LocalDate.of(2027, 2, 8), 9 to 1, 120),
        Triple(LocalDate.of(2027, 3, 8), 9 to 29, 120),     // the eve of Eid: Ramadan 1448 has 29 days
        Triple(LocalDate.of(2027, 3, 9), 10 to 1, 90),
    )

    @Test fun ramadanIshaFollowsTheGregorianDaysOfRamadanAsTheOfficialTableDoes() {
        for ((date, hijri, minutes) in official) {
            val h = HijriDate.of(date)
            assertEquals(hijri, h.month to h.day, "the Umm al-Qura date of $date, as the official table gives it")
            assertEquals(minutes, gap(date), "Maghrib to Isha on $date (${h.day}/${h.month}), as the official table gives it")
        }
    }
}
