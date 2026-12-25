package com.noor.app.weather

import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.time.ZoneId
import java.util.Collections

/**
 * (26 December 2026) The phone's clock was ahead for a while, by hand or by mistake, and is right again. What the weather had fetched,
 * tried or been refused then lies ahead of now, and counted as "just now" until the clock came to it. Held here: the forecast, a try
 * that failed, Open-Meteo's refusal, the official warnings and the map's grids are asked for again at once; a real wait still holds,
 * and so does a correction of a few seconds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ClockPutBackTest {
    private val zone = ZoneId.of("Asia/Dubai"); private val dubai = GeoPoint(25.22, 55.26); private val min = 60_000L; private val hour = 60 * min
    private val true0 = 1796785632L * 1000
    @Volatile private var t = true0
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())
    @Volatile private var reached = true
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private fun repo(name: String, gate: RateGate = RateGate(RateGate.MemoryStore(), { t }, { 0.0 })) =
        WeatherRepository(RuntimeEnvironment.getApplication(), "back-$name", gate, { t }, { url ->
            asked += url; if (!reached) throw UnknownHostException("api.open-meteo.com")
            when { "air-quality" in url -> text("air.json"); "marine" in url -> text("sea.json"); "models=" in url -> throw UnknownHostException("not in this test"); else -> text("forecast.json") }
        })

    @Test fun theForecastIsAskedForAgain() = runBlocking {
        val r = repo("forecast"); t = true0 + 5 * hour
        assertNotNull(r.refresh(dubai, zone)); val first = asked.size
        t = true0 + min
        assertEquals("a forecast fetched \"in five hours\" is taken for a new one", t / 1000, r.refresh(dubai, zone)!!.fetchedAt)
        assertTrue(asked.size > first)
    }

    @Test fun aTryThatFailedDoesNotHoldItBack() = runBlocking {
        val r = repo("try"); t = true0 + 400 * 24 * hour; reached = false
        assertNull(r.refresh(dubai, zone)); t = true0; reached = true
        assertEquals("the next try", 10 * min, r.nextAskInMs(10 * min))
        assertNotNull("held back by a try of next year", r.refresh(dubai, zone))
    }

    @Test fun aRefusalDoesNotHoldItBackForAYear() = runBlocking {
        val store = RateGate.MemoryStore(); t = true0 + 365 * 24 * hour
        RateGate(store, { t }, { 0.5 }).refused(null)
        t = true0; val gate = RateGate(store, { t }, { 0.5 }); gate.warm()
        assertTrue("refused for a year", gate.allowed()); assertEquals(0L, gate.waitMs()); assertFalse(gate.busy()); assertEquals("the page says busy", 0L, gate.until.value)
        assertNotNull(repo("gate", gate).refresh(dubai, zone))
        // A real refusal holds, the longest one too.
        gate.refused(60 * min); assertFalse(gate.allowed()); t += 60 * min; assertFalse(gate.allowed()); t += min; assertTrue(gate.allowed())
    }

    @Test fun theOfficialWarningsAreAskedForAgain() {
        val now = true0 / 1000; val source = OfficialWarnings.sourceFor("DE")!!; val place = WarningPlace(GeoPoint(52.52, 13.40), "DE", listOf("Berlin"), false)
        fun report(checked: Long, failed: Long = 0L) = WarningsReport(source.id, place.key, checked, emptyList(), failedAt = failed)
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(source, report(now - 60), place, now))
        assertEquals("none in force, says an answer from ahead", WarningsStatus.NO_DATA, OfficialWarnings.status(source, report(now + 5 * 3600), place, now))
        assertTrue("an answer from ahead", OfficialWarnings.due(report(now + 5 * 3600), now)); assertTrue("a failure from ahead", OfficialWarnings.due(report(now - 86_400, now + 5 * 3600), now))
        assertFalse("just asked", OfficialWarnings.due(report(now - 60), now)); assertFalse("just failed", OfficialWarnings.due(report(now - 86_400, now - 60), now))
        assertTrue("a day old", OfficialWarnings.due(report(now - 86_400), now))
    }

    @Test fun theMapsGridsToo() {
        fun grid(at: Long) = WeatherGrid(24.0, 54.0, 1.0, 1, 1, LongArray(1), emptyMap(), at)
        val now = true0 / 1000
        assertTrue(WeatherGrids.fresh(grid(now - 60), now)); assertFalse(WeatherGrids.fresh(grid(now - 86_400), now)); assertFalse("a grid from ahead", WeatherGrids.fresh(grid(now + 5 * 3600), now))
    }

    @Test fun aCorrectionOfSecondsAsksNothing() = runBlocking {
        val r = repo("seconds"); assertNotNull(r.refresh(dubai, zone)); val first = asked.size
        t -= 20_000L; assertNotNull(r.refresh(dubai, zone)); assertEquals(first, asked.size)
    }
}
