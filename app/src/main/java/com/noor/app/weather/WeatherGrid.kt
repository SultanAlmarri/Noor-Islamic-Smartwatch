package com.noor.app.weather

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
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
import kotlin.math.sin

/**
 * (0.36) The weather over a region, for the map: a regular grid of Open-Meteo points (one request for the whole grid),
 * hour by hour for two days. The map's colours and its moving wind are drawn from it on the phone, straight between
 * the points and between the hours: a picture of the forecast at the grid's spacing, not finer.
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
    enum class Field { TEMP, WIND_U, WIND_V, GUSTS, RAIN, CLOUD, DUST, AQI }

    val north get() = south + step * (rows - 1)
    val east get() = west + step * (cols - 1)
    val hours get() = time.size
    fun has(f: Field) = fields.containsKey(f)

    /** The fractional hour of [epochSec] in [time], clamped. */
    fun hourIndex(epochSec: Long): Float = if (time.size < 2) 0f else ((epochSec - time[0]) / 3600f).coerceIn(0f, (time.size - 1).toFloat())

    /** [f] at a place and moment, straight between the four points and the two hours around it; NaN outside the grid. */
    fun sample(f: Field, lat: Double, lon: Double, hour: Float): Float {
        val v = fields[f] ?: return Float.NaN
        val y = (lat - south) / step; val x = (lon - west) / step
        if (y < 0 || x < 0 || y > rows - 1 || x > cols - 1) return Float.NaN
        val r0 = floor(y).toInt().coerceAtMost(rows - 2); val c0 = floor(x).toInt().coerceAtMost(cols - 2)
        val fy = (y - r0).toFloat(); val fx = (x - c0).toFloat()
        val t0 = hour.toInt().coerceIn(0, hours - 1); val t1 = (t0 + 1).coerceAtMost(hours - 1); val ft = hour - t0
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

    fun windSpeed(lat: Double, lon: Double, hour: Float): Float =
        hypot(sample(Field.WIND_U, lat, lon, hour), sample(Field.WIND_V, lat, lon, hour))

    /** The way the wind blows from, degrees clockwise from north (as the forecast gives it). */
    fun windFrom(lat: Double, lon: Double, hour: Float): Float {
        val u = sample(Field.WIND_U, lat, lon, hour); val v = sample(Field.WIND_V, lat, lon, hour)
        return ((Math.toDegrees(kotlin.math.atan2(-u.toDouble(), -v.toDouble())).toFloat() + 360f) % 360f)
    }

    /** Whether this grid covers [r] at least as finely as it asks. */
    fun covers(r: Region): Boolean = r.step >= step - 1e-9 && r.south >= south - 1e-9 && r.west >= west - 1e-9 &&
        r.north <= north + 1e-9 && r.east <= east + 1e-9

    /** A region to fetch: its south-west corner and spacing snapped to a fixed lattice, so nearby views share a grid. */
    class Region(val south: Double, val west: Double, val step: Double, val rows: Int, val cols: Int) {
        val north get() = south + step * (rows - 1)
        val east get() = west + step * (cols - 1)
        val key get() = String.format(Locale.ROOT, "%.3f_%.3f_%.3f_%d_%d", south, west, step, rows, cols)

        companion object {
            /** The most points asked for at once: Open-Meteo counts each point as one call (10 000 a day are free). */
            const val MAX_SIDE = 15
            private val STEPS = doubleArrayOf(0.1, 0.15, 0.25, 0.4, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0)

            /** The grid that holds the view from [s],[w] to [n],[e] (with a margin) in at most [MAX_SIDE] points a side. */
            fun around(s: Double, w: Double, n: Double, e: Double): Region {
                val padLat = (n - s) * 0.12; val padLon = (e - w) * 0.12
                val s1 = (s - padLat).coerceAtLeast(-85.0); val n1 = (n + padLat).coerceAtMost(85.0)
                val w1 = w - padLon; val e1 = e + padLon
                val span = maxOf(n1 - s1, e1 - w1)
                val step = STEPS.firstOrNull { span / it <= MAX_SIDE - 1 } ?: STEPS.last()
                val south = floor(s1 / step) * step; val west = floor(w1 / step) * step
                val rows = (ceil((n1 - south) / step).toInt() + 1).coerceIn(2, MAX_SIDE)
                val cols = (ceil((e1 - west) / step).toInt() + 1).coerceIn(2, MAX_SIDE)
                return Region(south, west, step, rows, cols)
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
            field(fa, "precipitation")?.let { fields[Field.RAIN] = it }
            field(fa, "cloud_cover")?.let { fields[Field.CLOUD] = it }
            field(fa, "wind_gusts_10m")?.let { fields[Field.GUSTS] = it }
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
class WeatherGrids(private val context: Context) {
    private val lock = Mutex()
    private val memory = LinkedHashMap<String, WeatherGrid>()
    private val dir get() = File(context.filesDir, "weather/grids")

    /**
     * (Bug hunt, 9 Dec 2026) Forgets every grid, on the phone and in memory (the switch turned off), under the grids' own
     * lock: a grid fetch under way finishes first, and finding the switch off keeps nothing.
     */
    suspend fun clear() = lock.withLock { withContext(Dispatchers.IO) { dir.deleteRecursively(); memory.clear() } }

    /** A grid that covers [r] (kept or fetched), with the air when [air]; null if none could be had. */
    suspend fun get(r: WeatherGrid.Region, air: Boolean): WeatherGrid? = lock.withLock {
        val now = System.currentTimeMillis() / 1000
        fun fresh(g: WeatherGrid) = now - g.fetchedAt < KEEP_SECONDS && (!air || g.has(WeatherGrid.Field.DUST))
        memory.values.firstOrNull { it.covers(r) && fresh(it) }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val file = File(dir, r.key + (if (air) "_a" else "") + ".json")
            runCatching {
                val o = JSONObject(file.readText())
                parsed(o, r).takeIf { fresh(it) }
            }.getOrNull() ?: runCatching {
                val lats = StringBuilder(); val lons = StringBuilder()
                for (i in 0 until r.rows) for (j in 0 until r.cols) {
                    if (lats.isNotEmpty()) { lats.append(','); lons.append(',') }
                    lats.append(String.format(Locale.ROOT, "%.3f", r.south + i * r.step))
                    lons.append(String.format(Locale.ROOT, "%.3f", normLon(r.west + j * r.step)))
                }
                val at = "latitude=$lats&longitude=$lons&timeformat=unixtime&forecast_hours=$HOURS"
                val f = http("https://api.open-meteo.com/v1/forecast?$at&hourly=temperature_2m,precipitation,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m")
                val a = if (air) runCatching { http("https://air-quality-api.open-meteo.com/v1/air-quality?$at&hourly=dust,us_aqi") }
                    .onFailure { Log.i(TAG, "grid air: ${it.message}") }.getOrNull() else null
                val o = JSONObject().put("fetchedAt", now).put("forecast", f).put("air", a ?: "")
                // (Bug hunt, 9 Dec 2026) The switch turned off while the answer was on its way: nothing is kept.
                if ((context.applicationContext as? com.noor.app.NoorApplication)?.container?.settings?.current()?.realWeather == false) return@runCatching null
                dir.mkdirs()
                // (Only the latest few grids are kept on the phone.)
                dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(KEEP_FILES - 1)?.forEach { it.delete() }
                file.writeText(o.toString())
                parsed(o, r)
            }.onFailure { Log.i(TAG, "grid: ${it.message}") }.getOrNull()
        }?.also { g ->
            memory[r.key] = g
            while (memory.size > 4) memory.remove(memory.keys.first())
        }
    }

    private fun parsed(o: JSONObject, r: WeatherGrid.Region) =
        WeatherGrid.parse(o.getString("forecast"), o.optString("air").ifBlank { null }, r.south, r.west, r.step, r.rows, r.cols, o.getLong("fetchedAt"))

    private fun http(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 25_000
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
            setRequestProperty("Accept-Encoding", "gzip")
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val raw = c.inputStream
            val s = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            return s.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    companion object {
        private const val TAG = "NoorWeather"
        const val HOURS = 49
        const val KEEP_SECONDS = 3600L
        const val KEEP_FILES = 6
        fun normLon(l: Double): Double = ((l + 540.0) % 360.0) - 180.0
        @Volatile private var shared: WeatherGrids? = null
        fun of(context: Context): WeatherGrids = shared ?: synchronized(this) { shared ?: WeatherGrids(context.applicationContext).also { shared = it } }
    }
}
