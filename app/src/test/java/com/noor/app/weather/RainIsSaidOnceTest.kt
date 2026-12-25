package com.noor.app.weather

import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.Prayer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * (26 December 2026) Rain ahead has one first hour, whoever names it (the note, the Rain tile, the alert and the day's sentence), and "likely" is said only of a
 * chance of 40% or more. Every hour of eight cities' real forecasts (Open-Meteo, 25 December 2026) is looked at: in 94 of the 738
 * moments with rain ahead the tile said "Likely from ..." for an amount alone, at chances from 3 to 39%, 48 of them with another
 * hour than the note's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RainIsSaidOnceTest {
    private class Place(o: JSONObject) {
        val zone: ZoneId = ZoneId.of(o.getString("zone")); val start = o.getLong("start")
        val chance = o.getJSONArray("chance").let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
        val mm = o.getJSONArray("mm").let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
        val n = chance.size; val time = LongArray(n) { start + it * 3600L }
        private val days = (0..n / 24 + 1).map { Instant.ofEpochSecond(start).atZone(zone).toLocalDate().plusDays(it.toLong()) }
        private val prayers = days.flatMap { d -> listOf(Prayer.FAJR to 6, Prayer.DHUHR to 12, Prayer.ASR to 14, Prayer.MAGHRIB to 17, Prayer.ISHA to 19)
            .map { (p, h) -> p to d.atTime(LocalTime.of(h, 20)).atZone(zone).toInstant() } }
        fun reading(now: Instant): WeatherReading {
            fun f(v: Float) = FloatArray(n) { v }
            fun d(v: Float) = FloatArray(days.size) { v }
            val hourly = Forecast.Hourly(time, f(10f), f(10f), f(50f), f(5f), chance, mm, IntArray(n), f(0f), f(0f), f(0f), f(0f), f(20000f), f(10f), f(0f), f(15f), f(1f), f(1013f))
            val daily = Forecast.Daily(days.toTypedArray(), IntArray(days.size), d(12f), d(5f), d(0f), d(0f), d(1f),
                LongArray(days.size) { days[it].atTime(8, 0).atZone(zone).toEpochSecond() }, LongArray(days.size) { days[it].atTime(17, 0).atZone(zone).toEpochSecond() }, d(15f))
            return WeatherReading(Forecast(50.0, 10.0, zone, now.epochSecond, hourly, daily, null, null), now, zone, prayers)
        }
    }

    @Test fun oneFirstHourAndLikelyOnlyWhereItIs() {
        val places = JSONObject(javaClass.getResource("/weather/rain_real.json")!!.readText()).getJSONArray("places").let { a -> (0 until a.length()).map { Place(a.getJSONObject(it)) } }
        var moments = 0; var likely = 0; val two = mutableListOf<String>(); val not = mutableListOf<String>()
        for (p in places) for (i in 0 until p.n - 26) {
            // (Open-Meteo's figure at an hour is that of the hour before it.)
            if ((i until i + 24).none { p.chance[it + 1] >= 40f || p.mm[it + 1] >= 0.2f }) continue
            moments++
            val now = Instant.ofEpochSecond(p.time[i] + 600); val r = p.reading(now); val where = "${p.zone} ${now.atZone(p.zone).toLocalDateTime()}"
            fun hourOf(t: Instant?) = t?.let { Math.floorDiv(it.epochSecond - p.start, 3600L).toInt() }
            val tile = hourOf(r.nextRain)
            val note = hourOf(r.insights().filterIsInstance<WeatherReading.Insight.Rain>().singleOrNull()?.from)
            val alert = hourOf(WeatherAlerts.find(r).singleOrNull { it.kind == AlertKind.RAIN }?.from)
            // (The sentence looks from the next hour on; where it rains already it names no beginning.)
            val said = r.spell(now, now.plusSeconds(24 * 3600 - 600))?.takeIf { it.kind == SkyKind.RAIN }
            if (tile != note || tile != alert) two += "$where: tile $tile, note $note, alert $alert"
            if (tile == null && said != null) two += "$where: only the sentence speaks of rain"
            if (tile != null && tile > i) {
                val at = Instant.ofEpochSecond(p.time[tile])
                if (said == null || said.after != r.prayerBefore(at)) two += "$where: tile $tile, the sentence after ${said?.after}"
            }
            if (tile != null) { likely++; if (p.chance[tile + 1] < 40f) not += "$where: likely at ${p.chance[tile + 1].toInt()}%" }
        }
        println("$moments moments with rain ahead, $likely of them likely; two hours ${two.size}, not likely ${not.size}")
        assertEquals("the moments looked at", 738, moments); assertTrue("likely in $likely", likely > 600)
        assertEquals("another first hour", emptyList<String>(), two.take(5)); assertEquals("\"likely\" under 40%", emptyList<String>(), not.take(5))
    }
}
