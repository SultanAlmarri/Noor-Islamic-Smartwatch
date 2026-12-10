package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * (0.36) Real weather: fetched by the phone itself from Open-Meteo (no server of Minhad's; the owner has Open-Meteo's
 * written approval for direct calls from each installation), only while the "Real weather" switch is on, for the place
 * the prayer times are for. The position sent is rounded to 0.05° (about 5 km), never the exact one.
 *
 * One fetch serves the home screen's degrees, the weather page and the sky's real clouds. It is kept on the phone and
 * fetched again when it is more than [FRESH_MINUTES] old or the place has moved; a failed fetch keeps the last one and
 * waits [RETRY_MINUTES] before trying again (a refusal for too many requests, longer).
 */
class WeatherRepository(
    private val context: Context,
    /** (Plan 036 places) Where it is kept: the prayer place's "forecast"; an added place's "places/<id>" (PlaceForecasts). */
    private val name: String = "forecast",
    /** (Bug hunt) Whether the Real weather switch is on now: asked under the lock, before fetching and before keeping. */
    private val switchedOn: suspend () -> Boolean = { true },
) {
    private val _forecast = MutableStateFlow<Forecast?>(null)
    val forecast: StateFlow<Forecast?> = _forecast
    private val lock = Mutex()
    private var lastTry = 0L
    private var waitMinutes = RETRY_MINUTES
    /** (Bug hunt) The place and time zone of the last try: the wait after a failure holds only for them. */
    private var lastTryFor: String? = null
    private val file get() = File(context.filesDir, "weather/$name.json")

    /** The forecast kept on the phone, read once at the start. */
    suspend fun load() = withContext(Dispatchers.IO) {
        if (_forecast.value != null) return@withContext
        runCatching {
            val o = JSONObject(file.readText())
            _forecast.value = Forecast.parse(o.getString("forecast"), o.optString("air").ifBlank { null }, o.optString("sea").ifBlank { null }, o.getLong("fetchedAt"))
                .askedFor(o.optDouble("lat", Double.NaN), o.optDouble("lon", Double.NaN), o.optString("zone").ifBlank { null })
        }.onFailure { if (file.exists()) Log.i(TAG, "kept forecast unreadable: ${it.message}") }
    }

    /**
     * Fetches the weather for [point] (in [zone]) if the one kept is old, for another place or time zone, or [force].
     * Returns the forecast now on hand for that place and zone (new or kept), or null if there is none. Nothing is
     * fetched or kept while the Real weather switch is off.
     */
    suspend fun refresh(point: GeoPoint, zone: ZoneId, force: Boolean = false): Forecast? = lock.withLock {
        load()
        val now = Instant.now()
        val kept = _forecast.value
        val lat = round(point.latitude); val lon = round(point.longitude)
        // (Bug hunt) The place and the time zone both: a forecast asked in another zone has its days and hours there.
        val samePlace = kept != null && !kept.askedLat.isNaN() && kept.askedZone != null && kept.isFor(point, zone)
        val keptHere = kept?.takeIf { samePlace }
        if (!force && keptHere != null && keptHere.ageMinutes(now) < FRESH_MINUTES && keptHere.covers(now)) return keptHere
        // (The wait after a failure is for the place tried: a new place is tried at once.)
        val key = "$lat,$lon,${zone.id}"
        if (!force && key == lastTryFor && System.currentTimeMillis() - lastTry < waitMinutes * 60_000L) return keptHere
        if (!switchedOn()) return null
        lastTry = System.currentTimeMillis(); lastTryFor = key
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val tz = URLEncoder.encode(zone.id, "UTF-8")
                val at = "latitude=$lat&longitude=$lon&timezone=$tz&timeformat=unixtime"
                val f = get("https://api.open-meteo.com/v1/forecast?$at&past_days=1&forecast_days=15&past_hours=24&forecast_hours=72&models=${Forecast.BLEND_MODELS}" +
                    "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation_probability,precipitation,weather_code," +
                    "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,pressure_msl" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,uv_index_max,sunrise,sunset,wind_speed_10m_max,sunshine_duration,daylight_duration")
                val a = runCatching { get("https://air-quality-api.open-meteo.com/v1/air-quality?$at&past_hours=24&forecast_hours=72&hourly=us_aqi,pm2_5,pm10,dust") }
                    .onFailure { Log.i(TAG, "air: ${it.message}") }.getOrNull()
                val s = runCatching { get("https://marine-api.open-meteo.com/v1/marine?$at&current=sea_surface_temperature,wave_height") }.getOrNull()
                val t = now.epochSecond
                val parsed = Forecast.parse(f, a, s, t).askedFor(lat, lon, zone.id)
                // (Bug hunt) The switch turned off while the answer was on its way: nothing is kept.
                if (!switchedOn()) return@runCatching null
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.nameWithoutExtension + ".tmp")
                tmp.writeText(JSONObject().put("fetchedAt", t).put("lat", lat).put("lon", lon).put("zone", zone.id).put("forecast", f).put("air", a ?: "").put("sea", s ?: "").toString())
                tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
                parsed
            }.onFailure {
                Log.i(TAG, "forecast: ${it.message}")
                waitMinutes = if (it is TooMany) TOO_MANY_MINUTES else RETRY_MINUTES
            }.getOrNull()
        }
        if (fetched != null) { _forecast.value = fetched; waitMinutes = RETRY_MINUTES }
        _forecast.value?.takeIf { it.isFor(point, zone) }
    }

    /** Forgets the forecast (the switch turned off): nothing of the weather is kept. */
    suspend fun clear() = lock.withLock { withContext(Dispatchers.IO) { file.delete(); File(context.filesDir, "weather/grids").deleteRecursively(); _forecast.value = null; lastTry = 0L; waitMinutes = RETRY_MINUTES; lastTryFor = null } }

    private class TooMany : Exception("429")

    private fun get(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 20_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept-Encoding", "gzip")
        }
        try {
            val code = c.responseCode
            if (code == 429) throw TooMany()
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val raw = c.inputStream
            val stream = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            return stream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    companion object {
        private const val TAG = "NoorWeather"
        const val FRESH_MINUTES = 30L
        const val RETRY_MINUTES = 5L
        const val TOO_MANY_MINUTES = 60L
        /** Open-Meteo asks apps to say who they are. */
        const val USER_AGENT = "Minhad/0.36 (minhad.app@gmail.com)"
        /** The position sent: rounded to 0.05° (about 5 km). */
        fun round(deg: Double): Double = (deg * 20.0).roundToLong() / 20.0
    }
}
