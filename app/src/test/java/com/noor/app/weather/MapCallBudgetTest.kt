package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (Map round 17) Open-Meteo's free calls are counted for each connection, the app's own forecast and the map's grids
 * together: the map keeps to its own share ([MapCallBudget]: 1,500 an hour, 4,000 a day), kept across the app's
 * restarts, so the forecast always has the rest; and its requests are counted as Open-Meteo counts them.
 */
class MapCallBudgetTest {
    private val t0 = 1_800_000_000_000L
    private fun tmp() = File.createTempFile("map-calls", ".txt").apply { delete(); deleteOnExit() }

    @Test fun callsAreCountedAsOpenMeteoCountsThem() {
        // A place a call, for up to ten values and two weeks of hours...
        assertEquals(120, WeatherGrids.callsFor(120, WeatherGrids.FORECAST_VARIABLES, WeatherGrids.HOURS))
        assertEquals(120, WeatherGrids.callsFor(120, WeatherGrids.AIR_VARIABLES, WeatherGrids.HOURS))
        // ...more for more.
        assertEquals(240, WeatherGrids.callsFor(120, 11, 48))
        assertEquals(240, WeatherGrids.callsFor(120, 6, 15 * 24))
    }

    @Test fun theMapKeepsToItsShareOfTheHourAndTheDay() {
        val b = MapCallBudget(tmp())
        // An opening's view grid and the air: well within.
        assertTrue(b.take(240, t0))
        var t = t0; var used = 240
        while (used + 240 <= MapCallBudget.PER_HOUR) { t += 60_000; assertTrue(b.take(240, t)); used += 240 }
        // The hour's share spent: refused, nothing counted...
        assertFalse(b.take(240, t + 1_000))
        assertEquals(used.toLong(), b.used(t + 1_000).first)
        // ...until the first calls pass out of the hour.
        val free = b.freesAt(240, t + 1_000)
        assertEquals(t0 + 3_600_000L, free)
        assertTrue(b.take(240, free))
    }

    @Test fun theDaysShareHoldsAcrossHours() {
        val b = MapCallBudget(tmp())
        var t = t0; var used = 0
        while (used + 1_000 <= MapCallBudget.PER_DAY) { assertTrue(b.take(1_000, t)); used += 1_000; t += 3_700_000L }
        // Every hour has room, but the day's share is spent.
        assertFalse(b.take(1_000, t))
        assertEquals(t0 + 86_400_000L, b.freesAt(1_000, t))
    }

    @Test fun theCountSurvivesTheAppsRestart() {
        val f = tmp()
        val before = MapCallBudget(f)
        assertTrue(before.take(1_400, t0))
        // The app restarted: a new budget, the same file.
        val after = MapCallBudget(f)
        assertEquals(1_400L, after.used(t0 + 60_000).first)
        assertFalse(after.take(200, t0 + 60_000))
        assertTrue(after.take(100, t0 + 60_000))
        // A day on, all forgotten.
        assertEquals(0L, MapCallBudget(f).used(t0 + 86_400_000L + 120_000L).second)
    }

    @Test fun aCorruptFileIsAFreshStartNotACrash() {
        val f = tmp(); f.writeText("garbage\n12 x\n")
        assertTrue(MapCallBudget(f).take(100, t0))
    }

    @Test fun theClockSetBackDoesNotLockTheMapOut() {
        val f = tmp()
        assertTrue(MapCallBudget(f).take(1_500, t0))
        // The phone's clock set back a day: the calls dated ahead are forgotten, not counted for days.
        val back = t0 - 86_400_000L
        assertTrue(MapCallBudget(f).take(500, back))
    }

    @Test fun aHalfWrittenFileLosesOnlyItsBrokenLine() {
        val f = tmp(); f.writeText("${t0} 1000\n${t0 + 1_000} 3")
        // (The last line cut short: "3" read as 3 calls is harmless; a cut "12" or nothing is passed over.)
        val b = MapCallBudget(f)
        assertEquals(1_003L, b.used(t0 + 2_000).first)
        f.writeText("${t0} 1000\n17999")
        assertEquals(1_000L, MapCallBudget(f).used(t0 + 2_000).first)
    }

    @Test fun theMapsCostPerOpeningIsWithinTheTarget() {
        // A view grid (the forecast) at most; the air only for the dust and the air.
        assertTrue(WeatherGrids.callsFor(WeatherGrid.Region.VIEW_POINTS, WeatherGrids.FORECAST_VARIABLES, WeatherGrids.HOURS) < 200)
    }
}
