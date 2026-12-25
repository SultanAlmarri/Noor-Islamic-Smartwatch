package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.ZoneLaw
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
 * waits before trying again: [RETRY_MINUTES] when the network failed, [GAP_MINUTES] when Open-Meteo answered with an
 * error. A refusal for too many requests (HTTP 429) stops every request of the forecast's, for all places, for as long
 * as Open-Meteo asked ([RateGate], [ForecastGate]); the forecast kept is shown meanwhile, and with none kept the weather
 * says it is busy and tries again by itself.
 *
 * (12 Dec 2026) What one refresh weighs, as Open-Meteo counts it ([OpenMeteoLimit.weight]): the forecast in three
 * parts ([urls]: Open-Meteo's own 28 values, 6; the hours' blend, 2; the days' blend, 2), the air (1) and the sea (1),
 * 12 in all. It was 30: the 28 values asked of five models (140 variables, ⌈14⌉ × 2 for the 16 days) and the air and sea.
 * At most one refresh per place in [FRESH_MINUTES], and never two tries for a place within [GAP_MINUTES], however many
 * screens, widgets and background runs ask (they share this repository and its lock).
 */
class WeatherRepository(
    private val context: Context,
    /** (Plan 036 places) Where it is kept: the prayer place's "forecast"; an added place's "places/<id>" (PlaceForecasts). */
    private val name: String = "forecast",
    /** (12 Dec 2026) The wait after Open-Meteo's refusals, shared by all places; the phone's by default. */
    private val gate: RateGate = ForecastGate.of(context),
    /** (Tests) The time now (ms) and the network: Open-Meteo's answer to a URL, or a throw. */
    private val clock: () -> Long = System::currentTimeMillis,
    private val http: (String) -> String = { fetch(it) },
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

    /** The forecast kept on the phone, read once at the start (and the wait after Open-Meteo's refusals). */
    suspend fun load() = withContext(Dispatchers.IO) {
        gate.warm()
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
        val now = Instant.ofEpochMilli(clock())
        val kept = _forecast.value
        val lat = round(point.latitude); val lon = round(point.longitude)
        // (Bug hunt) The place and the time zone both: a forecast asked in another zone has its days and hours there.
        val samePlace = kept != null && !kept.askedLat.isNaN() && kept.askedZone != null && kept.isFor(point, zone)
        val keptHere = kept?.takeIf { samePlace }
        if (!force && keptHere != null && keptHere.ageMinutes(now) < FRESH_MINUTES && keptHere.covers(now)) return keptHere
        // (The wait after a failure is for the place tried: a new place is tried at once. Asked again at once ([force]
        // included), the same place waits: one try per place per [GAP_MINUTES] at most.)
        val key = "$lat,$lon,${ZoneLaw.plain(zone)}"
        if (key == lastTryFor && clock() - lastTry < waitMinutes * 60_000L) return keptHere
        // (12 Dec 2026) Open-Meteo refused lately: nothing is asked until the time it gave; the forecast kept is shown.
        if (!gate.allowed()) return keptHere
        if (!switchedOn()) return null
        lastTry = clock(); lastTryFor = key
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val u = urls(lat, lon, zone)
                val f0 = http(u.forecast)
                gate.answered()
                // The rest only while Open-Meteo answers: after a refusal nothing more is asked (the forecast is kept without it).
                fun more(url: String, what: String): String? = if (!gate.allowed()) null else runCatching { http(url) }
                    .onFailure { Log.i(TAG, "$what: ${it.message}"); if (it is TooManyRequests) gate.refused(it.retryAfterMs) }.getOrNull()
                val f = Forecast.withBlend(f0, more(u.hourlyBlend, "blend"), more(u.dailyBlend, "blend days"))
                val a = more(u.air, "air")
                val s = more(u.sea, "sea")
                val t = now.epochSecond
                val parsed = Forecast.parse(f, a, s, t).askedFor(lat, lon, ZoneLaw.plain(zone))
                // (Bug hunt) The switch turned off while the answer was on its way: nothing is kept.
                if (!switchedOn()) return@runCatching null
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.nameWithoutExtension + ".tmp")
                tmp.writeText(JSONObject().put("fetchedAt", t).put("lat", lat).put("lon", lon).put("zone", ZoneLaw.plain(zone)).put("forecast", f).put("air", a ?: "").put("sea", s ?: "").toString())
                tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
                parsed
            }.onFailure {
                Log.i(TAG, "forecast: ${it.message}")
                if (it is TooManyRequests) gate.refused(it.retryAfterMs)
                // An answer with an error waits longer than a network that failed (which cost Open-Meteo nothing).
                // A refusal is left to the gate (1, 2, 4 … minutes, or Open-Meteo's Retry-After).
                waitMinutes = when (it) { is TooManyRequests -> 0L; is HttpError -> GAP_MINUTES; else -> RETRY_MINUTES }
            }.getOrNull()
        }
        if (fetched != null) { _forecast.value = fetched; waitMinutes = GAP_MINUTES }
        _forecast.value?.takeIf { it.isFor(point, zone) }
    }

    /**
     * (12 Dec 2026) How long (ms) a screen asking every [usual] ms should wait before asking again: [usual], or less
     * when Open-Meteo's refusal or this place's wait ends sooner (the weather then comes as soon as it may).
     */
    fun nextAskInMs(usual: Long): Long {
        val now = clock()
        val gateEnds = gate.waitMs()
        val tryEnds = (lastTry + waitMinutes * 60_000L - now).coerceAtLeast(0L)
        val ends = maxOf(gateEnds, tryEnds)
        return if (ends in 1 until usual) (ends + 2_000L).coerceAtMost(usual) else usual
    }

    /** Whether Open-Meteo is refusing the forecast's requests now (the weather says "busy"). */
    fun busy(): Boolean = gate.busy()
    /** Until when Open-Meteo refuses (epoch ms; past or 0 when it does not), as it changes. */
    val busyUntil: StateFlow<Long> get() = gate.until

    /** Forgets the forecast (the switch turned off): nothing of the weather is kept. */
    suspend fun clear() = lock.withLock { withContext(Dispatchers.IO) { file.delete(); File(context.filesDir, "weather/grids").deleteRecursively(); _forecast.value = null; lastTry = 0L; waitMinutes = RETRY_MINUTES; lastTryFor = null } }

    /** The four requests of one refresh: the forecast in three parts (see [Forecast.withBlend]), the air and the sea. */
    data class Urls(val forecast: String, val hourlyBlend: String, val dailyBlend: String, val air: String, val sea: String) {
        val all get() = listOf(forecast, hourlyBlend, dailyBlend, air, sea)
    }

    /** An answer that was an error (not a refusal). */
    class HttpError(code: Int) : java.io.IOException("HTTP $code")

    companion object {
        private const val TAG = "NoorWeather"
        const val FRESH_MINUTES = 30L
        /** The wait after a try that failed for want of a network. */
        const val RETRY_MINUTES = 5L
        /** The least time between two tries for one place once Open-Meteo has answered (or refused). */
        const val GAP_MINUTES = 15L
        /** Open-Meteo asks apps to say who they are. */
        const val USER_AGENT = "Minhad/0.36 (minhad.app@gmail.com)"
        /** The position sent: rounded to 0.05° (about 5 km). */
        fun round(deg: Double): Double = (deg * 20.0).roundToLong() / 20.0

        /** One request to Open-Meteo: its answer, or [TooManyRequests] (with its Retry-After), [HttpError] or a network failure. */
        fun fetch(url: String): String {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000; readTimeout = 20_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Encoding", "gzip")
            }
            try {
                val code = c.responseCode
                if (code == 429) throw TooManyRequests(OpenMeteoLimit.retryAfterMs(c.getHeaderField("Retry-After"), System.currentTimeMillis()))
                if (code !in 200..299) throw HttpError(code)
                val raw = c.inputStream
                val stream = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
                return stream.bufferedReader().use { it.readText() }
            } finally { c.disconnect() }
        }

        private const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation_probability,precipitation,weather_code," +
            "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,pressure_msl"
        private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,uv_index_max,sunrise,sunset," +
            "wind_speed_10m_max,sunshine_duration,daylight_duration"

        /**
         * The requests for the rounded [lat], [lon] in [zone]. Every value is one the app shows (17 for the hours, 11
         * for the days). The days: yesterday and the 15 from today (the weather page's list, WeatherReading.DAYS_AHEAD);
         * the hours: 24 back and 72 ahead. The hours' blend asks only those hours (5 days, not 16).
         */
        fun urls(lat: Double, lon: Double, zone: ZoneId): Urls {
            val tz = URLEncoder.encode(ZoneLaw.plain(zone), "UTF-8")
            val at = "latitude=$lat&longitude=$lon&timezone=$tz&timeformat=unixtime"
            val api = "https://api.open-meteo.com/v1/forecast?$at"
            return Urls(
                forecast = "$api&past_days=1&forecast_days=15&past_hours=24&forecast_hours=72&hourly=$HOURLY&daily=$DAILY",
                hourlyBlend = "$api&past_days=1&forecast_days=4&past_hours=24&forecast_hours=72&models=${Forecast.HOURLY_BLEND_MODELS}&hourly=${Forecast.HOURLY_BLEND.joinToString(",")}",
                dailyBlend = "$api&past_days=1&forecast_days=15&models=${Forecast.DAILY_BLEND_MODELS}&daily=${Forecast.DAILY_BLEND.joinToString(",")}",
                air = "https://air-quality-api.open-meteo.com/v1/air-quality?$at&past_hours=24&forecast_hours=72&hourly=us_aqi,pm2_5,pm10,dust",
                sea = "https://marine-api.open-meteo.com/v1/marine?$at&current=sea_surface_temperature,wave_height",
            )
        }
    }
}
