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
import kotlin.math.tanh
import kotlin.math.cosh
import kotlin.math.asinh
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

/**
 * The way of the map to a far place: up, over and down, at an even pace for the eye (van Wijk and Nuij, "Smooth and
 * efficient zooming and panning", 2003). [far] is the distance and [from] and [to] the widths of the picture at both ends,
 * all in widths of the world.
 */
internal class MapFlight private constructor(private val far: Double, private val from: Double, to: Double) {
    private val r0 = -asinh((to * to - from * from + RHO4 * far * far) / (2 * from * RHO2 * far))
    private val r1 = -asinh((to * to - from * from - RHO4 * far * far) / (2 * to * RHO2 * far))
    /** Longer for a longer way, and never so long that one waits for it. */
    val millis = (650 + 35 * ((r1 - r0) / RHO - 2)).coerceIn(650.0, 1000.0).roundToInt()

    /** Where the way is highest (0 to 1). */
    val top = (-r0 / (r1 - r0)).coerceIn(0.0, 1.0)

    /** The share of the distance gone at [t] (0 to 1). */
    fun gone(t: Double) = (from / RHO2 * (cosh(r0) * tanh(r0 + (r1 - r0) * t) - sinh(r0)) / far).coerceIn(0.0, 1.0)
    /** The width of the picture at [t]. */
    fun width(t: Double) = from * cosh(r0) / cosh(r0 + (r1 - r0) * t)

    companion object {
        /** Slow to leave and slow to arrive, and never hurried between. */
        val Pace = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f)
        private const val RHO = 1.42
        private const val RHO2 = RHO * RHO
        private const val RHO4 = RHO2 * RHO2
        /** Null: the place lies within the picture on show (at the wider of the two looks), or there is no picture yet. */
        fun of(far: Double, from: Double, to: Double): MapFlight? = if (from <= 0 || to <= 0 || far <= maxOf(from, to)) null else MapFlight(far, from, to)
    }
}

/** One look of the map: its centre (Mercator 0..1) and its zoom. */
internal class Look(val x: Double, val y: Double, val zoom: Double)

/**
 * The tiles a far way ([MapFlight]) is drawn from, the coarsest first. In a frame of it the map passes a hundred screens of
 * street that nobody could load or see; asked for as at rest, they kept the workers from the place itself. So on the way it
 * asks only for what will be seen: the ground from the top, a few coarse tiles for the way down, and the place it goes to.
 * What it leaves is drawn from the tiles it has.
 */
internal class Passing private constructor(val tiles: List<Tile>) {
    /** [want]: how soon it is wanted (lower first); null: only drawn, if it is there. [labels]: with the layers over the ground. */
    class Tile(val z: Int, val x: Int, val y: Int, val labels: Boolean, val want: Float?)

