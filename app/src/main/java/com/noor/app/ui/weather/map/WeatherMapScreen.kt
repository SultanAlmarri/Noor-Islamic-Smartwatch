package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noor.app.R
import com.noor.app.ui.components.systemAllowsAmbientMotion
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.Radar
import com.noor.app.weather.RadarSources
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrids
import com.noor.app.weather.WorldTiles
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle as DayStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/** What the map shows of the screen: its edges (the map is never turned or tilted, so these are all it needs). */
internal data class View(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * (0.36; map round 15) The weather map, over the whole screen: the dark map with the chosen layer on it over the whole
 * world, the wind's moving streaks on the wind layer, the place of the prayer times; at the top close and the layers, one
 * touch each ([MapTopBar]); at the bottom back to the place and one card with the moment, the value at the place, play and
 * the time bar, the key and the credits ([MapBottomCard]). Which picture a moment shows, and when the moment changes, is
 * [MapTimeline]'s model.
 *
 * Where the weather comes from (map round 15, the owner, 11 December 2026: "It still doesn't load the whole world ... make
 * it run very fast and very smooth and load the entire world. Make the loading times better."):
 * - **Temperature, wind and rain**: the world forecast as map tiles ([WorldTiles], MET Norway): the whole world at every
 *   zoom, only what is on screen fetched, kept by the map; Open-Meteo is not asked for these at all.
 * - **Clouds, dust and air** (and the three above if the tiles cannot be had): Open-Meteo's grid of points, as before, but
 *   now always over a grid of the whole world ([WeatherGrid.Region.world], 10° apart, asked once and kept six hours), the
 *   view's finer grid laid over it close in. Before, a view of the whole world asked for a grid whose rows reached the
 *   poles, and its picture came out wholly clear ([MapLayer.colours]).
 * - **Rain and clouds seen** (radar, satellite), before Now, as before; around the rain seen, the world forecast's rain.
 * - The value at a touched place is read from a small grid around it, fetched when it is touched.
 */
@Composable
fun WeatherMapScreen(
    point: GeoPoint, zone: ZoneId, units: WxUnits, prayers: List<Pair<Prayer, Instant>>, own: com.noor.app.ui.weather.WeatherReading? = null, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val f = units.f
    val arabic = f.arabic
    val grids = remember { WeatherGrids.of(context) }
    val motion = systemAllowsAmbientMotion()

    var layer by rememberSaveable { mutableStateOf(cardLayer) }
    remember { MapTrace.open(layer) }
    // (Map round 17) Every list the map may need, asked for at once as it opens (most are on hand already: the weather
    // page asks as soon as it shows the map's card).
    remember { MapTileLooks.install(context); MapPrefetch.lists(context, point) }
    // ---- The grids of points: the world's, the view's own (finer), the place's, and around a touched place.
    var world by remember { mutableStateOf<WeatherGrid?>(null) }
    var fine by remember { mutableStateOf<WeatherGrid?>(null) }
    var home by remember { mutableStateOf<WeatherGrid?>(null) }
    var probe by remember { mutableStateOf<WeatherGrid?>(null) }
    var gridBusy by remember { mutableIntStateOf(0) }
    var gridFailure by remember { mutableStateOf<MapTileLooks.Failure?>(null) }
    var gridRetryAt by remember { mutableLongStateOf(0L) }
    var gridRetry by remember { mutableIntStateOf(0) }
    // (Map round 14) The moment chosen is a time (null: Now, [openedAt]).
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf(false) }
    // (Map round 17) While Play gathers its pictures: how many are in (0 to 1); null when it is not gathering.
    var buffering by remember { mutableStateOf<Float?>(null) }
    // (Map round 17) A finger on the time bar; and the moment as a position between steps while Play or the finger moves
    // it (read only by the map's cross-fade and the bar's drawing: no composition per frame).
    var scrubbing by remember { mutableStateOf(false) }
    // (Map round 14) The moment the map opened, or was looked at again ([rememberMapNow]): Now on the time bar.
    val openedAt = rememberMapNow(moving = playing || scrubbing)
    val pos = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val playLoop = remember { mutableStateOf(emptyList<Int>()) }
    val movingShown = remember { androidx.compose.animation.core.Animatable(0f) }
    // (Map round 14) The view, read in drawing only (a move of the map redraws the place's dot, not the whole screen).
    var view by remember { mutableStateOf<View?>(null) }
    var idleView by remember { mutableStateOf<View?>(null) }
    var moving by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var canvas by remember { mutableStateOf<MapCanvas?>(null) }
    var picked by remember { mutableStateOf<LatLng?>(null) }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    // What is drawn now and what is wanted (a picture's key): the map is loading while they differ.
    var drawnKey by remember { mutableStateOf<String?>(null) }
    // Whether the tiles were last looked at without a connection.
    val cutOff = remember { booleanArrayOf(false) }
    // The layer put on the map before its first tile came: still empty, also when the time bar was touched meanwhile.
    val emptyKey = remember { arrayOf<String?>(null) }
    val pictures = remember { PictureCache() }

    // ---- The world forecast's tiles, the three sets asked for at once.
    val online = rememberMapOnline(context)
    val lists = rememberWorldLists(online, openedAt)
    val worldSets = lists.sets; val worldFailure = lists.failure; val worldTried = lists.tried
    // (Only what the screen shows of the network: whether a service failed, and whether the pictures seen are on their
    // way. Not the whole count, which changes with every tile asked for and answered: collecting it recomposed the
    // whole screen twice per tile while the map was moved, the cause of the slower panning measured in round 15.)
    val netFailure by remember { MapTileLooks.net.map { it.failure }.distinctUntilChanged() }.collectAsState(MapTileLooks.net.value.failure)
    val seenBusy by remember { MapTileLooks.net.map { it.busy(MapTileLooks.Family.SEEN) }.distinctUntilChanged() }
        .collectAsState(MapTileLooks.net.value.busy(MapTileLooks.Family.SEEN))
    val set = layer.worldSet
    // (The service is beta: if its tiles are refused, these layers are drawn from Open-Meteo's grid instead.)
    var tilesBroken by remember { mutableStateOf(emptySet<WorldTiles.Set>()) }
    val frames = set?.takeIf { it !in tilesBroken }?.let { worldSets[it] }
    // (While the tiles' list is asked for, the first second or so, the layer waits for it rather than ask Open-Meteo.)
    val tilesFor = frames != null
    val usesGrid = !tilesFor && (set == null || worldTried)

    // ---- The pictures seen, as before (map round 14): asked for at most [SEEN_WAIT].
    val rainMaySee = remember(point) { RadarSources.covers(point) }
    val rainOutside = remember(point) { RadarSources.sources.firstOrNull { it.covers(point) }?.let { RadarSources.outside(it) } }
    var radar by remember { mutableStateOf<Radar?>(null) }
    var radarDone by remember { mutableStateOf(!rainMaySee) }
    LaunchedEffect(point) { if (rainMaySee) { radar = withTimeoutOrNull(SEEN_WAIT) { RadarSources.load(context, point) }; radarDone = true } }
    var clouds by remember { mutableStateOf<Radar?>(null) }
    var cloudsDone by remember { mutableStateOf(false) }
    // (Map round 17: asked for as the map opens, not when the clouds are chosen: their list took 2 s, after the touch.)
    LaunchedEffect(point) { clouds = withTimeoutOrNull(SEEN_WAIT) { RadarSources.clouds(point) }; cloudsDone = true }
    // (Night hunt, 25 December 2026) Now moved on (the map looked at again later): the pictures and the lists of tiles are
    // asked for again (each kept a while where it is still new). Pictures that cannot be had stay while they are recent.
    // (And the pictures once the connection is back, where the map was opened without one: as the lists, [rememberWorldLists].)
    val firstNow = remember { openedAt }
    var picturesAgain by remember { mutableIntStateOf(0) }
    AskAgainOnline(online, { clouds == null || (rainMaySee && radar == null) }) { picturesAgain++ }
    LaunchedEffect(openedAt, picturesAgain) {
        if (openedAt == firstNow && picturesAgain == 0) return@LaunchedEffect
        fun Radar.recent() = openedAt - (this.frames.lastOrNull()?.time ?: 0L) < SEEN_RECENT_S
        launch { if (rainMaySee) { radar = withTimeoutOrNull(SEEN_WAIT) { RadarSources.load(context, point) } ?: radar?.takeIf { it.recent() } } }
        launch { clouds = withTimeoutOrNull(SEEN_WAIT) { RadarSources.clouds(point) } ?: clouds?.takeIf { it.recent() } }
    }
    val seen = when (layer) { MapLayer.RAIN -> radar; MapLayer.CLOUDS -> clouds; else -> null }
    val seenPending = when (layer) { MapLayer.RAIN -> !radarDone; MapLayer.CLOUDS -> !cloudsDone; else -> false }

    // ---- The map view, tied to the screen's life.
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context, weatherMapOptions(context, point)).apply { onCreate(null) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart(); Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause(); Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    val density = LocalDensity.current
    val topInset = with(density) { WindowInsets.statusBars.getTop(this) }
    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isAttributionEnabled = false
            // (Map round 14) A finger that moves a little while it touches the map is a touch, not a drag.
            m.gesturesManager.moveGestureDetector.moveThreshold = android.view.ViewConfiguration.get(mapView.context).scaledTouchSlop.toFloat()
            fun readView() {
                val t = m.cameraPosition.target ?: return
                val d = mapView.resources.displayMetrics.density
                val wDp = mapView.width / d; val hDp = mapView.height / d
                if (wDp <= 0f || hDp <= 0f) return
                val worldDp = 512.0 * 2.0.pow(m.cameraPosition.zoom)
                val lonSpan = wDp / worldDp * 360.0
                val my = MapLayer.mercY(t.latitude); val dy = hDp / worldDp * 2 * PI
                view = View(MapLayer.latOfMercY(my - dy / 2), t.longitude - lonSpan / 2, MapLayer.latOfMercY(my + dy / 2), t.longitude + lonSpan / 2)
            }
            m.addOnCameraMoveStartedListener { moving = true }
            m.addOnCameraMoveListener { readView() }
            m.addOnCameraIdleListener { moving = false; readView(); idleView = view }
            m.addOnMapClickListener { ll -> picked = ll; true }
            mapView.addOnDidFinishRenderingFrameListener { fully, _, _ -> MapTrace.rendered(fully) }
            mapView.addOnTileActionListener { what, x, y, z, _, _, source ->
                if (what == org.maplibre.android.tile.TileOperation.EndParse && source.startsWith("wx-t-")) canvas?.tileIn(source, MapPrefetch.Tile(z, x, y))
                else if (what == org.maplibre.android.tile.TileOperation.EndParse && source == "omt") GroundMap.drawn(MapPrefetch.Tile(z, x, y))
            }
            GroundMap.begins()
            m.setStyle(Style.Builder().fromJson(MapStyle.json(arabic))) { s ->
                style = s; canvas = MapCanvas(s, motion); readView(); idleView = view
                MapTrace.note("style")
                keepPlaceClear(s, point, mapView.resources.displayMetrics.density)
            }
        }
    }

    // ---- The grids. (Each fetch counts in [gridBusy]: the map shows its loading while the layer waits for one.)
    suspend fun fetch(r: WeatherGrid.Region, air: Boolean): WeatherGrid? {
        gridBusy++
        try { return grids.get(r, air).also { gridFailure = if (it == null) grids.failure else null; gridRetryAt = grids.retryAtMs } } finally { gridBusy-- }
    }
    // (Map round 17) Open-Meteo asked the map to wait (too many asks): once it may, the grids are asked for again, the old
    // grid (or the "busy" note) shown meanwhile.
    LaunchedEffect(gridRetryAt) {
        val wait = gridRetryAt - System.currentTimeMillis()
        if (gridRetryAt == 0L || wait <= 0) return@LaunchedEffect
        delay(wait + 1_000)
        gridRetry++
    }
    // The world's: under every view, for the layers drawn from points (and the wind's streaks).
    // (Map round 17, Open-Meteo's free calls: an opening cost about 650 of its 5,000 an hour, shared with the app's own
    // forecast.) Only when a picture drawn from points is wanted: not at Now on a layer with pictures seen (the clouds',
    // the rain's), nor for the temperature drawn from tiles; and the air's values only for the dust and the air.
    val wantsWorldGrid = (usesGrid || layer == MapLayer.WIND) && (chosen != null || seen == null)
    var fineTried by remember { mutableStateOf(false) }
    // (The world's grid only where the view's own cannot serve: zoomed out, or the view's own not had. Asked for at
    // once, its 465 points took Open-Meteo's whole minute share, and the view's grid then waited up to a minute.)
    LaunchedEffect(wantsWorldGrid, idleView, fine, fineTried, gridRetry, layer.air) {
        if (!wantsWorldGrid) return@LaunchedEffect
        val v = idleView ?: return@LaunchedEffect
        val f = fine
        if (f != null && WeatherGrids.fresh(f) && f.serves(v.south, v.west, v.north, v.east, Double.MAX_VALUE)) return@LaunchedEffect
        if (!fineTried && WeatherGrid.Region.around(v.south, v.west, v.north, v.east, WeatherGrid.Region.VIEW_POINTS).step < WORLD_STEP) return@LaunchedEffect
        val w = world
        if (w != null && WeatherGrids.fresh(w) && (!layer.air || w.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        // (A view the view's own grid will serve once fetched, after a move: that first.)
        if (WeatherGrid.Region.around(v.south, v.west, v.north, v.east, WeatherGrid.Region.VIEW_POINTS).step < WORLD_STEP) delay(3_000)
        fetch(WeatherGrid.Region.world(), layer.air)?.let { world = it }
    }
    // The view's own, finer, once the map comes to rest closer in than the world's grid serves.
    LaunchedEffect(idleView, layer.air, wantsWorldGrid, gridRetry) {
        val v = idleView ?: return@LaunchedEffect
        if (!wantsWorldGrid) return@LaunchedEffect
        val r = WeatherGrid.Region.around(v.south, v.west, v.north, v.east, WeatherGrid.Region.VIEW_POINTS)
        if (r.step >= WORLD_STEP) { fineTried = true; return@LaunchedEffect }
        val g0 = fine
        if (g0 != null && WeatherGrids.fresh(g0) && g0.serves(v.south, v.west, v.north, v.east, r.step * SERVE_COARSER) && (!layer.air || g0.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        delay(MOVE_SETTLE_MS)
        fetch(r, layer.air)?.let { fine = it }
        fineTried = true
    }
    // (The home's grid: for the card's reading at an hour of the forecast, so asked for only once one is chosen.)
    LaunchedEffect(point, layer.air, chosen != null) {
        if (chosen == null) return@LaunchedEffect
        val h = home
        if (h != null && (!layer.air || h.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        val r = WeatherGrid.Region.around(point.latitude - HOME_REACH, point.longitude - HOME_REACH, point.latitude + HOME_REACH, point.longitude + HOME_REACH)
        grids.get(r, layer.air)?.let { home = it }
    }
    // Around a touched place: its reading at the grid's finest.
    LaunchedEffect(picked, layer.air) {
        val pk = picked ?: return@LaunchedEffect
        val near = listOfNotNull(probe, fine).firstOrNull { it.step <= 0.25 && it.serves(pk.latitude - 0.05, pk.longitude - 0.05, pk.latitude + 0.05, pk.longitude + 0.05, 0.25) && (!layer.air || it.has(WeatherGrid.Field.DUST)) }
        if (near != null) return@LaunchedEffect
        val r = WeatherGrid.Region.around(pk.latitude - HOME_REACH, pk.longitude - HOME_REACH, pk.latitude + HOME_REACH, pk.longitude + HOME_REACH)
        grids.get(r, layer.air)?.let { probe = it }
    }

    // ---- The time bar (MapTimeline): the pictures seen, Now, the forecast's hours.
    val anyGrid = fine ?: world ?: home
    // (The grid's rain ends an hour sooner than its hours: the last one's is not known.)
    val forecastEnd = anyGrid?.time?.lastOrNull()?.let { if (layer == MapLayer.RAIN) it - 3600 else it } ?: frames?.times?.last() ?: (openedAt / 3600 * 3600 + (WeatherGrids.HOURS - 1) * 3600L)
    val timeline = remember(seen, forecastEnd, openedAt) { MapTimeline(seen?.frames?.map { it.time }.orEmpty(), openedAt, forecastEnd) }
    val index = timeline.indexOf(chosen)
    val step = timeline.steps[index]
    val waitingAtNow = seenPending && index == timeline.nowIndex
    val forecastTime = if (!step.seen && !waitingAtNow) step.time else null
    val seenFrame = if (step.seen && seen != null) seen.frames.indexOfFirst { it.time == step.time } else -1

    // ---- What is wanted on the map now: tiles of the world forecast, or pictures of the grids (world, view).
    val tileLook: MapTileLooks.Look? = when {
        frames == null -> null
        forecastTime != null -> set!!.look
        layer == MapLayer.RAIN -> rainOutside   // the moments seen (and Now while they come): the forecast around them
        else -> null
    }
    val tileTime = forecastTime ?: if (tileLook != null) step.time else null
    val tileIdx = if (tileLook != null && tileTime != null) frames!!.nearest(tileTime) else -1
    val tileKey = if (tileIdx >= 0) "wx-t-${tileLook!!.code}-${frames!!.times[tileIdx]}" else null
    val worldGrid = world?.takeIf { usesGrid && (!layer.air || it.has(WeatherGrid.Field.DUST)) }
    val fineGrid = fine?.takeIf { g -> usesGrid && (!layer.air || g.has(WeatherGrid.Field.DUST)) && idleView?.let { v -> g.serves(v.south, v.west, v.north, v.east, Double.MAX_VALUE) } != false }
    val gridTime = if (usesGrid) forecastTime else null
    val shift = idleView?.let { (it.west + it.east) / 2 } ?: point.longitude
    val wantedKey = when {
        tileKey != null -> tileKey
        gridTime != null && (worldGrid != null || fineGrid != null) -> "g-${layer.name}-$gridTime-${System.identityHashCode(worldGrid)}-${System.identityHashCode(fineGrid)}"
        else -> null
    }

    // (Map round 17) Play's pictures cross-fade, and a finger on the bar moves the moment between steps: the map is then
    // drawn by [present] every frame, and the effects below, which show one step's picture, wait until it rests.
    val inMotion = scrubbing || (playing && buffering == null)
    if (!inMotion) androidx.compose.runtime.SideEffect { pos.floatValue = index.toFloat() }
    LaunchedEffect(inMotion) {
        if (inMotion) movingShown.animateTo(1f, androidx.compose.animation.core.tween(160))
        else { delay(450); movingShown.animateTo(0f, androidx.compose.animation.core.tween(380)) }
    }
    // The tiles of a step's picture over the view, at the map's zoom (to fetch them ahead: MapPrefetch).
    fun viewNow() = idleView ?: view
    fun zoomNow() = map?.cameraPosition?.zoom ?: START_ZOOM
    // (15 December 2026) The picture's tiles and its backdrop's together, the zoom out first (as MapLibre asks), to the
    // depth MapLibre is allowed for them ([MapPrefetch.SEEN_PARENTS]).
    fun seenUrls(r: Radar, k: Int, ring: Int = 0): List<String> = viewNow()?.let { v ->
        val own = MapPrefetch.cover(v, zoomNow(), r.tileSize, r.maxZoom, ring, MapPrefetch.SEEN_PARENTS).map { it.z to MapPrefetch.url(r.frames[k].tiles, it) }
        val back = r.backdrop?.let { b -> MapPrefetch.cover(v, zoomNow(), r.tileSize, RadarSources.WORLD_CLOUDS.maxZoom, ring, MapPrefetch.SEEN_PARENTS).map { it.z to MapPrefetch.url(b, it) } }.orEmpty()
        (own + back).sortedBy { it.first }.map { it.second } }.orEmpty()
    fun tileUrls(f: WorldTiles.Frames, look: MapTileLooks.Look, n: Int): List<String> = viewNow()?.let { v ->
        MapPrefetch.urls(listOf(f.url(n, look)), v, zoomNow(), 256, f.maxZoom) }.orEmpty()
    // Which pictures' tiles are on the phone for this view (then a step to them is at once).
    val warmed = remember { HashSet<String>() }
    val warming = remember { HashSet<String>() }
    LaunchedEffect(idleView) { warmed.clear() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun warm(id: String, urls: List<String>) {
        if (id in warmed || id in warming || urls.isEmpty()) return
        warming += id
        scope.launch { MapPrefetch.warm(urls); warming -= id; warmed += id }
    }
    // (Map round 17) The rain's and the clouds' pictures at Now, over the view, fetched onto the phone as the map opens:
    // the layers most often chosen next, their full picture then at once (before: 2-12 s on the touch, waiting on the
    // satellite's and the radar's servers). Only the tiles the view would show and a ring of one round them at the map's
    // zoom (the edge tiles MapLibre asks for besides: each cost 1-3 s when left), once an opening; only after the first
    // picture is on the map and its tiles are in, so that nothing the map is drawing waits for them.
    var openWarmed by remember { mutableStateOf(false) }
    LaunchedEffect(radar, clouds, drawnKey != null) {
        if (drawnKey == null || openWarmed || (radar == null && clouds == null)) return@LaunchedEffect
        withTimeoutOrNull(OPEN_WARM_WAIT_MS) { MapTileLooks.net.first { n -> n.pending.values.all { it == 0 } } }
        delay(200)
        for ((r, prefix) in listOf(clouds to CLOUDS_SEEN, radar to RAIN_SEEN)) {
            r ?: continue
            val k = r.frames.indexOfLast { it.time <= openedAt }.takeIf { it >= 0 } ?: r.frames.lastIndex
            if (k >= 0) warm("$prefix-l$k", seenUrls(r, k, ring = 1))
        }
        if (radar != null && clouds != null) openWarmed = true
    }

    // Tiles: loaded unseen, then cross-faded in over what is shown.
    // (Night hunt, 25 December 2026: and again when the connection goes or comes. A map left empty without one loads anew.)
    LaunchedEffect(canvas, tileKey, inMotion, online) {
        val c = canvas ?: return@LaunchedEffect
        val key = tileKey
        // (None wanted: what is shown stays until another picture takes its place, or the next effect takes it away.)
        if (key == null || inMotion) return@LaunchedEffect
        val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.get()
        val back = online && cutOff[0]; cutOff[0] = !online
        if (back) MapTileLooks.backOnline()
        c.ensureTiles(key, frames!!.url(tileIdx, tileLook!!), frames.maxZoom)
        if (!c.showing(key) || emptyKey[0] == key) {
            if (back && emptyKey[0] == key) {
                drawnKey = null
                if (key !in c.loaded.value) c.again(key, frames.url(tileIdx, tileLook), frames.maxZoom)
            }
            // (Map round 17) Its tiles: from the phone at once if they were fetched ahead; else as they come, for at most
            // [TILE_WAIT_MS], then shown as they are, the rest coming in place (before: up to 8 s, all or nothing).
            withTimeoutOrNull(150) { MapTileLooks.net.first { it.busy(tileLook.family) } }
            withTimeoutOrNull(TILE_WAIT_MS) { MapTileLooks.net.first { !it.busy(tileLook.family) } }
            if (tileLook.family in MapTileLooks.net.value.refused) { set?.let { tilesBroken = tilesBroken + it }; return@LaunchedEffect }
            // (Night hunt, 25 December 2026) Not one tile yet: the last layer's picture goes, and the map goes on loading, or
            // says why not, until one comes. After this second and a half it called an empty layer the forecast.
            c.showTiles(key, WORLD_OPACITY)
            c.picture(MapCanvas.WORLD, null, null, 0f); c.picture(MapCanvas.FINE, null, null, 0f)
            emptyKey[0] = key
            val held = c.loaded.map { key in it }
            MapTileLooks.asked(tileLook.family, had, lost, held, online)
            MapTileLooks.firstTile(tileLook.family, had, lost, online = online, held = held) {
                // (Only on the screen, and not while the phone is offline: MapLibre then waits for the connection itself.)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && org.maplibre.android.net.ConnectivityReceiver.instance(context.applicationContext).isConnected) {
                    c.again(key, frames.url(tileIdx, tileLook), frames.maxZoom); c.showTiles(key, WORLD_OPACITY)
                }
            }
            if (online) emptyKey[0] = null
            if (tileLook.family in MapTileLooks.net.value.refused) { set?.let { tilesBroken = tilesBroken + it }; return@LaunchedEffect }
        }
        c.showTiles(key, WORLD_OPACITY)
        c.picture(MapCanvas.WORLD, null, null, 0f); c.picture(MapCanvas.FINE, null, null, 0f)
        drawnKey = key
        MapTrace.shown("tiles $key")
        warmed += key
        // (The hours either side, and Play's next, fetched ahead: a step along the bar shows them at once.)
        if (forecastTime != null) for (j in listOf(index + 1, index - 1, index + playEvery(layer))) {
            if (j !in timeline.steps.indices || timeline.steps[j].seen) continue
            val n = frames.nearest(timeline.steps[j].time)
            warm("wx-t-${tileLook.code}-${frames.times[n]}", tileUrls(frames, tileLook, n))
        }
        delay(MapCanvas.FADE_MS + 80)
        c.dropFaded(setOf(key))
    }
    // Pictures of the grids: painted off the main thread, cross-faded in.
    LaunchedEffect(canvas, layer, gridTime, worldGrid, fineGrid, shift, inMotion) {
        val c = canvas ?: return@LaunchedEffect
        val t = gridTime ?: return@LaunchedEffect
        if (inMotion || (worldGrid == null && fineGrid == null)) return@LaunchedEffect
        val wb = worldGrid?.let { pictures.get(it, layer, t) }
        val fb = fineGrid?.let { pictures.get(it, layer, t) }
        c.showTiles(null, 0f)
        c.picture(MapCanvas.WORLD, wb?.bitmap, wb?.quad(shift), GRID_OPACITY)
        c.picture(MapCanvas.FINE, fb?.bitmap, fb?.quad(shift), GRID_OPACITY)
        drawnKey = wantedKey
        MapTrace.shown("grid $wantedKey")
        delay(MapCanvas.FADE_MS + 80); c.dropFaded(emptySet())
    }
    // Nothing of the forecast wanted at this moment (a picture seen alone, or none to be had): what is shown fades out, once
    // the pictures seen are in; while a layer's weather is still on its way, the last picture stays.
    LaunchedEffect(canvas, wantedKey, waitingAtNow, step.seen, gridBusy > 0, worldTried, inMotion) {
        val c = canvas ?: return@LaunchedEffect
        if (wantedKey != null || waitingAtNow || inMotion) return@LaunchedEffect
        if (step.seen) { delay(150); withTimeoutOrNull(4_000) { MapTileLooks.net.first { !it.busy(MapTileLooks.Family.SEEN) } } }
        else if (gridBusy > 0 || (set != null && !worldTried)) return@LaunchedEffect
        c.showTiles(null, 0f)
        c.picture(MapCanvas.WORLD, null, null, 0f); c.picture(MapCanvas.FINE, null, null, 0f)
        drawnKey = null
        delay(MapCanvas.FADE_MS + 80); c.dropFaded(emptySet())
    }

    // ---- The pictures seen: every frame a layer of its own, rain's and clouds' apart, added once (off). The frame shown is
    // on; its neighbours are fetched ahead onto the phone, not drawn (map round 17: before, two more frames were drawn
    // unseen and took the satellite's slow answers from the frame shown).
    LaunchedEffect(style, radar) { style?.let { s -> addSeen(s, radar, RAIN_SEEN); canvas?.forget(RAIN_SEEN); warmed.removeAll { id -> id.startsWith(RAIN_SEEN) } } }
    LaunchedEffect(style, clouds) { style?.let { s -> addSeen(s, clouds, CLOUDS_SEEN); canvas?.forget(CLOUDS_SEEN); warmed.removeAll { id -> id.startsWith(CLOUDS_SEEN) } } }
    // (Another layer's pictures seen stay until the new layer's picture is in: then they fade.)
    val revealed = wantedKey == null || drawnKey == wantedKey
    LaunchedEffect(canvas, radar, clouds, layer, seenFrame, revealed, inMotion) {
        val c = canvas ?: return@LaunchedEffect
        if (inMotion) return@LaunchedEffect
        for ((r, prefix, on) in listOf(Triple(radar, RAIN_SEEN, layer == MapLayer.RAIN), Triple(clouds, CLOUDS_SEEN, layer == MapLayer.CLOUDS))) {
            r ?: continue
            if (!on && !revealed) continue
            for (i in r.frames.indices) c.fade("$prefix-l$i", if (on && i == seenFrame) SEEN_OPACITY else 0f)
            c.fade("$prefix-lb", if (on && seenFrame >= 0) SEEN_OPACITY else 0f)
            if (on && seenFrame >= 0) MapTrace.shown("seen $prefix $seenFrame")
            if (on && seenFrame >= 0) for (d in listOf(-1, 1, -2, 2)) {
                val k = seenFrame + d
                if (k in r.frames.indices) warm("$prefix-l$k", seenUrls(r, k))
            }
        }
    }

    // ---- (Map round 17) The map while the moment moves: the pictures either side of it, cross-faded ([Crossfade]).
    /** A step's picture: a layer (a picture seen, or an hour of the world forecast's tiles), or an hour of the grids. */
    class Pic(val id: String?, val gridTime: Long?, val ensure: (MapCanvas) -> Unit = {}, val urls: () -> List<String> = { emptyList() })
    fun picOf(i: Int): Pic? {
        val st = timeline.steps[i]
        val r = seen
        if (st.seen) {
            if (r == null) return null
            val k = r.frames.indexOfFirst { it.time == st.time }.takeIf { it >= 0 } ?: return null
            val prefix = if (layer == MapLayer.CLOUDS) CLOUDS_SEEN else RAIN_SEEN
            return Pic("$prefix-l$k", null, urls = { seenUrls(r, k) })
        }
        val f = frames
        if (f != null && set != null) {
            val n = f.nearest(st.time)
            val id = "wx-t-${set.look.code}-${f.times[n]}"
            return Pic(id, null, ensure = { c -> c.ensureTiles(id, f.url(n, set.look), f.maxZoom) }, urls = { tileUrls(f, set.look, n) })
        }
        return if (usesGrid) Pic(null, st.time) else null
    }
    fun ready(c: MapCanvas, p: Pic): Boolean {
        val id = p.id ?: return false
        if (id !in warmed) { warm(id, p.urls()); return false }
        return c.onFor(id) >= READY_MS
    }
    val playHolder = remember { arrayOfNulls<Between>(1) }
    fun present(c: MapCanvas, bt: Between, window: List<Int>) {
        val pa = picOf(bt.a) ?: return
        val pb = if (bt.b != bt.a) picOf(bt.b) else null
        val seenPrefix = if (layer == MapLayer.CLOUDS) CLOUDS_SEEN else RAIN_SEEN
        val seenDeck = seen?.frames?.indices?.map { k -> "$seenPrefix-l$k" }.orEmpty()
        // (Between two pictures seen, the forecast's tiles round them, if any, stay as they are; else every layer is
        // the deck's: the moment may cross Now.)
        val bothSeen = timeline.steps[bt.a].seen && timeline.steps[bt.b].seen
        val deck = if (bothSeen) seenDeck else seenDeck + c.tileIds()
        fun gridPic(g: WeatherGrid?, t: Long?) = if (g == null || t == null) null
            else pictures.peek(g, layer, t) ?: null.also { scope.launch { pictures.get(g, layer, t) } }
        fun showGrids(ta: Long, tb: Long?, s: Float): Boolean {
            val wa = gridPic(worldGrid, ta); val fa = gridPic(fineGrid, ta)
            if (wa == null && fa == null) return false
            val wb = gridPic(worldGrid, tb); val fb = gridPic(fineGrid, tb)
            val sh = if (tb != null && (wb != null || fb != null)) s else 0f
            c.blendPictures(MapCanvas.WORLD, wa?.let { it.bitmap to it.quad(shift) }, wb?.let { it.bitmap to it.quad(shift) }, sh, GRID_OPACITY)
            c.blendPictures(MapCanvas.FINE, fa?.let { it.bitmap to it.quad(shift) }, fb?.let { it.bitmap to it.quad(shift) }, sh, GRID_OPACITY)
            return true
        }
        // The grids' pictures (painted, cross-faded); the layers off.
        if (pa.gridTime != null && (pb == null || pb.gridTime != null)) {
            if (showGrids(pa.gridTime, pb?.gridTime, bt.s)) c.blend(deck, null, null, 0f, 0f)
            return
        }
        // Across Now from a picture seen to the grids' forecast, or back: the nearer alone.
        if (pa.gridTime != null || pb?.gridTime != null) {
            val near = if (bt.s < 0.5f) pa else pb!!
            if (near.gridTime != null) { if (showGrids(near.gridTime, null, 0f)) c.blend(deck, null, null, 0f, 0f); return }
            if (near.id != null && ready(c, near)) {
                c.blend(deck, near.id, null, 0f, SEEN_OPACITY)
                c.picture(MapCanvas.WORLD, null, null, 0f, 0L); c.picture(MapCanvas.FINE, null, null, 0f, 0L)
            }
            return
        }
        // Layers: the window's are on (loading unseen), so that the next is drawn before it is needed.
        val keep = window.mapNotNull { j -> picOf(j)?.takeIf { it.id != null }?.also { it.ensure(c) }?.id }.toSet()
        pa.ensure(c); pb?.ensure(c)
        val aOk = ready(c, pa); val bOk = pb?.id != null && ready(c, pb)
        val (x, y, s) = when {
            aOk && bOk -> Triple(pa.id, pb!!.id, bt.s)
            aOk -> Triple(pa.id, null, 0f)
            bOk && bt.s >= 0.5f -> Triple(pb!!.id, null, 0f)
            else -> return   // (neither in yet: the picture shown stays)
        }
        val seenNow = timeline.steps[if (bt.s < 0.5f) bt.a else bt.b].seen
        c.blend(deck, x, y, s, if (seenNow) SEEN_OPACITY else WORLD_OPACITY, keep + setOfNotNull(pa.id, pb?.id))
        if (seenNow) c.fade("$seenPrefix-lb", SEEN_OPACITY, 0L) else c.fade("$seenPrefix-lb", 0f, 0L)
        if (!bothSeen) { c.picture(MapCanvas.WORLD, null, null, 0f, 0L); c.picture(MapCanvas.FINE, null, null, 0f, 0L) }
    }
    LaunchedEffect(inMotion, canvas, layer, timeline, seen, frames, worldGrid, fineGrid, shift) {
        val c = canvas ?: return@LaunchedEffect
        if (!inMotion) return@LaunchedEffect
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            val bt = (if (playing) playHolder[0] else null) ?: timeline.between(pos.floatValue)
            // (The next pictures loading unseen: Play's next two; either side of the finger's.)
            val w = if (playing) playLoop.value.let { l -> val k = l.indexOf(bt.a); if (k < 0) emptyList() else listOf(l[(k + 2) % l.size], l[(k + 1) % l.size]) }
                else listOf(bt.a - 1, bt.b + 1).filter { it in timeline.steps.indices }
            present(c, bt, w)
        }
    }

    // ---- Play (map round 17): every picture of the loop gathered onto the phone first (a ring fills round the button),
    // then a steady clock moves the moment through them, resting on each and gliding into the next ([PlayClock]), round
    // and round, with a longer rest at the end. The part the moment is in: the pictures seen, or the forecast's hours
    // ([MapTimeline.loop]: an hour apart for rain, three for the rest).
    LaunchedEffect(playing, timeline, layer, seen, frames, worldGrid, fineGrid) {
        if (!playing) { buffering = null; playHolder[0] = null; return@LaunchedEffect }
        val start = timeline.indexOf(chosen)
        val loop = timeline.loop(start, playEvery(layer))
        if (loop.size < 2) { playing = false; return@LaunchedEffect }
        playLoop.value = loop
        buffering = 0f
        val pics = loop.mapNotNull { picOf(it) }
        val total = pics.size.coerceAtLeast(1)
        var done = 0
        kotlinx.coroutines.coroutineScope {
            pics.forEach { p ->
                launch {
                    if (p.gridTime != null) {
                        worldGrid?.let { pictures.get(it, layer, p.gridTime) }; fineGrid?.let { pictures.get(it, layer, p.gridTime) }
                    } else if (p.id != null) { MapPrefetch.warm(p.urls()); warmed += p.id }
                    done++; buffering = done.toFloat() / total
                }
            }
        }
        val clock = PlayClock(if (timeline.steps[start].seen) SEEN_STEP_MS else FORECAST_STEP_MS)
        val k0 = loop.indexOfFirst { it >= start }.let { if (it < 0) 0 else it }
        playHolder[0] = Between(loop[k0], loop[k0], 0f)
        buffering = null
        var t0 = -1L
        var near = -1
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val ms = now / 1_000_000
                if (t0 < 0) t0 = ms - clock.startOf(k0)
                val (k, sh) = clock.at(ms - t0, loop.size)
                val a = loop[k]; val b = loop[(k + 1) % loop.size]
                playHolder[0] = Between(a, b, sh)
                // (Round the loop, from its last picture to its first, the thumb goes back at once; the map cross-fades.)
                pos.floatValue = if (b > a) a + sh * (b - a) else if (sh < 0.5f) a.toFloat() else b.toFloat()
                // (The moment named on the card: the step nearest the thumb, as its label says.)
                val n = timeline.between(pos.floatValue).nearest
                if (n != near) { near = n; chosen = if (n == timeline.nowIndex) null else timeline.steps[n].time }
            }
        }
    }

    // ---- What the map says over itself.
    // (Night hunt, 25 December 2026) Without a connection MapLibre asks for nothing, so nothing fails: the wind and the rain
    // were an empty dark map called "Now, forecast". Its own word on the connection is asked instead.
    AskAgainOnline(online, { gridFailure == MapTileLooks.Failure.OFFLINE }) { gridRetry++ }
    // (Night hunt, 25 December 2026) The layer is on the map, but nothing of it where one looks.
    val bare by remember(canvas, tileKey, idleView) {
        val c = canvas; val v = idleView
        if (c == null || tileKey == null || v == null) kotlinx.coroutines.flow.flowOf(null) else MapTileLooks.bare(c.loaded, tileKey, tileLook!!.family, v).distinctUntilChanged()
    }.collectAsState(null)
    // (26 December 2026) And parts of it: the loading line went with the first tile, over a map half empty still.
    val parts by remember(canvas, tileKey, idleView) {
        val c = canvas; val v = idleView
        if (c == null || tileKey == null || v == null || !tileLook!!.world) kotlinx.coroutines.flow.flowOf(false) else MapTileLooks.partsMissing(c.loaded, tileKey, tileLook.family, v).distinctUntilChanged()
    }.collectAsState(false)
    val tilesFailed = set != null && worldTried && frames == null
    val failure = when {
        !online -> MapTileLooks.Failure.OFFLINE
        tilesFor && netFailure != null && drawnKey != wantedKey -> netFailure
        bare == MapStatus.OFFLINE -> MapTileLooks.Failure.OFFLINE
        bare == MapStatus.BUSY -> MapTileLooks.Failure.REFUSED
        tilesFailed && usesGrid && world == null && fine == null -> gridFailure ?: worldFailure
        usesGrid && world == null && fine == null && gridBusy == 0 && gridFailure != null -> gridFailure
        else -> null
    }
    // (Map round 17: not while the moment moves, Play's or a finger's: the map then shows what it has, and Play's own
    // gathering is on its button.)
    val loadingNow = failure == null && !inMotion && (waitingAtNow || (wantedKey != null && drawnKey != wantedKey) || bare == MapStatus.LOADING || parts || (step.seen && seenBusy) ||
        (usesGrid && gridTime != null && worldGrid == null && fineGrid == null) || (set != null && !worldTried && frames == null))
    val loadingShown = steadyLoading(loadingNow)
    val status = when (failure) {
        MapTileLooks.Failure.OFFLINE -> MapStatus.OFFLINE
        MapTileLooks.Failure.REFUSED -> MapStatus.BUSY
        null -> if (loadingShown) MapStatus.LOADING else null
    }
    // (26 December 2026) The weather is there and the map under it is not ([GroundMap]).
    val groundMissing by remember(idleView) { idleView?.let { GroundMap.bare(it) } ?: kotlinx.coroutines.flow.flowOf(false) }.collectAsState(false)
    var groundSaid by remember { mutableStateOf(false) }
    LaunchedEffect(groundMissing) { if (groundMissing) delay(GroundMap.SAID_AFTER_MS); groundSaid = groundMissing }

    // (Debug and bench builds only, for the device tests: the camera and the layer set from the command line, since adb
    // cannot pinch. `am broadcast -a com.noor.smartwatch.debug.MAP --ef zoom 0.6 --ef lat 20 --ef lon 30 --es layer TEMP`.)
    if (com.noor.app.BuildConfig.TEST_ROUTES) DisposableEffect(map) {
        val m = map ?: return@DisposableEffect onDispose { }
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                val t = m.cameraPosition.target
                val z = i.getFloatExtra("zoom", m.cameraPosition.zoom.toFloat()).toDouble()
                val lat = i.getFloatExtra("lat", (t?.latitude ?: point.latitude).toFloat()).toDouble()
                val lon = i.getFloatExtra("lon", (t?.longitude ?: point.longitude).toFloat()).toDouble()
                m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), z))
                i.getStringExtra("layer")?.let { n -> MapLayer.entries.firstOrNull { it.name == n }?.let { l -> playing = false; if ((chosen ?: 0L) <= openedAt) chosen = null; if (l != layer) MapTrace.pick(l); layer = l } }
                // (Map round 17, measuring a cold start: every cache of the map's emptied; the app is then stopped by adb.)
                if (i.hasExtra("clearcache")) {
                    org.maplibre.android.offline.OfflineManager.getInstance(context).clearAmbientCache(object : org.maplibre.android.offline.OfflineManager.FileSourceCallback {
                        override fun onSuccess() { MapTrace.note("cleared ambient cache") }
                        override fun onError(message: String) { MapTrace.note("ambient cache: $message") }
                    })
                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                        grids.clear(); TileStore.clear(); com.noor.app.weather.WorldTiles.clear(); RadarSources.clear(); MapTrace.note("cleared grids, tiles, lists")
                    }
                }
                if (i.hasExtra("hours")) chosen = openedAt / 3600 * 3600 + i.getIntExtra("hours", 0) * 3600L
                // (Map round 16, measuring: the map's layers listed, or those whose names start so turned off.)
                style?.let { st ->
                    if (i.hasExtra("dump")) android.util.Log.i("NoorMap", "layers: " + st.layers.joinToString { l ->
                        l.id + "=" + l.visibility.value + ((l as? org.maplibre.android.style.layers.RasterLayer)?.rasterOpacity?.let { o -> "@" + o.toString().substringAfter("value=").take(40) } ?: "") })
                    i.getStringExtra("hide")?.let { pre -> st.layers.filter { it.id.startsWith(pre) }.forEach { it.setProperties(org.maplibre.android.style.layers.PropertyFactory.visibility("none")) } }
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(context, r, android.content.IntentFilter("com.noor.smartwatch.debug.MAP"), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(r) } }
    }

    Box(Modifier.fillMaxSize().background(Color(MAP_GROUND)).onSizeChanged { screen = it }) {
        AndroidView({ mapView }, Modifier.fillMaxSize())

        // ---- The wind's streaks (the wind layer, forecast steps), the place of the prayer times, the place touched.
        val streakGrid = fine?.takeIf { g -> idleView?.let { v -> g.serves(v.south, v.west, v.north, v.east, Double.MAX_VALUE) } == true } ?: world
        WindStreaks(streakGrid, { view }, streakGrid?.hourIndex(forecastTime ?: openedAt) ?: 0f,
            layer == MapLayer.WIND && forecastTime != null && !moving && motion, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val v = view ?: return@Canvas
            screenOf(v, size.width, size.height, point.latitude, point.longitude)?.let { p ->
                drawCircle(Color(0x553D9BE0), 18.dp.toPx(), p)
                drawCircle(Color.White, 7.dp.toPx(), p)
                drawCircle(Color(0xFF2F7BEA), 5.dp.toPx(), p)
            }
            picked?.let { pk -> screenOf(v, size.width, size.height, pk.latitude, pk.longitude) }?.let { p ->
                drawCircle(Color(0x66000000), 7.dp.toPx(), p)
                drawCircle(Color.White, 6.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            }
        }

        // ---- (Map round 17) Nothing of the loading over the map (it is on the layer's pill): only a still capsule under
        // the layers when the weather cannot come.
        MapLoading(if (failure == null && groundSaid) MapStatus.GROUND else status, motion, topPad = with(density) { (topInset).toDp() } + TOP_GAP + PICKER_H + 12.dp)

        // ---- A touch's reading, over the place touched: the forecast at the moment shown (on a picture seen, at Now).
        val pk = picked
        val rg = pk?.let { p -> listOfNotNull(probe, fine, world, home).firstOrNull { g -> !g.sample(WeatherGrid.Field.TEMP, p.latitude, p.longitude, 0f).isNaN() } }
        if (pk != null && rg != null) {
            val t = forecastTime ?: openedAt
            val caption = stringResource(R.string.wx_map_forecast_for, if (forecastTime == null || index == timeline.nowIndex) stringResource(R.string.wx_now) else dayHour(t, zone, units))
            MapReadout(rg, pk.latitude, pk.longitude, rg.hourIndex(t), caption, units, onHide = { picked = null },
                Modifier.offset {
                    val v = view ?: return@offset IntOffset(-10_000, 0)
                    val p = screenOf(v, screen.width.toFloat(), screen.height.toFloat(), pk.latitude, pk.longitude) ?: return@offset IntOffset(-10_000, 0)
                    readoutOffset(p.x, p.y, screen.width.toFloat(), 220.dp.toPx(), 150.dp.toPx(), topInset + 124.dp.toPx())
                })
        }

        // ---- The controls come in with a gentle spring: the layers from above, the card from below.
        val shown = remember { MutableTransitionState(!motion) }.apply { targetState = true }
        AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 300f)) { -it }) {
            MapTopBar(layer, loading = status == MapStatus.LOADING, motion = motion, onClose = onClose, onPick = { l ->
                if (l != layer) {
                    MapTrace.pick(l)
                    playing = false
                    // (Another layer keeps a forecast hour; a moment in the past becomes Now: MapTimeline.)
                    if ((chosen ?: 0L) <= openedAt) chosen = null
                    layer = l
                }
            })
        }

        // ---- The card: the moment, what the picture is, the value at the place, play and the time bar, the key, credits.
        val seenWord = seen?.let { stringResource(if (it.kind == Radar.Kind.SATELLITE) R.string.wx_map_satellite else R.string.wx_map_radar) }
        val seenLabel = stringResource(if (layer == MapLayer.CLOUDS) R.string.wx_map_clouds_seen
            else if (seen?.kind == Radar.Kind.SATELLITE) R.string.wx_map_sat_seen else R.string.wx_map_radar_seen)
        val elsewhere = if (layer == MapLayer.RAIN && tileKey != null) " · " + stringResource(R.string.wx_map_forecast_elsewhere) else ""
        val forecastLabel = stringResource(when (layer) { MapLayer.RAIN -> R.string.wx_map_rain_forecast; MapLayer.CLOUDS -> R.string.wx_map_clouds_forecast; else -> R.string.wx_map_forecast })
        val atNow = index == timeline.nowIndex
        val near = if (atNow) null else prayers.filter { abs(it.second.epochSecond - step.time) <= 25 * 60 }.minByOrNull { abs(it.second.epochSecond - step.time) }
        val title = when {
            atNow -> stringResource(R.string.wx_now)
            step.seen -> units.time(Instant.ofEpochSecond(step.time), zone)
            else -> dayHour(step.time, zone, units)
        }
        val subtitle = when {
            near != null -> f.prayerNameShort(near.first, near.second.atZone(zone).toLocalDate()) + " · " + units.time(near.second, zone)
            step.seen && atNow -> seenLabel + " · " + units.time(Instant.ofEpochSecond(step.time), zone) + elsewhere
            step.seen -> seenLabel + elsewhere
            else -> forecastLabel
        }
        val value = if (forecastTime == null) null else valueAtHome(layer, own, home?.takeIf { !layer.air || it.has(WeatherGrid.Field.DUST) } ?: anyGrid, point, forecastTime)?.let { formatValue(layer, it, units) }
        MapSpoken(mapView, layer, title, f.listComma)
        val moment = MapMoment(title, subtitle, near != null, value, if (step.seen) seenWord else null)
        val dayMarks = remember(timeline, zone, f.locale) {
            val start = timeline.steps.first().time; val end = timeline.steps.last().time
            (0..3).mapNotNull { d ->
                val mid = Instant.ofEpochSecond(start).atZone(zone).toLocalDate().plusDays(d.toLong()).atStartOfDay(zone).toEpochSecond()
                if (mid <= start || mid >= end) null else mid to Instant.ofEpochSecond(mid).atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, f.locale)
            }
        }
        val nowWord = stringResource(R.string.wx_now)
        val labelOf: (Int) -> String = { i ->
            val st = timeline.steps[i]
            when {
                i == timeline.nowIndex -> nowWord
                st.seen -> units.time(Instant.ofEpochSecond(st.time), zone)
                else -> dayHour(st.time, zone, units)
            }
        }
        val credits = (if (tilesFor) stringResource(R.string.wx_map_world_credit) + " " else "") + stringResource(R.string.wx_map_source) +
            (seen?.let { " " + stringResource(if (layer == MapLayer.CLOUDS) R.string.wx_map_clouds_by else R.string.wx_map_radar_by, it.credit) } ?: "") +
            " " + stringResource(R.string.wx_map_base_credit)
        AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 260f)) { it / 2 }) {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Spacer(Modifier.weight(1f))
                    HereButton({ map?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(point.latitude, point.longitude)), 600) })
                }
                MapBottomCard(moment, timeline, index, playing, seenWord, dayMarks,
                    legend = { if (layer == MapLayer.RAIN && seen != null && step.seen && seen.scale == null) RadarLegend(seen, units) else Legend(layer, units) },
                    credits = credits,
                    onPlay = { playing = !playing },
                    onNow = { playing = false; chosen = null },
                    onPick = { i -> playing = false; chosen = if (i == timeline.nowIndex) null else timeline.steps[i].time },
                    buffering = buffering,
                    position = { pos.floatValue }, moving = { movingShown.value }, labelOf = labelOf,
                    onScrub = { p -> if (p != null) { playing = false; scrubbing = true; pos.floatValue = p } else scrubbing = false })
            }
        }
    }
}

