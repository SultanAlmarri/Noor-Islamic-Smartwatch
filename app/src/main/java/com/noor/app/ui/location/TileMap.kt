package com.noor.app.ui.location

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.noor.app.data.WorldStore
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/**
 * The map layers (0.9.7): Esri's World Imagery (satellite and aerial photographs, sub-metre in most cities) with
 * Esri's boundaries and place names over it, or Esri's street map. Free for non-commercial use with attribution
 * (Esri's terms); tiles are fetched only while the map is open and kept in the app's cache.
 */
enum class MapLayer(val urls: List<String>, val attribution: String) {
    SATELLITE(listOf(
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}",
    ), "Esri, Vantor, Earthstar Geographics, GIS User Community · Labels: Esri, HERE, Garmin, © OpenStreetMap contributors"),
    STREETS(listOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"),
        "Esri, HERE, Garmin, USGS, © OpenStreetMap contributors, GIS User Community"),
}

/** Web Mercator, the projection of every web map: x and y from 0 to 1 across the world. */
object Mercator {
    const val MAX_LAT = 85.05112878
    fun x(lon: Double) = (lon + 180.0) / 360.0
    fun y(lat: Double): Double { val r = Math.toRadians(lat.coerceIn(-MAX_LAT, MAX_LAT)); return (1 - ln(tan(r) + 1 / kotlin.math.cos(r)) / PI) / 2 }
    fun lon(x: Double) = x * 360.0 - 180.0
    fun lat(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))
}

/** Where the map looks: its centre (Mercator 0..1) and zoom (continuous; 2 is the world, 18 a street). */
@Stable
class MapState(center: GeoPoint, zoom: Double) {
    var x by mutableDoubleStateOf(Mercator.x(center.longitude))
    var y by mutableDoubleStateOf(Mercator.y(center.latitude))
    var zoom by mutableDoubleStateOf(zoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
    /** True while a finger is on the map or it is still gliding. */
    var moving by mutableStateOf(false)
    internal var size = IntSize.Zero
    internal var tilePx = 256f

    val center: GeoPoint get() = GeoPoint(Mercator.lat(y), Mercator.lon(wrap(x)))

    /** World size in pixels at the current zoom. */
    internal fun worldPx(z: Double = zoom) = tilePx * 2.0.pow(z)

    fun moveBy(dx: Float, dy: Float) {
        val w = worldPx()
        x = wrap(x - dx / w); y = (y - dy / w).coerceIn(0.0, 1.0)
    }

    /** Zoom by [factor] keeping the point under [focus] (px from the top-left) where it is. */
    fun zoomBy(factor: Float, focus: Offset) {
        val fx = focus.x - size.width / 2f; val fy = focus.y - size.height / 2f
        val before = worldPx()
        val wx = x + fx / before; val wy = y + fy / before
        zoom = (zoom + ln(factor.toDouble()) / ln(2.0)).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val after = worldPx()
        x = wrap(wx - fx / after); y = (wy - fy / after).coerceIn(0.0, 1.0)
    }

    suspend fun animateTo(p: GeoPoint, toZoom: Double = zoom) {
        val from = Triple(x, y, zoom)
        val tx = Mercator.x(p.longitude); val ty = Mercator.y(p.latitude)
        val dxw = (tx - from.first).let { if (it > 0.5) it - 1 else if (it < -0.5) it + 1 else it }
        val a = Animatable(0f)
        a.animateTo(1f, tween(650)) {
            val t = value.toDouble()
            x = wrap(from.first + dxw * t); y = from.second + (ty - from.second) * t
            zoom = from.third + (toZoom.coerceIn(MIN_ZOOM, MAX_ZOOM) - from.third) * t
        }
    }

    private var shownLevel = -1

    /**
     * The tile level drawn: a whole number near the zoom, changing only once the zoom is clearly past the middle
     * (so a pinch that hovers around a level does not switch tiles back and forth).
     */
    internal fun level(): Int {
        val z = zoom
        if (shownLevel < 0 || z > shownLevel + 0.8 || z < shownLevel - 0.3) shownLevel = floor(z + 0.3).toInt().coerceIn(1, 19)
        return shownLevel
    }

    fun jumpTo(p: GeoPoint, toZoom: Double = zoom) { x = Mercator.x(p.longitude); y = Mercator.y(p.latitude); zoom = toZoom.coerceIn(MIN_ZOOM, MAX_ZOOM) }

    companion object {
        const val MIN_ZOOM = 1.5
        const val MAX_ZOOM = 19.0
        fun wrap(x: Double) = x - floor(x)
    }
}

/**
 * Map tiles (0.9.8): kept in memory (up to a sixth of the app's memory, at most 96 MB; photographs decoded at half the
 * memory of labels) and on disk (the app's cache folder, 30 days, about 150 MB). One cache for the whole app, so moving
 * between the map and the confirmation never starts again from nothing.
 *
 * Loading: each frame says which tiles it wants and how much (the ones in the middle of the screen at the current
 * zoom first, then the coarser level underneath and a ring around the screen). Six workers always take the most wanted
 * tile that is still wanted: tiles that went off screen while the map moved are not fetched. A tile that failed is
 * tried again a few seconds later.
 */
class TileCache private constructor(context: Context) {
    // (0.33) Asked for by the first tile's worker, not when the cache is made: that is as the location page is first
    // composed, on the main thread, and Android checks (and the first time creates) the cache folder on the disk.
    private val dir by lazy { File(context.cacheDir, "map-tiles") }
    private val memory = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 6).coerceIn(24L * 1024 * 1024, 96L * 1024 * 1024).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    private val lock = Any()
    /** Wanted this frame: url → priority (lower first). */
    private var wanted = HashMap<String, Float>()
    private val loading = HashSet<String>()
    private val failedAt = HashMap<String, Long>()
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Bumped when a tile arrives, to redraw. */
    var version by mutableIntStateOf(0)
    /** True while tiles cannot be fetched (no network): the screen says so. */
    var offline by mutableStateOf(false)
    /** How many maps are on screen (a failed tile is tried again only while one is). */
    private val users = java.util.concurrent.atomic.AtomicInteger(0)
    private val retryArmed = java.util.concurrent.atomic.AtomicBoolean(false)

