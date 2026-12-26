package com.noor.app.weather

import android.content.Context
import android.util.Log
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

/**
 * (0.36, fog) Fog and visibility data for the place of the prayer times, fetched by the phone itself and only while the
 * Real weather switch is on (the weather page asks; turning the switch off calls [clear]):
 *
 * - **DWD MOSMIX** for the nearest station within [Stations.MAX_KM] (opendata.dwd.de, CC BY 4.0): one file of about
 *   10–20 KB, asked again when the kept one is more than [MOSMIX_HOURS] hours old (DWD issues a new one every six
 *   hours), with its ETag, so an unchanged file is not sent again.
 * - **METARs** of up to three nearest airports within [Stations.MAX_KM] (aviationweather.gov's Data API, in one
 *   request), asked again after [METAR_MINUTES] minutes (airports report every half hour or hour).
 *
 * The stations are chosen on the phone from the bundled lists ([Stations]): no position is sent, only the station's
 * file name or the airport codes (which still say roughly where the place is: docs/PRIVACY.md). What comes back is kept
 * in files/weather/fog. A failed request waits [RETRY_MINUTES] minutes; a refusal for too many requests, an hour.
 */
class FogRepository(private val context: Context) {
    /** The station forecast in use, with its station and distance. */
    class StationForecast(val data: Mosmix, val station: Station, val km: Double, val fetchedAt: Long)
    /** The airports' latest reports (nearest first) and the airports asked about. */
    class Observations(val reports: List<Pair<Metar, Pair<Station, Double>>>, val fetchedAt: Long) {
        /** The nearest airport whose report is under [MAX_REPORT_HOURS] old at [nowSec], or null. */
        fun current(nowSec: Long): Pair<Metar, Pair<Station, Double>>? =
            reports.firstOrNull { nowSec - it.first.observed in -900L..MAX_REPORT_HOURS * 3600L }

        /**
         * (Bug hunt) The reports of airports within [Stations.MAX_KM] of [lat],[lon], with their distances from there,
         * nearest first: the reports kept may be the last place's (until the refresh for this one is back). Null where
         * every report kept is from elsewhere.
         */
        fun near(lat: Double, lon: Double): Observations? {
            val here = reports.map { (m, at) -> m to (at.first to at.first.km(lat, lon)) }.filter { it.second.second <= Stations.MAX_KM }.sortedBy { it.second.second }
            return if (here.isEmpty() && reports.isNotEmpty()) null else Observations(here, fetchedAt)
        }
    }

    private val _mosmix = MutableStateFlow<StationForecast?>(null)
    val mosmix: StateFlow<StationForecast?> = _mosmix
    private val _metar = MutableStateFlow<Observations?>(null)
    val metar: StateFlow<Observations?> = _metar
    private val _stationNear = MutableStateFlow<Boolean?>(null)
    /** Whether a MOSMIX station is within reach of the place (null until known): without one, the model stands in. */
    val stationNear: StateFlow<Boolean?> = _stationNear

    private val lock = Mutex()
    private val dir get() = File(context.filesDir, "weather/fog")
    private var loaded = false
    private var mosmixWait = 0L; private var metarWait = 0L
    @Volatile private var mosmixList: List<Station>? = null
    @Volatile private var metarList: List<Station>? = null

    private fun mosmixStations() = mosmixList ?: Stations.parseMosmix(context.assets.open("weather/mosmix_stations.txt").bufferedReader().use { it.readText() }).also { mosmixList = it }
    private fun metarStations() = metarList ?: Stations.parseMetar(context.assets.open("weather/metar_stations.txt").bufferedReader().use { it.readText() }).also { metarList = it }

