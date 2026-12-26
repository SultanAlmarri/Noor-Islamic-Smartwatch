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
import java.time.ZoneId
import kotlin.math.abs

/**
 * (0.36, plan 036 places) The weather of the places the user added, each fetched and kept on its own, and the
 * ensembles behind the forecast's confidence (for those places and for the prayer place).
 *
 * An added place's forecast is exactly the prayer place's: one [WeatherRepository] per place (its own file under
 * weather/places), so the same request, rounding (0.05°), User-Agent, parsing, freshness and back-off. It is asked for
 * only while its page is looked at, and only if the one kept is old. The prayer place keeps its own repository
 * (`AppContainer.weather`), which the home screen's degrees, the sky, the map and the notification read; nothing here
 * touches it.
 *
 * Everything here is deleted when the Real weather switch is turned off ([clear]); the list of places is not.
 */
class PlaceForecasts(private val context: Context) {
    val places = SavedPlacesStore(File(context.filesDir, "weather_places.json"))
    private val repos = HashMap<String, WeatherRepository>()
    private val ensembleLock = Mutex()
    private val confidences = HashMap<String, MutableStateFlow<Confidence?>>()
    private val ensembleTries = HashMap<String, Long>()
    private val ensembleWait = HashMap<String, Long>()

    @Synchronized
    fun repository(p: SavedPlace): WeatherRepository = repos.getOrPut(p.id) { WeatherRepository(context, "places/" + p.id, switchedOn = switchedOn) }

    /**
     * (Bug hunt, 9 Dec 2026) Whether the Real weather switch is on, asked by each place's repository before it fetches
     * and again before it keeps an answer: a fetch under way when the switch was turned off wrote the place's file
     * again after [clear] had deleted it (the prayer place's repository already asked).
     */
    private val switchedOn: suspend () -> Boolean = {
        (context.applicationContext as? com.noor.app.NoorApplication)?.container?.settings?.current()?.realWeather ?: true
    }

    /** The forecast kept for [p] (read from the phone on first use), as it changes. */
    fun forecast(p: SavedPlace): StateFlow<Forecast?> = repository(p).forecast

    /** Reads [p]'s kept forecast from the phone, if not yet read (nothing is fetched). */
    suspend fun load(p: SavedPlace) = repository(p).load()

    /** Fetches [p]'s weather if the one kept is old (30 minutes) or missing; returns the one on hand. */
    suspend fun refresh(p: SavedPlace): Forecast? {
        if (!network) { load(p); return forecast(p).value }
        return repository(p).refresh(p.point, runCatching { com.noor.prayer.geo.ZoneLaw.of(p.zoneId) }.getOrDefault(ZoneId.of("UTC")))
    }

    /** Removes [p] from the list and deletes what was kept for it. */
    suspend fun remove(p: SavedPlace) {
        places.remove(p.id)
        // (25 December 2026) A fetch goes on when its page is left ([WeatherRepository]): it may not write the file again.
        synchronized(this) { repos[p.id] }?.stop()
        withContext(Dispatchers.IO) {
            File(context.filesDir, "weather/places/${p.id}.json").delete()
            File(ensembleDir, "${p.id}.json").delete()
        }
        synchronized(this) { repos.remove(p.id) }
        ensembleLock.withLock { synchronized(confidences) { confidences.remove(p.id)?.value = null }; keptFor.remove(p.id) }
    }

    /** Forgets every kept forecast and ensemble (the switch turned off). The list of places stays. */
    suspend fun clear() {
        synchronized(this) { repos.values.toList() }.forEach { it.stop() }
        withContext(Dispatchers.IO) { File(context.filesDir, "weather/places").deleteRecursively() }
        synchronized(this) { repos.clear() }
        // (Bug hunt, 9 Dec 2026) The ensembles deleted under their lock: an ensemble fetch under way (it holds the lock)
        // wrote its file after the folder had gone.
        ensembleLock.withLock {
            withContext(Dispatchers.IO) { ensembleDir.deleteRecursively() }
            synchronized(confidences) { confidences.values.forEach { it.value = null } }; keptFor.clear(); ensembleTries.clear()
        }
    }

    // ---- the ensemble ----

    private val ensembleDir get() = File(context.filesDir, "weather/ensemble")

    /** The confidence kept under [key] ("prayer" for the prayer place, else the place's id), as it changes. */
    fun confidence(key: String): StateFlow<Confidence?> = held(key)
    private fun held(key: String): MutableStateFlow<Confidence?> = synchronized(confidences) { confidences.getOrPut(key) { MutableStateFlow(null) } }