    /** A map on screen uses the cache ([shown] true) or has gone (false). */
    internal fun shown(shown: Boolean) { if (shown) users.incrementAndGet() else users.decrementAndGet() }

    init {
        repeat(WORKERS) { scope.launch { work() } }
    }

    fun get(url: String): ImageBitmap? = memory.get(url)

    /** Starts a frame's list of wanted tiles. */
    fun beginFrame() = synchronized(lock) { wanted = HashMap(wanted.size) }

    /** Asks for a tile; [priority] lower is sooner. */
    fun want(url: String, priority: Float) {
        if (!networkAllowed) { offline = true; return }
        if (memory.get(url) != null) return
        synchronized(lock) {
            val prev = wanted[url]
            if (prev == null || priority < prev) wanted[url] = priority
        }
    }

    /** Ends a frame: wakes the workers. */
    fun endFrame() { wake.trySend(Unit) }

    private suspend fun work() {
        while (true) {
            val url = synchronized(lock) {
                val now = System.currentTimeMillis()
                wanted.entries.asSequence()
                    .filter { it.key !in loading && memory.get(it.key) == null && (failedAt[it.key]?.let { t -> now - t > RETRY_MS } ?: true) }
                    .minByOrNull { it.value }?.key?.also { loading += it }
            }
            if (url == null || paused) { if (url != null) synchronized(lock) { loading -= url }; wake.receive(); continue }
            val got = runCatching { load(url) }.getOrNull()
            val bmp = got?.image
            synchronized(lock) { loading -= url; if (bmp == null) failedAt[url] = System.currentTimeMillis() else failedAt.remove(url) }
            if (bmp != null) memory.put(url, bmp)
            // (0.35 bug hunt) Offline only when the network itself failed (no connection, a time-out); any answer of the
            // server, a tile or "no such tile" (the open ocean, past the zoom range), says it is there. A 404 counted as
            // offline and the note flickered over the sea while the phone was online.
            if (got != null) offline = !got.reached
            // (0.33) Redrawn only when a tile came: a tile that failed changes nothing on screen (the offline note
            // follows [offline] by itself). Offline, every failure redrew the map, several times a second for as long
            // as it stayed open, and each redraw asked for the same tiles again.
            if (bmp != null) withContext(Dispatchers.Main) { version++ }
            if (bmp == null) {
                kotlinx.coroutines.delay(400); wake.trySend(Unit)
                // The failed tiles are tried again once their wait is over, while a map is on screen (the redraws used
                // to wake the workers for that).
                if (retryArmed.compareAndSet(false, true)) scope.launch {
                    kotlinx.coroutines.delay(RETRY_MS + 100)
                    retryArmed.set(false)
                    if (users.get() > 0) wake.trySend(Unit)
                }
            }
        }
    }