    /** The data kept on the phone, read once. */
    private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            val meta = JSONObject(File(dir, "mosmix.json").readText())
            val m = Mosmix.parseKmz(File(dir, "mosmix.kmz").readBytes())
            val s = mosmixStations().firstOrNull { it.id == meta.getString("station") } ?: return@runCatching
            _mosmix.value = StationForecast(m, s, meta.getDouble("km"), meta.getLong("fetchedAt"))
        }
        runCatching {
            val o = JSONObject(File(dir, "metar.json").readText())
            _metar.value = observations(o.getString("body"), o.getString("ids").split(','), o.getDouble("lat"), o.getDouble("lon"), o.getLong("fetchedAt"))
        }
    }

    private fun observations(body: String, ids: List<String>, lat: Double, lon: Double, fetchedAt: Long): Observations {
        val st = metarStations()
        val reports = Metar.parseList(body).mapNotNull { m ->
            val s = st.firstOrNull { it.id == m.icao } ?: return@mapNotNull null
            if (m.icao !in ids) return@mapNotNull null
            m to (s to s.km(lat, lon))
        }.sortedBy { it.second.second }
        return Observations(reports, fetchedAt)
    }

    /**
     * (Bug hunt, 9 Dec 2026) What is kept on the phone, read from its files if this process has not read them yet;
     * nothing is downloaded. The background alert check runs in a fresh process, where [mosmix] was always null
     * until the weather page called [refresh], so a station's fog forecast never raised an alert there.
     */
    suspend fun kept(): StationForecast? = lock.withLock { withContext(Dispatchers.IO) { load(); _mosmix.value } }

    /**
     * Brings both up to date for the place at [lat],[lon] if they are old or for another place. Call it only while the
     * Real weather switch is on.
     */
    suspend fun refresh(lat: Double, lon: Double, force: Boolean = false) = lock.withLock {
        withContext(Dispatchers.IO) {
            load()
            val now = System.currentTimeMillis() / 1000
            runCatching { refreshMosmix(lat, lon, now, force) }.onFailure { Log.i(TAG, "mosmix: ${it.message}") }
            runCatching { refreshMetar(lat, lon, now, force) }.onFailure { Log.i(TAG, "metar: ${it.message}") }
        }
    }

    /** (A wait longer than any given was set before the clock was put back.) */
    private fun waits(now: Long, until: Long) = until - now in 1..TOO_MANY_MINUTES * 60

    private fun refreshMosmix(lat: Double, lon: Double, now: Long, force: Boolean) {
        val near = Stations.nearest(mosmixStations(), lat, lon)
        _stationNear.value = near.isNotEmpty()
        if (near.isEmpty()) { if (_mosmix.value != null) { File(dir, "mosmix.kmz").delete(); File(dir, "mosmix.json").delete(); _mosmix.value = null }; return }
        val kept = _mosmix.value
        // (Bug hunt, 10 December 2026) Kept from any of the nearest stations (the nearest may have no file): fresh is fresh,
        // and its ETag is sent; before, a 404 at the nearest meant the full file again every 15 minutes.
        val sameStation = kept != null && near.any { it.first.id == kept.station.id }
        if (!force && sameStation && recent(now, kept!!.fetchedAt, MOSMIX_HOURS * 3600)) return
        if (!force && waits(now, mosmixWait)) return
        val etag = if (sameStation) runCatching { JSONObject(File(dir, "mosmix.json").readText()).optString("etag") }.getOrNull() else null
        for ((s, km) in near) {
            val r = get("$MOSMIX_BASE/${s.id}/kml/MOSMIX_L_LATEST_${s.id}.kmz", if (s.id == kept?.station?.id) etag else null, gzip = false)
            when (r.code) {
                304 -> { kept?.let { save(it.data, s, km, now, etag) }; return }
                in 200..299 -> {
                    val m = Mosmix.parseKmz(r.body)
                    dir.mkdirs()
                    File(dir, "mosmix.kmz").writeBytes(r.body)
                    save(m, s, km, now, r.etag)
                    return
                }
                404 -> continue   // (a station of the list without a file: the next nearest)
                429, 403 -> { mosmixWait = now + TOO_MANY_MINUTES * 60; return }
                else -> { mosmixWait = now + RETRY_MINUTES * 60; return }
            }
        }
        mosmixWait = now + RETRY_MINUTES * 60
    }

    private fun save(m: Mosmix, s: Station, km: Double, now: Long, etag: String?) {
        dir.mkdirs()
        File(dir, "mosmix.json").writeText(JSONObject().put("station", s.id).put("km", km).put("fetchedAt", now).put("etag", etag ?: "").toString())
        _mosmix.value = StationForecast(m, s, km, now)
    }

    private fun refreshMetar(lat: Double, lon: Double, now: Long, force: Boolean) {
        val near = Stations.nearest(metarStations(), lat, lon)
        if (near.isEmpty()) { if (_metar.value != null) { File(dir, "metar.json").delete(); _metar.value = null }; return }
        val ids = near.map { it.first.id }
        val kept = _metar.value
        val keptIds = runCatching { JSONObject(File(dir, "metar.json").readText()).getString("ids").split(',') }.getOrNull()
        if (!force && kept != null && keptIds == ids && recent(now, kept.fetchedAt, METAR_MINUTES * 60)) return
        if (!force && waits(now, metarWait)) return
        val r = get("$METAR_URL?ids=${ids.joinToString(",")}&format=json", null, gzip = true)
        when (r.code) {
            in 200..299 -> {
                val body = if (r.code == 204) "[]" else String(r.body, Charsets.UTF_8)
                val o = observations(body, ids, lat, lon, now)
                dir.mkdirs()
                File(dir, "metar.json").writeText(JSONObject().put("ids", ids.joinToString(",")).put("lat", lat).put("lon", lon).put("fetchedAt", now).put("body", body).toString())
                _metar.value = o
            }
            429, 403 -> metarWait = now + TOO_MANY_MINUTES * 60
            else -> metarWait = now + RETRY_MINUTES * 60
        }
    }

    /**
     * A station's name to show: the airport's name where the station is an airport Minhad knows (in Arabic where one
     * was written), otherwise DWD's own (written in capitals there, shown in title case).
     */
    fun nameOf(s: Station, arabic: Boolean): String {
        val airport = s.icao.takeIf { it.isNotBlank() }?.let { ic -> metarList?.firstOrNull { it.id == ic } }
        if (airport != null) return if (arabic && airport.nameAr.isNotBlank()) airport.nameAr else airport.name
        if (arabic && s.nameAr.isNotBlank()) return s.nameAr
        return titleCase(s.name)
    }

    /** Forgets everything kept (the Real weather switch turned off). */
    suspend fun clear() = lock.withLock {
        withContext(Dispatchers.IO) { dir.deleteRecursively(); _mosmix.value = null; _metar.value = null; _stationNear.value = null; mosmixWait = 0; metarWait = 0 }
    }

    private class Answer(val code: Int, val body: ByteArray, val etag: String?)

    private fun get(url: String, etag: String?, gzip: Boolean): Answer {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 20_000
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
            if (gzip) setRequestProperty("Accept-Encoding", "gzip")
            if (!etag.isNullOrEmpty()) setRequestProperty("If-None-Match", etag)
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) return Answer(code, ByteArray(0), null)
            val raw = c.inputStream
            val s = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            val bytes = s.use { it.readBytes() }
            require(bytes.size <= MAX_BYTES) { "too large" }
            return Answer(code, bytes, c.getHeaderField("ETag"))
        } finally { c.disconnect() }
    }

    companion object {
        private const val TAG = "NoorFog"
        const val MOSMIX_BASE = "https://opendata.dwd.de/weather/local_forecasts/mos/MOSMIX_L/single_stations"
        const val METAR_URL = "https://aviationweather.gov/api/data/metar"
        const val MOSMIX_HOURS = 3L
        const val METAR_MINUTES = 20L
        const val RETRY_MINUTES = 10L
        const val TOO_MANY_MINUTES = 60L
        /** A report older than this is not shown as "now". */
        const val MAX_REPORT_HOURS = 3L
        private const val MAX_BYTES = 2_000_000

        fun titleCase(n: String): String = n.lowercase().split(' ').joinToString(" ") { w ->
            w.split('/').joinToString("/") { p -> p.split('-').joinToString("-") { q -> q.replaceFirstChar { it.titlecase() } } }
        }

        @Volatile private var shared: FogRepository? = null
        fun of(context: Context): FogRepository = shared ?: synchronized(this) { shared ?: FogRepository(context.applicationContext).also { shared = it } }
    }
}
