package com.noor.app.weather

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * (0.36) The weather over a region, for the map: a regular grid of Open-Meteo points (one request for the whole grid),
 * hour by hour for two days. The map's colours and its moving wind are drawn from it on the phone, straight between
 * the points and between the hours (the rain: the hour's own, [hourly]): a picture of the forecast at the grid's spacing, not finer.
 *
 * Values: temperature °C, wind km/h (as east and north parts, so it can be blended), rain mm in the hour, cloud %,
 * dust µg/m³ and the US air index (Copernicus CAMS, through Open-Meteo). NaN where the service gave nothing.
 */
class WeatherGrid(
    val south: Double, val west: Double, val step: Double,
    /** Points from south to north, and from west to east. */
    val rows: Int, val cols: Int,
    val time: LongArray,
    private val fields: Map<Field, FloatArray>,
    val fetchedAt: Long,
) {
    /**
     * [hourly]: what the service gives for a whole hour, not for a moment (the rain that falls in it, its strongest gust): kept here at the hour it
     * begins, and the same to its end. (26 December 2026) It was blended with the next hour's like a temperature: "Now" at 3:45 PM was a quarter of
     * this hour's rain and three quarters of the next one's, where the place's card under it and the page gave this hour's.
     */
    enum class Field(val hourly: Boolean = false) { TEMP, WIND_U, WIND_V, GUSTS(true), RAIN(true), CLOUD, DUST, AQI }

    val north get() = south + step * (rows - 1)
    val east get() = west + step * (cols - 1)
    val hours get() = time.size
    fun has(f: Field) = fields.containsKey(f)

    /** The fractional hour of [epochSec] in [time], clamped. */
    fun hourIndex(epochSec: Long): Float = if (time.size < 2) 0f else ((epochSec - time[0]) / 3600f).coerceIn(0f, (time.size - 1).toFloat())

    /**
     * (Map round 13) [lon] moved by whole turns of the Earth into the grid's own span where it can be: the map's
     * longitudes run on past 180° (a view across the date line) while the touch and the place give them from −180° to 180°.
     */
    fun wrapLon(lon: Double): Double {
        if (lon >= west - 1e-9 && lon <= east + 1e-9) return lon
        val k = Math.floor((lon - west) / 360.0)
        val x = lon - k * 360.0
        return if (x <= east + 1e-9) x else lon
    }

    /** The whole turns (a multiple of 360°) to add to the grid's longitudes to bring its middle nearest [centerLon]. */
    fun lonShiftFor(centerLon: Double): Double = Math.round((centerLon - (west + east) / 2) / 360.0) * 360.0

    /**
     * (Map round 13) Whether this grid can stand for a view from [s],[w] to [n],[e] (longitudes may run past 180°) that
     * would be fetched at [wantStep]: it covers the whole view, whole turns of the Earth apart allowed, and its points are
     * no farther apart than asked (a finer grid from a closer look serves a wider look as long as it covers it).
     */
    fun serves(s: Double, w: Double, n: Double, e: Double, wantStep: Double): Boolean {
        if (step > wantStep + 1e-9) return false
        // (Up to ±85°, the map's edge, or the lattice's last row short of the poles: a coarse world grid's rows stop at
        // 84° when 12° apart, and the sliver beyond is left.)
        val sMin = maxOf(-85.0, Math.ceil(-90.0 / step - 1e-9) * step); val nMax = minOf(85.0, Math.floor(90.0 / step + 1e-9) * step)
        if (s.coerceAtLeast(sMin) < south - 1e-9 || n.coerceAtMost(nMax) > north + 1e-9) return false
        if (e - w >= 360.0 - 1e-9) return east - west >= 360.0 - step - 1e-9
        val w1 = wrapLon(w)
        return w1 >= west - 1e-9 && w1 + (e - w) <= east + 1e-9
    }

    /** [f] at a place and moment, straight between the four points and the two hours around it (or in its hour, [Field.hourly]); NaN outside the grid. */
    fun sample(f: Field, lat: Double, lon: Double, hour: Float): Float {
        val v = fields[f] ?: return Float.NaN
        val y = (lat - south) / step; val x = (wrapLon(lon) - west) / step
        if (y < 0 || x < 0 || y > rows - 1 || x > cols - 1) return Float.NaN
        val r0 = floor(y).toInt().coerceAtMost(rows - 2); val c0 = floor(x).toInt().coerceAtMost(cols - 2)
        val fy = (y - r0).toFloat(); val fx = (x - c0).toFloat()
        val t0 = hour.toInt().coerceIn(0, hours - 1); val t1 = (t0 + 1).coerceAtMost(hours - 1); val ft = if (f.hourly) 0f else hour - t0
        // (Round 8) Between the points a smooth (Catmull-Rom) curve, not straight lines: straight lines drew rain on a
        // coarse grid as diamonds (the emulator, 9 December). Where a neighbour is missing, the straight line.
        fun at(t: Int): Float {
            val b = t * rows * cols
            fun p(r: Int, c: Int) = v[b + r.coerceIn(0, rows - 1) * cols + c.coerceIn(0, cols - 1)]
            fun cr(a: Float, b0: Float, c: Float, d: Float, x: Float): Float =
                b0 + 0.5f * x * (c - a + x * (2f * a - 5f * b0 + 4f * c - d + x * (3f * (b0 - c) + d - a)))
            var acc = 0f; val rowsV = FloatArray(4)
            for (k in 0 until 4) {
                val r = r0 - 1 + k
                rowsV[k] = cr(p(r, c0 - 1), p(r, c0), p(r, c0 + 1), p(r, c0 + 2), fx)
            }
            acc = cr(rowsV[0], rowsV[1], rowsV[2], rowsV[3], fy)
            if (!acc.isNaN()) return acc
            val a00 = v[b + r0 * cols + c0]; val a01 = v[b + r0 * cols + c0 + 1]
            val a10 = v[b + (r0 + 1) * cols + c0]; val a11 = v[b + (r0 + 1) * cols + c0 + 1]
            // (0.36 bug hunt) Straight between the four, from those the service gave: one missing point no longer leaves
            // a clear disc around it on the map (NaN only where all four are missing).
            var sw = 0f; var sv = 0f
            fun add(v0: Float, wt: Float) { if (!v0.isNaN() && wt > 0f) { sw += wt; sv += v0 * wt } }
            add(a00, (1 - fx) * (1 - fy)); add(a01, fx * (1 - fy)); add(a10, (1 - fx) * fy); add(a11, fx * fy)
            if (sw > 0f) return sv / sw
            val near = listOf(a00, a01, a10, a11).firstOrNull { !it.isNaN() }
            return near ?: Float.NaN
        }
        val a = at(t0)
        val out = if (t1 == t0 || ft == 0f) a else a + (at(t1) - a) * ft
        // (The curve can overshoot a little: nothing below none, no cloud above a full sky.)
        return when (f) {
            Field.TEMP, Field.WIND_U, Field.WIND_V -> out
            Field.CLOUD -> out.coerceIn(0f, 100f)
            else -> out.coerceAtLeast(0f)
        }
    }

    /**
     * (Map round 13) [f] at every point (rows from the south, each from the west) at [hour], straight between the two hours
     * around it (or in its hour, [Field.hourly]); for the map's picture, which curves between the points itself. Null if the grid has no [f].
     */
    fun pointsAt(f: Field, hour: Float): FloatArray? {
        val v = fields[f] ?: return null
        val n = rows * cols
        val t0 = hour.toInt().coerceIn(0, hours - 1); val t1 = (t0 + 1).coerceAtMost(hours - 1); val ft = (hour - t0).coerceIn(0f, 1f)
        if (f.hourly) return FloatArray(n) { v[t0 * n + it] }
        return FloatArray(n) { i ->
            val a = v[t0 * n + i]; val b = v[t1 * n + i]
            if (a.isNaN()) b else if (b.isNaN()) a else a + (b - a) * ft
        }
    }

    /** Whether the grid goes all the way round the Earth (its last column is its first again). */
    val wholeWorld get() = east - west >= 360.0 - step - 1e-9

    /**
     * (Map round 15) A whole-world grid widened by at least [extra] degrees on each side, its columns repeated round the
     * Earth, so that its picture still covers a view that runs past ±180°, or the world's copies side by side on a phone
     * zoomed far out (the map draws a picture once, not on each copy of the world). Any other grid is itself.
     */
    fun widened(extra: Double): WeatherGrid {
        if (!wholeWorld) return this
        val add = ceil(extra / step - 1e-9).toInt(); val turn = cols - 1
        val nc = cols + 2 * add
        // (And a row more toward each pole where its rows stop short of the map's edge, ±85.05°, the last row's values
        // repeated: the picture then reaches the map's top and bottom.)
        val padS = if (south > -85.0511) 1 else 0; val padN = if (north < 85.0511) 1 else 0
        val nr = rows + padS + padN
        val nf = fields.mapValues { (_, v) ->
            FloatArray(hours * nr * nc) { i ->
                val t = i / (nr * nc); val r = ((i / nc) % nr - padS).coerceIn(0, rows - 1); val c = i % nc
                v[t * rows * cols + r * cols + Math.floorMod(c - add, turn)]
            }
        }
        return WeatherGrid(south - padS * step, west - add * step, step, nr, nc, time, nf, fetchedAt)
    }

    fun windSpeed(lat: Double, lon: Double, hour: Float): Float =
        hypot(sample(Field.WIND_U, lat, lon, hour), sample(Field.WIND_V, lat, lon, hour))

    /** The way the wind blows from, degrees clockwise from north (as the forecast gives it). */
    fun windFrom(lat: Double, lon: Double, hour: Float): Float {
        val u = sample(Field.WIND_U, lat, lon, hour); val v = sample(Field.WIND_V, lat, lon, hour)
        return ((Math.toDegrees(kotlin.math.atan2(-u.toDouble(), -v.toDouble())).toFloat() + 360f) % 360f)
    }

    /** Whether this grid covers [r] at least as finely as it asks. */
    fun covers(r: Region): Boolean = r.step >= step - 1e-9 && r.south >= south - 1e-9 && r.north <= north + 1e-9 &&
        wrapLon(r.west).let { w -> w >= west - 1e-9 && w + (r.east - r.west) <= east + 1e-9 }

    /** A region to fetch: its south-west corner and spacing snapped to a fixed lattice, so nearby views share a grid. */
    class Region(val south: Double, val west: Double, val step: Double, val rows: Int, val cols: Int) {
        val north get() = south + step * (rows - 1)
        val east get() = west + step * (cols - 1)
        val points get() = rows * cols
        val key get() = String.format(Locale.ROOT, "%.3f_%.3f_%.3f_%d_%d", south, west, step, rows, cols)

        companion object {
            /**
             * (Map round 13) The most points asked for at once. Open-Meteo counts each point as one call, and its free
             * service allows 600 a minute, 5 000 an hour and 10 000 a day from one address (its X-RateLimit headers and
             * terms, checked 10 December 2026): a view's grid stays well under a minute's worth.
             */
            const val MAX_POINTS = 300
            /**
             * (Map round 17) The most points of the map's own view grid: 120 (one part, [WeatherGrids.CHUNK]), about 2.5°
             * apart at the opening zoom. The clouds take their look from [com.noor.app.ui.weather.map.CloudLook], not
             * from more points; an opening's grid costs 120 of Open-Meteo's calls, not 190 (and 190 more for the air).
             */
            const val VIEW_POINTS = 120
            /**
             * (Map round 15) The whole world's grid, under every view (so no part of the world is ever without weather):
             * 12° apart, 465 points (within a minute's share, [GridBudget.PER_MINUTE]), asked for once and kept for
             * [WeatherGrids.keepFor] (six hours); the view's own, finer grid is laid over it close in.
             */
            const val WORLD_POINTS = 500
            fun world(): Region = around(-85.0, -180.0, 85.0, 180.0, WORLD_POINTS)
            /** The lattice's spacings (degrees), finest first: never closer than about 10 km (docs/PRIVACY.md). */
            val STEPS = doubleArrayOf(0.1, 0.15, 0.2, 0.25, 0.3, 0.4, 0.5, 0.6, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 9.0, 10.0, 12.0, 15.0, 18.0, 20.0)
            /** The margin fetched beyond each side of the view, as a share of the view (a small move needs nothing new). */
            const val MARGIN = 0.1

            /**
             * (Map round 13, the owner, 10 December 2026: "the weather only covers a square around my place") The grid that
             * holds the view from [s],[w] to [n],[e] (with a margin), as finely as [maxPoints] allow: coarse over the whole
             * world, fine close in. Longitudes may run past ±180° (a view across the date line, or the world's copies side
             * by side): a view wider than the Earth takes the Earth once, centred on it. Latitudes stop at ±85°, as the map.
             */
            fun around(s: Double, w: Double, n: Double, e: Double, maxPoints: Int = MAX_POINTS): Region {
                val padLat = (n - s) * MARGIN; val padLon = (e - w) * MARGIN
                val s1 = (s - padLat).coerceIn(-85.0, 84.0); val n1 = (n + padLat).coerceIn(s1 + 0.1, 85.0)
                var w1 = w - padLon; var e1 = e + padLon
                if (e1 - w1 >= 360.0) { val c = (w + e) / 2; w1 = c - 180.0; e1 = c + 180.0 }
                for (step in STEPS) {
                    var south = floor(s1 / step) * step
                    if (south < -90.0 - 1e-9) south += step
                    var rows = ceil((n1 - south) / step - 1e-9).toInt() + 1
                    while (rows > 2 && south + (rows - 1) * step > 90.0 + 1e-9) rows--
                    val west = floor(w1 / step) * step
                    // (A whole Earth is one turn: its last column is its first again, so it joins up on the map.)
                    val cols = if (e1 - w1 >= 360.0 - 1e-9) (360.0 / step).roundToInt() + 1 else ceil((e1 - west) / step - 1e-9).toInt() + 1
                    if (rows.coerceAtLeast(2) * cols.coerceAtLeast(2) <= maxPoints || step == STEPS.last())
                        return Region(south, west, step, rows.coerceAtLeast(2), cols.coerceAtLeast(2))
                }
                error("unreachable")
            }
        }
    }

    companion object {
        fun parse(forecast: String, air: String?, south: Double, west: Double, step: Double, rows: Int, cols: Int, fetchedAt: Long): WeatherGrid {
            val n = rows * cols
            val fa = list(forecast, n)
            val time = fa.getJSONObject(0).getJSONObject("hourly").getJSONArray("time").let { a -> LongArray(a.length()) { a.getLong(it) } }
            val hours = time.size
            fun field(src: JSONArray, key: String, map: (Float) -> Float = { it }): FloatArray? {
                if (!src.getJSONObject(0).getJSONObject("hourly").has(key)) return null
                val out = FloatArray(hours * n) { Float.NaN }
                for (p in 0 until n) {
                    val a = src.getJSONObject(p).getJSONObject("hourly").optJSONArray(key) ?: continue
                    for (t in 0 until minOf(hours, a.length())) if (!a.isNull(t)) out[t * n + p] = map(a.optDouble(t, Double.NaN).toFloat())
                }
                return out
            }
            val fields = HashMap<Field, FloatArray>()
            field(fa, "temperature_2m")?.let { fields[Field.TEMP] = it }
            // (Written for the hour before each time: here at the hour it begins, as in the forecast ([Forecast.Hourly.over]);
            // so the last hour's is not known.)
            fun begun(r: FloatArray) = FloatArray(r.size) { r.getOrElse(it + n) { Float.NaN } }
            field(fa, "precipitation")?.let { fields[Field.RAIN] = begun(it) }
            field(fa, "cloud_cover")?.let { fields[Field.CLOUD] = it }
            field(fa, "wind_gusts_10m")?.let { fields[Field.GUSTS] = begun(it) }
            val sp = field(fa, "wind_speed_10m"); val dir = field(fa, "wind_direction_10m")
            if (sp != null && dir != null) {
                // (The wind blows toward the opposite of where it comes from: east and north parts of that.)
                fields[Field.WIND_U] = FloatArray(sp.size) { val r = Math.toRadians(dir[it].toDouble()); (-sp[it] * sin(r)).toFloat() }
                fields[Field.WIND_V] = FloatArray(sp.size) { val r = Math.toRadians(dir[it].toDouble()); (-sp[it] * cos(r)).toFloat() }
            }
            if (air != null) runCatching {
                val aa = list(air, n)
                val atime = aa.getJSONObject(0).getJSONObject("hourly").getJSONArray("time").let { a -> LongArray(a.length()) { a.getLong(it) } }
                // (The air's hours are put on the forecast's.)
                fun airField(key: String): FloatArray? {
                    val raw = field(aa, key) ?: return null
                    val ah = atime.size
                    return FloatArray(hours * n) { i ->
                        val t = i / n; val p = i % n
                        val k = ((time[t] - atime[0]) / 3600L).toInt()
                        if (k in 0 until ah) raw.getOrElse(k * n + p) { Float.NaN } else Float.NaN
                    }
                }
                airField("dust")?.let { fields[Field.DUST] = it }
                airField("us_aqi")?.let { fields[Field.AQI] = it }
            }.onFailure { Log.i("NoorWeather", "grid air: ${it.message}") }
            return WeatherGrid(south, west, step, rows, cols, time, fields, fetchedAt)
        }

        private fun list(json: String, n: Int): JSONArray {
            val t = json.trimStart()
            val a = if (t.startsWith("[")) JSONArray(t) else JSONArray().put(JSONObject(t))
            require(a.length() == n) { "grid: ${a.length()} of $n points" }
            return a
        }
    }
}

/**
 * Fetches and keeps the map's grids: an hour on the phone (files in weather/grids, the last few in memory), so that
 * opening the map again, or moving it a little, asks Open-Meteo nothing.
 */
class WeatherGrids(
    private val context: Context,
    /** (Tests) The network: the answer to a request's address and body, or a throw. */
    private val network: ((String, String) -> String)? = null,
) {
    private val lock = Mutex()
    /**
     * (Map round 17) One lock for each grid, not one for all: before, the view's grid, waiting for Open-Meteo's minute
     * share, kept the world's grid waiting behind it (the dust layer took 20 s on the emulator, 11 December 2026).
     */
    private val locks = HashMap<String, Mutex>()
    private fun lockFor(key: String) = synchronized(locks) { locks.getOrPut(key) { Mutex() } }
    private val memory = LinkedHashMap<String, WeatherGrid>()
    private val dir get() = File(context.filesDir, "weather/grids")

    /**
     * (Bug hunt, 9 Dec 2026) Forgets every grid, on the phone and in memory (the switch turned off), under the grids' own
     * lock: a grid fetch under way finishes first, and finding the switch off keeps nothing.
     */
    suspend fun clear() = lock.withLock { withContext(Dispatchers.IO) { dir.deleteRecursively(); synchronized(memory) { memory.clear() } } }

    /** A grid that covers [r] (kept or fetched), with the air when [air]; null if none could be had. */
    suspend fun get(r: WeatherGrid.Region, air: Boolean): WeatherGrid? =
        com.noor.app.ui.weather.map.MapTrace.timed("grid points=${r.points} step=${r.step} air=$air") { getTimed(r, air) }

    private suspend fun getTimed(r: WeatherGrid.Region, air: Boolean): WeatherGrid? = lockFor(r.key + air).withLock {
        val now = System.currentTimeMillis() / 1000
        fun fresh(g: WeatherGrid) = recent(now, g.fetchedAt, keepFor(g.step)) && (!air || g.has(WeatherGrid.Field.DUST))
        synchronized(memory) { memory.values.firstOrNull { it.covers(r) && fresh(it) } }?.let { return@withLock it }
        val file = File(dir, r.key + (if (air) "_a" else "") + ".json")
        withContext(Dispatchers.IO) { runCatching { parsed(JSONObject(file.readText()), r).takeIf { fresh(it) } }.getOrNull() }?.let { g ->
            synchronized(memory) { memory[r.key] = g; trimMemory() }; return@withLock g
        }
        // (Map round 17) Any grid on the phone that holds these points, at least as finely, still fresh (another opening's
        // view nearby, or the world's): used rather than asked for again.
        withContext(Dispatchers.IO) { keptCovering(r, air)?.takeIf { fresh(it) } }?.let { g ->
            synchronized(memory) { memory[g.key()] = g; trimMemory() }; return@withLock g
        }
        // (Map round 17) Refused for asking too much (HTTP 429: Open-Meteo's minute or hour share, which other apps on the
        // same connection spend too): asked again only once its Retry-After, or a wait doubling from 5 s, has passed, at
        // most [TRIES] times; the map meanwhile keeps its picture and its pill's loading line (the fetch is under way).
        // A longer wait (the hour's share spent: Open-Meteo then says an hour) is not waited here: the last grid had for
        // the place is used, however old, or none (the map says the service is busy), and [retryAtMs] says when the map
        // may ask again.
        // (15 Dec 2026) Open-Meteo refuses a whole connection, so the forecast's wait ([ForecastGate]) holds the map too.
        val gate = ForecastGate.of(context).also { withContext(Dispatchers.IO) { it.warm() } }
        var tries = 0
        while (true) {
            val hosts = if (air) listOf(FORECAST_HOST, AIR_HOST) else listOf(FORECAST_HOST)
            val w = OpenMeteoShare.waitMs(hosts.maxOf { HostBackoff.of(it).waitMs(System.currentTimeMillis()) }, gate)
            if (w > WAIT_IN_PLACE_MS) {
                Log.i(TAG, "grid: Open-Meteo asked to wait ${w / 1000} s")
                retryAtMs = System.currentTimeMillis() + w
                break
            }
            if (w > 0) kotlinx.coroutines.delay(w)
            try {
                fetched(r, air, file, now)?.let { return@withLock it }
                break
            } catch (e: HttpRefused) {
                if (e.code != 429) break
                val host = e.host ?: FORECAST_HOST
                HostBackoff.of(host).refused(System.currentTimeMillis(), e.retryAfterS)
                OpenMeteoShare.refused(gate, e.retryAfterS)
                if (++tries >= TRIES) break
            }
        }
        failure = com.noor.app.ui.weather.map.MapTileLooks.Failure.REFUSED.takeIf { failure == null } ?: failure
        lastHad(r, air, file)
    }

    /**
     * The last grid had for [r], as long as it holds this hour: it carries [HOURS] hours from its own. (26 December 2026) Older ones were given out too,
     * and their last hour stood on the map as now: opened after three days without the service, yesterday's temperature.
     */
    private suspend fun lastHad(r: WeatherGrid.Region, air: Boolean, file: File): WeatherGrid? {
        val now = System.currentTimeMillis() / 1000
        fun holds(g: WeatherGrid) = g.time.isNotEmpty() && now < g.time.last() + 3600
        return synchronized(memory) { staleFor(memory.values.filter(::holds), r, air) }
            ?: withContext(Dispatchers.IO) { runCatching { parsed(JSONObject(file.readText()), r).takeIf { holds(it) && (!air || it.has(WeatherGrid.Field.DUST)) } }.getOrNull() }
    }

    /** A grid's key in memory and on the phone. */
    private fun WeatherGrid.key() = WeatherGrid.Region(south, west, step, rows, cols).key

    /** A grid kept on the phone that covers [r] (with the air when [air]), the finest first; its file's name says where. */
    private fun keptCovering(r: WeatherGrid.Region, air: Boolean): WeatherGrid? {
        val files = dir.listFiles() ?: return null
        val candidates = files.mapNotNull { f ->
            val name = f.name.removeSuffix(".json")
            val withAir = name.endsWith("_a")
            if (air && !withAir) return@mapNotNull null
            val p = name.removeSuffix("_a").split('_')
            if (p.size != 5) return@mapNotNull null
            val south = p[0].toDoubleOrNull() ?: return@mapNotNull null; val west = p[1].toDoubleOrNull() ?: return@mapNotNull null
            val step = p[2].toDoubleOrNull() ?: return@mapNotNull null
            val rows = p[3].toIntOrNull() ?: return@mapNotNull null; val cols = p[4].toIntOrNull() ?: return@mapNotNull null
            if (System.currentTimeMillis() - f.lastModified() >= keepFor(step) * 1000) return@mapNotNull null
            val c = WeatherGrid.Region(south, west, step, rows, cols)
            if (r.step < step - 1e-9 || r.south < c.south - 1e-9 || r.north > c.north + 1e-9) return@mapNotNull null
            f to c
        }.sortedBy { it.second.step }
        for ((f, c) in candidates) {
            val g = runCatching { parsed(JSONObject(f.readText()), c) }.getOrNull() ?: continue
            if (g.covers(r) && (!air || g.has(WeatherGrid.Field.DUST))) return g
        }
        return null
    }

    /**
     * One fetch of [r]'s grid (with the air's fields when [air]), kept on the phone and in memory; null if none could be
     * had. Throws [HttpRefused] for HTTP 429 (too many asks), for [getTimed] to wait and ask again.
     */
    private suspend fun fetched(r: WeatherGrid.Region, air: Boolean, file: File, now: Long): WeatherGrid? {
        // (Map round 13) Within Open-Meteo's free limits, counted here as it counts them (a point a call): past a minute's
        // share the fetch waits (the map keeps its picture meanwhile; a newer view cancels the wait); past an hour's share
        // nothing more is asked until it frees.
        // (Map round 17) The forecast's part already on the phone for these points (fetched without the air), when only
        // the air is wanted now: reused, and only the air asked for.
        val plain = File(dir, r.key + ".json")
        val kept = if (air && plain.exists() && recent(System.currentTimeMillis(), plain.lastModified(), keepFor(r.step) * 1000, 60_000L))
            withContext(Dispatchers.IO) { runCatching { JSONObject(plain.readText()).getString("forecast") }.getOrNull() } else null
        // (Map round 17) The map's own share of Open-Meteo's free calls (MapCallBudget: an hour's and a day's, kept across
        // the app's restarts), counted as Open-Meteo counts them; the rest is the forecast's, which the map never spends.
        val calls = (if (kept == null) callsFor(r.points, FORECAST_VARIABLES, HOURS) else 0) + (if (air) callsFor(r.points, AIR_VARIABLES, HOURS) else 0)
        val asked = System.currentTimeMillis()
        if (!MapCallBudget.shared(context).take(calls, asked)) {
            Log.i(TAG, "grid: the map's share of Open-Meteo is spent ($calls calls asked)")
            retryAtMs = MapCallBudget.shared(context).freesAt(calls, System.currentTimeMillis())
            failure = com.noor.app.ui.weather.map.MapTileLooks.Failure.REFUSED; return null
        }
        com.noor.app.ui.weather.map.MapTrace.note("calls $calls points=${r.points} air=$air reused=${kept != null}")
        if (kept == null && !GridBudget.take(FORECAST_HOST, r.points)) { Log.i(TAG, "grid: the hour's share of Open-Meteo is spent"); failure = com.noor.app.ui.weather.map.MapTileLooks.Failure.REFUSED; return null }
        val airOk = air && GridBudget.take(AIR_HOST, r.points)
        var tooMany: HttpRefused? = null
        // (Night hunt, 25 December 2026) The requests that reached Open-Meteo, or may have (a silence after asking).
        val reached = java.util.concurrent.atomic.AtomicInteger()
        fun ask(url: String, form: String): String {
            try { return http(url, form).also { reached.incrementAndGet() } } catch (e: Throwable) {
                if (e !is java.net.UnknownHostException && e !is java.net.ConnectException && e !is java.net.NoRouteToHostException) reached.incrementAndGet()
                throw e
            }
        }
        val g = withContext(Dispatchers.IO) {
            runCatching {
                // (Map round 17) Open-Meteo answers a request of many points one point after another (465 points took
                // some 10 s; 120 points 3 s, measured 11 December 2026): the points are asked for in parts of at most
                // [CHUNK], all at once, and the forecast and the air at once too. The same points are counted.
                val points = ArrayList<Pair<String, String>>(r.points)
                for (i in 0 until r.rows) for (j in 0 until r.cols)
                    points += String.format(Locale.ROOT, "%.3f", r.south + i * r.step) to String.format(Locale.ROOT, "%.3f", normLon(r.west + j * r.step))
                // (Sent in the request's body: a view's few hundred points make an address longer than servers take.)
                val parts = points.chunked(CHUNK).map { c ->
                    "latitude=${c.joinToString(",") { it.first }}&longitude=${c.joinToString(",") { it.second }}&timeformat=unixtime&forecast_hours=$HOURS"
                }
                val (f, a) = kotlinx.coroutines.coroutineScope {
                    val fj = if (kept != null) null else parts.map { at -> async { ask("https://$FORECAST_HOST/v1/forecast", "$at&hourly=temperature_2m,precipitation,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m") } }
                    val aj = if (airOk) parts.map { at -> async { runCatching { ask("https://$AIR_HOST/v1/air-quality", "$at&hourly=dust,us_aqi") }
                        .onFailure { Log.i(TAG, "grid air: ${it.message}"); if (it is HttpRefused && it.code == 429) tooMany = it }.getOrNull() } } else null
                    (kept ?: joined(fj!!.awaitAll())) to aj?.awaitAll()?.let { all -> if (all.any { it == null }) null else joined(all.filterNotNull()) }
                }
                val o = JSONObject().put("fetchedAt", now).put("forecast", f).put("air", a ?: "")
                // (Bug hunt, 9 Dec 2026) The switch turned off while the answer was on its way: nothing is kept.
                if ((context.applicationContext as? com.noor.app.NoorApplication)?.container?.settings?.current()?.realWeather == false) return@runCatching null
                dir.mkdirs()
                // (Only the latest few grids are kept on the phone.)
                dir.listFiles()?.filterNot { it.name.startsWith(WeatherGrid.Region.world().key) }?.sortedByDescending { it.lastModified() }?.drop(KEEP_FILES - 1)?.forEach { it.delete() }
                // (Map round 17: the air refused, what came is kept under the forecast's own name, where an ask for the
                // air alone finds it; written whole or not at all.)
                val target = if (air && a == null) plain else file
                val tmp = File(target.path + ".part")
                tmp.writeText(o.toString())
                if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
                parsed(o, r)
            }.onFailure {
                Log.i(TAG, "grid: ${it.message}")
                if (it is HttpRefused && it.code == 429) tooMany = it
                failure = if (it is HttpRefused) com.noor.app.ui.weather.map.MapTileLooks.Failure.REFUSED else com.noor.app.ui.weather.map.MapTileLooks.Failure.OFFLINE
            }.getOrNull().also {
                // (None reached it: nothing was spent. Counted, a few looks at the map without a connection spent the hour's
                // share, and the connection back it said "The weather service is busy" for up to an hour.)
                if (reached.get() == 0) {
                    MapCallBudget.shared(context).giveBack(calls, asked)
                    if (kept == null) GridBudget.giveBack(FORECAST_HOST, r.points)
                    if (airOk) GridBudget.giveBack(AIR_HOST, r.points)
                }
            }
        }
        // (The forecast had but the air refused for asking too much: the dust waits and asks again; what came is kept.)
        if (g != null) { synchronized(memory) { memory[r.key] = g; trimMemory() }; failure = null; HostBackoff.of(FORECAST_HOST).ok(); ForecastGate.of(context).answered() }
        tooMany?.let { throw it }
        if (g != null && airOk) HostBackoff.of(AIR_HOST).ok()
        return g
    }

    /** The answers of the parts of a request ([CHUNK]), each a list of points (or one point alone), as one list in order. */
    private fun joined(parts: List<String>): String {
        if (parts.size == 1) return parts[0]
        val out = org.json.JSONArray()
        for (p in parts) {
            val t = p.trimStart()
            if (t.startsWith("[")) { val a = org.json.JSONArray(t); for (k in 0 until a.length()) out.put(a.get(k)) } else out.put(JSONObject(t))
        }
        return out.toString()
    }

    /** (Map round 17) When the map may ask Open-Meteo again after it asked to wait (ms since 1970; 0: no wait asked). */
    @Volatile var retryAtMs: Long = 0L
        private set

    /** (Map round 15) Why the last grid could not be had (the service refused, or no connection); null after one came. */
    @Volatile var failure: com.noor.app.ui.weather.map.MapTileLooks.Failure? = null
        private set

    /** A request refused with HTTP [code] by [host]; [retryAfterS]: its Retry-After, in seconds, if it gave one. */
    internal class HttpRefused(val code: Int, val host: String? = null, val retryAfterS: Long? = null) : java.io.IOException("HTTP $code")

    private fun trimMemory() { while (memory.size > 6) memory.remove(memory.keys.first()) }

    private fun parsed(o: JSONObject, r: WeatherGrid.Region) =
        WeatherGrid.parse(o.getString("forecast"), o.optString("air").ifBlank { null }, r.south, r.west, r.step, r.rows, r.cols, o.getLong("fetchedAt"))

    private fun http(url: String, form: String): String {
        network?.let { return it(url, form) }
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 25_000
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
            setRequestProperty("Accept-Encoding", "gzip")
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            c.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) throw HttpRefused(code, URL(url).host, c.getHeaderField("Retry-After")?.trim()?.toLongOrNull())
            val raw = c.inputStream
            val s = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            return s.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    companion object {
        private const val TAG = "NoorWeather"
        const val HOURS = 49
        const val KEEP_SECONDS = 3600L
        /** (Map round 13) The world's coarse grids (2° apart and more) change little in three hours: kept that long. */
        fun keepFor(step: Double): Long = if (step >= 10.0) 6 * KEEP_SECONDS else if (step >= 2.0) 3 * KEEP_SECONDS else KEEP_SECONDS
        const val KEEP_FILES = 16
        /** (Map round 17) How many times a grid refused for asking too much (HTTP 429) is asked for, waiting between. */
        const val TRIES = 4
        /** The forecast's hourly values asked for, and the air's (Open-Meteo counts a call for every ten). */
        const val FORECAST_VARIABLES = 6
        const val AIR_VARIABLES = 2

        /**
         * (Map round 17) What a request costs, as Open-Meteo counts its free calls: each place a call, more for more than
         * ten values or more than two weeks of hours.
         */
        fun callsFor(points: Int, variables: Int, hours: Int): Int =
            points * maxOf(1, Math.ceil(variables / 10.0).toInt()) * maxOf(1, Math.ceil(hours / (14.0 * 24)).toInt())
        /** (Map round 17) The longest wait for Open-Meteo's leave sat out while the map waits; longer: [staleFor]. */
        const val WAIT_IN_PLACE_MS = 20_000L
        /** (Map round 17) Whether [g] is still fresh enough not to be asked for again. */
        fun fresh(g: WeatherGrid, nowS: Long = System.currentTimeMillis() / 1000): Boolean = recent(nowS, g.fetchedAt, keepFor(g.step))

        /**
         * (Map round 17) The grid kept in [grids] that covers [r] (with the air's fields when [air]), however old: what the
         * map shows when a fresh one cannot be had. The finest first.
         */
        internal fun staleFor(grids: Collection<WeatherGrid>, r: WeatherGrid.Region, air: Boolean): WeatherGrid? =
            grids.filter { it.serves(r.south, r.west, r.north, r.east, Double.MAX_VALUE) && (!air || it.has(WeatherGrid.Field.DUST)) }.minByOrNull { it.step }
        /** (Map round 17) The most points asked for in one request; more are asked for in parts, at once. */
        const val CHUNK = 120
        const val FORECAST_HOST = "api.open-meteo.com"
        const val AIR_HOST = "air-quality-api.open-meteo.com"
        fun normLon(l: Double): Double = ((l + 540.0) % 360.0) - 180.0
        /** (Tests put their own here.) */
        @Volatile internal var shared: WeatherGrids? = null
        fun of(context: Context): WeatherGrids = shared ?: synchronized(this) { shared ?: WeatherGrids(context.applicationContext).also { shared = it } }
    }
}

/**
 * (Map round 13) The calls the map has made to each Open-Meteo service in the last hour, kept below the free service's
 * limits for one address (600 a minute, 5 000 an hour; each point is one call): [take] waits for a minute's share, and
 * refuses past an hour's.
 */
/**
 * (Map round 17) A service's wait after it refused for asking too much (HTTP 429): its Retry-After if it gave one, else
 * [baseMs] doubling with each refusal in a row up to [maxMs]; a success starts the doubling again. Every request to the
 * service waits it out ([waitMs]), so a refusal is never answered with more asking.
 */
internal class Backoff(private val baseMs: Long = 5_000L, private val maxMs: Long = 300_000L) {
    private var inARow = 0
    private var untilMs = 0L

    /** How long a request at [nowMs] must wait (0: it may go). */
    @Synchronized fun waitMs(nowMs: Long): Long = (untilMs - nowMs).coerceAtLeast(0L)

    /** A refusal at [nowMs], with the service's Retry-After [retryAfterS] if any; the wait it sets (ms). */
    @Synchronized fun refused(nowMs: Long, retryAfterS: Long?): Long {
        val doubling = (baseMs shl minOf(inARow, 16)).coerceAtMost(maxMs)
        inARow++
        // (The service's own word, up to an hour, before the doubling's.)
        val wait = retryAfterS?.takeIf { it > 0 }?.let { minOf(it * 1000L, 3_600_000L) } ?: doubling
        untilMs = maxOf(untilMs, nowMs + wait)
        return wait
    }

    @Synchronized fun ok() { inARow = 0 }
}

/**
 * (15 Dec 2026) The map and the forecast ask Open-Meteo from one connection, and a refusal holds for all of it: the
 * map waits while the forecast's [RateGate] waits, and tells it of a refusal that holds the connection longer than the
 * map waits in place (the hour's share spent), once: so the forecast does not ask only to be refused, and a refusal is
 * counted once. A refusal for the minute's share (a short Retry-After, or none) stays the map's own ([HostBackoff]):
 * the gate's shortest wait is a minute, longer than the map's.
 */
internal object OpenMeteoShare {
    fun waitMs(mapWaitMs: Long, gate: RateGate): Long = maxOf(mapWaitMs, gate.waitMs())

    /** Returns whether the refusal was passed on to [gate]. */
    fun refused(gate: RateGate, retryAfterS: Long?): Boolean {
        val ms = retryAfterS?.takeIf { it > 0 }?.times(1000L) ?: return false
        if (ms <= WeatherGrids.WAIT_IN_PLACE_MS || gate.waitMs() >= ms) return false
        gate.refused(ms)
        return true
    }
}

/** (Map round 17) Each service's [Backoff], shared by every grid asked of it. */
internal object HostBackoff {
    private val all = HashMap<String, Backoff>()
    @Synchronized fun of(host: String): Backoff = all.getOrPut(host) { Backoff() }
    @Synchronized fun reset() = all.clear()
}

/**
 * (Map round 17) The map's own share of Open-Meteo's free calls, which are counted for each connection (about 600 a
 * minute, 5,000 an hour, 10,000 a day): at most [perHour] an hour and [perDay] a day for the map's grids together, so
 * that the app's own forecast (the home page, the widgets) always has the rest. Kept in [file] across the app's restarts.
 * When it is spent the map shows the grids it has, or says the service is busy.
 */
class MapCallBudget(private val file: File?, val perHour: Int = PER_HOUR, val perDay: Int = PER_DAY) {
    private val spent = ArrayDeque<LongArray>()
    private var loaded = false

    private fun load() {
        if (loaded) return
        loaded = true
        val f = file ?: return
        // (A line that cannot be read is passed over, not the rest of the file.)
        runCatching { if (f.exists()) f.readLines() else emptyList() }.getOrDefault(emptyList()).forEach { l ->
            val p = l.trim().split(' ')
            val t = p.getOrNull(0)?.toLongOrNull(); val n = p.getOrNull(1)?.toLongOrNull()
            if (p.size == 2 && t != null && n != null && n > 0) spent.addLast(longArrayOf(t, n))
        }
        spent.sortedBy { it[0] }.let { spent.clear(); spent.addAll(it) }
    }

    /** Written whole or not at all: to a file beside it, then put in its place. */
    private fun save() {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".part")
            tmp.writeText(spent.joinToString("\n") { "${it[0]} ${it[1]}" })
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    /**
     * Forgets what has passed out of the day (a rolling 24 hours, as strict as a day from midnight or stricter), and
     * what is dated ahead of [nowMs] (the phone's clock set back): kept, it would count for days.
     */
    private fun drop(nowMs: Long) {
        spent.removeAll { nowMs - it[0] >= DAY_MS || it[0] - nowMs > CLOCK_SLACK_MS }
    }
    private fun within(nowMs: Long, ms: Long) = spent.filter { nowMs - it[0] < ms }.sumOf { it[1] }

    /** Whether [calls] may be made at [nowMs]; if so they are counted (and kept). */
    @Synchronized fun take(calls: Int, nowMs: Long): Boolean {
        load(); drop(nowMs)
        if (calls <= 0) return true
        if (within(nowMs, HOUR_MS) + calls > perHour || within(nowMs, DAY_MS) + calls > perDay) return false
        spent.addLast(longArrayOf(nowMs, calls.toLong())); save()
        return true
    }

    /** Takes back [calls] counted at [atMs]: they never reached Open-Meteo. */
    @Synchronized fun giveBack(calls: Int, atMs: Long) {
        load()
        val i = spent.indexOfLast { it[0] == atMs && it[1] == calls.toLong() }
        if (i >= 0) { spent.removeAt(i); save() }
    }

    /** The calls counted in the hour and the day before [nowMs]. */
    @Synchronized fun used(nowMs: Long): Pair<Long, Long> { load(); drop(nowMs); return within(nowMs, HOUR_MS) to within(nowMs, DAY_MS) }

    /** When [calls] will fit again (ms since 1970), as the oldest calls counted pass out of the hour and the day. */
    @Synchronized fun freesAt(calls: Int, nowMs: Long): Long {
        load(); drop(nowMs)
        val times = (listOf(nowMs) + spent.flatMap { listOf(it[0] + HOUR_MS, it[0] + DAY_MS) }).filter { it >= nowMs }.sorted()
        for (t in times) if (within(t, HOUR_MS) + calls <= perHour && within(t, DAY_MS) + calls <= perDay) return t
        return nowMs + DAY_MS
    }

    companion object {
        const val PER_HOUR = 1_500
        const val PER_DAY = 4_000
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 86_400_000L
        private const val CLOCK_SLACK_MS = 60_000L
        @Volatile private var instance: MapCallBudget? = null
        fun shared(context: Context): MapCallBudget = instance ?: synchronized(this) {
            instance ?: MapCallBudget(File(context.applicationContext.filesDir, "weather/map-calls.txt")).also { instance = it }
        }
    }
}

internal object GridBudget {
    const val PER_MINUTE = 540
    const val PER_HOUR = 4500
    private val spent = HashMap<String, ArrayDeque<LongArray>>()

    /** Whether [n] calls to [host] may be made at [nowMs], and if so, counts them; null: wait and ask again. */
    @Synchronized internal fun tryTake(host: String, n: Int, nowMs: Long): Boolean? {
        val q = spent.getOrPut(host) { ArrayDeque() }
        while (q.isNotEmpty() && nowMs - q.first()[0] >= 3_600_000L) q.removeFirst()
        // (Map round 15: more than a minute's share at once would have waited for ever: refused.)
        if (n > PER_MINUTE || q.sumOf { it[1] } + n > PER_HOUR) return false
        if (q.filter { nowMs - it[0] < 60_000L }.sumOf { it[1] } + n > PER_MINUTE) return null
        q.addLast(longArrayOf(nowMs, n.toLong()))
        return true
    }

    suspend fun take(host: String, n: Int): Boolean {
        while (true) {
            tryTake(host, n, System.currentTimeMillis())?.let { return it }
            kotlinx.coroutines.delay(2_000)
        }
    }

    /** Takes back the last [n] calls counted to [host]: they never reached it. */
    @Synchronized internal fun giveBack(host: String, n: Int) {
        val q = spent[host] ?: return
        val i = q.indexOfLast { it[1] == n.toLong() }
        if (i >= 0) q.removeAt(i)
    }

    @Synchronized internal fun reset() = spent.clear()
}
