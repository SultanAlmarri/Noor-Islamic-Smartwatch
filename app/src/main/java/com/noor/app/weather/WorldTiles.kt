package com.noor.app.weather

import android.util.Log
import com.noor.app.ui.weather.map.MapTileLooks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * (Map round 15, the owner, 11 December 2026: "It still doesn't load the whole world. When I click on a specific weather
 * setting, I should be able to see the entire world with that weather setting.") The forecast of the whole world as map
 * tiles: MET Norway's map service (`tiles.yr.no`, the tiles behind Yr's maps), the temperature, the wind and the rain,
 * hour by hour for some two and a half days, at every zoom up to 5 or 6 (about 5 km a pixel), from a cache in front of it.
 * Its tiles hold numbers coded as colours; the phone draws them in the map's own colours as they arrive
 * ([MapTileLooks.Look.YR_TEMP] and the rest), so the map shows the whole world at once, and only what is on screen is
 * fetched. Open-Meteo's grid of points (with its daily limit) stays for the clouds, the dust and the air, and for these
 * three where the tiles cannot be had.
 *
 * Terms (client.yr-maps.met.no/termsofservice, read 11 December 2026): no registration, CC BY 4.0; every request names
 * the app in its User-Agent as `<app name>/<contact e-mail>` ([USER_AGENT]); under 80 requests a second on average;
 * caching asked for (MapLibre keeps the tiles). The service calls itself beta and may move to a versioned address: the
 * address is one constant ([BASE]), and when its list or its tiles cannot be had the map draws these layers from
 * Open-Meteo's grid of points instead, as before.
 * The service learns the tiles asked for (the area looked at) and the IP address, as any map service; docs/PRIVACY.md.
 */
object WorldTiles {
    private const val TAG = "NoorWorldTiles"
    const val HOST = "tiles.yr.no"
    /** The service's address (one place to change if it moves to a versioned path). */
    const val BASE = "https://$HOST/api"
    /** As the service's terms ask: the app's name and version, and the app's own contact address (not a person's). */
    val USER_AGENT = "Minhad/${com.noor.app.BuildConfigInfo.versionName} minhad.app@gmail.com"
    const val CREDIT = "MET Norway"

    enum class Set(val dataset: String, val look: MapTileLooks.Look) {
        TEMP("air-temperature", MapTileLooks.Look.YR_TEMP),
        WIND("wind", MapTileLooks.Look.YR_WIND),
        RAIN("precipitation-amount", MapTileLooks.Look.YR_RAIN),
    }

    /** A set's hours (epoch seconds, oldest first) and the address of each hour's tiles (`{z}/{x}/{y}`). */
    class Frames(val times: LongArray, val tiles: List<String>, val maxZoom: Float, val fetchedAt: Long,
                 /** Each picture is of the hour that begins at its time (the rain's), not of the moment. */ private val hours: Boolean = false) {
        init { require(times.isNotEmpty() && times.size == tiles.size) }

        /** The hour nearest [epochSec], for the rain the hour holding it (the first or the last beyond them). */
        fun nearest(epochSec: Long): Int {
            if (hours) return times.indexOfLast { it <= epochSec }.coerceAtLeast(0)
            var best = 0
            for (i in times.indices) if (kotlin.math.abs(times[i] - epochSec) < kotlin.math.abs(times[best] - epochSec)) best = i
            return best
        }

        /** Hour [i]'s tiles, to be drawn as [look]. */
        fun url(i: Int, look: MapTileLooks.Look) = MapTileLooks.mark(tiles[i], look)
    }


    /**
     * A list as the map uses it: the rain's pictures at the hour they begin, as everywhere in the app
     * ([Forecast.Hourly.over]). MET Norway writes the rain of 3 to 4 PM at 4 PM. It does not say so; measured on
     * 25 December 2026: nine hourly tiles over the Southern Ocean against ECMWF's hourly rain (Open-Meteo, whose hour is
     * the one before its time) at 36 points, n = 324: correlation 0.87 at the same time, 0.65 and 0.67 an hour to either side.
     */
    internal fun begun(s: Set, f: Frames): Frames =
        if (s != Set.RAIN) f else Frames(LongArray(f.times.size) { f.times[it] - 3600 }, f.tiles, f.maxZoom, f.fetchedAt, hours = true)

