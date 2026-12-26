package com.noor.app.weather

import org.json.JSONArray
import org.json.JSONObject

/** For tests of the map's weather: a weather of their own in Open-Meteo's words. */
internal object GridAnswer {
    /** The answer for the points asked for in [form]: at each its [temp] in every hour, dry and still; the hours begin [ago] hours before this one. */
    fun of(form: String, ago: Int = 0, temp: (Double, Double) -> Double = { _, _ -> 20.0 }): String {
        fun list(key: String) = form.split('&').first { it.startsWith("$key=") }.substringAfter('=').split(',').map { it.toDouble() }
        val lat = list("latitude"); val lon = list("longitude"); val first = (System.currentTimeMillis() / 3_600_000L - ago) * 3600
        val hours = (0 until WeatherGrids.HOURS).toList()
        fun same(v: Double) = JSONArray(hours.map { v })
        return JSONArray(lat.indices.map { i -> JSONObject().put("hourly", JSONObject().put("time", JSONArray(hours.map { first + it * 3600L })).put("temperature_2m", same(temp(lat[i], lon[i])))
            .put("precipitation", same(0.0)).put("cloud_cover", same(0.0)).put("wind_speed_10m", same(5.0)).put("wind_direction_10m", same(300.0)).put("wind_gusts_10m", same(8.0))) }).toString()
    }
}