/**
 * (Night hunt, 25 December 2026) The map as TalkBack reads it: "Weather map, Temperature, Now", in the app's language. MapLibre
 * gives its [view] an English sentence of its own.
 */
@Composable
internal fun MapSpoken(view: android.view.View, layer: MapLayer, time: String, comma: String) {
    val said = listOf(stringResource(R.string.wx_map_title), stringResource(layer.label), time).joinToString(comma)
    androidx.compose.runtime.SideEffect { if (view.contentDescription?.toString() != said) view.contentDescription = said }
}

/**
 * (Map round 15: the city's name lay under the place's dot.) An unseen square over the place, placed among the map's
 * names: MapLibre places the topmost layer's symbols first, so a name that would touch the dot gives way to it.
 */
private fun keepPlaceClear(s: Style, point: GeoPoint, density: Float) {
    val px = (PLACE_CLEAR_DP * density).toInt().coerceAtLeast(1)
    s.addImage(PLACE_ID, Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888))
    s.addSource(org.maplibre.android.style.sources.GeoJsonSource(PLACE_ID,
        org.maplibre.geojson.Point.fromLngLat(point.longitude, point.latitude)))
    s.addLayer(org.maplibre.android.style.layers.SymbolLayer(PLACE_ID, PLACE_ID).withProperties(
        PropertyFactory.iconImage(PLACE_ID), PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(false)))
}
private const val PLACE_ID = "wx-place-clear"
/** The square kept clear of names over the place's dot (its halo is 36 dp across). */
private const val PLACE_CLEAR_DP = 40f