    /**
     * A tile as loaded ([image] null: none to show); [reached]: the network answered, or the fresh cache had it (false:
     * the network failing, an old tile kept or nothing).
     */
    private class Loaded(val image: ImageBitmap?, val reached: Boolean)

    private fun load(url: String): Loaded {
        val f = fileFor(url)
        val opaque = !url.contains("/Reference/")
        val opts = BitmapFactory.Options().apply { inPreferredConfig = if (opaque) android.graphics.Bitmap.Config.RGB_565 else android.graphics.Bitmap.Config.ARGB_8888 }
        fun fromDisk() = BitmapFactory.decodeFile(f.path, opts)?.let { it.prepareToDraw(); it.asImageBitmap() }
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30L * 24 * 3600 * 1000) fromDisk()?.let { return Loaded(it, true) }
        // (A thrown error is the network's: no answer at all. Null is the server's answer that it has no such tile.)
        val answer = runCatching { (fetcher ?: ::fetch)(url) }
        val fetched = answer.getOrNull()
        // (0.33, offline) A tile kept from more than 30 days ago is still the place: shown when a fresh one cannot be had,
        // rather than nothing. (Fetched again, and replaced, when the network is back and the map is next opened.)
        if (fetched == null) return Loaded(if (f.exists()) fromDisk() else null, answer.isSuccess)
        val bmp = BitmapFactory.decodeByteArray(fetched, 0, fetched.size, opts) ?: return Loaded(null, true)
        bmp.prepareToDraw()
        runCatching { dir.mkdirs(); f.writeBytes(fetched) }
        return Loaded(bmp.asImageBitmap(), true)
    }

    private fun fetch(url: String): ByteArray? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000; readTimeout = 10_000; setRequestProperty("User-Agent", WorldStore.USER_AGENT)
        }
        // (An error of the connection itself is thrown: offline. Any answer that is not a tile: null.)
        return try { if (c.responseCode != 200) null else c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }

    /** Keeps the disk cache under about 150 MB, removing the oldest tiles. */
    fun trim() = scope.launch {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return@launch
        var total = files.sumOf { it.length() }
        for (f in files) { if (total < 150L * 1024 * 1024) break; total -= f.length(); f.delete() }
    }

    /** For tests: a tile as if it had been loaded. */
    internal fun put(url: String, img: ImageBitmap) { memory.put(url, img) }

    /** For tests: what is wanted now, most wanted first. */
    internal fun wantedNow(): List<String> = synchronized(lock) { wanted.entries.sortedBy { it.value }.map { it.key } }

    /** Lets go of the tiles in memory (the location screens are closed), and of the tiles they wanted. */
    fun release() { memory.evictAll(); synchronized(lock) { wanted = HashMap() } }

    /** For tests: the folder the tiles are kept in, and how a tile's file is named. */
    internal fun fileFor(url: String) = File(dir, url.substringAfter("/services/").replace('/', '_'))

    companion object {
        private const val WORKERS = 6
        private const val RETRY_MS = 4_000L
        /** Off in tests: no tile is fetched and the map says it is offline. */
        @Volatile var networkAllowed = true
        /** In tests: tiles are wanted (and listed) but not fetched. */
        @Volatile internal var paused = false
        /** In tests: what the network answers for a tile (null: the network itself). */
        @Volatile internal var fetcher: ((String) -> ByteArray?)? = null
        @Volatile private var instance: TileCache? = null
        fun get(context: Context): TileCache = instance ?: synchronized(this) { instance ?: TileCache(context.applicationContext).also { instance = it } }
        /** (0.33) Android is short of memory and the app is in the background: the tiles in memory go (if a map was ever opened). */
        fun trimMemory() { instance?.let { it.memory.evictAll() } }
    }
}

