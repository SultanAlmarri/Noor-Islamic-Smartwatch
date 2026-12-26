package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlinx.coroutines.flow.first

/**
 * (Map round 13, the owner, 10 December 2026: clouds should "look like clouds", rain "like radar".) Satellite pictures
 * made to sit on Minhad's dark map, on the phone, as MapLibre loads them: their tiles' addresses carry a mark ([MARK]),
 * which is taken off before the request leaves the phone, and the picture that comes back is redrawn:
 *
 * - **Clouds** ([Look.CLOUDS]): an infrared picture (grey, the colder the whiter) becomes white cloud, as opaque as it is
 *   cold and clear where the ground shows: the map is never darkened, there are no holes, as Zoom Earth's and Windy's
 *   satellite layers look. Where two satellites' pictures meet, each fades out across a band ([footprint]).
 * - **Satellite rain** ([Look.HSAF_RAIN]): EUMETSAT H SAF's rain rate (drawn by EUMETView in a pale yellow-green to blue
 *   ramp, the "lime-green blobs") is read back to mm/h and drawn in the map's own rain colours ([MapLayer.RAIN]), so the
 *   rain seen and the rain forecast share one look and one key.
 *
 * Close in, a tile is drawn from the satellite's own pixels, enlarged smoothly ([dataGrid], [enlarge]).
 */
object MapTileLooks {
    const val MARK = "minhad"

    /**
     * What a tile becomes. The code is part of the tile's address, so MapLibre's cache keeps each look apart (and a new
     * code for a look drawn anew, so that no tile drawn the old way is shown again). [satellite]: for rain, the longitude
     * of the satellite it was seen by.
     */
    enum class Look(val code: String, val satellite: Double = 0.0, val family: Family = Family.SEEN) {
        CLOUDS("c2"), CLOUDS_IODC("ci2"), CLOUDS_AROUND_IODC("co2"), HSAF_RAIN("r2"), HSAF_RAIN_IODC("ri2", MapTileLooks.IODC_LON),
        // (Map round 15) MET Norway's world forecast ([com.noor.app.weather.WorldTiles]): numbers coded as colours, drawn in
        // the map's own colours.
        YR_TEMP("yt1", family = Family.TEMP), YR_WIND("yw1", family = Family.WIND), YR_RAIN("yr1", family = Family.RAIN),
        // Its rain where a source of rain seen does not reach (there, at the moments seen, the pictures seen are shown):
        // outside Meteosat's disc at 0°, at 45.5° E, outside the US radar's box, Canada's.
        YR_RAIN_NOT_FES("yrf1", 0.0, Family.RAIN), YR_RAIN_NOT_IODC("yri1", MapTileLooks.IODC_LON, Family.RAIN),
        YR_RAIN_NOT_US("yru1", family = Family.RAIN), YR_RAIN_NOT_CA("yrc1", family = Family.RAIN);

        /** A look of MET Norway's tiles (`{z}/{x}/{y}`), not a WMS's. */
        val world get() = code.startsWith("y")
    }

    /** What a tile is of, to tell when a layer's tiles are all in ([net]). */
    enum class Family { TEMP, WIND, RAIN, SEEN }

    /** [url] marked to be drawn as [look]. */
    fun mark(url: String, look: Look) = url + (if ('?' in url) "&" else "?") + "$MARK=${look.code}"

    /** Why tiles could not be had lately. */
    enum class Failure { OFFLINE, REFUSED }

    /**
     * (Map round 15) The marked tiles on their way, by [Family], and the last failure (cleared by the next tile that comes):
     * the map shows its loading while its layer's tiles are on their way, and says so when they cannot be had.
     */
    class Net(val pending: Map<Family, Int>, val failure: Failure?, val refused: Set<Family> = emptySet()) {
        fun busy(f: Family) = (pending[f] ?: 0) > 0
    }
    val net = kotlinx.coroutines.flow.MutableStateFlow(Net(emptyMap(), null))
    /** (Night hunt, 25 December 2026) The world forecast's tiles given to the map (from the network or the phone), and those that failed, so far. */
    val given = java.util.concurrent.atomic.AtomicInteger(); val failed = java.util.concurrent.atomic.AtomicInteger()

