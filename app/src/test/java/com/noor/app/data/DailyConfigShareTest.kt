package com.noor.app.data

import com.noor.prayer.GeoPoint
import com.noor.shared.geo.OfficialTimetables
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (0.33) The app's start-up and every change of a setting worked out the eight weeks of times sent to the watch and
 * armed as alerts four times over (the alerts, the countdown notification, the widgets, the watch), each by itself;
 * three of them now share [DailyConfig]'s one result. That result must be exactly what each worked out before:
 * `WearSync.configFor(s, 0L, tables)`, for official tables (Dubai), for calculated times (Abu Dhabi, London, a point
 * chosen by hand), and with the user's choices. The time each way takes is printed (a desktop JVM, not a phone).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DailyConfigShareTest {
    @Test fun theSharedResultIsExactlyWhatEachWorkedOut() = runBlocking {
        val tables = OfficialTimetables(RuntimeEnvironment.getApplication())
        val dubai = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val cases = listOf(
            dubai,
            dubai.copy(manualCityId = "auh", asrSchool = com.noor.prayer.AsrSchool.HANAFI, hijriAdjust = 1),
            dubai.copy(manualCityId = "lon", offsets = mapOf(com.noor.prayer.Prayer.FAJR to 2), numerals = Numerals.ARABIC_INDIC),
            dubai.copy(manualCityId = null, manualPlace = KnownLocation(GeoPoint(21.4225, 39.8262), "Asia/Riyadh", "Makkah", "SA", null, 0L, precise = true)),
            dubai.copy(locationMode = LocationMode.AUTO, lastLocation = KnownLocation(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "AE", "AE-DU", 0L)),
        )
        for (s in cases) {
            val direct = WearSync.configFor(s, 0L, tables)
            val shared = DailyConfig.get(s, tables)
            assertEquals("for ${s.manualCityId ?: s.manualPlace?.placeName ?: "automatic"}", direct, shared)
            // Asked again (another follower, a page): the same result, not worked out again.
            assertSame(shared, DailyConfig.get(s, tables))
            // The alerts and "Sync now" take it stamped with the moment: exactly configFor(s, now).
            val now = System.currentTimeMillis()
            assertEquals(WearSync.configFor(s, now, tables), shared?.copy(updatedAtEpochMs = now))
        }
        // How long: three followers each working it out, against one shared result (after a warm-up).
        repeat(3) { WearSync.configFor(dubai.copy(manualCityId = "lon"), 0L, tables) }
        val london = dubai.copy(manualCityId = "lon", theme = ThemeMode.DARK)
        val t0 = System.nanoTime()
        repeat(3) { WearSync.configFor(london, 0L, tables) }
        val before = (System.nanoTime() - t0) / 1e6
        val t1 = System.nanoTime()
        repeat(3) { DailyConfig.get(london, tables) }
        val after = (System.nanoTime() - t1) / 1e6
        println("DailyConfigShareTest: three followers, London (calculated, 58 days): each its own %.1f ms, shared %.1f ms".format(before, after))
    }
}