/**
 * A slippy map: drag to move, pinch or double-tap to zoom, fling to glide. Nothing goes blank while tiles load: the
 * coarser level is always drawn underneath (and finer tiles already loaded fill in when zooming out).
 */
@Composable
fun TileMap(state: MapState, layer: MapLayer, cache: TileCache, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    state.tilePx = 256f * (density / 1.5f).coerceAtLeast(1f)
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { cache.trim() }
    androidx.compose.runtime.DisposableEffect(cache) { cache.shown(true); onDispose { cache.shown(false) } }
    Box(modifier
        .pointerInput(state) {
            detectTapGestures(onDoubleTap = { p -> scope.launch {
                val a = Animatable(0f)
                var last = 0f
                a.animateTo(1f, tween(280)) { val f = 2.0.pow((value - last).toDouble()).toFloat(); last = value; state.zoomBy(f, p) }
            } })
        }
        .pointerInput(state) {
            val decay = exponentialDecay<Offset>(frictionMultiplier = 1.6f)
            val conv = TwoWayConverter<Offset, AnimationVector2D>({ AnimationVector2D(it.x, it.y) }, { Offset(it.v1, it.v2) })
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                state.moving = true
                val tracker = VelocityTracker()
                var multi = false
                do {
                    val e = awaitPointerEvent()
                    val pan = e.calculatePan(); val zoom = e.calculateZoom()
                    if (e.changes.count { it.pressed } > 1) multi = true
                    if (zoom != 1f) state.zoomBy(zoom, e.calculateCentroid())
                    if (pan != Offset.Zero) state.moveBy(pan.x, pan.y)
                    e.changes.firstOrNull()?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                    e.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (e.changes.any { it.pressed })
                val v = tracker.calculateVelocity()
                if (!multi && (kotlin.math.abs(v.x) + kotlin.math.abs(v.y)) > 300f) scope.launch {
                    var prev = Offset.Zero
                    Animatable(Offset.Zero, conv).animateDecay(Offset(v.x, v.y), decay) {
                        val d = value - prev; prev = value; state.moveBy(d.x, d.y)
                    }
                    state.moving = false
                } else state.moving = false
            }
        }) {
        Canvas(Modifier.fillMaxSize()) {
            state.size = IntSize(size.width.toInt(), size.height.toInt())
            @Suppress("UNUSED_VARIABLE") val v = cache.version // redraw when a tile arrives
            drawRect(layer.ground)
            val level = state.level()
            cache.beginFrame()
            layer.urls.forEachIndexed { i, url -> drawLayer(state, url, cache, level, layerPriority = i * 0.5f) }
            cache.endFrame()
        }
    }
}

private fun tileUrl(template: String, z: Int, x: Int, y: Int) = template.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")

