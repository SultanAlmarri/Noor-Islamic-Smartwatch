package com.noor.app.weather

import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.Prayer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * (0.36, weather alerts) A made-up forecast for Dubai around 9 December 2026, calm to begin with (25 °C, a light breeze,
 * 20 km of visibility, clean air), hour by hour from the 8th to the end of the 11th, for the alerts' tests to change.
 */
class WxFixture(val zone: ZoneId = ZoneId.of("Asia/Dubai")) {
    val day: LocalDate = LocalDate.of(2026, 12, 9)
    private val first = day.minusDays(1).atStartOfDay(zone).toEpochSecond()
    val n = 96
    val time = LongArray(n) { first + it * 3600L }
    val temperature = FloatArray(n) { 25f }; val feels = FloatArray(n) { 25f }
    val rainChance = FloatArray(n) { 0f }; val rain = FloatArray(n) { 0f }; val code = IntArray(n) { 0 }
    val visibility = FloatArray(n) { 20000f }; val wind = FloatArray(n) { 10f }; val gusts = FloatArray(n) { 15f }
    val dust = FloatArray(n) { 10f }
    val humidity = FloatArray(n) { 50f }; val windFrom = FloatArray(n) { 0f }
    val high = FloatArray(4) { 27f }; val low = FloatArray(4) { 20f }
    val cloud = FloatArray(n) { 0f }; val cloudHigh = FloatArray(n) { 0f }; val uv = FloatArray(n) { 3f }; val pressure = FloatArray(n) { 1013f }
    /** The days' own rain (mm) and weather code (the 8th to the 11th). */
    val dayRain = FloatArray(4); val dayCode = IntArray(4)
    private val days = (0 until 4).map { day.minusDays(1).plusDays(it.toLong()) }

    fun at(d: LocalDate, h: Int, m: Int = 0): Instant = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    fun today(h: Int, m: Int = 0) = at(day, h, m)
    fun tomorrow(h: Int, m: Int = 0) = at(day.plusDays(1), h, m)
    private fun index(t: LocalDateTime) = ((t.atZone(zone).toEpochSecond() - first) / 3600).toInt()

    /** Sets [a] to [v] for [hours] hours from [from] (the hour's value as the forecast gives it). */
    fun set(a: FloatArray, from: Instant, hours: Int, v: Float) { val i = index(from.atZone(zone).toLocalDateTime()); for (k in i until i + hours) a[k] = v }
    fun set(a: IntArray, from: Instant, hours: Int, v: Int) { val i = index(from.atZone(zone).toLocalDateTime()); for (k in i until i + hours) a[k] = v }

    fun forecast(fetchedAt: Instant): Forecast {
        val f = { v: Float -> FloatArray(n) { v } }
        val hourly = Forecast.Hourly(time, temperature, feels, humidity, f(12f), rainChance, rain, code, cloud, f(0f), f(0f), cloudHigh,
            visibility, wind, windFrom, gusts, uv, pressure)
        val daily = Forecast.Daily(days.toTypedArray(), dayCode, high, low, FloatArray(4), dayRain, FloatArray(4) { 4f },
            LongArray(4) { at(days[it], 6, 50).epochSecond }, LongArray(4) { at(days[it], 17, 35).epochSecond }, FloatArray(4) { 15f })
        val air = Forecast.Air(time, f(30f), f(10f), f(20f), dust)
        return Forecast(25.2, 55.3, zone, fetchedAt.epochSecond, hourly, daily, air, null)
    }

    fun prayers(): List<Pair<Prayer, Instant>> = listOf(day, day.plusDays(1)).flatMap { d ->
        listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19),
            Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    }

    fun reading(now: Instant) = WeatherReading(forecast(now), now, zone, prayers())
}
