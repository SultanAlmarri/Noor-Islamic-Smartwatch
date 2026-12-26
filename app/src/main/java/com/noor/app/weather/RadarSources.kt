package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.app.ui.weather.map.MapTileLooks
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.todayIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant

/**
 * (Round 11) Which rain map may be shown for a place, and from where. Only sources whose terms allow a free app are used
 * (checked 9 December 2026: research_notes/Rain map 2026; each is in docs/PRIVACY.md):
 *
 * - **Radar** where a national service gives it freely: the United States (NOAA's MRMS, public domain) and Canada
 *   (Environment and Climate Change Canada, open licence).
 * - **Satellite rain** elsewhere under Meteosat: the Gulf, the Middle East, Africa, Europe and South Asia (EUMETSAT's
 *   rain-rate estimates, H SAF products H63 and H60B, CC BY 4.0). Not radar, and named as what it is.
 *
 * Germany's DWD radar was tried and left out: its pictures paint "no rain" solid white over the map (9 December 2026).
 * RainViewer's radar mosaic waits on its maker's word that a free app may use it (its terms: personal and educational).
 * Elsewhere the map shows the forecast rain alone, named as a forecast.
 *
 * Every source here is a WMS with a time dimension: its capabilities list the pictures' times, and MapLibre fetches the
 * tiles of each ([Radar.Frame.tiles], `{bbox-epsg-3857}`).
 */
object RadarSources {
    private const val TAG = "NoorRadar"

    /** A WMS layer, the region it serves, how far back it is shown, and its credit. */
    internal class Wms(
        val endpoint: String, val capabilities: String, val layer: String, val kind: Radar.Kind, val credit: String,
        val south: Double, val west: Double, val north: Double, val east: Double, val window: Duration, val maxZoom: Float,
        val scale: List<Pair<Float, Int>>? = null,
        /** (Map round 13) How the phone redraws its tiles ([MapTileLooks]); null: as the source draws them. */
        val look: MapTileLooks.Look? = null,
    ) {
        fun covers(p: GeoPoint) = p.latitude in south..north && p.longitude in west..east
        fun tiles(time: Instant, look: MapTileLooks.Look? = this.look): String {
            val url = "$endpoint?service=WMS&version=1.3.0&request=GetMap&layers=$layer&styles=&format=image/png" +
                "&transparent=true&crs=EPSG:3857&bbox={bbox-epsg-3857}&width=$TILE&height=$TILE&time=$time"
            return if (look != null) MapTileLooks.mark(url, look) else url
        }
    }

    /**
     * (Map round 13, the owner: satellite rain in "large blocky square pixels" close in.) The satellites' tiles are asked
     * for up to zoom [SAT_ZOOM], and the map enlarges them beyond; from zoom [MapTileLooks.DATA_ZOOM] on, each is drawn on
     * the phone from the satellite's own pixels, enlarged smoothly ([MapTileLooks.dataGrid]), not as the server's squares.
     */
    private const val SAT_ZOOM = 7f

    /**
     * (Map round 17) The pictures seen are asked for in tiles of 512 pixels, a quarter as many as of 256: EUMETView takes
     * about a second to draw any tile (0.6 to 4.6 s on 11 December 2026, the same for 256 or 512 pixels), so the number
     * of tiles, not their size, is what the map waited for.
     */
    const val TILE = 512

    /** In order of preference: a radar before a satellite's estimate. */
    /**
     * H SAF's rain-rate colours as EUMETView draws H60B and H63 (its legend, read 9 December 2026): mm/h, each the lower
     * edge of its colour.
     */
    private val H_SAF = listOf(
        0f to 0xFFE3F4C0.toInt(), 1f to 0xFFC6E8B3.toInt(), 2f to 0xFFA2DAB7.toInt(), 3f to 0xFF7ECCBA.toInt(), 5f to 0xFF60C2BF.toInt(),
        7f to 0xFF41B7C4.toInt(), 10f to 0xFF2FA4C2.toInt(), 15f to 0xFF1D91BF.toInt(), 20f to 0xFF2078B4.toInt(), 30f to 0xFF225EA8.toInt(),
        50f to 0xFF0C2C85.toInt(),
    )