/** The world forecast's set a layer is drawn from, if any. */
internal val MapLayer.worldSet: WorldTiles.Set? get() = when (this) {
    MapLayer.TEMP -> WorldTiles.Set.TEMP; MapLayer.WIND -> WorldTiles.Set.WIND; MapLayer.RAIN -> WorldTiles.Set.RAIN; else -> null
}

/** Adds a source's pictures seen to the map, every frame unseen ([addSeen]'s caller shows them). */
private fun addSeen(s: Style, r: Radar?, prefix: String) {
    s.layers.filter { it.id.startsWith(prefix) }.forEach { s.removeLayer(it) }
    s.sources.filter { it.id.startsWith(prefix) }.forEach { s.removeSource(it) }
    if (r == null) return
    fun add(id: String, tiles: String, maxZoom: Float) {
        s.addSource(RasterSource("$prefix-s$id", TileSet("2.2.0", tiles).apply { this.maxZoom = maxZoom; attribution = r.credit }, r.tileSize)
            .apply { prefetchZoomDelta = MapPrefetch.SEEN_PARENTS })
        // (Off until shown or loading unseen: a layer on, even at no opacity, has its tiles loaded as the map moves.)
        s.addLayerBelow(RasterLayer("$prefix-l$id", "$prefix-s$id").withProperties(PropertyFactory.rasterOpacity(0f), PropertyFactory.visibility("none"),
            PropertyFactory.rasterFadeDuration(0f), PropertyFactory.rasterResampling("linear")).apply { rasterOpacityTransition = TransitionOptions(0, 0) }, MapStyle.BELOW)
    }
    r.backdrop?.let { add("b", it, RadarSources.WORLD_CLOUDS.maxZoom) }
    r.frames.forEachIndexed { i, fr -> add("$i", fr.tiles, r.maxZoom) }
}