    /**
     * (Night hunt, 25 December 2026) Returns once the map has something to show of [family]: a tile was given since [given]
     * was [had]; or nothing is asked for and nothing failed since [failed] was [lost] (MapLibre has them itself, or the phone
     * is offline and it holds them); or the service refuses. While all fail, [again] asks for them anew every [every] ms:
     * after one timeout MapLibre did not ask again (seen for 48 s on the emulator, its names' server gone and back).
     * [held]: MapLibre has a tile of it, its own too. Not [online]: at once, as [asked].
     */
    suspend fun firstTile(family: Family, had: Int, lost: Int, every: Long = AGAIN_MS, online: Boolean = true,
                          held: kotlinx.coroutines.flow.Flow<Boolean> = kotlinx.coroutines.flow.flowOf(false), again: () -> Unit) {
        fun none(n: Net) = given.get() == had && family !in n.refused && (n.busy(family) || failed.get() != lost)
        while (online) {
            // (Looked at before it is waited for: on a busy phone the time was up before the wait had looked at all.)
            if (!none(net.value)) return
            kotlinx.coroutines.withTimeoutOrNull(every) { kotlinx.coroutines.flow.combine(net, held) { n, h -> h || !none(n) }.first { it } }?.let { return }
            if (none(net.value) && !net.value.busy(family)) again()
        }
    }
    /**
     * (Night hunt, 25 December 2026) Returns once it is known whether MapLibre needs the network for [family]: a tile of it is asked
     * for, was given (since [given] was [had]) or failed (since [failed] was [lost]), or the service refuses; or MapLibre has a tile of
     * it itself ([held]). On a slow line it asked half a second after the map had looked: the empty map was called drawn, and said
     * nothing for the fourteen seconds until its first tile. Not [online]: at once, for MapLibre then asks for nothing, and what it
     * holds is all there is.
     */
    suspend fun asked(family: Family, had: Int, lost: Int, held: kotlinx.coroutines.flow.Flow<Boolean>, online: Boolean = true) {
        if (!online) return
        kotlinx.coroutines.flow.combine(net, held) { n, h ->
            h || n.busy(family) || family in n.refused || given.get() != had || failed.get() != lost
        }.first { it }
    }
    /** (Night hunt, 25 December 2026) The connection is back: what failed for want of it is no word on the tiles asked for now. */
    fun backOnline() = synchronized(net) { net.value.let { if (it.failure == Failure.OFFLINE) net.value = Net(it.pending, null, it.refused) } }
    /**
     * (Night hunt, 25 December 2026) What the map says of a layer it has drawn while no tile of it lies over the middle of the view [v]: that
     * it is loading while some are on their way, else why they could not be had; null when there is nothing to say. Moved without a
     * connection to where the phone held nothing, the map stayed empty and silent for the ten to twenty seconds after the connection was back.
     * [loaded]: the tiles MapLibre has, by the layer's key.
     */
    internal fun bare(loaded: kotlinx.coroutines.flow.Flow<Map<String, Set<MapPrefetch.Tile>>>, key: String, family: Family, v: View): kotlinx.coroutines.flow.Flow<MapStatus?> =
        kotlinx.coroutines.flow.combine(net, loaded) { n, l ->
            val mine = l[key]
            when {
                mine == null || MapPrefetch.covers(mine, v) -> null   // (Not one tile yet: [firstTile] sees to it.)
                n.busy(family) -> MapStatus.LOADING
                family in n.refused || n.failure == Failure.REFUSED -> MapStatus.BUSY
                n.failure == Failure.OFFLINE -> MapStatus.OFFLINE
                else -> null
            }
        }
    /**
     * (26 December 2026) Whether parts of the view [v] have no tile yet of a layer on show ([key]) while some of its [family] are on their way. (Not
     * where a blurred one of a zoom out stands in for them: there is something to see, and a pinch would light the line each time.)
     */
    internal fun partsMissing(loaded: kotlinx.coroutines.flow.Flow<Map<String, Set<MapPrefetch.Tile>>>, key: String, family: Family, v: View): kotlinx.coroutines.flow.Flow<Boolean> =
        kotlinx.coroutines.flow.combine(net, loaded) { n, l -> l[key]?.let { n.busy(family) && !MapPrefetch.coversAll(it, v) } ?: false }
    private const val AGAIN_MS = 30_000L

    private fun count(f: Family, d: Int, failure: Failure? = null, ok: Boolean = false) = synchronized(net) {
        if (ok) given.incrementAndGet(); if (failure != null) failed.incrementAndGet()
        val p = net.value.pending.toMutableMap(); p[f] = ((p[f] ?: 0) + d).coerceAtLeast(0)
        // (Which kinds of tiles a service refused lately: the map draws those layers another way, map round 15.)
        val r = net.value.refused.let { if (ok) it - f else if (failure == Failure.REFUSED) it + f else it }
        net.value = Net(p, if (ok) null else failure ?: net.value.failure, r)
    }

    @Volatile private var installed = false
    @Volatile private var client: OkHttpClient? = null
    @Volatile private var warmClient: OkHttpClient? = null