    companion object {
        /** The level on which the whole world is [WORLD] by [WORLD] tiles. */
        const val WORLD_LEVEL = 2
        const val WORLD = 1 shl WORLD_LEVEL

        /** How clearly a tile is drawn over a coarser one, by its [size] on the screen (1: as at rest): all of it from half on, none under a fifth. */
        fun clear(size: Float): Float { val k = ((size - 0.2f) / 0.3f).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

        fun of(map: MapState, from: Look, top: Look, to: Look): Passing {
            val all = LinkedHashMap<Triple<Int, Int, Int>, Tile>()
            /** The tiles of [level] the screen covers at [look], and [ring] more around them. */
            fun cover(look: Look, level: Int, labels: Boolean, want: Float?, ring: Int = 0) {
                val z = level.coerceIn(1, 19); val n = 1 shl z
                val w = map.size.width / map.worldPx(look.zoom) / 2; val h = map.size.height / map.worldPx(look.zoom) / 2
                for (ty in (floor((look.y - h) * n).toInt() - ring).coerceAtLeast(0)..(floor((look.y + h) * n).toInt() + ring).coerceAtMost(n - 1))
                    for (tx in floor((look.x - w) * n).toInt() - ring..floor((look.x + w) * n).toInt() + ring) {
                        val wx = ((tx % n) + n) % n
                        val off = kotlin.math.hypot(tx + 0.5 - look.x * n, ty + 0.5 - look.y * n).toFloat()
                        all.getOrPut(Triple(z, wx, ty)) { Tile(z, wx, ty, labels, want?.plus(off)) }
                    }
            }
            fun levelAt(zoom: Double) = floor(zoom + 0.3).toInt()
            // Beneath all of it the world, which the map has had since it was opened (TileMap): no way is bare while its own come.
            for (ty in 0 until WORLD) for (tx in 0 until WORLD) all[Triple(WORLD_LEVEL, tx, ty)] = Tile(WORLD_LEVEL, tx, ty, labels = false, want = 30f)
            cover(top, floor(top.zoom - 0.7).toInt(), labels = false, want = 0f)
            var down = to.zoom - 2.5; var step = 1
            while (down > top.zoom + 1.5) { cover(Look(to.x, to.y, down), floor(down - 1).toInt(), labels = false, want = 1000f - 100f * step); down -= 2.5; step++ }
            cover(to, levelAt(to.zoom), labels = true, want = 1000f)
            cover(from, levelAt(from.zoom), labels = true, want = null, ring = 1)
            cover(from, levelAt(from.zoom) - 1, labels = false, want = null)
            return Passing(all.values.sortedBy { it.z })
        }
    }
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

    /** On its way to a place ([animateTo]); a finger on the map ends it ([stop]). */
    private var way: kotlinx.coroutines.Job? = null

    /** The map stays where it is now: a finger has taken it. */
    internal fun stop() { way?.cancel(); way = null }

    /**
     * To [p] at [toZoom]. A place within the picture on show: straight there. Farther: the map rises until both lie in the
     * picture, travels and comes down ([MapFlight]; until 0.36 it went straight across at the height of the street, hundreds
     * of screens in a frame from Dubai to Tokyo).
     */
    suspend fun animateTo(p: GeoPoint, toZoom: Double = zoom) {
        val x0 = x; val y0 = y; val z0 = zoom; val z1 = toZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val x1 = Mercator.x(p.longitude); val y1 = Mercator.y(p.latitude)
        val dx = (x1 - x0).let { if (it > 0.5) it - 1 else if (it < -0.5) it + 1 else it }; val dy = y1 - y0
        val flight = MapFlight.of(kotlin.math.hypot(dx, dy), size.width / worldPx(z0), size.width / worldPx(z1))
        fun zoomOf(width: Double) = (ln(size.width / (tilePx * width)) / ln(2.0)).coerceIn(MIN_ZOOM, MAX_ZOOM)
        kotlinx.coroutines.coroutineScope {
            stop()
            way = launch {
                try {
                    if (flight != null) passing = Passing.of(this@MapState, Look(x0, y0, z0),
                        flight.top.let { Look(wrap(x0 + dx * flight.gone(it)), y0 + dy * flight.gone(it), zoomOf(flight.width(it))) }, Look(wrap(x1), y1, z1))
                    Animatable(0f).animateTo(1f, if (flight == null) tween(650) else tween(flight.millis, easing = MapFlight.Pace)) {
                        val t = value.toDouble()
                        val gone = flight?.gone(t) ?: t
                        x = wrap(x0 + dx * gone); y = y0 + dy * gone
                        zoom = if (flight == null) z0 + (z1 - z0) * t else zoomOf(flight.width(t))
                    }
                    x = wrap(x1); y = y1; zoom = z1
                } finally { passing = null }
            }
        }
    }

    /** On a far way: the tiles it is drawn from. Null: at rest, under a finger or on a short way, every tile of the look. */
    internal var passing by mutableStateOf<Passing?>(null)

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
                state.stop()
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
            val passing = state.passing
            layer.urls.forEachIndexed { i, url ->
                if (passing != null) drawPassing(state, url, cache, passing, over = i > 0) else drawLayer(state, url, cache, level, layerPriority = i * 0.5f)
            }
            // The whole world in sixteen tiles, wanted after everything else and kept: the ground of a far way (Passing).
            if (passing == null) for (ty in 0 until Passing.WORLD) for (tx in 0 until Passing.WORLD)
                tileUrl(layer.urls.first(), Passing.WORLD_LEVEL, tx, ty).let { if (cache.get(it) == null) cache.want(it, 5000f) }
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
        for (up in 1..6) {
            val pz = zi - up; if (pz < 0) break
            val k = 1 shl up
            val parent = cache.get(tileUrl(template, pz, wx / k, ty / k))
            if (parent == null) {
                // The next level up is wanted too, so zooming out always has something to show.
                if (up == 1) cache.want(tileUrl(template, pz, wx / k, ty / k), layerPriority + 20f)
                continue
            }
            val sub = parent.width / k
            drawImage(parent, srcOffset = IntOffset((wx % k) * sub, (ty % k) * sub), srcSize = IntSize(sub, sub), dstOffset = dst, dstSize = dstSize)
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

/**
 * A frame of a far way ([Passing]): each tile at its place, a finer one over a coarser; as it grows small it goes softly
 * ([Passing.clear]), once there is ground beneath it: the place one leaves stood as a hard square on the wide land.
 */
private fun DrawScope.drawPassing(state: MapState, template: String, cache: TileCache, passing: Passing, over: Boolean) {
    val world = state.worldPx()
    val ground = passing.tiles.first().z; var laid = over
    for (t in passing.tiles) {
        if (over && !t.labels) continue
        val url = tileUrl(template, t.z, t.x, t.y)
        val img = cache.get(url)
        if (img == null) { t.want?.let { cache.want(url, it + if (over) 0.5f else 0f) }; continue }
        val n = 1 shl t.z; val px = world / n
        val clear = if (laid && t.z != ground) Passing.clear((px / state.tilePx).toFloat()) else 1f
        if (px < 4 || clear <= 0f) continue
        // (The copy of the world nearest to the middle of the screen: the way may go over the date line.)
        val away = ((t.x + 0.5) / n - state.x).let { it - kotlin.math.round(it) }
        val left = away * world - px / 2 + size.width / 2; val top = ((t.y + 0.5) / n - state.y) * world - px / 2 + size.height / 2
        if (left >= size.width || left + px <= 0 || top >= size.height || top + px <= 0) continue
        val dst = IntOffset(left.roundToInt(), top.roundToInt())
        drawImage(img, dstOffset = dst, dstSize = IntSize((left + px).roundToInt() - dst.x, (top + px).roundToInt() - dst.y), alpha = clear)
        if (t.z == ground) laid = true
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