    internal val sources = listOf(
        Wms("https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows",
            "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?service=WMS&version=1.3.0&request=GetCapabilities",
            "conus_bref_qcd", Radar.Kind.RADAR, "NOAA/NWS MRMS", 24.0, -126.0, 50.0, -66.0, Duration.ofHours(2), 10f),
        Wms("https://geo.weather.gc.ca/geomet",
            "https://geo.weather.gc.ca/geomet?service=WMS&version=1.3.0&request=GetCapabilities&layer=RADAR_1KM_RRAI",
            "RADAR_1KM_RRAI", Radar.Kind.RADAR, "Data Source: Environment and Climate Change Canada", 41.5, -141.0, 70.0, -52.0, Duration.ofHours(2), 10f),
        // (Meteosat over the Indian Ocean, 45.5° E: the Gulf to India; its rain rate every 15 minutes.)
        Wms("https://view.eumetsat.int/geoserver/wms",
            "https://view.eumetsat.int/geoserver/msg_iodc/h63/ows?service=WMS&version=1.3.0&request=GetCapabilities",
            "msg_iodc:h63", Radar.Kind.SATELLITE, EUMETSAT, -60.0, 20.0, 60.0, 110.0, Duration.ofHours(3), SAT_ZOOM, H_SAF, MapTileLooks.Look.HSAF_RAIN_IODC),
        // (Meteosat at 0°: Europe and Africa.)
        Wms("https://view.eumetsat.int/geoserver/wms",
            "https://view.eumetsat.int/geoserver/msg_fes/h60b/ows?service=WMS&version=1.3.0&request=GetCapabilities",
            "msg_fes:h60b", Radar.Kind.SATELLITE, EUMETSAT, -60.0, -45.0, 62.0, 20.0, Duration.ofHours(3), SAT_ZOOM, H_SAF, MapTileLooks.Look.HSAF_RAIN),
    )

    /**
     * (Map round 13, the owner, 10 December 2026: "clouds look like clouds") The clouds as satellites see them, in
     * infrared (day and night alike), redrawn on the phone as white cloud over the map ([MapTileLooks]):
     * EUMETSAT's picture of the whole world from the ring of weather satellites (Meteosat, GOES, Himawari), every three
     * hours; and where the place of the prayer times is under Meteosat over the Indian Ocean (45.5° E: the Gulf, the Middle
     * East, Africa, Europe, South and Central Asia), that satellite's own pictures every 15 minutes, over the world's.
     */
    internal val WORLD_CLOUDS = Wms("https://view.eumetsat.int/geoserver/wms",
        "https://view.eumetsat.int/geoserver/mumi/worldcloudmap_ir108/ows?service=WMS&version=1.3.0&request=GetCapabilities",
        "mumi:worldcloudmap_ir108", Radar.Kind.SATELLITE, EUMETSAT_DATA, -85.0, -180.0, 85.0, 180.0, Duration.ofHours(12), SAT_ZOOM, look = MapTileLooks.Look.CLOUDS)
    internal val IODC_CLOUDS = Wms("https://view.eumetsat.int/geoserver/wms",
        "https://view.eumetsat.int/geoserver/msg_iodc/ir108/ows?service=WMS&version=1.3.0&request=GetCapabilities",
        "msg_iodc:ir108", Radar.Kind.SATELLITE, EUMETSAT_DATA, -MapTileLooks.IODC_LAT, MapTileLooks.IODC_WEST, MapTileLooks.IODC_LAT, MapTileLooks.IODC_EAST,
        Duration.ofHours(3), SAT_ZOOM, look = MapTileLooks.Look.CLOUDS_IODC)

    /** The clouds seen for [point] ([WORLD_CLOUDS], [IODC_CLOUDS]), or null if neither answers. */
    suspend fun clouds(point: GeoPoint): Radar? = com.noor.app.ui.weather.map.MapTrace.timed("list clouds") {
        kept("clouds", point) { cloudsTimed(point) }
    }

    /**
     * (Map round 17) A list of pictures seen, kept [KEEP_MS] (new pictures come every 5 to 15 minutes), so that the map,
     * opened again or asked for it twice (the weather page asks as soon as it shows the map's card: MapPrefetch), has it
     * at once; a second ask while the first is on its way waits for it. A list that could not be had is not kept.
     */
    private class Kept(val at: Long, val radar: Radar)
    private val keptLists = HashMap<String, Kept>()
    private val listLocks = HashMap<String, kotlinx.coroutines.sync.Mutex>()
    private suspend fun kept(kind: String, point: GeoPoint, load: suspend () -> Radar?): Radar? {
        // (Per place, to a tenth of a degree: the source chosen depends on it.)
        val key = kind + ":" + Math.round(point.latitude * 10) + ":" + Math.round(point.longitude * 10)
        val lock = synchronized(listLocks) { listLocks.getOrPut(key) { kotlinx.coroutines.sync.Mutex() } }
        return lock.withLock {
            val now = android.os.SystemClock.elapsedRealtime()
            synchronized(keptLists) { keptLists[key]?.takeIf { now - it.at < KEEP_MS } }?.let { return@withLock it.radar }
            load()?.also { r -> synchronized(keptLists) { keptLists[key] = Kept(now, r) } }
        }
    }
    private const val KEEP_MS = 4 * 60_000L

    /** Forgets the lists kept (the test hook's cold start). */
    fun clear() = synchronized(keptLists) { keptLists.clear() }