private fun DrawScope.drawLayer(state: MapState, template: String, cache: TileCache, zi: Int, layerPriority: Float) {
    val n = 1 shl zi
    val tile = (state.tilePx * 2.0.pow(state.zoom - zi)).toFloat()
    val worldX = state.x * n * tile; val worldY = state.y * n * tile
    val left = worldX - size.width / 2; val top = worldY - size.height / 2
    val x0 = floor(left / tile).toInt(); val x1 = floor((left + size.width) / tile).toInt()
    val y0 = floor(top / tile).toInt().coerceAtLeast(0); val y1 = floor((top + size.height) / tile).toInt().coerceAtMost(n - 1)
    val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
    // The tiles high above the screen, each looked for once a frame (it lies over many of the tiles below).
    val high = HashMap<Triple<Int, Int, Int>, List<ImageBitmap?>>()
    for (ty in y0..y1) for (tx in x0..x1) {
        val wx = ((tx % n) + n) % n
        val dx = (tx * tile - left).toFloat(); val dy = (ty * tile - top).toFloat()
        val dst = IntOffset(dx.roundToInt(), dy.roundToInt())
        val dstSize = IntSize((dx + tile).roundToInt() - dst.x, (dy + tile).roundToInt() - dst.y)
        val url = tileUrl(template, zi, wx, ty)
        val img = cache.get(url)
        if (img != null) { drawImage(img, dstOffset = dst, dstSize = dstSize); continue }
        // Wanted most in the middle of the screen.
        cache.want(url, layerPriority + kotlin.math.hypot((tx - cx).toDouble(), (ty - cy).toDouble()).toFloat())
        // Meanwhile, finer tiles already loaded (zooming out), else the same area from a coarser tile, enlarged.
        if (drawChildren(template, cache, zi, wx, ty, dst, dstSize)) continue
        // (26 December 2026) However many levels up: six were looked at, and after a jump to a far place at street level the map
        // stood empty though the wide map had been seen. (Seven up and more, only the ground: names would be smears.)
        for (up in 1..(if (layerPriority == 0f) zi else 6)) {
            val pz = zi - up; if (pz < 0) break
            val k = 1 shl up
            val parent = if (up <= 6) cache.get(tileUrl(template, pz, wx / k, ty / k))
                else high.getOrPut(Triple(pz, wx / k, ty / k)) { listOf(cache.get(tileUrl(template, pz, wx / k, ty / k))) }.single()
            if (parent == null) {
                // The next level up is wanted too, so zooming out always has something to show.
                if (up == 1) cache.want(tileUrl(template, pz, wx / k, ty / k), layerPriority + 20f)
                continue
            }
            // (Nine up and more, a tile's part of it is less than a pixel: that pixel.)
            val sub = (parent.width / k).coerceAtLeast(1)
            drawImage(parent, srcOffset = IntOffset((wx % k).toLong().times(parent.width).div(k).toInt(), (ty % k).toLong().times(parent.height).div(k).toInt()), srcSize = IntSize(sub, sub), dstOffset = dst, dstSize = dstSize)
            break
        }
    }
    // A ring of tiles just outside the screen, so a short pan finds them ready.
    for (ty in (y0 - 1)..(y1 + 1)) for (tx in (x0 - 1)..(x1 + 1)) {
        if (ty in y0..y1 && tx in x0..x1) continue
        if (ty < 0 || ty >= n) continue
        cache.want(tileUrl(template, zi, ((tx % n) + n) % n, ty), layerPriority + 40f)
    }
}

/** Draws the four finer tiles of a tile if all are in memory; true if it did. */
private fun DrawScope.drawChildren(template: String, cache: TileCache, zi: Int, x: Int, y: Int, dst: IntOffset, dstSize: IntSize): Boolean {
    if (zi >= 19) return false
    val kids = (0..1).flatMap { j -> (0..1).map { i -> cache.get(tileUrl(template, zi + 1, x * 2 + i, y * 2 + j)) } }
    if (kids.any { it == null }) return false
    val hw = dstSize.width / 2; val hh = dstSize.height / 2
    kids.forEachIndexed { k, img ->
        val i = k % 2; val j = k / 2
        drawImage(img!!, dstOffset = IntOffset(dst.x + i * hw, dst.y + j * hh),
            dstSize = IntSize(if (i == 0) hw else dstSize.width - hw, if (j == 0) hh else dstSize.height - hh))
    }
    return true
}

/** The app's tile cache. */
@Composable
fun rememberTileCache(): TileCache {
    val context = LocalContext.current.applicationContext
    return remember { TileCache.get(context) }
}