    class Result(val frames: Frames?, val failure: MapTileLooks.Failure?)

    private val kept = java.util.concurrent.ConcurrentHashMap<Set, Frames>()
    /**
     * (Map round 17) One lock for each set: before, one lock for the three made them come one after another (the
     * temperature's list in 0.5-1.3 s, the rain's only after 0.9-1.9 s, on the emulator, 11 December 2026). A second ask
     * for the same set waits for the first and takes its answer.
     */
    private val locks = Set.entries.associateWith { Mutex() }

    /** (Map round 17) Where the lists are kept between the app's runs, so that the map opens on them at once. */
    @Volatile var dir: java.io.File? = null

    /** A set's hours, kept for [KEEP_SECONDS] (the service makes a new run about every 6 hours). */
    suspend fun load(s: Set): Result = com.noor.app.ui.weather.map.MapTrace.timed("list yr ${s.name}") { loadTimed(s) }

    /** A set's hours if on hand (in memory, fresh), without asking. */
    fun peek(s: Set): Frames? = kept[s]?.takeIf { recent(Instant.now().epochSecond, it.fetchedAt, KEEP_SECONDS) }

    private suspend fun loadTimed(s: Set): Result = locks.getValue(s).withLock {
        val now = Instant.now().epochSecond
        kept[s]?.takeIf { recent(now, it.fetchedAt, KEEP_SECONDS) }?.let { return@withLock Result(it, null) }
        // (Map round 17) The list kept on the phone, if its run is fresh: the tiles' addresses hold their run, and a run's
        // tiles are served for hours after the next run comes.
        val file = dir?.let { java.io.File(it, "yr-${s.dataset}.json") }
        withContext(Dispatchers.IO) { file?.takeIf { it.exists() }?.let { f -> runCatching { val o = JSONObject(f.readText()); parse(o.getString("list"), o.getLong("at")) }.getOrNull() } }
            ?.takeIf { recent(now, it.fetchedAt, KEEP_SECONDS) && it.times.last() > now }
            ?.let { val f = begun(s, it); kept[s] = f; return@withLock Result(f, null) }
        withContext(Dispatchers.IO) {
            val c = (URL("$BASE/${s.dataset}/available.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 15_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = c.responseCode
                if (code !in 200..299) { Log.i(TAG, "${s.dataset}: HTTP $code"); return@withContext Result(kept[s], MapTileLooks.Failure.REFUSED) }
                val text = c.inputStream.bufferedReader().use { it.readText() }
                val f = parse(text, now)?.let { begun(s, it) }
                if (f == null) Result(kept[s], MapTileLooks.Failure.REFUSED) else {
                    kept[s] = f
                    file?.let { out -> runCatching { out.parentFile?.mkdirs(); out.writeText(JSONObject().put("at", now).put("list", text).toString()) } }
                    Result(f, null)
                }
            } catch (e: java.io.IOException) {
                Log.i(TAG, "${s.dataset}: ${e.message}")
                Result(kept[s], MapTileLooks.Failure.OFFLINE)
            } finally { c.disconnect() }
        }
    }

    /** The service's list of a set's hours ([available.json]), the PNG tiles of each (their values are exact). */
    internal fun parse(json: String, fetchedAt: Long): Frames? = runCatching {
        val o = JSONObject(json)
        val a = o.getJSONArray("times")
        val times = ArrayList<Long>(); val tiles = ArrayList<String>()
        for (i in 0 until a.length()) {
            val t = a.getJSONObject(i)
            val png = t.optJSONObject("tiles")?.optString("png").orEmpty()
            if (png.isEmpty() || !png.startsWith("https://$HOST/")) continue
            times += Instant.parse(t.getString("time")).epochSecond; tiles += png
        }
        val order = times.indices.sortedBy { times[it] }
        if (order.isEmpty()) null
        else Frames(LongArray(order.size) { times[order[it]] }, order.map { tiles[it] }, o.optDouble("maxzoom", 5.0).toFloat(), fetchedAt)
    }.onFailure { Log.i(TAG, "parse: ${it.message}") }.getOrNull()

    private const val KEEP_SECONDS = 45 * 60L

    /** Forgets the lists (the test hook's cold start). */
    fun clear() { kept.clear(); dir?.listFiles()?.filter { it.name.startsWith("yr-") }?.forEach { it.delete() } }
}