    private suspend fun cloudsTimed(point: GeoPoint): Radar? = withContext(Dispatchers.IO) {
        val now = Instant.now()
        // (Map round 17) Both satellites' lists asked for at once (each took 1-1.5 s, one after the other before).
        val iodc = if (MapTileLooks.iodcShare(point.longitude, point.latitude) >= 0.5f) async {
            runCatching { radar(IODC_CLOUDS, times(http(IODC_CLOUDS.capabilities), IODC_CLOUDS.layer), now) }
                .onFailure { Log.i(TAG, "clouds iodc: ${it.message}") }.getOrNull()
        } else null
        val world = runCatching { times(http(WORLD_CLOUDS.capabilities), WORLD_CLOUDS.layer) }
            .onFailure { Log.i(TAG, "clouds: ${it.message}") }.getOrDefault(emptyList())
        if (iodc != null) {
            val r = iodc.await()
            if (r != null) {
                val back = world.lastOrNull { !it.isAfter(now) }?.let { WORLD_CLOUDS.tiles(it, MapTileLooks.Look.CLOUDS_AROUND_IODC) }
                return@withContext Radar(r.frames, r.maxZoom, r.credit, r.tileSize, r.kind, r.scale, backdrop = back)
            }
        }
        radar(WORLD_CLOUDS, world, now)
    }

    /** (Map round 14) Whether a source of rain seen may be used at [point] (the map then waits for it before showing Now). */
    fun covers(point: GeoPoint): Boolean = sources.any { it.covers(point) }

    /** The rain map for [point], or null where no source may be used there (or none answers). */
    suspend fun load(@Suppress("UNUSED_PARAMETER") context: Context, point: GeoPoint): Radar? = com.noor.app.ui.weather.map.MapTrace.timed("list rain") {
        kept("rain", point) { loadTimed(point) }
    }

    private suspend fun loadTimed(point: GeoPoint): Radar? = withContext(Dispatchers.IO) {
        for (s in sources) if (s.covers(point)) {
            val r = runCatching { radar(s, times(http(s.capabilities), s.layer), Instant.now()) }
                .onFailure { Log.i(TAG, "${s.layer}: ${it.message}") }.getOrNull()
            if (r != null) return@withContext r
        }
        null
    }

    /** (Map round 15) The world forecast's rain drawn around [s]'s rain seen: outside its disc or its box. */
    internal fun outside(s: Wms): MapTileLooks.Look? = when (s.look) {
        MapTileLooks.Look.HSAF_RAIN -> MapTileLooks.Look.YR_RAIN_NOT_FES
        MapTileLooks.Look.HSAF_RAIN_IODC -> MapTileLooks.Look.YR_RAIN_NOT_IODC
        null -> if (s.west < -130) MapTileLooks.Look.YR_RAIN_NOT_CA else MapTileLooks.Look.YR_RAIN_NOT_US
        else -> null
    }

    /** The radar of [s] at [now]: its pictures of the last [Wms.window], at most [MAX_FRAMES], evenly thinned. */
    internal fun radar(s: Wms, all: List<Instant>, now: Instant): Radar? {
        val recent = all.filter { !it.isAfter(now) && !it.isBefore(now.minus(s.window)) }.sorted()
        if (recent.isEmpty()) return null
        val kept = if (recent.size <= MAX_FRAMES) recent
            else (0 until MAX_FRAMES).map { recent[(it * (recent.size - 1) / (MAX_FRAMES - 1f)).toInt()] }.distinct()
        return Radar(kept.map { Radar.Frame(it.epochSecond, s.tiles(it)) }, s.maxZoom, s.credit, tileSize = TILE, kind = s.kind, scale = s.scale, outside = outside(s))
    }

    /**
     * The times a WMS layer's capabilities give for [layer]: a list ("t1,t2,...") or a span ("start/end/PT5M"; only its
     * last day is taken). The layer's own entry is preferred; a capabilities document of one layer has its time anywhere.
     */
    internal fun times(xml: String, layer: String): List<Instant> {
        val bare = layer.substringAfter(':')
        val at = Regex("<Name>(?:[\\w-]+:)?${Regex.escape(bare)}</Name>").find(xml)?.range?.first ?: 0
        val dim = Regex("<Dimension[^>]*name=\"time\"[^>]*>([^<]+)</Dimension>").find(xml, at)
            ?: Regex("<Dimension[^>]*name=\"time\"[^>]*>([^<]+)</Dimension>").find(xml) ?: return emptyList()
        val text = dim.groupValues[1].trim()
        return text.split(',').flatMap { part ->
            val bits = part.trim().split('/')
            if (bits.size == 3) {
                val start = Instant.parse(bits[0]); val end = Instant.parse(bits[1]); val step = Duration.parse(bits[2])
                if (step.isZero || step.isNegative) emptyList()
                else generateSequence(end) { it.minus(step) }.takeWhile { !it.isBefore(start) && !it.isBefore(end.minus(Duration.ofDays(1))) }.toList()
            } else listOfNotNull(runCatching { Instant.parse(bits[0]) }.getOrNull())
        }.sorted()
    }

    private fun http(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 25_000
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
        }
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** The credit EUMETSAT's data policy asks for: "Contains modified EUMETSAT [data/product] [year]". */
    private val EUMETSAT get() = "Contains modified EUMETSAT H SAF data ${todayIn(java.time.ZoneId.systemDefault()).year}"
    private val EUMETSAT_DATA get() = "Contains modified EUMETSAT data ${todayIn(java.time.ZoneId.systemDefault()).year}"


    /** At most this many pictures in an animation (every source's tiles are fetched for each). */
    internal const val MAX_FRAMES = 13
}
