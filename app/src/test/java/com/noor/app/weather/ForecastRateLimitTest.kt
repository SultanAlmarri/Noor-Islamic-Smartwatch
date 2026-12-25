package com.noor.app.weather

import com.noor.app.R
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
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
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * (12 Dec 2026) The forecast and Open-Meteo's limits: Retry-After read, the backoff when there is none, the wait kept
 * for every place, the weather "busy" on a first install (and the kept forecast shown when there is one), one try per
 * place however many ask, and what a refresh weighs. Robolectric: Android's org.json and a Context.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class ForecastRateLimitTest {
    private val min = 60_000L

    // ---- Retry-After ----

    @Test fun retryAfterInSecondsOrAsADate() {
        val now = 1_797_000_000_000L
        assertEquals(120_000L, OpenMeteoLimit.retryAfterMs("120", now))
        assertEquals(3_600_000L, OpenMeteoLimit.retryAfterMs(" 3600 ", now))
        // at most an hour, at least a minute (never straight back)
        assertEquals(3_600_000L, OpenMeteoLimit.retryAfterMs("86400", now))
        assertEquals(60_000L, OpenMeteoLimit.retryAfterMs("0", now))
        val date = { ms: Long -> DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC)) }
        assertEquals(600_000L, OpenMeteoLimit.retryAfterMs(date(now + 600_000L), now))
        assertEquals(3_600_000L, OpenMeteoLimit.retryAfterMs(date(now + 5 * 3_600_000L), now))
        assertEquals(60_000L, OpenMeteoLimit.retryAfterMs(date(now - 600_000L), now))
        assertEquals(600_000L, OpenMeteoLimit.retryAfterMs("Sat, 12 Dec 2026 21:10:00 GMT", Instant.parse("2026-12-12T21:00:00Z").toEpochMilli()))
        // absent or unreadable: none (the backoff then)
        for (bad in listOf(null, "", "  ", "soon", "-5", "12.5")) assertNull(bad, OpenMeteoLimit.retryAfterMs(bad, now))
    }

    @Test fun theBackoffDoublesUpToAnHour() {
        assertEquals(listOf(1L, 2L, 4L, 8L, 16L, 32L, 60L, 60L, 60L), (1..9).map { OpenMeteoLimit.backoffMs(it) / min })
        assertEquals(1L, OpenMeteoLimit.backoffMs(0) / min)
    }

    @Test fun theGateWaitsAsAskedKeepsItAndForgetsItOnAnAnswer() {
        var t = 1_000_000_000L
        val store = RateGate.MemoryStore()
        val g = RateGate(store, { t }, { 0.0 })
        assertTrue(g.allowed()); assertFalse(g.busy())
        // no Retry-After: 1, 2, 4 minutes as refusals follow each other
        assertEquals(t + 1 * min, g.refused(null)); assertTrue(g.busy()); assertEquals(1 * min, g.waitMs())
        t += 1 * min; assertTrue(g.allowed())
        assertEquals(t + 2 * min, g.refused(null))
        t += 2 * min
        assertEquals(t + 4 * min, g.refused(null))
        // kept on the phone: a new process (a widget's, a restart) waits as well
        val again = RateGate(store, { t }, { 0.0 })
        assertTrue(again.busy()); assertEquals(4 * min, again.waitMs())
        // Retry-After: as Open-Meteo asked, at most an hour
        t += 4 * min
        assertEquals(t + 60 * min, g.refused(3 * 3_600_000L))
        // a later refusal with a shorter wait never shortens it
        assertEquals(t + 60 * min, g.refused(2 * min))
        t += 60 * min
        g.answered(); assertTrue(g.allowed())
        assertEquals(t + 1 * min, g.refused(null))
        // the jitter spreads one network's phones over at most half a minute more
        val j = RateGate(RateGate.MemoryStore(), { t }, { 1.0 })
        assertEquals(t + 1 * min + RateGate.JITTER_MS, j.refused(null))
    }

    // ---- the weight ----

    @Test fun aRefreshWeighsTwelveNotThirty() {
        val zone = ZoneId.of("Asia/Dubai")
        val u = WeatherRepository.urls(25.2, 55.25, zone)
        // as Open-Meteo counts: ⌈variables × models / 10⌉ × ⌈days / 14⌉
        assertEquals(6, OpenMeteoLimit.weight(u.forecast))     // 28 values, one model, 16 days
        assertEquals(2, OpenMeteoLimit.weight(u.hourlyBlend))  // 5 values × 4 models, 5 days
        assertEquals(2, OpenMeteoLimit.weight(u.dailyBlend))   // 2 values × 3 models, 16 days
        assertEquals(1, OpenMeteoLimit.weight(u.air))
        assertEquals(1, OpenMeteoLimit.weight(u.sea))
        assertEquals(12, u.all.sumOf { OpenMeteoLimit.weight(it) })
        // the request before (12 Dec 2026): the 28 values of five models in one
        val before = "https://api.open-meteo.com/v1/forecast?latitude=25.2&longitude=55.25&timezone=Asia%2FDubai&timeformat=unixtime" +
            "&past_days=1&forecast_days=15&past_hours=24&forecast_hours=72&models=${Forecast.BLEND_MODELS}" +
            "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation_probability,precipitation,weather_code," +
            "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,pressure_msl" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,uv_index_max,sunrise,sunset,wind_speed_10m_max,sunshine_duration,daylight_duration"
        assertEquals(28, OpenMeteoLimit.weight(before))
        assertEquals(30, OpenMeteoLimit.weight(before) + OpenMeteoLimit.weight(u.air) + OpenMeteoLimit.weight(u.sea))
        // still every day the weather page shows: yesterday and 15 from today
        assertTrue(u.forecast.contains("past_days=1&forecast_days=15"))
    }

    // ---- the blend asked apart reads as the one five-model answer ----

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()

    /** A real five-model answer cut as the three requests now ask: Open-Meteo's own, the hours' blend, the days' blend. */
    private fun parts(dropFirstHour: Boolean = false): Triple<String, String, String> {
        val raw = JSONObject(text("forecast_blend.json"))
        val main = JSONObject(raw.toString())
        for (part in listOf("hourly", "daily")) {
            val src = raw.getJSONObject(part); val out = JSONObject().put("time", src.getJSONArray("time"))
            for (k in src.keys()) if (k.endsWith("_best_match")) out.put(k.removeSuffix("_best_match"), src.get(k))
            main.put(part, out)
        }
        fun cut(part: String, keys: List<String>, models: String, drop: Boolean): String {
            val src = raw.getJSONObject(part)
            val from = if (drop) 1 else 0
            fun slice(a: JSONArray) = JSONArray().also { o -> for (i in from until a.length()) o.put(a.get(i)) }
            val out = JSONObject().put("time", slice(src.getJSONArray("time")))
            for (k in keys) for (m in models.split(',')) out.put("${k}_$m", slice(src.getJSONArray("${k}_$m")))
            return JSONObject().put("timezone", raw.getString("timezone")).put(part, out).toString()
        }
        return Triple(main.toString(), cut("hourly", Forecast.HOURLY_BLEND, Forecast.HOURLY_BLEND_MODELS, dropFirstHour),
            cut("daily", Forecast.DAILY_BLEND, Forecast.DAILY_BLEND_MODELS, false))
    }

    @Test fun theBlendAskedApartIsTheSame() {
        val whole = Forecast.parse(text("forecast_blend.json"), null, null, 1796785632L)
        val (main, hours, days) = parts()
        val split = Forecast.parse(Forecast.withBlend(main, hours, days), null, null, 1796785632L)
        val a = whole.hourly; val b = split.hourly
        assertArrayEquals(a.time, b.time)
        for ((name, x, y) in listOf(Triple("temperature", a.temperature, b.temperature), Triple("feels", a.feelsLike, b.feelsLike),
            Triple("humidity", a.humidity, b.humidity), Triple("dew", a.dewPoint, b.dewPoint), Triple("rainChance", a.rainChance, b.rainChance),
            Triple("rain", a.rain, b.rain), Triple("cloud", a.cloud, b.cloud), Triple("low", a.cloudLow, b.cloudLow), Triple("mid", a.cloudMid, b.cloudMid),
            Triple("high", a.cloudHigh, b.cloudHigh), Triple("visibility", a.visibility, b.visibility), Triple("wind", a.wind, b.wind),
            Triple("windFrom", a.windFrom, b.windFrom), Triple("gusts", a.gusts, b.gusts), Triple("uv", a.uv, b.uv), Triple("pressure", a.pressure, b.pressure)))
            assertArrayEquals(name, x, y, 1e-4f)
        assertArrayEquals(a.code, b.code)
        val d = whole.daily; val e = split.daily
        assertEquals(d.date.toList(), e.date.toList())
        for ((name, x, y) in listOf(Triple("high", d.high, e.high), Triple("low", d.low, e.low), Triple("rainChance", d.rainChance, e.rainChance),
            Triple("rain", d.rain, e.rain), Triple("uvMax", d.uvMax, e.uvMax), Triple("windMax", d.windMax, e.windMax),
            Triple("sunshine", d.sunshine, e.sunshine), Triple("daylight", d.daylight, e.daylight)))
            assertArrayEquals(name, x, y, 1e-4f)
        assertArrayEquals(d.code, e.code); assertArrayEquals(d.sunrise, e.sunrise); assertArrayEquals(d.sunset, e.sunset)
    }

    @Test fun theBlendIsMatchedByTimeAndMissingPartsAreOpenMeteosOwn() {
        val (main, hours, days) = parts(dropFirstHour = true)
        val whole = Forecast.parse(text("forecast_blend.json"), null, null, 1796785632L)
        val shifted = Forecast.parse(Forecast.withBlend(main, hours, days), null, null, 1796785632L)
        val own = Forecast.parse(main, null, null, 1796785632L)
        // the hour the blend lacks is Open-Meteo's own; every other hour is the blend, at its own time
        assertEquals(own.hourly.temperature[0], shifted.hourly.temperature[0], 1e-4f)
        for (i in 1 until whole.hourly.size) assertEquals("hour $i", whole.hourly.temperature[i], shifted.hourly.temperature[i], 1e-4f)
        // no blend at all (both parts failed): Open-Meteo's own forecast, whole
        val alone = Forecast.parse(Forecast.withBlend(main, null, "{\"error\":true}"), null, null, 1796785632L)
        assertArrayEquals(own.hourly.temperature, alone.hourly.temperature, 0f)
        assertEquals(whole.daily.size, alone.daily.size)
    }

    // ---- the repository: busy on a first install, the kept forecast, one try per place ----

    private val zone = ZoneId.of("Asia/Dubai")
    private val dubai = GeoPoint(25.22, 55.26)
    /** The fixture's answer was fetched at this time: its hours cover it. */
    private var t = 1796785632L * 1000

    private inner class Net {
        // (Three of the five are asked for at the same time.)
        val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
        var answer: (String) -> String = { url -> when {
            url.contains("air-quality") -> text("air.json")
            url.contains("marine") -> text("sea.json")
            url.contains("models=") -> throw java.io.IOException("not in this test")
            else -> text("forecast.json")
        } }
        fun forecasts() = asked.count { it.startsWith("https://api.open-meteo.com/") && !it.contains("models=") }
    }

    private fun repo(net: Net, gate: RateGate, name: String) =
        WeatherRepository(RuntimeEnvironment.getApplication(), "test-$name", gate, { t }, { url -> net.asked += url; net.answer(url) })

    @Test fun aFirstInstallRefusedSaysBusyAndTriesAgainWhenAllowed() = runBlocking {
        val gate = RateGate(RateGate.MemoryStore(), { t }, { 0.0 })
        val net = Net()
        val r = repo(net, gate, "first")
        net.answer = { throw TooManyRequests(null) }
        assertNull(r.refresh(dubai, zone))
        assertEquals(1, net.asked.size)
        // nothing kept, Open-Meteo refusing: the calm "busy", not an error, not blank
        assertTrue(r.busy())
        assertEquals(R.string.wx_busy, ForecastWaitWords.of(hasForecast = r.forecast.value != null, busy = r.busy()))
        assertEquals(R.string.wx_waiting, ForecastWaitWords.of(hasForecast = false, busy = false))
        assertEquals(R.string.wx_offline, ForecastWaitWords.of(hasForecast = true, busy = false))
        // the screen asks again when the wait ends (a minute, no Retry-After), not ten minutes later
        assertEquals(min + 2_000L, r.nextAskInMs(10 * min))
        // asked again meanwhile, by anyone: nothing goes out
        t += 30_000L
        assertNull(r.refresh(dubai, zone)); assertNull(r.refresh(dubai, zone, force = true))
        assertEquals(1, net.asked.size)
        // refused again, now with Retry-After: an hour
        t += 31_000L
        net.answer = { throw TooManyRequests(3_600_000L) }
        assertNull(r.refresh(dubai, zone))
        assertEquals(2, net.asked.size)
        t += 59 * min
        assertNull(r.refresh(dubai, zone)); assertEquals(2, net.asked.size)
        assertEquals(min + 2_000L, r.nextAskInMs(10 * min))
        // allowed again: fetched by itself, the busy state over
        t += 61_000L
        net.answer = Net().answer
        val fc = r.refresh(dubai, zone)
        assertNotNull(fc); assertFalse(r.busy())
        // the forecast, the two parts of the blend, the air, the sea
        assertEquals(7, net.asked.size)
        assertEquals(R.string.wx_offline, ForecastWaitWords.of(true, r.busy()))
    }

    @Test fun refusedWithAForecastKeptTheKeptOneIsShown() = runBlocking {
        val gate = RateGate(RateGate.MemoryStore(), { t }, { 0.0 })
        val net = Net()
        val r = repo(net, gate, "kept")
        val first = r.refresh(dubai, zone)
        assertNotNull(first)
        t += 40 * min
        net.answer = { throw TooManyRequests(20 * min) }
        assertEquals(first!!.fetchedAt, r.refresh(dubai, zone)!!.fetchedAt)
        assertTrue(r.busy())
        // another place (an added one), same network: waits too, without asking
        val other = repo(net, gate, "other")
        val n = net.asked.size
        assertNull(other.refresh(GeoPoint(24.45, 54.38), zone))
        assertEquals(n, net.asked.size)
        // a refusal midway (the blend, the air) keeps the forecast that came, and asks nothing after it
        t += 21 * min
        val net2 = Net(); net2.answer = { url -> if (url.contains("models=")) throw TooManyRequests(null) else Net().answer(url) }
        val r2 = repo(net2, RateGate(RateGate.MemoryStore(), { t }, { 0.0 }), "midway")
        assertNotNull(r2.refresh(dubai, zone))
        assertEquals(2, net2.asked.size)
    }

    @Test fun oneTryPerPlaceHoweverManyAsk() = runBlocking {
        val gate = RateGate(RateGate.MemoryStore(), { t }, { 0.0 })
        val net = Net()
        val r = repo(net, gate, "many")
        // the home screen, the weather page, the background run and the widgets asking at once
        val got = (1..20).map { async(Dispatchers.Default) { r.refresh(dubai, zone) } }.awaitAll()
        assertTrue(got.all { it != null })
        assertEquals(1, net.forecasts())
        // asked again within half an hour, forced or not: the one fetched (no second try within 15 minutes)
        t += 10 * min
        r.refresh(dubai, zone); r.refresh(dubai, zone, force = true)
        assertEquals(1, net.forecasts())
        t += 6 * min
        r.refresh(dubai, zone, force = true)
        assertEquals(2, net.forecasts())
        // an error answer: not again for 15 minutes; a failed network: 5
        t += 31 * min
        net.answer = { throw WeatherRepository.HttpError(500) }
        r.refresh(dubai, zone); val n = net.asked.size
        t += 14 * min; r.refresh(dubai, zone); assertEquals(n, net.asked.size)
        t += 2 * min; r.refresh(dubai, zone); assertEquals(n + 1, net.asked.size)
        net.answer = { throw java.net.UnknownHostException("offline") }
        t += 16 * min; r.refresh(dubai, zone); val m = net.asked.size
        t += 4 * min; r.refresh(dubai, zone); assertEquals(m, net.asked.size)
        t += 2 * min; r.refresh(dubai, zone); assertEquals(m + 1, net.asked.size)
    }
}
