package com.noor.app.weather

import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import java.io.File
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026) The forecast was asked for in five parts, one after the other, and nothing of it was shown until the last was there:
 * on a slow line Home stood without its degrees although Open-Meteo's own forecast had long come, and leaving the app threw all of it
 * away. Now the first answer is shown and kept, the blend's hours follow, then the days, the air and the sea together, each put in as it
 * comes; with the same five requests, and no figure changing more often than it must.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ForecastInPartsTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val dubai = GeoPoint(25.22, 55.26)
    private val abuDhabi = GeoPoint(24.45, 54.38)
    @Volatile private var t = 1796785632L * 1000
    private val min = 60_000L
    private val screen = CoroutineScope(Job() + Dispatchers.Default)
    private val lines = ArrayList<Line>()
    @After fun allLetThrough() { lines.forEach { l -> l.held.values.forEach { it.countDown() } }; screen.cancel() }

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    /** A real answer of five models, cut as the app asks for it: Open-Meteo's own, the hours' blend, the days'. */
    private val own: String; private val hours: String; private val days: String
    init {
        val raw = JSONObject(text("forecast_blend.json")); val main = JSONObject(raw.toString())
        for (part in listOf("hourly", "daily")) {
            val src = raw.getJSONObject(part); val out = JSONObject().put("time", src.getJSONArray("time"))
            for (k in src.keys()) if (k.endsWith("_best_match")) out.put(k.removeSuffix("_best_match"), src.get(k))
            main.put(part, out)
        }
        fun cut(part: String, keys: List<String>, models: String): String {
            val src = raw.getJSONObject(part); val out = JSONObject().put("time", src.getJSONArray("time"))
            for (k in keys) for (m in models.split(',')) out.put("${k}_$m", src.get("${k}_$m") as JSONArray)
            return JSONObject().put("timezone", raw.getString("timezone")).put(part, out).toString()
        }
        own = main.toString(); hours = cut("hourly", Forecast.HOURLY_BLEND, Forecast.HOURLY_BLEND_MODELS); days = cut("daily", Forecast.DAILY_BLEND, Forecast.DAILY_BLEND_MODELS)
    }
    private val alone = Forecast.parse(own, null, null, 1796785632L)
    private val whole = Forecast.parse(Forecast.withBlend(own, hours, days), null, null, 1796785632L)

    /** A line on which the parts named in [held] come only when let through. */
    private inner class Line(vararg held: String) {
        val asked: MutableList<String> = Collections.synchronizedList(ArrayList())
        val held = held.associateWith { CountDownLatch(1) }
        @Volatile var answer: (String) -> String = { p -> when (p) { "own" -> own; "hours" -> hours; "days" -> days; "air" -> text("air.json"); else -> text("sea.json") } }
        init { lines += this }
        fun get(url: String): String {
            val p = when { "air-quality" in url -> "air"; "marine" in url -> "sea"; "models=" !in url -> "own"; "hourly=" in url -> "hours"; else -> "days" }
            asked += p; held[p]?.await(30, TimeUnit.SECONDS); return answer(p)
        }
        fun let(vararg p: String) = p.forEach { held.getValue(it).countDown() }
    }
    private val gate = RateGate(RateGate.MemoryStore(), { t }, { 0.0 })
    private fun repo(name: String, line: Line, on: () -> Boolean = { true }) = WeatherRepository(RuntimeEnvironment.getApplication(), "parts-$name", gate, { t }, { line.get(it) }, switchedOn = { on() })
    private fun file(name: String) = File(RuntimeEnvironment.getApplication().filesDir, "weather/parts-$name.json")
    /** Whether [what] comes to be within [ms]. */
    private suspend fun soon(ms: Long = 6_000L, what: () -> Boolean): Boolean { val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { if (what()) return true; delay(10) }; return what() }
    private fun same(what: String, a: Forecast, b: Forecast) {
        assertArrayEquals("$what: the hours", a.hourly.temperature, b.hourly.temperature, 1e-4f); assertArrayEquals("$what: the days", a.daily.high, b.daily.high, 1e-4f)
    }

    @Test fun theFirstAnswerIsShownAndKeptWhileTheRestIsOnItsWay() = runBlocking {
        val line = Line("hours", "days", "air", "sea"); val r = repo("first", line)
        val asking = screen.async { r.refresh(dubai, zone) }
        assertTrue("Open-Meteo's own forecast is there, and nothing is shown", soon { r.forecast.value != null })
        same("shown", alone, r.forecast.value!!); assertNull(r.forecast.value!!.air)
        val again = repo("first", Line()); again.load()
        assertNotNull("kept on the phone too", again.forecast.value); same("kept", alone, again.forecast.value!!)
        line.let("hours", "days", "air", "sea")
        val f = asking.await()!!
        same("all there", whole, f); assertNotNull(f.air); assertNotNull(f.sea)
        assertEquals(listOf("air", "days", "hours", "own", "sea"), line.asked.sorted())
    }

    @Test fun eachPartIsPutInAsItComesTheBlendAtOnce() = runBlocking {
        val line = Line("days", "sea"); val r = repo("each", line)
        val asking = screen.async { r.refresh(dubai, zone) }
        assertTrue("the air is there, the days and the sea are not", soon { r.forecast.value?.air != null })
        // (The hours' blend has come, the days' has not: the day's high would be another model's than its hours.)
        same("while the days are missing", alone, r.forecast.value!!); assertNull(r.forecast.value!!.sea)
        line.let("days")
        assertTrue(soon { r.forecast.value!!.daily.high.contentEquals(whole.daily.high) }); same("the blend", whole, r.forecast.value!!); assertNull(r.forecast.value!!.sea)
        line.let("sea"); assertNotNull(asking.await()!!.sea)
    }

    @Test fun onAGoodLineEverythingAppearsAtOnce() = runBlocking {
        val r = repo("good", Line()); val seen = Collections.synchronizedList(ArrayList<Forecast>())
        val looking = screen.launch(Dispatchers.Unconfined) { r.forecast.collect { if (it != null) seen += it } }
        r.refresh(dubai, zone); delay(200); looking.cancel()
        assertEquals("the forecast was shown so many times", 1, seen.size); same("shown", whole, seen[0]); assertNotNull(seen[0].air); assertNotNull(seen[0].sea)
    }

    /** (Filmed on the emulator, 26 December: 18° for less than half a second, then the blend's 16°.) A second and a half is still a good line. */
    @Test fun aRestThatFollowsWithinASecondAndAHalfIsWaitedFor() = runBlocking {
        val line = Line("days"); val r = repo("soon", line); val seen = Collections.synchronizedList(ArrayList<Forecast>())
        val looking = screen.launch(Dispatchers.Unconfined) { r.forecast.collect { if (it != null) seen += it } }
        val asking = screen.async { r.refresh(dubai, zone) }
        assertTrue(soon { "days" in line.asked }); delay(1_400); line.let("days"); asking.await(); looking.cancel()
        assertEquals("the forecast was shown so many times", 1, seen.size); same("shown", whole, seen[0])
    }

    @Test fun aGoodForecastOnShowIsReplacedOnce() = runBlocking {
        val line = Line("sea"); line.let("sea"); val r = repo("once", line); val first = r.refresh(dubai, zone)!!
        t += 40 * min
        val slow = Line("hours", "sea"); val r2 = WeatherRepository(RuntimeEnvironment.getApplication(), "parts-once", gate, { t }, { slow.get(it) }); r2.load()
        val seen = Collections.synchronizedList(ArrayList<Forecast>()); val looking = screen.launch(Dispatchers.Unconfined) { r2.forecast.collect { if (it != null) seen += it } }
        val asking = screen.async { r2.refresh(dubai, zone) }
        delay(1_600); slow.let("hours"); delay(400)
        assertEquals("while the new one is on its way", listOf(first.fetchedAt), seen.map { it.fetchedAt }); assertNotNull(seen[0].air)
        slow.let("sea"); asking.await(); looking.cancel()
        assertEquals(listOf(first.fetchedAt, t / 1000), seen.map { it.fetchedAt }); assertNotNull(seen[1].sea)
    }

    @Test fun leavingTheAppThrowsNothingAway() = runBlocking {
        val line = Line("own"); val r = repo("left", line)
        val asking = screen.launch { r.refresh(dubai, zone) }
        assertTrue(soon { "own" in line.asked }); asking.cancel(); delay(50); line.let("own")
        assertTrue("the answer that came after the app was left is thrown away", soon { r.forecast.value?.sea != null && r.forecast.value?.air != null })
        same("shown", whole, r.refresh(dubai, zone)!!)
        assertEquals("asked for", 5, line.asked.size)
    }

    @Test fun whoeverComesBackWaitsForTheSameAnswer() = runBlocking {
        val line = Line("own"); val r = repo("back", line)
        val asking = screen.launch { r.refresh(dubai, zone) }
        assertTrue(soon { "own" in line.asked }); asking.cancel()
        val again = screen.async { r.refresh(dubai, zone) }; delay(100); line.let("own")
        assertNotNull(again.await()); assertEquals("asked for", 5, line.asked.size)
    }

    @Test fun whenTheAppEndedMidwayOnlyTheMissingPartsAreAskedFor() = runBlocking {
        val line = Line("air", "sea"); val r = repo("ended", line); screen.launch { r.refresh(dubai, zone) }
        assertTrue("nothing kept of what has come", soon { file("ended").exists() && r.forecast.value?.daily?.high?.contentEquals(whole.daily.high) == true })
        // The app started again (what was on its way is gone with the old one).
        t += 2 * min
        val next = Line(); val r2 = repo("ended", next); r2.load(); same("kept", whole, r2.forecast.value!!)
        val f = r2.refresh(dubai, zone)!!
        assertEquals(listOf("air", "sea"), next.asked.sorted()); assertNotNull(f.air); assertNotNull(f.sea); same("then", whole, f)
        // Whole now: nothing more is asked for while it is fresh, also after another start.
        val r3 = repo("ended", next); r3.load(); r3.refresh(dubai, zone); assertEquals(2, next.asked.size)
    }

    @Test fun theDaysTheAirAndTheSeaAreAskedForTogether() = runBlocking {
        val line = Line(); val r = repo("together", line)
        val all = CountDownLatch(3); val met = Collections.synchronizedList(ArrayList<Boolean>()); val usual = line.answer
        line.answer = { p -> if (p == "days" || p == "air" || p == "sea") { all.countDown(); met += all.await(3, TimeUnit.SECONDS) }; usual(p) }
        assertNotNull(r.refresh(dubai, zone))
        assertEquals("each waited for the other two", listOf(true, true, true), met)
    }

    @Test fun refusedTogetherIsOneRefusal() = runBlocking {
        val line = Line(); val r = repo("refused", line); val all = CountDownLatch(3); val usual = line.answer
        line.answer = { p -> if (p == "days" || p == "air" || p == "sea") { all.countDown(); all.await(1, TimeUnit.SECONDS); throw TooManyRequests(null) }; usual(p) }
        val f = r.refresh(dubai, zone)!!
        assertNull(f.air); assertArrayEquals("what came is used", whole.hourly.temperature, f.hourly.temperature, 1e-4f)
        assertEquals("a minute's wait, as after one", min, gate.waitMs())
    }

    @Test fun aPlaceLeftIsNotShownAnyMore() = runBlocking {
        val line = Line("own"); val r = repo("moved", line); screen.launch { r.refresh(dubai, zone) }
        assertTrue(soon { line.asked.size == 1 })
        val there = screen.async { r.refresh(abuDhabi, zone) }
        delay(200); line.let("own")
        assertTrue(there.await()!!.isFor(abuDhabi, zone)); delay(500)
        assertTrue("the place now", r.forecast.value!!.isFor(abuDhabi, zone))
        val kept = repo("moved", Line()); kept.load(); assertTrue("and kept", kept.forecast.value!!.isFor(abuDhabi, zone))
    }

    @Test fun switchedOffMeanwhileNothingIsKept() = runBlocking {
        var on = true; val line = Line("air", "sea"); val r = repo("off", line) { on }
        screen.launch { r.refresh(dubai, zone) }; assertTrue(soon { "sea" in line.asked || "air" in line.asked })
        on = false; val off = screen.launch { r.clear() }; delay(100); line.let("air", "sea"); off.join(); delay(500)
        assertNull(r.forecast.value); assertFalse(file("off").exists())
    }
}
