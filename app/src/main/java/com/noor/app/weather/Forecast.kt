package com.noor.app.weather

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * (0.36) The weather at the prayer place: Open-Meteo's forecast (ECMWF and the other models it blends), Copernicus's
 * air (CAMS, through Open-Meteo) and Open-Meteo Marine's sea, as the phone fetched them. Temperatures in °C, wind in
 * km/h, visibility in metres, pressure in hPa; a value the service did not give is NaN (or -1 for a code).
 *
 * Hours are whole UTC hours ([Hourly.time], epoch seconds), yesterday's included; days are the place's own calendar
 * days ([Daily.date]), from yesterday to 15 days ahead.
 */
class Forecast(
    val latitude: Double,
    val longitude: Double,
    val zone: ZoneId,
    /** When the phone received it (epoch seconds). */
    val fetchedAt: Long,
    val hourly: Hourly,
    val daily: Daily,
    val air: Air?,
    val sea: Sea?,
) {
    class Hourly(
        val time: LongArray,
        val temperature: FloatArray, val feelsLike: FloatArray, val humidity: FloatArray, val dewPoint: FloatArray,
        val rainChance: FloatArray, val rain: FloatArray, val code: IntArray,
        val cloud: FloatArray, val cloudLow: FloatArray, val cloudMid: FloatArray, val cloudHigh: FloatArray,
        val visibility: FloatArray, val wind: FloatArray, val windFrom: FloatArray, val gusts: FloatArray,
        val uv: FloatArray, val pressure: FloatArray,
    ) {
        val size get() = time.size
        /** The fractional index of [epochSec] in [time] (hours apart), clamped to the hours there are. */
        fun index(epochSec: Long): Float = if (size == 0) 0f else ((epochSec - time[0]) / 3600f).coerceIn(0f, (size - 1).toFloat())
        /** [v] at [epochSec], straight between the hours around it; NaN where either hour is missing. */
        fun at(v: FloatArray, epochSec: Long): Float {
            val x = index(epochSec); val i = x.toInt(); val j = minOf(i + 1, size - 1); val f = x - i
            return v[i] + (v[j] - v[i]) * f
        }
        /** The hour holding [epochSec] (its index). */
        fun hourOf(epochSec: Long): Int = index(epochSec).roundToInt()
    }

    class Daily(
        val date: Array<LocalDate>, val code: IntArray, val high: FloatArray, val low: FloatArray,
        val rainChance: FloatArray, val rain: FloatArray, val uvMax: FloatArray,
        val sunrise: LongArray, val sunset: LongArray, val windMax: FloatArray,
        /** (Round 8) Hours of bright sun and of daylight, in seconds; NaN where not given. */
        val sunshine: FloatArray = FloatArray(date.size) { Float.NaN }, val daylight: FloatArray = FloatArray(date.size) { Float.NaN },
    ) {
        val size get() = date.size
        fun indexOf(d: LocalDate): Int = date.indexOf(d)
    }

    /** Copernicus's air, hour by hour (its own hours, not [Hourly]'s). */
    class Air(val time: LongArray, val usAqi: FloatArray, val pm25: FloatArray, val pm10: FloatArray, val dust: FloatArray) {
        fun at(v: FloatArray, epochSec: Long): Float {
            if (time.isEmpty()) return Float.NaN
            val i = ((epochSec - time[0]) / 3600L).toInt().coerceIn(0, time.size - 1)
            return v[i]
        }
    }

    /** The sea nearest the place, now; null inland. */
    class Sea(val temperature: Float, val waveHeight: Float)

    /** How old the forecast is at [now], in minutes. */
    fun ageMinutes(now: Instant): Long = (now.epochSecond - fetchedAt) / 60

    /** Whether the forecast still covers [now] (its hours reach past it): an old one is not shown. */
    fun covers(now: Instant): Boolean = hourly.size > 0 && now.epochSecond >= hourly.time[0] && now.epochSecond <= hourly.time[hourly.size - 1]

    companion object {
        /**
         * Reads Open-Meteo's three answers (the forecast's is required; the air's and the sea's may be null when they
         * failed or the place has no sea). Throws on a forecast that is not one.
         */
        fun parse(forecast: String, air: String?, sea: String?, fetchedAt: Long): Forecast {
            val f = JSONObject(forecast)
            val zone = runCatching { ZoneId.of(f.getString("timezone")) }.getOrDefault(ZoneId.of("UTC"))
            val h = f.getJSONObject("hourly")
            val d = f.getJSONObject("daily")
            val hourly = Hourly(
                longs(h, "time"),
                floats(h, "temperature_2m"), floats(h, "apparent_temperature"), floats(h, "relative_humidity_2m"), floats(h, "dew_point_2m"),
                floats(h, "precipitation_probability"), floats(h, "precipitation"), ints(h, "weather_code"),
                floats(h, "cloud_cover"), floats(h, "cloud_cover_low"), floats(h, "cloud_cover_mid"), floats(h, "cloud_cover_high"),
                floats(h, "visibility"), floats(h, "wind_speed_10m"), floats(h, "wind_direction_10m"), floats(h, "wind_gusts_10m"),
                floats(h, "uv_index"), floats(h, "pressure_msl"),
            )
            require(hourly.size > 0 && hourly.temperature.size == hourly.size) { "no hours" }
            val days = longs(d, "time")
            val daily = Daily(
                Array(days.size) { Instant.ofEpochSecond(days[it]).atZone(zone).toLocalDate() }, ints(d, "weather_code"),
                floats(d, "temperature_2m_max"), floats(d, "temperature_2m_min"), floats(d, "precipitation_probability_max"),
                floats(d, "precipitation_sum"), floats(d, "uv_index_max"), longs(d, "sunrise"), longs(d, "sunset"), floats(d, "wind_speed_10m_max"),
                floats(d, "sunshine_duration"), floats(d, "daylight_duration"),
            )
            val a = air?.let { s -> runCatching {
                val ah = JSONObject(s).getJSONObject("hourly")
                Air(longs(ah, "time"), floats(ah, "us_aqi"), floats(ah, "pm2_5"), floats(ah, "pm10"), floats(ah, "dust"))
            }.getOrNull() }
            val m = sea?.let { s -> runCatching {
                val c = JSONObject(s).getJSONObject("current")
                val t = c.optDouble("sea_surface_temperature", Double.NaN).toFloat(); val w = c.optDouble("wave_height", Double.NaN).toFloat()
                if (t.isNaN() && w.isNaN()) null else Sea(t, w)
            }.getOrNull() }
            return Forecast(f.getDouble("latitude"), f.getDouble("longitude"), zone, fetchedAt, hourly, daily, a, m)
        }

        private fun arr(o: JSONObject, k: String): JSONArray? = o.optJSONArray(k)
        private fun longs(o: JSONObject, k: String): LongArray = arr(o, k)?.let { a -> LongArray(a.length()) { a.optLong(it) } } ?: LongArray(0)
        private fun floats(o: JSONObject, k: String): FloatArray {
            val a = arr(o, k) ?: return FloatArray(longs(o, "time").size) { Float.NaN }
            return FloatArray(a.length()) { if (a.isNull(it)) Float.NaN else a.optDouble(it, Double.NaN).toFloat() }
        }
        private fun ints(o: JSONObject, k: String): IntArray = arr(o, k)?.let { a -> IntArray(a.length()) { if (a.isNull(it)) -1 else a.optInt(it, -1) } } ?: IntArray(0)
    }
}
