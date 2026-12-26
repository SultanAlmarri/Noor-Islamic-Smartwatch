package com.noor.app.ui.weather.map

import android.content.Context
import com.noor.app.weather.RadarSources
import com.noor.app.weather.WorldTiles
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * (Map round 17) The map's weather fetched before it is asked for, so that a layer, a step of the time bar or Play shows
 * at once:
 *
 * - [lists]: the lists of what there is to show (the world forecast's hours, the pictures seen of rain and of clouds),
 *   asked for together as soon as the weather page shows the map's card, and again when the map opens (each is kept a
 *   while: a second ask costs nothing);
 * - [warm]: the tiles of given pictures over the part of the world on screen, at the zoom the map will ask for them,
 *   fetched and redrawn into [TileStore] a few at a time (never more than [PARALLEL] at once, and never counted as the
 *   map's loading), so that MapLibre finds them there.
 *
 * Nothing here asks a service the map does not already ask (docs/PRIVACY.md).
 */
internal object MapPrefetch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val PARALLEL = 6
    private val gate = Semaphore(PARALLEL)

    /** Asks for every list the map may need at [point] (once each; a list on hand is not asked again). */
    fun lists(context: Context, point: GeoPoint) {
        val app = context.applicationContext
        val t = System.nanoTime(); MapTileLooks.install(app); android.util.Log.i("NoorCard", "MapLibre and its client set up on the main thread: ${(System.nanoTime() - t) / 1000} us")
        WorldTiles.Set.entries.forEach { s -> scope.launch { WorldTiles.load(s) } }
        if (RadarSources.covers(point)) scope.launch { RadarSources.load(app, point) }
        scope.launch { RadarSources.clouds(point) }
    }

    /** A tile: zoom, column, row. */
    data class Tile(val z: Int, val x: Int, val y: Int)

    /**
     * The tiles MapLibre asks for to draw a source of [tileSize] pixels over [v] at the map's [zoom]: its zoom is the
     * map's, plus one for 256-pixel tiles, rounded (MapLibre's own rule for raster sources), at most the source's
     * [maxZoom]; and the same view's tiles a few zooms out, which MapLibre asks for first to have something to show
     * (its prefetch, [PARENTS] zooms). With [ring], that many tiles more round the view at the map's own zoom (only):
     * the edge tiles MapLibre asks for where the view's box and its own cover differ by a little.
     */
    fun cover(v: View, zoom: Double, tileSize: Int, maxZoom: Float, ring: Int = 0, parents: Int = PARENTS): List<Tile> {
        val z0 = (zoom + ln(512.0 / tileSize) / ln(2.0)).roundToInt().coerceIn(0, floor(maxZoom.toDouble()).toInt())
        val out = ArrayList<Tile>()
        // (The zooms out first: a tile or two each, and MapLibre asks for them first.)
        for (z in maxOf(0, z0 - parents)..z0) {
            val n = 1 shl z
            val r = if (z == z0) ring else 0
            val x0 = floor(xOf(v.west) * n).toInt() - r; val x1 = floor(xOf(v.east) * n - 1e-9).toInt() + r
            val y0 = (floor(yOf(v.north) * n).toInt() - r).coerceIn(0, n - 1); val y1 = (floor(yOf(v.south) * n - 1e-9).toInt() + r).coerceIn(0, n - 1)
            val xs = (x0..x1).map { Math.floorMod(it, n) }.distinct().take(n)
            for (y in y0..y1) for (x in xs) out += Tile(z, x, y)
        }
        return out
    }

    /** MapLibre prefetches lower zooms of a view (its default delta is 4); asking for two of them covers what it shows first. */
    private const val PARENTS = 2

    /**
     * (15 December 2026) How many zooms out MapLibre asks for the pictures seen (the satellites', the radar's), set on
     * their sources, and fetched ahead here to match. MapLibre's own four reached the satellites' pictures of a hemisphere
     * or the world (200-300 KB each, which EUMETSAT took 8-18 s to draw) for a view at zoom 4: the view's own tiles were
     * all on the phone at the touch, and the clouds still "loading" 13 s after it, three openings in three. One zoom out
     * is a few tiles of 30-40 KB.
     */
    const val SEEN_PARENTS = 1

    private fun xOf(lon: Double) = (lon + 180.0) / 360.0
    private fun yOf(lat: Double): Double {
        val l = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        return (1.0 - ln(tan(PI / 4 + l / 2)) / PI) / 2.0
    }

    /** (Night hunt, 25 December 2026) Whether one of [tiles], of any zoom, lies over the middle of [v]: MapLibre draws there what it has, a blurred one of a zoom out too. */
    fun covers(tiles: Collection<Tile>, v: View): Boolean {
        val x = xOf((v.west + v.east) / 2).let { it - floor(it) }; val y = (yOf(v.south) + yOf(v.north)) / 2
        return tiles.any { t -> val n = 1 shl t.z; floor(x * n).toInt() == t.x && floor(y * n).toInt().coerceIn(0, n - 1) == t.y }
    }

    /** (26 December 2026) Whether [tiles], of any zoom, lie over every part of [v]: looked at in 9 by 9 points, finer than the tiles of its own zoom. */
    fun coversAll(tiles: Collection<Tile>, v: View): Boolean {
        val top = yOf(v.north); val foot = yOf(v.south)
        fun at(k: Int) = 0.01 + 0.98 * k / 8   // (Not the very edge, where a rounding would decide.)
        return (0..8).all { i -> val x = xOf(v.west + (v.east - v.west) * at(i)).let { it - floor(it) }
            (0..8).all { j -> val y = top + (foot - top) * at(j)
                tiles.any { t -> val n = 1 shl t.z; floor(x * n).toInt() == t.x && floor(y * n).toInt().coerceIn(0, n - 1) == t.y } } }
    }

    /** [template] (`{z}/{x}/{y}` or a WMS's `{bbox-epsg-3857}`) at [t]. */
    fun url(template: String, t: Tile): String {
        if (template.contains("{bbox-epsg-3857}")) {
            val size = 2 * HALF_WORLD / (1 shl t.z)
            val box = doubleArrayOf(-HALF_WORLD + t.x * size, HALF_WORLD - (t.y + 1) * size, -HALF_WORLD + (t.x + 1) * size, HALF_WORLD - t.y * size)
            return template.replace("{bbox-epsg-3857}", box.joinToString(",") { String.format(Locale.ROOT, "%.6f", it) })
        }
        return template.replace("{z}", t.z.toString()).replace("{x}", t.x.toString()).replace("{y}", t.y.toString())
    }

    private const val HALF_WORLD = 20037508.342789244

    /** The addresses of the tiles of each template in [templates] over [v]. */
    fun urls(templates: List<String>, v: View, zoom: Double, tileSize: Int, maxZoom: Float, ring: Int = 0): List<String> {
        val tiles = cover(v, zoom, tileSize, maxZoom, ring)
        return templates.flatMap { tpl -> tiles.map { url(tpl, it) } }
    }

    /** Whether every tile of [urls] is on the phone. */
    fun ready(urls: List<String>): Boolean = urls.all { u -> u.toHttpUrlOrNull()?.let { TileStore.has(TileStore.key(it)) } ?: true }

    /** Fetches every tile of [urls] not on the phone yet ([PARALLEL] at a time); [progress]: how many are in, of all. */
    suspend fun warm(urls: List<String>, progress: (Int, Int) -> Unit = { _, _ -> }): Boolean = withContext(Dispatchers.IO) {
        val total = urls.size
        var done = 0
        val ok = urls.map { u ->
            async {
                val r = gate.withPermit { MapTileLooks.fetchForStore(u) }
                synchronized(this@MapPrefetch) { done++ }
                progress(done, total)
                r
            }
        }.awaitAll()
        ok.all { it }
    }

    /** Starts [warm] in the background (the map does not wait for it). */
    fun warmLater(urls: List<String>) { if (urls.isNotEmpty()) scope.launch { warm(urls) } }

}
