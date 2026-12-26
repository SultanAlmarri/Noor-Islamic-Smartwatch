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
    /**
     * (Bug hunt) The place it was asked for (rounded, [WeatherRepository.round]) and the time zone it was asked in: its own
     * [latitude] and [longitude] are its model's grid point. NaN and null where not known (a forecast made in a test).
     */
    val askedLat: Double = Double.NaN,
    val askedLon: Double = Double.NaN,
    val askedZone: String? = null,
    /**
     * (25 December 2026) Parts of it (the models' blend, the air, the sea) are still on their way ([WeatherRepository.refresh]):
     * shown as it is, but not looked at for alerts yet, nor handed to the widgets and the watch.
     */
    val partial: Boolean = false,
    /** And the models' blend among them: the temperatures and the wind may still change by a little, once. */
    val blendComing: Boolean = false,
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
        /**
         * [v] at [epochSec], straight between the hours around it; NaN where either hour is missing, and (bug hunt) outside
         * the forecast's hours: an old forecast's last hour is not repeated for the hours after it.
         */
        fun at(v: FloatArray, epochSec: Long): Float {
            if (size == 0 || epochSec < time[0] || epochSec > time[size - 1]) return Float.NaN
            val x = index(epochSec); val i = x.toInt(); val j = minOf(i + 1, size - 1); val f = x - i
            return v[i] + (v[j] - v[i]) * f
        }
        /** The hour nearest [epochSec] (its index): for what is given for the moment itself (the clouds, the fog, the temperature). */
        fun hourOf(epochSec: Long): Int = index(epochSec).roundToInt()

        /**
         * Where the values of the hour that holds [epochSec] stand, for what Open-Meteo gives for the hour BEFORE each of its
         * times: the rain, its chance, the rain and thunder of the weather code, the gusts (its documentation, hourly table,
         * "Valid time": "Preceding hour"; "Instant for clouds and fog, preceding hour for precipitation"). The rain it writes at
         * 4 PM falls from 3 to 4 PM: 3 PM and 3:59 PM read the value at 4 PM. -1 where there is none (after the last hour):
         * not known, neither dry nor a repeat. (Night hunt, 25 December 2026: read as the hour that begins, rain was shown and
         * alerted an hour late. This is the one place that knows it; the arrays stay as the service gives them.)
         */
        fun over(epochSec: Long): Int =
            if (size == 0 || epochSec < time[0] - 3600 || epochSec >= time[size - 1]) -1 else Math.floorDiv(epochSec - time[0], 3600L).toInt() + 1
        /**
         * The UV index at [epochSec]. Open-Meteo gives the MEAN of the hour before each of its times ("Preceding hour mean", open-meteo.com/en/docs,
         * hourly table, "Valid time"; 26 December 2026): a mean stands for the middle of its hour, the one written at 1 PM for 12:30. Read as the
         * moment's own, the index stood half an hour late: its height half an hour after the Sun's, 0.1 at 6 PM after a sunset at 5:36.
         */
        fun uvAt(epochSec: Long): Float = at(uv, epochSec + 1800)
        /** [v] (one of those) in the hour that holds [epochSec]; NaN where not known. */
        fun during(v: FloatArray, epochSec: Long): Float = over(epochSec).let { if (it < 0) Float.NaN else v[it] }
        /** The code of the rain, snow or thunder in the hour that holds [epochSec], or -1: none, or not known. */
        fun wetDuring(epochSec: Long): Int = code.getOrElse(over(epochSec)) { -1 }.let { if (it >= WET_CODE) it else -1 }
        /** The code of the clouds or the fog at the hour nearest [epochSec], or -1 (a code of rain says nothing of the clouds). */
        fun dryAt(epochSec: Long): Int = code.getOrElse(hourOf(epochSec)) { -1 }.let { if (it >= WET_CODE) -1 else it }
        /** The weather code of the hour that holds [epochSec]: its rain, else its clouds. */
        fun codeDuring(epochSec: Long): Int = wetDuring(epochSec).let { if (it >= 0) it else dryAt(epochSec) }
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

    /**
     * (Bug hunt) Whether it was asked for [point] (rounded as the request rounds it) in [zone]: a forecast kept for
     * another place or another time zone is not shown or alerted from. What is not known ([askedLat], [askedZone]) is
     * not held against it.
     */
    fun isFor(point: com.noor.prayer.GeoPoint, zone: ZoneId): Boolean {
        val placeOk = askedLat.isNaN() || askedLon.isNaN() ||
            (kotlin.math.abs(askedLat - WeatherRepository.round(point.latitude)) < 1e-6 && kotlin.math.abs(askedLon - WeatherRepository.round(point.longitude)) < 1e-6)
        return placeOk && (askedZone == null || askedZone == com.noor.prayer.geo.ZoneLaw.plain(zone))
    }

    /** (Bug hunt) The same forecast, marked with the place and time zone it was asked for. */
    fun askedFor(lat: Double, lon: Double, zone: String?, partial: Boolean = false, blendComing: Boolean = false): Forecast =
        Forecast(latitude, longitude, this.zone, fetchedAt, hourly, daily, air, sea, lat, lon, zone, partial, blendComing)

    companion object {
        /** (Bug hunt) A forecast older than this (minutes) is marked "not up to date" on the weather page. */
        const val STALE_MINUTES = 6 * 60L
        /** The WMO's codes from here on are drizzle, rain, snow, showers and thunder; those below, clouds and fog. */
        const val WET_CODE = 51

        /**
         * Reads Open-Meteo's three answers (the forecast's is required; the air's and the sea's may be null when they
         * failed or the place has no sea). Throws on a forecast that is not one.
         */
        fun parse(forecast: String, air: String?, sea: String?, fetchedAt: Long): Forecast {
            val f = JSONObject(forecast)
            val zone = runCatching { com.noor.prayer.geo.ZoneLaw.of(f.getString("timezone")) }.getOrDefault(ZoneId.of("UTC"))
            val h = f.getJSONObject("hourly")
            val d = f.getJSONObject("daily")
            // (Round 12) The blend: see [BLEND_MODELS]. A forecast kept from before it (one model, no suffixes) reads as before.
            val temp = blend(h, "temperature_2m", TEMP_MODELS)
            val dew = blend(h, "dew_point_2m", TEMP_MODELS).also { dp -> for (k in dp.indices) if (dp[k] > temp.getOrElse(k) { Float.NaN }) dp[k] = temp[k] }
            val (wind, windFrom) = blendWind(h)
            // (Night hunt, 25 December 2026) The gusts are Open-Meteo's own choice beside several models' wind: "Wind 12,
            // gusts 9 km/h" in 21 of Dubai's 96 hours. A gust is the strongest wind of its hour: at least the wind.
            val gusts = floats(h, "wind_gusts_10m").also { g -> for (k in g.indices) for (w in listOf(wind.getOrElse(k) { Float.NaN }, wind.getOrElse(k - 1) { Float.NaN })) if (g[k] < w) g[k] = w }
            val hourly = Hourly(
                longs(h, "time"),
                temp, blend(h, "apparent_temperature", TEMP_MODELS), humidity(temp, dew, floats(h, "relative_humidity_2m")), dew,
                floats(h, "precipitation_probability"), floats(h, "precipitation"), ints(h, "weather_code"),
                floats(h, "cloud_cover"), floats(h, "cloud_cover_low"), floats(h, "cloud_cover_mid"), floats(h, "cloud_cover_high"),
                floats(h, "visibility"), wind, windFrom, gusts,
                floats(h, "uv_index"), floats(h, "pressure_msl"),
            )
            require(hourly.size > 0 && hourly.temperature.size == hourly.size) { "no hours" }
            val days = longs(d, "time")
            // And a day whose 24 hours are here has their highest wind (as Open-Meteo works it out for its own), so the day's
            // figure is the one its chart reaches: Dubai on 25 December had 20 km/h over a chart reaching 23.
            val windMax = floats(d, "wind_speed_10m_max")
            // (Night hunt, 25 December 2026) In the polar night both the sunrise and the sunset are written as the day's midnight,
            // with no daylight: there is none of either (0), not a Sun from midnight to midnight.
            val daylight = floats(d, "daylight_duration")
            fun noneInTheDark(v: LongArray) { for (j in v.indices) if (daylight.getOrElse(j) { Float.NaN } == 0f) v[j] = 0L }
            for (j in windMax.indices) {
                val v = hourly.time.indices.filter { hourly.time[it] - days[j] in 0 until 86_400L && !wind[it].isNaN() }
                if (v.size == 24) windMax[j] = v.maxOf { wind[it] }
            }
            val daily = Daily(
                // (Night hunt, 25 December 2026) The date at the day's middle, not at its start: Open-Meteo counts every day of
                // an answer from midnight in one offset, so past a change of the clocks its "midnight" is 11 PM of the day
                // before (or 1 AM), and the days were a date out for two weeks before Europe's clocks go back.
                Array(days.size) { Instant.ofEpochSecond(days[it] + 43_200L).atZone(zone).toLocalDate() }, ints(d, "weather_code"),
                blend(d, "temperature_2m_max", TEMP_MODELS), blend(d, "temperature_2m_min", TEMP_MODELS), floats(d, "precipitation_probability_max"),
                floats(d, "precipitation_sum"), floats(d, "uv_index_max"), longs(d, "sunrise").also(::noneInTheDark), longs(d, "sunset").also(::noneInTheDark), windMax,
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

        /**
         * (Round 12) The models asked for, in one call: Open-Meteo's own choice for the place ("best_match": everything
         * not blended, and the hours the others do not reach) and four global models, averaged where that was shown to
         * be more accurate. A year of hourly forecasts against Dubai's and Abu Dhabi's airport observations (December
         * 2025 to November 2026, `reports/Dubai forecast accuracy backtest.md` in the owner's project folder): the mean
         * of ECMWF's 9 km model, ECMWF's AI model (AIFS) and DWD's ICON cut the day-ahead temperature error from
         * 1.67 °C to 1.48 °C in Dubai (better than any one model) and from 1.55 °C to 0.95 °C in Abu Dhabi, and the dew
         * point's from 2.63 °C to 1.99 °C in Dubai; with Canada's GEM added, the wind's from 1.46 to 1.05 m/s. Rain,
         * the weather code, UV, visibility and gusts stay Open-Meteo's own (too few rainy hours to prove a blend better;
         * the others are missing from some models).
         */
        const val BLEND_MODELS = "best_match,ecmwf_ifs,ecmwf_aifs025_single,icon_seamless,gem_seamless"
        private val TEMP_MODELS = listOf("ecmwf_ifs", "ecmwf_aifs025_single", "icon_seamless")
        private val WIND_MODELS = TEMP_MODELS + "gem_seamless"

        /**
         * (12 Dec 2026) The blend asked for apart, so that only what is blended is asked of every model: Open-Meteo
         * counts each variable once per model, and asking all 28 of five models weighed 14 calls before the days. The
         * hours' blended values ([HOURLY_BLEND], of [HOURLY_BLEND_MODELS]) and the days' ([DAILY_BLEND], of
         * [DAILY_BLEND_MODELS]) are put into Open-Meteo's own answer by [withBlend], which then reads as the one
         * five-model answer did.
         */
        val HOURLY_BLEND = listOf("temperature_2m", "apparent_temperature", "dew_point_2m", "wind_speed_10m", "wind_direction_10m")
        val DAILY_BLEND = listOf("temperature_2m_max", "temperature_2m_min")
        val HOURLY_BLEND_MODELS = WIND_MODELS.joinToString(",")
        val DAILY_BLEND_MODELS = TEMP_MODELS.joinToString(",")

        /**
         * Open-Meteo's own answer ([main], one model, no suffixes) with the models' hours ([hourly]) and days ([daily])
         * put in, matched by their times; a blended value of Open-Meteo's own is renamed "…_best_match", as in a
         * five-model answer. A missing or unreadable part is left out: the forecast is then Open-Meteo's own there.
         */
        fun withBlend(main: String, hourly: String?, daily: String?): String {
            val f = JSONObject(main)
            hourly?.let { s -> runCatching { mergeModels(f.getJSONObject("hourly"), JSONObject(s).getJSONObject("hourly"), HOURLY_BLEND) } }
            daily?.let { s -> runCatching { mergeModels(f.getJSONObject("daily"), JSONObject(s).getJSONObject("daily"), DAILY_BLEND) } }
            return f.toString()
        }

        private fun mergeModels(main: JSONObject, models: JSONObject, blended: List<String>) {
            val t = main.optJSONArray("time") ?: return
            val tm = models.optJSONArray("time") ?: return
            val at = HashMap<Long, Int>(); for (i in 0 until tm.length()) at[tm.optLong(i)] = i
            val index = IntArray(t.length()) { at[t.optLong(it)] ?: -1 }
            if (index.none { it >= 0 }) return
            val added = ArrayList<String>()
            for (name in models.keys().asSequence().toList()) {
                if (name == "time" || main.has(name)) continue
                val k = blended.filter { name.startsWith(it + "_") }.maxByOrNull { it.length } ?: continue
                val src = models.optJSONArray(name) ?: continue
                val out = JSONArray()
                for (i in index.indices) out.put(if (index[i] < 0 || src.isNull(index[i])) JSONObject.NULL else src.get(index[i]))
                main.put(name, out); added += k
            }
            for (k in added.distinct()) if (main.has(k)) { main.put("${k}_best_match", main.get(k)); main.remove(k) }
        }

        /**
         * [k] averaged over [models] hour by hour where at least two of them have it (ICON ends after about a week, GEM
         * after ten days), Open-Meteo's own choice elsewhere. A one-model answer (no suffixes) is read as it is.
         */
        private fun blend(o: JSONObject, k: String, models: List<String>): FloatArray {
            val base = floats(o, k)
            if (o.has(k)) return base
            val each = models.mapNotNull { m -> arr(o, "${k}_$m")?.let { floats(o, "${k}_$m") } }
            return FloatArray(base.size) { i ->
                val v = each.mapNotNull { a -> a.getOrNull(i)?.takeIf { !it.isNaN() } }
                if (v.size >= 2) v.average().toFloat() else base[i]
            }
        }

        /** The wind's speed (the mean of [WIND_MODELS]) and the direction it comes from (their mean as vectors). */
        private fun blendWind(o: JSONObject): Pair<FloatArray, FloatArray> {
            val speed = blend(o, "wind_speed_10m", WIND_MODELS); val from = floats(o, "wind_direction_10m")
            if (o.has("wind_speed_10m")) return speed to from
            val each = WIND_MODELS.mapNotNull { m -> if (o.has("wind_speed_10m_$m") && o.has("wind_direction_10m_$m")) floats(o, "wind_speed_10m_$m") to floats(o, "wind_direction_10m_$m") else null }
            for (i in from.indices) {
                var x = 0.0; var y = 0.0; var n = 0
                each.forEach { (s, dir) -> val sv = s.getOrNull(i) ?: Float.NaN; val dv = dir.getOrNull(i) ?: Float.NaN
                    if (!sv.isNaN() && !dv.isNaN()) { val r = Math.toRadians(dv.toDouble()); x += sv * Math.sin(r); y += sv * Math.cos(r); n++ } }
                if (n >= 2 && (x != 0.0 || y != 0.0)) from[i] = ((Math.toDegrees(Math.atan2(x, y)) + 360.0) % 360.0).toFloat()
            }
            return speed to from
        }

        /** Relative humidity (%) from the blended temperature and dew point (Magnus), so the three always agree; [given] where either is missing. */
        private fun humidity(t: FloatArray, td: FloatArray, given: FloatArray): FloatArray = FloatArray(t.size) { i ->
            val a = t[i]; val b = td.getOrElse(i) { Float.NaN }
            if (a.isNaN() || b.isNaN()) given.getOrElse(i) { Float.NaN }
            else (100.0 * Math.exp(17.625 * b / (243.04 + b) - 17.625 * a / (243.04 + a))).toFloat().coerceIn(0f, 100f)
        }

        private fun arr(o: JSONObject, k: String): JSONArray? = o.optJSONArray(k) ?: o.optJSONArray("${k}_best_match")
        private fun longs(o: JSONObject, k: String): LongArray = arr(o, k)?.let { a -> LongArray(a.length()) { a.optLong(it) } } ?: LongArray(0)
        private fun floats(o: JSONObject, k: String): FloatArray {
            val a = arr(o, k) ?: return FloatArray(longs(o, "time").size) { Float.NaN }
            return FloatArray(a.length()) { if (a.isNull(it)) Float.NaN else a.optDouble(it, Double.NaN).toFloat() }
        }
        private fun ints(o: JSONObject, k: String): IntArray = arr(o, k)?.let { a -> IntArray(a.length()) { if (a.isNull(it)) -1 else a.optInt(it, -1) } } ?: IntArray(0)
    }
}