/** A day's short name and the hour, for a forecast step. */
private fun dayHour(t: Long, zone: ZoneId, units: WxUnits): String =
    Instant.ofEpochSecond(t).atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, units.f.locale) + " " + units.time(Instant.ofEpochSecond(t / 900 * 900), zone)

/** A grid's picture and where it lies (a whole-world grid's picture is widened round the Earth: [WeatherGrid.widened]). */
internal class GridPicture(val bitmap: Bitmap, val grid: WeatherGrid) {
    /** Its corners, moved by whole turns of the Earth to lie nearest [centerLon]. */
    fun quad(centerLon: Double): LatLngQuad {
        val s = grid.lonShiftFor(centerLon)
        val w = grid.west + s; val e = grid.east + s; val n = MapLayer.northOf(grid); val so = MapLayer.southOf(grid)
        return LatLngQuad(LatLng(n, w), LatLng(n, e), LatLng(so, e), LatLng(so, w))
    }
}

/**
 * (Map round 14) The pictures of the grids painted lately (off the main thread), so that Play, a step back and a layer
 * shown again show them at once.
 */
private class PictureCache {
    private val kept = object : LinkedHashMap<String, GridPicture>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GridPicture>?) = size > KEPT_PICTURES
    }
    private fun key(g: WeatherGrid, l: MapLayer, t: Long) = "${System.identityHashCode(g)}:${l.name}:$t"

    /**
     * (Map round 17) Pictures being painted: a second ask for one waits for it rather than paint it again. Painted apart
     * from whoever asked (a review, 15 December 2026): before, the first asker's cancelling (the map's effect started
     * again as a second grid came in) cancelled the painting, and the effect started again, waiting on it, was cancelled
     * with it: no picture was shown until something else changed.
     */
    private val painting = HashMap<String, kotlinx.coroutines.Deferred<GridPicture>>()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    suspend fun get(g: WeatherGrid, l: MapLayer, t: Long): GridPicture {
        val k = key(g, l, t)
        val d = synchronized(kept) {
            kept[k]?.let { return it }
            painting.getOrPut(k) {
                scope.async { try { paint(g, l, t, k) } finally { synchronized(kept) { painting.remove(k) } } }
            }
        }
        return d.await()
    }

    private suspend fun paint(g: WeatherGrid, l: MapLayer, t: Long, k: String): GridPicture {
        val p = withContext(Dispatchers.Default) {
            val t0 = android.os.SystemClock.elapsedRealtime()
            // (The world's grid is painted widened by 150° each side, wider than its own turn of the Earth: a view
            // across ±180°, or the whole world on a phone, is covered whichever way it is moved.)
            val wide = if (g.wholeWorld) g.widened(WORLD_WIDEN) else g
            GridPicture(MapLayer.paint(wide, l, wide.hourIndex(t), if (g.wholeWorld) 900 else if (l == MapLayer.CLOUDS) 960 else 640), wide).also {
                android.util.Log.i("NoorMap", "painted ${l.name} ${it.bitmap.width}x${it.bitmap.height} in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            }
        }
        synchronized(kept) { kept[k] = p }
        return p
    }

    fun has(g: WeatherGrid, l: MapLayer, t: Long) = synchronized(kept) { kept.containsKey(key(g, l, t)) }

    /** The picture if it is painted already (for Play's cross-fade, every frame: never waits). */
    fun peek(g: WeatherGrid, l: MapLayer, t: Long): GridPicture? = synchronized(kept) { kept[key(g, l, t)] }

    companion object {
        /** (Map round 17: 10 before.) Play's 16 pictures of the world's grid and of the view's, and a few more. */
        const val KEPT_PICTURES = 36
    }
}

/**
 * (Map round 13) The grid whose picture is laid on the map: the view's own ([grid]), or, where that covers only part of
 * [view] (south, west, north, east) and the widest on hand ([wide]) covers it all, that one, until the view's own is
 * fetched; [air]: the layer needs the air's fields.
 */
internal fun shownGrid(grid: WeatherGrid?, wide: WeatherGrid?, view: DoubleArray?, air: Boolean): WeatherGrid? {
    val g = grid ?: return null
    if (view == null || wide == null || wide === g || (air && !wide.has(WeatherGrid.Field.DUST))) return g
    val (s, w, n, e) = view.toList()
    return if (!g.serves(s, w, n, e, Double.MAX_VALUE) && wide.serves(s, w, n, e, Double.MAX_VALUE)) wide else g
}

/** The map's zoom when it opens: the place's region (a little of the world around it). */
private const val START_ZOOM = 4.4
/** (Map round 13) A grid up to this much coarser than a view would be fetched at still serves it (a little zoom asks nothing). */
private const val SERVE_COARSER = 1.6
/** The world grid's spacing: a view whose own would be this coarse is served by the world's. */
private const val WORLD_STEP = 12.0
/** How far (degrees) a whole-world grid's picture is widened each side ([WeatherGrid.widened]). */
private const val WORLD_WIDEN = 150.0
/** How long the map must rest before the view's own grid is asked for. */
private const val MOVE_SETTLE_MS = 450L
/** How far about the place (degrees) its own fine points reach: some 50 points, 0.1° apart. */
private const val HOME_REACH = 0.25
/** (Map round 17) How long the rain's and clouds' pictures at Now wait at open for the first picture's tiles to be in. */
private const val OPEN_WARM_WAIT_MS = 3_000L
private const val RAIN_SEEN = "wx-rain"
private const val CLOUDS_SEEN = "wx-cloud"
private const val WORLD_OPACITY = 0.9f
private const val GRID_OPACITY = 0.9f
private const val SEEN_OPACITY = 0.85f
/** (Map round 14) How long the map waits for the pictures seen before the layer is the forecast's alone. */
private const val SEEN_WAIT = 8_000L
/**
 * (Map round 17) Play's steady pace: a picture seen every 650 ms (they are 10-15 minutes apart), an hour of the forecast
 * every 750 ms (one to three hours apart); each rests, then glides into the next ([PlayClock]).
 */
private const val SEEN_STEP_MS = 650L
private const val FORECAST_STEP_MS = 750L
/**
 * (Map round 17) A step's tiles are waited for at most this long, then shown as they are, the rest coming in place
 * (round 15 waited up to 8 s for all of them). Tiles fetched ahead are on the phone and come at once.
 */
private const val TILE_WAIT_MS = 1_500L

/** Whether the phone has a connection, as MapLibre knows it (it holds every request while there is none). */
@Composable
internal fun rememberMapOnline(context: android.content.Context): Boolean {
    val receiver = remember { org.maplibre.android.net.ConnectivityReceiver.instance(context.applicationContext) }
    var online by remember { mutableStateOf(receiver.isConnected) }
    DisposableEffect(receiver) {
        val l = org.maplibre.android.net.ConnectivityListener { online = it }
        receiver.addListener(l); online = receiver.isConnected
        onDispose { receiver.removeListener(l) }
    }
    return online
}

/** The world forecast's lists of hours: those that came, why the last that did not failed, and whether all three were tried. */
internal class WorldLists {
    val sets = mutableStateMapOf<WorldTiles.Set, WorldTiles.Frames>()
    var failure by mutableStateOf<MapTileLooks.Failure?>(null)
    var tried by mutableStateOf(false)
}

/**
 * The three lists, asked for at once as the map opens, again when now has moved on ([openedAt]), and (night hunt, 25 December 2026) once
 * the connection is back where one is lacking: the map opened in airplane mode with none kept never asked again, and the
 * temperature, the wind and the rain stayed on Open-Meteo's coarse grid, or "busy" where that was used up.
 */
@Composable
internal fun rememberWorldLists(online: Boolean, openedAt: Long, load: suspend (WorldTiles.Set) -> WorldTiles.Result = { WorldTiles.load(it) }): WorldLists {
    val lists = remember { WorldLists().apply { WorldTiles.Set.entries.forEach { s -> WorldTiles.peek(s)?.let { sets[s] = it } } } }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(openedAt, again) {
        val jobs = WorldTiles.Set.entries.map { s -> launch { load(s).let { r -> r.frames?.let { lists.sets[s] = it }; if (r.failure != null) lists.failure = r.failure } } }
        jobs.forEach { it.join() }; lists.tried = true
    }
    AskAgainOnline(online, { WorldTiles.Set.entries.any { it !in lists.sets } }) { again++ }
    return lists
}

/**
 * (Night hunt, 25 December 2026) What could not be had without a connection ([lacking]) is asked for [again] once it is back: a
 * second after, and once more if the names or the way out were not there yet. Only the tiles came by themselves; the dust,
 * the air and the clouds went on saying "No connection" until the map was moved.
 */
@Composable
internal fun AskAgainOnline(online: Boolean, lacking: () -> Boolean, again: () -> Unit) {
    LaunchedEffect(online) {
        if (online) for (wait in longArrayOf(1_000L, 15_000L)) { delay(wait); if (!lacking()) break; again() }
    }
}
/** The ground of the map's own style (its layer "bg"), under everything. */
internal const val MAP_GROUND = 0xFF141E30.toInt()
/**
 * The map's settings. (26 December 2026) In its ground's colour from the first frame: MapLibre covers the view with a colour of its own until the
 * style is there, a pale cream, a bright flash for up to three seconds on a map that is dark by day and by night.
 */
internal fun weatherMapOptions(context: android.content.Context, point: GeoPoint): MapLibreMapOptions =
    MapLibreMapOptions.createFromAttributes(context).textureMode(true).foregroundLoadColor(MAP_GROUND)
        .camera(CameraPosition.Builder().target(LatLng(point.latitude, point.longitude)).zoom(START_ZOOM).build())
        .minZoomPreference(0.0).maxZoomPreference(10.5)
        .rotateGesturesEnabled(false).tiltGesturesEnabled(false).compassEnabled(false).logoEnabled(false)
/** How old the last picture seen may be to stay when newer ones cannot be had, in seconds. */
private const val SEEN_RECENT_S = 3600L
/** (Map round 17) While the moment moves, a picture is cross-faded in once its layer has been loading this long unseen. */
private const val READY_MS = 120L

/** A place's point on the screen, for a view [v] drawn over [w]×[h] (Mercator, north up); null off the screen. */
private fun screenOf(v: View, w: Float, h: Float, lat: Double, lon0: Double): Offset? {
    val lon = lon0 + Math.round(((v.west + v.east) / 2 - lon0) / 360.0) * 360.0
    val x = ((lon - v.west) / (v.east - v.west) * w).toFloat()
    val yN = MapLayer.mercY(v.north); val yS = MapLayer.mercY(v.south)
    val y = ((yN - MapLayer.mercY(lat)) / (yN - yS) * h).toFloat()
    return if (x < -40 || y < -40 || x > w + 40 || y > h + 40) null else Offset(x, y)
}

/**
 * The wind, moving: short streaks carried by the grid's wind at the moment shown, each living a few seconds and fading
 * along its tail (Windy's and earth.nullschool's way of showing it). Hidden while the map moves. (Map round 15: fewer
 * streaks, drawn with plain ends, and the wind under each read from a small table of the screen made once per view and
 * hour, not from the grid's curves for every streak in every frame: the emulator drew some 5 frames a second before.)
 */
@Composable
private fun WindStreaks(g: WeatherGrid?, view: () -> View?, hour: Float, on: Boolean, modifier: Modifier) {
    if (!on || g == null) return
    val density = LocalDensity.current.density
    val state = remember { StreakState() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(g) { state.reset() }
    LaunchedEffect(Unit) { while (true) withFrameNanos { frame++ } }
    val paint = remember { Paint().apply { color = android.graphics.Color.WHITE; strokeWidth = 1.5f * density; isAntiAlias = true; strokeCap = Paint.Cap.BUTT } }
    Canvas(modifier) {
        frame
        val v = view() ?: return@Canvas
        state.step(g, v, hour, size.width, size.height, 0.032f * density)
        state.draw(drawContext.canvas.nativeCanvas, paint)
    }
}

private class StreakState {
    private val T = 7
    private var n = 0
    private var xs = FloatArray(0); private var ys = FloatArray(0)
    private var age = IntArray(0); private var life = IntArray(0)
    private var head = 0
    private var w = 0f; private var h = 0f
    private val rnd = java.util.Random(7)
    private var lines = FloatArray(0)
    private var lastView: View? = null
    private var lastHour = Float.NaN
    private var lastGrid: WeatherGrid? = null
    // The wind across the screen, every [CELL] pixels (east and north parts, km/h); NaN where there is none.
    private var cu = FloatArray(0); private var cv = FloatArray(0); private var cw = 0; private var ch = 0

    fun reset() { n = 0 }

    private fun spawn(i: Int) {
        val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
        for (k in 0 until T) { xs[i * T + k] = x; ys[i * T + k] = y }
        age[i] = 0; life[i] = 50 + rnd.nextInt(110)
    }

    private fun table(g: WeatherGrid, v: View, hour: Float) {
        cw = (w / CELL).toInt() + 2; ch = (h / CELL).toInt() + 2
        cu = FloatArray(cw * ch); cv = FloatArray(cw * ch)
        val yN = MapLayer.mercY(v.north); val yS = MapLayer.mercY(v.south)
        for (j in 0 until ch) {
            val lat = MapLayer.latOfMercY(yN - (yN - yS) * (j * CELL) / h)
            for (i in 0 until cw) {
                val lon = v.west + (v.east - v.west) * (i * CELL) / w
                cu[j * cw + i] = g.sample(WeatherGrid.Field.WIND_U, lat, lon, hour); cv[j * cw + i] = g.sample(WeatherGrid.Field.WIND_V, lat, lon, hour)
            }
        }
    }

    fun step(g: WeatherGrid, v: View, hour: Float, width: Float, height: Float, k: Float) {
        if (v != lastView || width != w || height != h) { lastView = v; n = 0 }
        if (n == 0) {
            w = width; h = height
            n = (w * h / (1080f * 2000f) * 1100f).toInt().coerceIn(300, 1300)
            xs = FloatArray(n * T); ys = FloatArray(n * T); age = IntArray(n); life = IntArray(n); lines = FloatArray(n * 4)
            for (i in 0 until n) { spawn(i); age[i] = rnd.nextInt(life[i]) }
            table(g, v, hour); lastHour = hour; lastGrid = g
        } else if (hour != lastHour || g !== lastGrid) { table(g, v, hour); lastHour = hour; lastGrid = g }
        val prev = head; head = (head + 1) % T
        for (i in 0 until n) {
            val x = xs[i * T + prev]; val y = ys[i * T + prev]
            val fx = x / CELL; val fy = y / CELL
            val i0 = fx.toInt().coerceIn(0, cw - 2); val j0 = fy.toInt().coerceIn(0, ch - 2)
            val ax = (fx - i0).coerceIn(0f, 1f); val ay = (fy - j0).coerceIn(0f, 1f)
            val p = j0 * cw + i0
            val u = (cu[p] * (1 - ax) + cu[p + 1] * ax) * (1 - ay) + (cu[p + cw] * (1 - ax) + cu[p + cw + 1] * ax) * ay
            val vv = (cv[p] * (1 - ax) + cv[p + 1] * ax) * (1 - ay) + (cv[p + cw] * (1 - ax) + cv[p + cw + 1] * ax) * ay
            age[i]++
            if (u.isNaN() || vv.isNaN() || age[i] > life[i]) { spawn(i); continue }
            val nx = x + u * k; val ny = y - vv * k
            if (nx < 0 || ny < 0 || nx > w || ny > h) { spawn(i); continue }
            xs[i * T + head] = nx; ys[i * T + head] = ny
        }
    }

    fun draw(c: android.graphics.Canvas, paint: Paint) {
        // (Newest segment brightest; each older one fainter; a streak's first and last frames fade in and out.)
        for (s in 0 until T - 1) {
            val a = (head - s + T) % T; val b = (head - s - 1 + T) % T
            var m = 0
            for (i in 0 until n) {
                if (age[i] < s + 1) continue
                lines[m++] = xs[i * T + a]; lines[m++] = ys[i * T + a]; lines[m++] = xs[i * T + b]; lines[m++] = ys[i * T + b]
            }
            paint.alpha = (215 * (1f - s / (T - 1f))).toInt()
            if (m > 0) c.drawLines(lines, 0, m, paint)
        }
    }

    companion object { const val CELL = 24f }
}
