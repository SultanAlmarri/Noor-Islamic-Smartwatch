package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.ZoneLaw
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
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
 *
 * (25 December 2026) The same five requests, no longer all waited for. With nothing good on show (a first install, a new
 * place, a forecast [Forecast.STALE_MINUTES] old) Open-Meteo's own forecast is shown and kept as soon as it is there, and
 * the blend, the air and the sea are put in as each comes; on a good line, where they follow within [TOGETHER_MS],
 * everything appears at once. A good forecast on show is replaced once, by the whole new one. A fetch belongs to this
 * repository, not to the screen that asked: leaving the app no longer throws away what has come; and when the app ended
 * midway, only the parts still missing are asked for.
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
    /** (Tests) How long the first answer waits for the rest before it is shown without it (ms). */
    private val togetherMs: Long = TOGETHER_MS,
    /** The phone's connection (tests: their own). */
    private val online: Online = Online.Phone(context),
    /** (Bug hunt) Whether the Real weather switch is on now: asked under the lock, before fetching and before keeping. */
    private val switchedOn: suspend () -> Boolean = { true },
) {
    private val _forecast = MutableStateFlow<Forecast?>(null)
    val forecast: StateFlow<Forecast?> = _forecast
    private val lock = Mutex()
    private var lastTry = 0L
    @Volatile private var waitMinutes = RETRY_MINUTES
    /** (Bug hunt) The place and time zone of the last try: the wait after a failure holds only for them. */
    private var lastTryFor: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _unreached = MutableStateFlow(false)
    /** The last try brought nothing (no connection, a network without internet, an error), and nothing is on its way now. */
    val unreached: StateFlow<Boolean> = _unreached
    /** That try was made without a connection: the next is due as soon as there is one ([nextAsk]). */
    @Volatile private var wasOffline = false
    /** The fetch under way and the place and zone it is for: whoever asks for the same meanwhile waits for it too. */
    private var underWay: Pair<String, Deferred<Unit>>? = null
    private val file get() = File(context.filesDir, "weather/$name.json")

    /** What has come of one forecast, as it is kept: Open-Meteo's answers, and which parts were not asked for to the end. */
    private class Kept(val fetchedAt: Long, val lat: Double, val lon: Double, val zone: String?, val forecast: String, val air: String?, val sea: String?, val missing: Set<Part>) {
        fun parse(): Forecast = Forecast.parse(forecast, air, sea, fetchedAt).askedFor(lat, lon, zone, partial = missing.isNotEmpty(), blendComing = Part.HOURS in missing)
        fun json(): String = JSONObject().put("fetchedAt", fetchedAt).put("lat", lat).put("lon", lon).put("zone", zone).put("forecast", forecast).put("air", air ?: "").put("sea", sea ?: "")
            .also { if (missing.isNotEmpty()) it.put("missing", missing.joinToString(",")) }.toString()
    }
    /** What is asked for after Open-Meteo's own forecast: the hours' and the days' blend, the air, the sea. */
    private enum class Part { HOURS, DAYS, AIR, SEA }

    private fun readKept(): Kept {
        val o = JSONObject(file.readText())
        return Kept(o.getLong("fetchedAt"), o.optDouble("lat", Double.NaN), o.optDouble("lon", Double.NaN), o.optString("zone").ifBlank { null },
            o.getString("forecast"), o.optString("air").ifBlank { null }, o.optString("sea").ifBlank { null },
            o.optString("missing").split(',').mapNotNull { m -> Part.entries.firstOrNull { it.name == m } }.toSet())
    }

    /** The forecast kept on the phone, read once at the start (and the wait after Open-Meteo's refusals). */
    suspend fun load() = withContext(Dispatchers.IO) {
        gate.warm()
        if (_forecast.value != null) return@withContext
        runCatching { _forecast.compareAndSet(null, readKept().parse()) }.onFailure { if (file.exists()) Log.i(TAG, "kept forecast unreadable: ${it.message}") }
        Unit
    }

    /**
     * Fetches the weather for [point] (in [zone]) if the one kept is old, for another place or time zone, or [force].
     * Returns the forecast now on hand for that place and zone (new or kept), or null if there is none, once every part has
     * come or failed; [forecast] shows it before that. Nothing is fetched or kept while the Real weather switch is off.
     */
    suspend fun refresh(point: GeoPoint, zone: ZoneId, force: Boolean = false): Forecast? {
        val fetch = lock.withLock {
            load()
            val now = Instant.ofEpochMilli(clock())
            val kept = _forecast.value
            val lat = round(point.latitude); val lon = round(point.longitude)
            val key = "$lat,$lon,${ZoneLaw.plain(zone)}"
            underWay?.let { (place, f) -> if (f.isActive) { if (place == key) return@withLock f; f.cancel() } }
            // (Bug hunt) The place and the time zone both: a forecast asked in another zone has its days and hours there.
            val samePlace = kept != null && !kept.askedLat.isNaN() && kept.askedZone != null && kept.isFor(point, zone)
            val keptHere = kept?.takeIf { samePlace }
            val fresh = keptHere != null && recent(now.epochSecond, keptHere.fetchedAt, FRESH_MINUTES * 60) && keptHere.covers(now)
            if (!force && fresh && !keptHere!!.partial) return keptHere
            // (The wait after a failure is for the place tried: a new place is tried at once. Asked again at once ([force]
            // included), the same place waits: one try per place per [GAP_MINUTES] at most.)
            if (key == lastTryFor && recent(clock(), lastTry, waitMinutes * 60_000L, 60_000L)) return keptHere
            // (12 Dec 2026) Open-Meteo refused lately: nothing is asked until the time it gave; the forecast kept is shown.
            if (!gate.allowed()) return keptHere
            if (!switchedOn()) return null
            lastTry = clock(); lastTryFor = key
            // The app ended while parts of the one kept were on their way: only those are asked for.
            val begun = if (fresh && keptHere!!.partial) runCatching { readKept() }.getOrNull()?.takeIf { it.missing.isNotEmpty() && it.fetchedAt == keptHere.fetchedAt } else null
            val good = keptHere != null && !keptHere.partial && keptHere.covers(now) && keptHere.ageMinutes(now) < Forecast.STALE_MINUTES
            scope.async { fetch(urls(lat, lon, zone), lat, lon, ZoneLaw.plain(zone), now.epochSecond, begun, once = good) }.also { underWay = key to it }
        }
        // (Another place asked for meanwhile stops this one's fetch, not whoever waited for it.)
        try { fetch.await() } catch (e: CancellationException) { currentCoroutineContext().ensureActive() }
        return _forecast.value?.takeIf { it.isFor(point, zone) }
    }

    /**
     * One refresh: Open-Meteo's own forecast first (or what of it was kept, [begun]), then the hours' blend alone, so that a
     * refusal there asks for nothing more, then the days' blend, the air and the sea together (each from its own address).
     * [once]: a good forecast is on show, and is replaced once all is there.
     */
    private suspend fun fetch(u: Urls, lat: Double, lon: Double, zone: String, t: Long, begun: Kept?, once: Boolean) {
        val refused = AtomicBoolean(false)
        val connected = online.now
        wasOffline = false; if (connected) _unreached.value = false
        fun failed(e: Throwable, what: String) {
            Log.i(TAG, "$what: ${e.message}")
            // (Answers asked for together may all be refused: one refusal, not three in a row.)
            if (e is TooManyRequests && refused.compareAndSet(false, true)) gate.refused(e.retryAfterMs)
        }
        // The rest only while Open-Meteo answers: after a refusal nothing more is asked (the forecast is kept without it).
        fun more(url: String, what: String): String? = if (!gate.allowed()) null else runCatching { http(url) }.onFailure { failed(it, what) }.getOrNull()
        try {
            var now = begun ?: http(u.forecast).let { f ->
                gate.answered()
                Kept(t, lat, lon, zone, f, null, null, Part.entries.toSet()).also { it.parse() }   // (throws on an answer that is no forecast)
            }
            waitMinutes = GAP_MINUTES; _unreached.value = false
            coroutineScope {
                val came = Channel<Pair<Part, String?>?>(Channel.UNLIMITED)   // (null: the first answer has waited long enough)
                val wanted = now.missing
                launch {
                    if (Part.HOURS in wanted) came.send(Part.HOURS to more(u.hourlyBlend, "blend"))
                    if (Part.DAYS in wanted) launch { came.send(Part.DAYS to more(u.dailyBlend, "blend days")) }
                    if (Part.AIR in wanted) launch { came.send(Part.AIR to more(u.air, "air")) }
                    if (Part.SEA in wanted) launch { came.send(Part.SEA to more(u.sea, "sea")) }
                }
                val wait = if (once) null else launch { delay(togetherMs); came.send(null) }
                var shown = begun != null
                val here = HashMap<Part, String?>()
                while (now.missing.isNotEmpty()) {
                    val c = came.receive()
                    if (c == null) { if (!shown) { shown = true; keep(now) }; continue }
                    here[c.first] = c.second
                    // The hours' and the days' blend at once: a day's high is never below its own hours'.
                    val blend = Part.HOURS !in now.missing || (Part.HOURS in here && Part.DAYS in here)
                    val done = here.keys.filter { blend || (it != Part.HOURS && it != Part.DAYS) }.toSet()
                    if (now.missing.none { it in done }) continue
                    now = Kept(now.fetchedAt, now.lat, now.lon, now.zone,
                        if (Part.HOURS in now.missing && Part.HOURS in done) Forecast.withBlend(now.forecast, here[Part.HOURS], here[Part.DAYS]) else now.forecast,
                        if (Part.AIR in now.missing && Part.AIR in done) here[Part.AIR] else now.air,
                        if (Part.SEA in now.missing && Part.SEA in done) here[Part.SEA] else now.sea, now.missing - done)
                    if (shown || now.missing.isEmpty()) keep(now)
                }
                wait?.cancel()
            }
        } catch (e: CancellationException) { throw e } catch (e: Throwable) {
            failed(e, "forecast")
            // An answer with an error waits longer than a network that failed (which cost Open-Meteo nothing).
            // A refusal is left to the gate (1, 2, 4 … minutes, or Open-Meteo's Retry-After).
            waitMinutes = when (e) { is TooManyRequests -> 0L; is HttpError -> GAP_MINUTES; else -> RETRY_MINUTES }
            _unreached.value = e !is TooManyRequests   // (that one is "busy")
            wasOffline = e is java.io.IOException && e !is TooManyRequests && e !is HttpError && !(connected && online.now)
        }
    }

    /** Keeps [k] on the phone and shows it, unless its place was left or the switch turned off while it was on its way. */
    private suspend fun keep(k: Kept) {
        val f = k.parse(); val text = k.json()
        lock.withLock {
            currentCoroutineContext().ensureActive()
            if (!switchedOn()) return
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.nameWithoutExtension + ".tmp")
            tmp.writeText(text)
            tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
            _forecast.value = f
        }
    }

    /** Stops the fetch under way, if any: nothing of it is kept or shown any more (the place removed, the switch turned off). */
    suspend fun stop() = lock.withLock { underWay?.second?.cancel(); underWay = null }

    /**
     * (12 Dec 2026) How long (ms) a screen asking every [usual] ms should wait before asking again: [usual], or less
     * when Open-Meteo's refusal or this place's wait ends sooner (the weather then comes as soon as it may).
     */
    fun nextAskInMs(usual: Long): Long {
        val now = clock()
        val gateEnds = gate.waitMs()
        val tryEnds = if (recent(now, lastTry, waitMinutes * 60_000L, 60_000L)) lastTry + waitMinutes * 60_000L - now else 0L
        val ends = maxOf(gateEnds, tryEnds)
        return if (ends in 1 until usual) (ends + 2_000L).coerceAtMost(usual) else usual
    }

    /**
     * (26 December 2026) Waits until a screen asking every [usual] ms should ask again ([nextAskInMs]). After a try without a connection it
     * waits for the connection instead, if that is sooner: the weather stood on "Fetching the weather…" for five minutes, the phone long
     * online again. A try that failed with a connection waits its time, so nothing is asked over and over.
     */
    suspend fun nextAsk(usual: Long) {
        val wait = nextAskInMs(usual)
        if (!wasOffline) return delay(wait)
        // (If the phone cannot tell, it waits as before.)
        val back = withTimeoutOrNull(wait) { runCatching { online.again() }.onFailure { currentCoroutineContext().ensureActive(); delay(wait) } }
        // (A connection that comes and goes: a try every [SOONEST_MS] at most, each only after the phone has said it is online.)
        if (back != null) { delay((lastTry + SOONEST_MS - clock()).coerceIn(0L, SOONEST_MS)); wasOffline = false; waitMinutes = 0L }
    }

    /** Whether Open-Meteo is refusing the forecast's requests now (the weather says "busy"). */
    fun busy(): Boolean = gate.busy()
    /** Until when Open-Meteo refuses (epoch ms; past or 0 when it does not), as it changes. */
    val busyUntil: StateFlow<Long> get() = gate.until

    /** Forgets the forecast (the switch turned off): nothing of the weather is kept. */
    suspend fun clear() = lock.withLock { underWay?.second?.cancel(); underWay = null; withContext(Dispatchers.IO) { file.delete(); File(context.filesDir, "weather/grids").deleteRecursively(); _forecast.value = null; lastTry = 0L; waitMinutes = RETRY_MINUTES; lastTryFor = null } }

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
        /** How long Open-Meteo's own forecast waits for the blend, the air and the sea, to appear with them, before it is shown alone. */
        const val TOGETHER_MS = 2_000L
        /** From one try without a connection to the next, once there is one ([nextAsk]). */
        const val SOONEST_MS = 5_000L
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
