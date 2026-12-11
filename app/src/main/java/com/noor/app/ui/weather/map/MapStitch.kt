package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngQuad
import java.io.File
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln

/**
 * (Map round 16, 11 December 2026: panning close in was slower than before round 15, the map drawing and fetching the
 * world forecast's tiles as it moved.) The forecast's tiles ([com.noor.app.weather.WorldTiles]) put together on the phone
 * into one picture of the view and a tile around it, laid on the map as the grids' pictures are: while the map moves the
 * map draws that one picture, and asks for nothing. A new picture is made only when the map comes to rest beyond what the
 * last one covers, or at another zoom's level of detail ([span]), or for another hour or layer. Tiles come at the zoom's
 * own level of detail (as the map would ask for them), are redrawn in the map's colours once
 * ([MapTileLooks.worldTile]) and kept, recoloured, for the next picture; the service's own answers are kept on disk as
 * its terms ask (its cache headers).
 */
internal object TileStitch {
    /** Tile side, pixels. */
    const val T = 256
    /** At most this many tiles across and down (the picture at most 1792 × 2560 pixels). */
    const val MAX_COLS = 7
    const val MAX_ROWS = 10

    /** A block of tiles: level [z], columns [x0]..[x1] (they may run past a turn of the Earth: taken round), rows [y0]..[y1]. */
    data class Span(val z: Int, val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
        val cols get() = x1 - x0 + 1
        val rows get() = y1 - y0 + 1
        fun covers(o: Span) = z == o.z && x0 <= o.x0 && x1 >= o.x1 && y0 <= o.y0 && y1 >= o.y1
    }

    /** The level of detail the map would show for a view [lonSpan] degrees across on [widthDp] (256-pixel tiles). */
    fun level(lonSpan: Double, widthDp: Float, maxZoom: Int): Int {
        if (lonSpan <= 0.0 || widthDp <= 0f) return 0
        return Math.round(ln(360.0 * widthDp / (T * lonSpan)) / ln(2.0)).toInt().coerceIn(0, maxZoom)
    }

    /**
     * The tiles of a view (south, west, north, east; longitudes may run past 180°) with [margin] tiles around it, at the
     * view's level of detail, or coarser while that would take more than [MAX_COLS] × [MAX_ROWS] tiles.
     */
    fun span(s: Double, w: Double, n: Double, e: Double, widthDp: Float, maxZoom: Int, margin: Int): Span {
        var z = level(e - w, widthDp, maxZoom)
        while (true) {
            val sp = spanAt(z, s, w, n, e, margin)
            if (z == 0 || (sp.cols <= MAX_COLS && sp.rows <= MAX_ROWS)) return sp
            z--
        }
    }

    /** [span] at level [z]. A view wider than the Earth takes one turn of it and a tile on each side. */
    fun spanAt(z: Int, s: Double, w: Double, n: Double, e: Double, margin: Int): Span {
        val k = 1 shl z
        var x0 = floor((w + 180.0) / 360.0 * k).toInt() - margin
        var x1 = floor((e + 180.0) / 360.0 * k - 1e-9).toInt() + margin
        if (x1 - x0 + 1 > k + 2) { val c = Math.floorDiv(x0 + x1, 2); x0 = c - k / 2 - 1; x1 = x0 + k + 1 }
        val y0 = (rowOf(n, k) - margin).coerceIn(0, k - 1)
        val y1 = (rowOf(s, k) + margin).coerceIn(0, k - 1)
        return Span(z, x0, y0, x1, y1)
    }

    private fun rowOf(lat: Double, k: Int): Int =
        floor((1.0 - MapLayer.mercY(lat.coerceIn(-MapLayer.MAP_EDGE, MapLayer.MAP_EDGE)) / PI) / 2.0 * k).toInt().coerceIn(0, k - 1)

    /** The latitude of the top of tile row [y] of [k]. */
    fun latOfRow(y: Int, k: Int): Double = MapLayer.latOfMercY(PI * (1.0 - 2.0 * y / k))

    /** Where a span's picture lies on the map. */
    fun quad(sp: Span): LatLngQuad {
        val k = 1 shl sp.z
        val w = sp.x0 * 360.0 / k - 180.0; val e = (sp.x1 + 1) * 360.0 / k - 180.0
        val n = latOfRow(sp.y0, k); val s = latOfRow(sp.y1 + 1, k)
        return LatLngQuad(LatLng(n, w), LatLng(n, e), LatLng(s, e), LatLng(s, w))
    }

    /** A tile's address from the service's pattern (`{z}/{x}/{y}`). */
    fun address(pattern: String, z: Int, x: Int, y: Int) =
        pattern.replace("{z}", z.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())

    // ---- The tiles: the service's answers on disk, the recoloured pixels in memory.

    @Volatile private var client: OkHttpClient? = null
    private fun client(cacheDir: File): OkHttpClient = client ?: synchronized(this) {
        client ?: OkHttpClient.Builder().cache(Cache(File(cacheDir, "yr-tiles"), 40L * 1024 * 1024)).build().also { client = it }
    }

    /** Recoloured tiles lately used (each 256 KB: some 16 MB at most). */
    private val kept = object : LinkedHashMap<String, IntArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IntArray>?) = size > 64
    }
    private val fetching = Semaphore(6)

    private suspend fun tile(pattern: String, look: MapTileLooks.Look, z: Int, x: Int, y: Int, cacheDir: File): IntArray? {
        val url = address(pattern, z, Math.floorMod(x, 1 shl z), y)
        val key = look.code + "|" + url
        synchronized(kept) { kept[key] }?.let { return it }
        val px = fetching.withPermit { MapTileLooks.worldTile(client(cacheDir), url, look, z, Math.floorMod(x, 1 shl z), y, T) } ?: return null
        synchronized(kept) { kept[key] = px }
        return px
    }

    /** Fetches (or finds) a span's tiles, so that its picture is quick to make later (Play's next hour). */
    suspend fun prefetch(pattern: String, look: MapTileLooks.Look, sp: Span, cacheDir: File) = withContext(Dispatchers.IO) {
        coroutineScope {
            (sp.y0..sp.y1).flatMap { y -> (sp.x0..sp.x1).map { x -> async { tile(pattern, look, sp.z, x, y, cacheDir) } } }.awaitAll()
        }
        Unit
    }

    /** A span's picture; null if not one of its tiles could be had. */
    suspend fun picture(pattern: String, look: MapTileLooks.Look, sp: Span, cacheDir: File): Bitmap? = withContext(Dispatchers.IO) {
        val cols = sp.cols; val rows = sp.rows
        val tiles = coroutineScope {
            (0 until rows).flatMap { j -> (0 until cols).map { i -> async { tile(pattern, look, sp.z, sp.x0 + i, sp.y0 + j, cacheDir) } } }.awaitAll()
        }
        if (tiles.all { it == null }) return@withContext null
        val wide = cols * T
        val out = IntArray(wide * rows * T)
        for (j in 0 until rows) for (i in 0 until cols) {
            val px = tiles[j * cols + i] ?: continue
            for (r in 0 until T) System.arraycopy(px, r * T, out, (j * T + r) * wide + i * T, T)
        }
        Bitmap.createBitmap(out, wide, rows * T, Bitmap.Config.ARGB_8888)
    }
}