    /**
     * Gives MapLibre an HTTP client that redraws the marked tiles, and keeps them ([TileStore]); and the lists' and the
     * tiles' places on the phone (once, before the first map or the first [MapPrefetch]).
     */
    fun install(context: android.content.Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            // (MapLibre's HTTP layer may only be touched once MapLibre is set up: the weather page's card installs this
            // before any map exists. Found on the emulator, 11 December 2026: the app stopped as the card showed.)
            org.maplibre.android.MapLibre.getInstance(context.applicationContext)
            TileStore.init(context)
            com.noor.app.weather.WorldTiles.dir = java.io.File(context.cacheDir, "map-lists")
            // (MapLibre's own client asks up to 20 tiles of one host at once. Map round 15: on the emulator, 11 December, a
            // third of the base map stayed dark for seconds after the map opened: OkHttp's default of 64 requests at once
            // was all taken by the satellite's slow pictures, every frame of them asked for at once, and the base map's
            // tiles waited behind them. Now more at once, fewer of one host, and the frames are asked for a few at a time.)
            val d = Dispatcher().apply { maxRequests = 128; maxRequestsPerHost = 16 }
            val c = OkHttpClient.Builder().dispatcher(d).addInterceptor(Redraw).build()
            HttpRequestUtil.setOkHttpClient(c)
            client = c
            // (Map round 17) The tiles fetched ahead ([MapPrefetch]): the same connections, their own few at a time, so
            // that they never hold up the tiles the map is drawing.
            warmClient = c.newBuilder().dispatcher(Dispatcher().apply { maxRequests = 12; maxRequestsPerHost = 6 }).build()
            installed = true
        }
    }

    /** A request header: a tile fetched ahead ([MapPrefetch]), not counted as the map's loading. */
    private const val AHEAD = "X-Minhad-Ahead"

    /**
     * (Map round 17) Fetches and redraws the tile at [url] (marked, [mark]) into [TileStore] if it is not there; true if it
     * is there after. Called off the main thread, by [MapPrefetch].
     */
    fun fetchForStore(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        if (TileStore.has(TileStore.key(u))) return true
        val c = warmClient ?: return false
        return runCatching { c.newCall(okhttp3.Request.Builder().url(u).header(AHEAD, "1").build()).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    private object Redraw : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val req0 = chain.request()
            val code = req0.url.queryParameter(MARK) ?: return if (req0.url.host == GroundMap.HOST) GroundMap.ask(chain) else chain.proceed(req0)
            val look = Look.entries.firstOrNull { it.code == code }
            val ahead = req0.header(AHEAD) != null
            val req = if (ahead) req0.newBuilder().removeHeader(AHEAD).build() else req0
            val clean = req.url.newBuilder().removeAllQueryParameters(MARK).build()
            val family = look?.family ?: Family.SEEN
            val ttl = TileStore.ttlSeconds(look)
            // (Map round 17) A tile on the phone is served from there at once: no network, no redrawing.
            val key = if (ttl > 0) TileStore.key(req.url) else null
            if (key != null) TileStore.get(key)?.let { if (!ahead && look?.world == true) given.incrementAndGet(); return stored(req, it, ttl) }
            if (!ahead) count(family, +1)
            try {
                fun make(): Response = if (look != null && look.world) world(chain, req, clean, look) else seen(chain, req, clean, look, ahead)
                if (key == null) return make()
                // (Two asks for one tile at once, the map's and one ahead of it: fetched once.)
                var own: Response? = null
                val bytes = TileStore.obtain(key, ttl) {
                    val r = make()
                    if (r.isSuccessful && r.header(REDRAWN) != null) r.body?.bytes() else { own = r; null }
                }
                if (bytes != null) return stored(req, bytes, ttl)
                return own ?: make()
            } finally { if (!ahead) count(family, -1) }
        }

        private fun seen(chain: Interceptor.Chain, req: okhttp3.Request, clean: okhttp3.HttpUrl, look: Look?, ahead: Boolean = false): Response {
            val box = (clean.queryParameter("bbox") ?: clean.queryParameter("BBOX"))
                ?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == 4 }?.toDoubleArray()
            val width = clean.queryParameter("width")?.toIntOrNull() ?: 256
            val height = clean.queryParameter("height")?.toIntOrNull() ?: 256
            // Close in: the satellite's own pixels around the tile, to be enlarged here.
            val grid = if (look != null && box != null) dataGrid(box, width) else null
            val asked = if (grid == null) clean else clean.newBuilder()
                .setQueryParameter("bbox", grid.box.joinToString(",") { String.format(Locale.ROOT, "%.3f", it) })
                .setQueryParameter("width", grid.cols.toString()).setQueryParameter("height", grid.rows.toString()).build()
            val t0 = android.os.SystemClock.elapsedRealtime()
            val resp = chain.proceed(req.newBuilder().url(asked).build())
            if (look == null || !resp.isSuccessful) return resp
            val body = resp.body ?: return resp
            val type = body.contentType()
            val bytes = body.bytes()
            val t1 = android.os.SystemClock.elapsedRealtime()
            val out = runCatching { behindTheScreen { redraw(bytes, look, box, grid, width, height) } }
                .onFailure { Log.i("NoorMap", "tile: ${it.message}") }.getOrNull()
            // (The tile's zoom, from its box's width, and whether it was fetched ahead: for measuring.)
            val z = box?.let { b -> Math.round(kotlin.math.ln(2 * 20037508.342789244 / (b[2] - b[0])) / kotlin.math.ln(2.0)) }
            MapTrace.note("tile look=${look.code} z=$z ahead=$ahead net=${t1 - t0} redraw=${android.os.SystemClock.elapsedRealtime() - t1} in=${bytes.size} out=${out?.size ?: 0}")
            return if (out != null) resp.newBuilder().removeHeader("Content-Length").header(REDRAWN, "1").body(out.toResponseBody("image/png".toMediaType())).build()
                else resp.newBuilder().removeHeader("Content-Length").body(bytes.toResponseBody(type)).build()
        }
    }

    /** A response header: the tile was redrawn (and may be kept). */
    private const val REDRAWN = "X-Minhad-Redrawn"

    /** A kept tile as MapLibre wants it, told it may keep it as long ([ttl] seconds). */
    private fun stored(req: okhttp3.Request, bytes: ByteArray, ttl: Long): Response = Response.Builder()
        .request(req).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("OK")
        .header("Content-Type", "image/png").header("Cache-Control", "max-age=$ttl")
        .body(bytes.toResponseBody("image/png".toMediaType())).build()

    /**
     * (Map round 15) One of MET Norway's world tiles: asked for with the app's name (its terms), and redrawn in the map's
     * colours ([worldPixels]).
     */
    private fun world(chain: Interceptor.Chain, req: okhttp3.Request, clean: okhttp3.HttpUrl, look: Look): Response {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val resp = try {
            chain.proceed(req.newBuilder().url(clean).header("User-Agent", com.noor.app.weather.WorldTiles.USER_AGENT).build())
        } catch (e: java.io.IOException) { count(look.family, 0, Failure.OFFLINE); throw e }
        if (!resp.isSuccessful) { if (resp.code != 404) count(look.family, 0, Failure.REFUSED); return resp }
        val body = resp.body ?: return resp
        val bytes = body.bytes()
        val t1 = android.os.SystemClock.elapsedRealtime()
        val zxy = tileOf(clean.encodedPath)
        val out = runCatching { behindTheScreen {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                inPremultiplied = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: return@runCatching null
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h); bmp.recycle()
            worldPixels(px, w, h, look, zxy?.let { tileBox(it[0], it[1], it[2]) })
            encode(px, w, h)
        } }.onFailure { Log.i("NoorMap", "world tile: ${it.message}") }.getOrNull() ?: return resp.newBuilder().body(bytes.toResponseBody(body.contentType())).build()
        count(look.family, 0, ok = true)
        MapTrace.note("tile look=${look.code} z=${zxy?.get(0)} net=${t1 - t0} redraw=${android.os.SystemClock.elapsedRealtime() - t1} in=${bytes.size} out=${out.size}")
        return resp.newBuilder().removeHeader("Content-Length").header(REDRAWN, "1").body(out.toResponseBody("image/png".toMediaType())).build()
    }

    /** A redrawn tile's pixels as a picture file for MapLibre. */
    private fun encode(px: IntArray, w: Int, h: Int): ByteArray {
        val o = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { s -> o.compress(Bitmap.CompressFormat.PNG, 100, s); o.recycle(); s.toByteArray() }
    }

    /**
     * (Map round 15, the panning measured slower) Work on a tile (decoding, redrawing, encoding again) at the priority of
     * background work: on a phone with few cores it gives way to the screen's own threads while the map is moved.
     */
    private inline fun <T> behindTheScreen(block: () -> T): T {
        val tid = android.os.Process.myTid()
        val was = runCatching { android.os.Process.getThreadPriority(tid) }.getOrNull()
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
        try { return block() } finally { if (was != null) runCatching { android.os.Process.setThreadPriority(was) } }
    }

    /** The zoom, column and row of a tile's address (`.../{z}/{x}/{y}.png`); null if it has none. */
    internal fun tileOf(path: String): IntArray? {
        val m = Regex("/(\\d+)/(\\d+)/(\\d+)\\.(png|webp)$").find(path) ?: return null
        return intArrayOf(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }

    /** A tile's corners in EPSG:3857 metres (west, south, east, north). */
    internal fun tileBox(z: Int, x: Int, y: Int): DoubleArray {
        val size = 2 * HALF_WORLD / (1 shl z)
        return doubleArrayOf(-HALF_WORLD + x * size, HALF_WORLD - (y + 1) * size, -HALF_WORLD + (x + 1) * size, HALF_WORLD - y * size)
    }

    /**
     * The value one pixel of MET Norway's tiles codes (client.yr-maps.met.no/concepts, read 11 December 2026), in the
     * map layer's own unit; NaN where it has none.
     * - temperature: red − 128, °C;
     * - wind: east and north parts, each (red or green − 128) / 2 m/s; its speed in km/h;
     * - rain: one of seven colours, each a band of mm/h (none below 0.03, white where there is no data); the middle of
     *   its band.
     */
    fun worldValue(look: Look, argb: Int): Float {
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        return when (look.family) {
            Family.TEMP -> r - 128f
            Family.WIND -> kotlin.math.hypot((r - 128) / 2f, (g - 128) / 2f) * 3.6f
            else -> {
                var best = Float.NaN; var d = Int.MAX_VALUE
                for ((c, v) in YR_RAIN_BANDS) {
                    val e = kotlin.math.abs(((c shr 16) and 0xFF) - r) + kotlin.math.abs(((c shr 8) and 0xFF) - g) + kotlin.math.abs((c and 0xFF) - b)
                    if (e < d) { d = e; best = v }
                }
                best
            }
        }
    }

    /** MET Norway's rain colours and the rain (mm/h) each stands for here (NaN: no data). */
    internal val YR_RAIN_BANDS = listOf(
        0xFFFFFF to Float.NaN, 0x000000 to 0f, 0x91E4FF to 0.04f, 0x5ED7FF to 0.12f, 0x00AAFF to 0.5f, 0x0080FF to 2.2f,
        0x0055FF to 8.5f, 0x7A0087 to 25f,
    )

    /**
     * [px] (one of MET Norway's tiles, [w] × [h], [box] its corners) redrawn in place in the map layer's colours: the values
     * softened by a pixel (rain's bands and the temperature's whole degrees then meet in a soft edge, as weather does), and
     * the rain outside a source seen faded out across its edge.
     */
    fun worldPixels(px: IntArray, w: Int, h: Int, look: Look, box: DoubleArray?) {
        val layer = when (look.family) { Family.TEMP -> MapLayer.TEMP; Family.WIND -> MapLayer.WIND; else -> MapLayer.RAIN }
        val v = FloatArray(w * h) { val x = worldValue(look, px[it]); if (look.family == Family.RAIN && x.isNaN()) 0f else x }
        MapLayer.soften(v, w, h, 1)
        for (j in 0 until h) {
            val lat = if (box == null) 0.0 else latOf(box[3] - (box[3] - box[1]) * (j + 0.5) / h)
            for (i in 0 until w) {
                val k = j * w + i
                // (Rain: any rain at all drawn at least as light rain, as the rain seen is ([rain]): the forecast's rain
                // around the satellite's disc then reads as plainly as the rain inside it. The softened edge, under
                // 0.03 mm/h, stays clear.)
                var c = if (look.family == Family.RAIN) { val x = v[k]; if (x >= 0.03f) layer.color(x.coerceAtLeast(RAIN_FROM + 0.1f)) else 0 } else layer.color(v[k])
                if (box != null && c != 0) {
                    val lon = Math.toDegrees((box[0] + (box[2] - box[0]) * (i + 0.5) / w) / EARTH)
                    val keep = when (look) {
                        Look.YR_RAIN_NOT_FES, Look.YR_RAIN_NOT_IODC -> 1f - rainSeen(lon, lat, look.satellite)
                        Look.YR_RAIN_NOT_US -> 1f - inBox(lon, lat, 24.0, -126.0, 50.0, -66.0)
                        Look.YR_RAIN_NOT_CA -> 1f - inBox(lon, lat, 41.5, -141.0, 70.0, -52.0)
                        else -> 1f
                    }
                    c = fade(c, keep)
                }
                px[k] = c
            }
        }
    }

    /** 1 well inside a box, 0 outside it, smoothly across a degree at its edges. */
    internal fun inBox(lon: Double, lat: Double, s: Double, w: Double, n: Double, e: Double): Float {
        fun edge(d: Double) = (d.coerceIn(0.0, 1.0)).let { it * it * (3 - 2 * it) }
        return (edge(lat - s) * edge(n - lat) * edge(lon - w) * edge(e - lon)).toFloat()
    }

    /**
     * A tile's picture redrawn as [look]; null if it is not a picture. [box]: the tile's corners, EPSG:3857 metres; [grid]:
     * the satellite's pixels the picture holds, if it was asked for as them, to be enlarged onto [width] × [height].
     */
    private fun redraw(bytes: ByteArray, look: Look, box: DoubleArray?, grid: DataGrid?, width: Int, height: Int): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inPremultiplied = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: return null
        var w = bmp.width; var h = bmp.height
        var px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        redrawPixels(px, w, h, look, grid?.box ?: box)
        if (grid != null && box != null) {
            px = enlarge(px, DataGrid(grid.box, w, h), box, width, height)
            w = width; h = height
        }
        return encode(px, w, h)
    }

    // ---- The satellite's pixels, enlarged smoothly.

    /**
     * (Map round 13, the owner: satellite rain at the Gulf in "large blocky square pixels"; it should look as smooth as
     * radar.) Meteosat sees the ground in pixels some 3-5 km across, about one pixel of a tile at zoom [DATA_ZOOM]: asked
     * for a closer tile, EUMETView draws each as a square of many pixels (8 by 8 at zoom 8), and enlarged by the map they
     * stay squares. So a closer tile is asked for as the satellite's pixels, on the grid of zoom [DATA_ZOOM]'s tile pixels
     * (one grid for the whole world: neighbouring tiles read the same pixels, and meet without a seam), with a margin of
     * [MARGIN] all round, and enlarged here with a cubic B-spline ([enlarge]): edges come out round and soft, as radar's.
     */
    const val DATA_ZOOM = 5
    private const val HALF_WORLD = 20037508.342789244
    private val DATA_PX = 2 * HALF_WORLD / (256 shl DATA_ZOOM)
    private const val MARGIN = 2

    /** The satellite's pixels around a tile: their box (EPSG:3857 metres, west, south, east, north), columns and rows. */
    class DataGrid(val box: DoubleArray, val cols: Int, val rows: Int)

    /** The satellite's pixels around a tile ([box], [width] pixels across); null if its own are no smaller than theirs. */
    fun dataGrid(box: DoubleArray, width: Int): DataGrid? {
        if ((box[2] - box[0]) / width > DATA_PX * 0.75) return null
        val i0 = floor((box[0] + HALF_WORLD) / DATA_PX + 1e-6).toInt() - MARGIN
        val i1 = ceil((box[2] + HALF_WORLD) / DATA_PX - 1e-6).toInt() + MARGIN
        val j0 = floor((HALF_WORLD - box[3]) / DATA_PX + 1e-6).toInt() - MARGIN
        val j1 = ceil((HALF_WORLD - box[1]) / DATA_PX - 1e-6).toInt() + MARGIN
        return DataGrid(doubleArrayOf(-HALF_WORLD + i0 * DATA_PX, HALF_WORLD - j1 * DATA_PX,
            -HALF_WORLD + i1 * DATA_PX, HALF_WORLD - j0 * DATA_PX), i1 - i0, j1 - j0)
    }

    /**
     * [src] ([g]'s pixels, ARGB not pre-blended, rows from the north) enlarged onto a [w] × [h] tile covering [box], with
     * a cubic B-spline over the pre-blended colour: no squares, no rings, and a lone pixel becomes a soft round dot.
     */
    fun enlarge(src: IntArray, g: DataGrid, box: DoubleArray, w: Int, h: Int): IntArray {
        val n = g.cols * g.rows
        val pa = FloatArray(n); val pr = FloatArray(n); val pg = FloatArray(n); val pb = FloatArray(n)
        for (k in 0 until n) {
            val c = src[k]; val a = ((c ushr 24) and 0xFF) / 255f
            pa[k] = a; pr[k] = a * ((c shr 16) and 0xFF); pg[k] = a * ((c shr 8) and 0xFF); pb[k] = a * (c and 0xFF)
        }
        val gw = (g.box[2] - g.box[0]) / g.cols; val gh = (g.box[3] - g.box[1]) / g.rows
        fun taps(count: Int, size: Int, at: (Int) -> Double): Pair<IntArray, FloatArray> {
            val idx = IntArray(count * 4); val wt = FloatArray(count * 4)
            for (o in 0 until count) {
                val u = at(o) - 0.5
                val u0 = floor(u).toInt(); val t = (u - u0).toFloat()
                val t2 = t * t; val t3 = t2 * t
                wt[o * 4] = (1 - t) * (1 - t) * (1 - t) / 6f
                wt[o * 4 + 1] = (3 * t3 - 6 * t2 + 4) / 6f
                wt[o * 4 + 2] = (-3 * t3 + 3 * t2 + 3 * t + 1) / 6f
                wt[o * 4 + 3] = t3 / 6f
                for (m in 0 until 4) idx[o * 4 + m] = (u0 - 1 + m).coerceIn(0, size - 1)
            }
            return idx to wt
        }
        val (xi, xw) = taps(w, g.cols) { i -> (box[0] + (box[2] - box[0]) * (i + 0.5) / w - g.box[0]) / gw }
        val (yi, yw) = taps(h, g.rows) { j -> (g.box[3] - (box[3] - (box[3] - box[1]) * (j + 0.5) / h)) / gh }
        val out = IntArray(w * h)
        for (j in 0 until h) for (i in 0 until w) {
            var a = 0f; var r = 0f; var gg = 0f; var b = 0f
            for (n2 in 0 until 4) {
                val row = yi[j * 4 + n2] * g.cols; val wy = yw[j * 4 + n2]
                for (m in 0 until 4) {
                    val k = row + xi[i * 4 + m]; val wgt = wy * xw[i * 4 + m]
                    a += wgt * pa[k]; r += wgt * pr[k]; gg += wgt * pg[k]; b += wgt * pb[k]
                }
            }
            val ai = (a * 255f + 0.5f).toInt().coerceIn(0, 255)
            out[j * w + i] = if (ai == 0) 0 else (ai shl 24) or
                ((r / a + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((gg / a + 0.5f).toInt().coerceIn(0, 255) shl 8) or
                (b / a + 0.5f).toInt().coerceIn(0, 255)
        }
        return out
    }

    /**
     * [px] (ARGB, not pre-blended, [w] × [h], rows from the north) redrawn as [look] in place. (Map round 17: the same
     * pixels as before, worked out faster: the satellites' reach is the cosine of a row's latitude times that of a
     * column's longitude, so the cosines are taken once a row and once a column, and an arc only where a pixel lies in the
     * band where a picture fades; a cloud's colour is read from a table of the 766 greys.)
     */
    fun redrawPixels(px: IntArray, w: Int, h: Int, look: Look, box: DoubleArray?) {
        val cosLat = DoubleArray(h) { j -> if (box == null) 1.0 else kotlin.math.cos(Math.toRadians(latOf(box[3] - (box[3] - box[1]) * (j + 0.5) / h))) }
        val lons = DoubleArray(w) { i -> if (box == null) look.satellite else Math.toDegrees((box[0] + (box[2] - box[0]) * (i + 0.5) / w) / EARTH) }
        fun cosTo(lon0: Double) = DoubleArray(w) { i -> kotlin.math.cos(Math.toRadians(lons[i] - lon0)) }
        when (look) {
            Look.HSAF_RAIN, Look.HSAF_RAIN_IODC -> {
                val cl = cosTo(look.satellite)
                for (j in 0 until h) for (i in 0 until w) { val k = j * w + i; px[k] = fade(rain(px[k]), RAIN_REACH.of(cosLat[j] * cl[i])) }
            }
            Look.CLOUDS_IODC -> {
                val cl = cosTo(IODC_LON)
                for (j in 0 until h) for (i in 0 until w) { val k = j * w + i; px[k] = fade(cloud(px[k]), IODC_REACH.of(cosLat[j] * cl[i])) }
            }
            Look.CLOUDS_AROUND_IODC, Look.CLOUDS -> {
                val ci = if (look == Look.CLOUDS_AROUND_IODC) cosTo(IODC_LON) else null
                // (The nearest of the ring of satellites: the largest cosine; the row's cosine is never negative.)
                val best = DoubleArray(w) { i -> GEO_LONS.maxOf { g -> kotlin.math.cos(Math.toRadians(lons[i] - g)) } }
                for (j in 0 until h) for (i in 0 until w) {
                    val k = j * w + i
                    val seen = WORLD_REACH.of(cosLat[j] * best[i])
                    px[k] = fade(cloud(px[k]), if (ci == null) seen else (1f - IODC_REACH.of(cosLat[j] * ci[i])) * seen)
                }
            }
            // (The world forecast's tiles are redrawn by [worldPixels], never here.)
            else -> Unit
        }
    }

    /**
     * How much is shown at a place whose arc from a satellite's point below has cosine c: all within [near] degrees,
     * none beyond [far], smoothly between ([rainSeen], [iodcShare], [worldSeen] in one).
     */
    private class Reach(val near: Double, val far: Double) {
        private val cNear = kotlin.math.cos(Math.toRadians(near)); private val cFar = kotlin.math.cos(Math.toRadians(far))
        fun of(c: Double): Float {
            if (c >= cNear) return 1f
            if (c <= cFar) return 0f
            val x = ((far - Math.toDegrees(kotlin.math.acos(c.coerceIn(-1.0, 1.0)))) / (far - near)).coerceIn(0.0, 1.0)
            return (x * x * (3 - 2 * x)).toFloat()
        }
    }
    private val RAIN_REACH by lazy { Reach(RAIN_NEAR, RAIN_FAR) }
    private val IODC_REACH by lazy { Reach(IODC_NEAR, IODC_FAR) }
    private val WORLD_REACH by lazy { Reach(WORLD_NEAR, WORLD_FAR) }

    /**
     * (Seen on the emulator, 10 December 2026: wedges of the heaviest rain, magenta, over Lapland and Novaya Zemlya, and
     * streaks over the Southern Ocean.) H SAF's rain is read from a satellite looking down from over the equator: far
     * from below it, toward the edge of the Earth's disc, it looks through so much air that its rain is no longer rain,
     * and its pictures there show smooth ramps up to 50 mm/h. Its rain is shown out to [RAIN_NEAR] degrees of arc from the
     * point below the satellite (some 58° of latitude straight north of it), fading out by [RAIN_FAR].
     */
    private const val RAIN_NEAR = 58.0
    private const val RAIN_FAR = 64.0

    /** How much of the rain a satellite over the equator at [satellite] degrees east reads at a place is shown (0 to 1). */
    fun rainSeen(lon: Double, lat: Double, satellite: Double): Float {
        val arc = Math.toDegrees(kotlin.math.acos((kotlin.math.cos(Math.toRadians(lat)) * kotlin.math.cos(Math.toRadians(lon - satellite))).coerceIn(-1.0, 1.0)))
        val x = ((RAIN_FAR - arc) / (RAIN_FAR - RAIN_NEAR)).coerceIn(0.0, 1.0)
        return (x * x * (3 - 2 * x)).toFloat()
    }

    // ---- Clouds.

    /** The infrared picture's grey where cloud begins to show, and where it is thick (EUMETView's IR 10.8 enhancement). */
    const val CLOUD_FROM = 96
    const val CLOUD_FULL = 205

    /**
     * One infrared pixel (grey: the colder, the whiter) as cloud: white, as opaque as it is cold, clear on the warm
     * ground and sea; a pixel the source left clear stays clear. Cold ground (ice, a winter's night) shows as thin cloud,
     * as it does in every infrared picture.
     */
    fun cloud(argb: Int): Int {
        val a0 = (argb ushr 24) and 0xFF
        if (a0 == 0) return 0
        val sum = (argb shr 16 and 0xFF) + (argb shr 8 and 0xFF) + (argb and 0xFF)
        val alpha = (a0 * 0.94f * cloudShare[sum]).toInt().coerceIn(0, 255)
        if (alpha == 0) return 0
        return (alpha shl 24) or cloudRgb[sum]
    }

    /** (Map round 17) [cloud]'s thickness (of 1, before its 0.94) and colour for each sum of the three channels, 0 to 765. */
    private val cloudShare = FloatArray(766)
    private val cloudRgb = IntArray(766)
    init {
        for (sum in 0..765) {
            val g = sum / 3f
            val t = ((g - CLOUD_FROM) / (CLOUD_FULL - CLOUD_FROM)).coerceIn(0f, 1f)
            val s = t * t * (3f - 2f * t)
            cloudShare[sum] = s.toDouble().pow(0.85).toFloat()
            // (Thin cloud a cool grey-white, thick cloud white.)
            cloudRgb[sum] = MapLayer.mix(0xFFC9D3E2.toInt(), 0xFFFFFFFF.toInt(), s) and 0xFFFFFF
        }
    }

    private fun fade(argb: Int, k: Float): Int {
        if (k >= 1f) return argb
        val a = (((argb ushr 24) and 0xFF) * k.coerceIn(0f, 1f)).toInt()
        return if (a == 0) 0 else (a shl 24) or (argb and 0xFFFFFF)
    }

    /**
     * Meteosat over the Indian Ocean (above 0° N 45.5° E) sees a round disc, not a box: its pictures are used where it
     * looks down steeply enough (within [IODC_NEAR] degrees of arc of the point below it), fading into the world's
     * picture by [IODC_FAR]. (A box left gaps at its corners, where the disc had ended and the world's had faded out.)
     */
    private const val IODC_LON = 45.5
    private const val IODC_NEAR = 55.0
    private const val IODC_FAR = 66.0
    /** The box around the disc where [iodcShare] is above 0, for asking for its tiles. */
    const val IODC_LAT = IODC_FAR
    const val IODC_WEST = IODC_LON - IODC_FAR
    const val IODC_EAST = IODC_LON + IODC_FAR

    /**
     * The world's picture is put together from the ring of weather satellites over the equator (GOES West and East,
     * Meteosat at 0° and 45.5° E, Himawari), and ends where the last of them stops seeing, some 73-75 degrees of arc from
     * the point below it: beyond, toward the poles, it has nothing, and its edge was a hard line across the Arctic, with
     * the cold ground near it drawn as a grey film. It fades out from [WORLD_NEAR] to [WORLD_FAR] degrees from the nearest.
     */
    private val GEO_LONS = doubleArrayOf(-137.2, -75.2, 0.0, 45.5, 140.7)
    private const val WORLD_NEAR = 60.0
    private const val WORLD_FAR = 71.0

    /** How much of the world's picture is shown at a place (1 well within a satellite's sight, 0 near its edge). */
    fun worldSeen(lon: Double, lat: Double): Float {
        val c = kotlin.math.cos(Math.toRadians(lat))
        var best = -1.0
        for (g in GEO_LONS) best = maxOf(best, c * kotlin.math.cos(Math.toRadians(lon - g)))
        val arc = Math.toDegrees(kotlin.math.acos(best.coerceIn(-1.0, 1.0)))
        val x = ((WORLD_FAR - arc) / (WORLD_FAR - WORLD_NEAR)).coerceIn(0.0, 1.0)
        return (x * x * (3 - 2 * x)).toFloat()
    }

    /** The share of a place's cloud taken from Meteosat over the Indian Ocean (the rest from the world's picture). */
    fun iodcShare(lon: Double, lat: Double): Float {
        val arc = Math.toDegrees(kotlin.math.acos((kotlin.math.cos(Math.toRadians(lat)) * kotlin.math.cos(Math.toRadians(lon - IODC_LON))).coerceIn(-1.0, 1.0)))
        val x = ((IODC_FAR - arc) / (IODC_FAR - IODC_NEAR)).coerceIn(0.0, 1.0)
        return (x * x * (3 - 2 * x)).toFloat()
    }

    private const val EARTH = 6378137.0
    private fun latOf(yMetres: Double) = Math.toDegrees(2 * atan(exp(yMetres / EARTH)) - PI / 2)

    // ---- Rain seen by satellite.

    /** H SAF's ramp as EUMETView draws it (read from its pictures, 10 December 2026), with the rain (mm/h) at each colour. */
    internal val HSAF_RAMP = listOf(
        0.2f to 0xFFFFCC, 0.5f to 0xE3F4C0, 1f to 0xC6E8B3, 2f to 0xA2DAB7, 3f to 0x7ECCBA, 5f to 0x60C2BF, 7f to 0x41B7C4,
        10f to 0x2FA4C2, 15f to 0x1D91BF, 20f to 0x2078B4, 30f to 0x225EA8, 50f to 0x0C2C85,
    )

    /** The rain (mm/h) at every colour of a 32-level cube, read back along [HSAF_RAMP] (the nearest point on it). */
    private val hsafCube: FloatArray by lazy {
        val r = HSAF_RAMP.map { floatArrayOf(((it.second shr 16) and 0xFF).toFloat(), ((it.second shr 8) and 0xFF).toFloat(), (it.second and 0xFF).toFloat()) }
        FloatArray(32 * 32 * 32) { idx ->
            val p = floatArrayOf(((idx shr 10) and 31) * 8f + 4f, ((idx shr 5) and 31) * 8f + 4f, (idx and 31) * 8f + 4f)
            var best = Float.MAX_VALUE; var at = 0f
            for (k in 0 until r.size - 1) {
                val a = r[k]; val b = r[k + 1]
                var ab2 = 0f; var dot = 0f
                for (c in 0 until 3) { val ab = b[c] - a[c]; ab2 += ab * ab; dot += ab * (p[c] - a[c]) }
                val t = (dot / ab2).coerceIn(0f, 1f)
                var d = 0f
                for (c in 0 until 3) { val q = p[c] - (a[c] + (b[c] - a[c]) * t); d += q * q }
                if (d < best) { best = d; at = HSAF_RAMP[k].first + (HSAF_RAMP[k + 1].first - HSAF_RAMP[k].first) * t }
            }
            at
        }
    }

    /** The rain (mm/h) a pixel of H SAF's picture shows; NaN where it shows none. */
    fun hsafRain(argb: Int): Float {
        if ((argb ushr 24) == 0) return Float.NaN
        val i = (((argb shr 19) and 31) shl 10) or (((argb shr 11) and 31) shl 5) or ((argb shr 3) and 31)
        return hsafCube[i]
    }

    /** One pixel of H SAF's picture in the map's own rain colours, its edge as soft as the source drew it. */
    fun rain(argb: Int): Int {
        val v = hsafRain(argb)
        if (v.isNaN()) return 0
        val c = MapLayer.RAIN.color(v.coerceAtLeast(RAIN_FROM + 0.1f))
        val a = (((c ushr 24) and 0xFF) * ((argb ushr 24) and 0xFF) / 255f).toInt()
        return if (a == 0) 0 else (a shl 24) or (c and 0xFFFFFF)
    }
}