    /**
     * Fetches the ensemble for [point] (rounded to 0.05°, as the forecast) under [key] when the one kept is more than
     * [ENSEMBLE_FRESH_HOURS] old, for another place, or missing. Reads the kept one first. Never more often than that
     * for one place; a failed fetch waits [ENSEMBLE_RETRY_MINUTES] (a refusal for too many requests, two hours).
     */
    suspend fun refreshConfidence(key: String, point: GeoPoint, zone: ZoneId): Confidence? = ensembleLock.withLock {
        val flow = held(key)
        val lat = WeatherRepository.round(point.latitude); val lon = WeatherRepository.round(point.longitude)
        val file = File(ensembleDir, "$key.json")
        fun same(o: JSONObject) = abs(o.optDouble("lat", 999.0) - lat) < 1e-6 && abs(o.optDouble("lon", 999.0) - lon) < 1e-6
        val now = System.currentTimeMillis() / 1000
        // What is kept on the phone: shown at once, if for this place.
        val kept = flow.value?.takeIf { it.zone == zone && keptFor[key] == lat to lon } ?: withContext(Dispatchers.Default) {
            runCatching {
                val o = JSONObject(file.readText())
                if (!same(o)) null else Confidence(Ensemble.parse(o.getString("ensemble"), o.getLong("fetchedAt")), zone)
            }.getOrNull()
        }?.also { flow.value = it; keptFor[key] = lat to lon }
        // (The place moved and nothing is kept for where it is now: the old place's confidence is not shown for it.)
        if (kept == null && keptFor[key] != lat to lon) { flow.value = null; keptFor.remove(key) }
        if (kept != null && recent(now, kept.fetchedAt, ENSEMBLE_FRESH_HOURS * 3600L) || !network) return@withLock kept
        if (recent(now, ensembleTries[key] ?: 0L, (ensembleWait[key] ?: ENSEMBLE_RETRY_MINUTES) * 60L)) return@withLock kept
        // (12 Dec 2026) Open-Meteo refused one of the forecast's requests lately (the same IP): not asked until it may be.
        val gate = ForecastGate.of(context)
        withContext(Dispatchers.IO) { gate.warm() }
        if (!gate.allowed()) return@withLock kept
        ensembleTries[key] = now
        val fresh = withContext(Dispatchers.IO) {
            runCatching {
                val body = http(url(lat, lon, zone))
                val c = Confidence(Ensemble.parse(body, now), zone)
                // (Bug hunt, 9 Dec 2026) The switch turned off while the answer was on its way: nothing is kept.
                if (!switchedOn()) return@runCatching null
                ensembleDir.mkdirs()
                val tmp = File(ensembleDir, "$key.json.tmp")
                tmp.writeText(JSONObject().put("fetchedAt", now).put("lat", lat).put("lon", lon).put("ensemble", body).toString())
                tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
                c
            }.onFailure {
                Log.i(TAG, "ensemble: ${it.message}")
                if (it is TooManyRequests) gate.refused(it.retryAfterMs)
                ensembleWait[key] = if (it is TooManyRequests) TOO_MANY_MINUTES else ENSEMBLE_RETRY_MINUTES
            }.getOrNull()
        }
        if (fresh != null) { flow.value = fresh; keptFor[key] = lat to lon; ensembleWait.remove(key); gate.answered() }
        flow.value
    }

    private val keptFor = HashMap<String, Pair<Double, Double>>()

    private fun http(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 25_000
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
            setRequestProperty("Accept-Encoding", "gzip")
        }
        try {
            val code = c.responseCode
            if (code == 429) throw TooManyRequests(OpenMeteoLimit.retryAfterMs(c.getHeaderField("Retry-After"), System.currentTimeMillis()))
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val raw = c.inputStream
            val s = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            return s.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    companion object {
        private const val TAG = "NoorWeather"
        const val ENSEMBLE_FRESH_HOURS = 6L
        const val ENSEMBLE_RETRY_MINUTES = 30L
        const val TOO_MANY_MINUTES = 120L
        /** The key of the prayer place's ensemble. */
        const val PRAYER = "prayer"

        /** The ensemble request: the rounded position, its zone, the two values, the 15 days ECMWF's ensemble covers. */
        fun url(lat: Double, lon: Double, zone: ZoneId): String =
            "https://ensemble-api.open-meteo.com/v1/ensemble?latitude=$lat&longitude=$lon&timezone=${URLEncoder.encode(com.noor.prayer.geo.ZoneLaw.plain(zone), "UTF-8")}" +
                "&timeformat=unixtime&models=${Ensemble.MODEL}&hourly=temperature_2m,precipitation&forecast_days=15"

        /** For tests: false keeps every place to what is kept on the phone (nothing is fetched). */
        @Volatile var network = true
        @Volatile private var shared: PlaceForecasts? = null
        fun of(context: Context): PlaceForecasts = shared ?: synchronized(this) { shared ?: PlaceForecasts(context.applicationContext).also { shared = it } }
    }
}
