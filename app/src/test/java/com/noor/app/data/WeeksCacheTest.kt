package com.noor.app.data

import com.noor.prayer.GeoPoint
import com.noor.prayer.authority.Timetable
import com.noor.shared.geo.OfficialTimetables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.TimeZone

/**
 * (0.33) [WearSync.configFor] keeps the weeks of times it last worked out (58 days of the engine's times, or of an
 * official table) and gives them again for the same inputs. It runs at each rebuild of the notification and the widgets
 * (each minute while the screen is on): the weeks were worked out afresh each time. Here every result with the weeks
 * kept is compared with the same call worked out afresh (as before 0.33), across places (calculated, official tables,
 * polar days), dates, offsets, the Hijri adjustment, the phone's time zone (automatic location) and a new official
 * table; and the time each takes is printed. One test method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeeksCacheTest {
    @Test fun keptWeeksAreTheWeeksWorkedOutAfresh() {
        val app = RuntimeEnvironment.getApplication()
        val tables = OfficialTimetables(app)
        val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL)
        val auto = AppSettings(onboardingDone = true, locationMode = LocationMode.AUTO, lastLocation = KnownLocation(
            GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "AE", "AE-DU", 0L))
        val settings = listOf(
            base.copy(manualCityId = "auh"), base.copy(manualCityId = "dxb"), base.copy(manualCityId = "sin"),
            base.copy(manualCityId = "lon"), base.copy(manualCityId = "mak"), base.copy(manualCityId = "ist"),
            base.copy(manualCityId = "dxb", offsets = mapOf(com.noor.prayer.Prayer.ASR to 3)),
            base.copy(manualCityId = "dxb", hijriAdjust = 1),
            base.copy(manualPlace = KnownLocation(GeoPoint(69.6492, 18.9553, 10.0), "Europe/Oslo", "Tromsø", "NO", null, 0L)),
            auto,
        ).filter { PrayerProvider.place(it) != null }
        assertTrue("places resolved: ${settings.size}", settings.size >= 8)
        val dates = listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 3, 1), LocalDate.of(2027, 6, 21))
        val before = TimeZone.getDefault()
        var fresh = 0L; var kept = 0L; var calls = 0
        try {
            for (zone in listOf("Asia/Dubai", "Europe/London")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                for (s in settings) for (d in dates) {
                    WearSync.cacheWeeks = false
                    var t = System.nanoTime()
                    val a = WearSync.configFor(s, 1L, tables) { d }
                    fresh += System.nanoTime() - t
                    WearSync.cacheWeeks = true
                    WearSync.configFor(s, 1L, tables) { d }
                    t = System.nanoTime()
                    val b = WearSync.configFor(s, 1L, tables) { d }
                    kept += System.nanoTime() - t
                    calls++
                    assertEquals("$zone ${PrayerProvider.place(s)?.nameEn} $d", a, b)
                    assertEquals(a?.official?.encode(), b?.official?.encode())
                }
            }
        } finally {
            TimeZone.setDefault(before)
            WearSync.cacheWeeks = true
        }
        println("configFor: %.2f ms worked out afresh, %.3f ms with the weeks kept (mean of %d)".format(fresh / 1e6 / calls, kept / 1e6 / calls, calls))

        // The same inputs a minute later: worked out once.
        val dxb = base.copy(manualCityId = "dxb", profileId = null)
        val d = LocalDate.of(2026, 11, 30)
        WearSync.configFor(dxb, 1L, tables) { d }
        val n = WearSync.weeksWorkedOut
        repeat(60) { WearSync.configFor(dxb, 1L + it * 60_000L, tables) { d } }
        assertEquals(n, WearSync.weeksWorkedOut)
        // A new day, or a new official table stored, works them out again.
        WearSync.configFor(dxb, 1L, tables) { d.plusDays(1) }
        assertEquals(n + 1, WearSync.weeksWorkedOut)
        val sin = base.copy(manualCityId = "sin")
        val old = WearSync.configFor(sin, 1L, tables) { d }!!.official
        val id = PrayerProvider.authority(sin, PrayerProvider.place(sin)!!)?.timetableId
        if (id != null) {
            // A table with one more day than the one kept.
            val longer = Timetable.parse(id, (0L..1500L).joinToString("\n") { k ->
                "${LocalDate.of(2026, 1, 1).plusDays(k)},05:30,06:50,13:05,16:25,19:10,20:20" })
            tables.store(id, longer)
            val newer = WearSync.configFor(sin, 1L, tables) { d }!!.official
            WearSync.cacheWeeks = false
            assertEquals(WearSync.configFor(sin, 1L, tables) { d }!!.official, newer)
            WearSync.cacheWeeks = true
            assertNotEquals(old, newer)
        }
    }
}
