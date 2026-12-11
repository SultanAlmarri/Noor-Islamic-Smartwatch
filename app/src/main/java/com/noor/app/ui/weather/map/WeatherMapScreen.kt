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
    point: GeoPoint, zone: ZoneId, units: WxUnits, prayers: List<Pair<Prayer, Instant>>, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val f = units.f
    val arabic = f.arabic
    val grids = remember { WeatherGrids.of(context) }
    val motion = systemAllowsAmbientMotion()

    var layer by rememberSaveable { mutableStateOf(cardLayer) }
    remember { MapTrace.open(layer) }
    // ---- The grids of points: the world's, the view's own (finer), the place's, and around a touched place.
    var world by remember { mutableStateOf<WeatherGrid?>(null) }
    var fine by remember { mutableStateOf<WeatherGrid?>(null) }
    var home by remember { mutableStateOf<WeatherGrid?>(null) }
    var probe by remember { mutableStateOf<WeatherGrid?>(null) }
    var gridBusy by remember { mutableIntStateOf(0) }
    var gridFailure by remember { mutableStateOf<MapTileLooks.Failure?>(null) }
    // (Map round 14) The moment the map opened: Now on the time bar. The moment chosen is a time (null: Now).
    val openedAt = rememberSaveable { Instant.now().epochSecond }
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf(false) }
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
    val pictures = remember { PictureCache() }

    // ---- The world forecast's tiles, the three sets asked for at once.
    val worldSets = remember { mutableStateMapOf<WorldTiles.Set, WorldTiles.Frames>() }
    var worldFailure by remember { mutableStateOf<MapTileLooks.Failure?>(null) }
    var worldTried by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val jobs = WorldTiles.Set.entries.map { s -> launch { WorldTiles.load(s).let { r -> r.frames?.let { worldSets[s] = it }; if (r.failure != null) worldFailure = r.failure } } }
        jobs.forEach { it.join() }; worldTried = true
    }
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
    LaunchedEffect(point, layer == MapLayer.CLOUDS) {
        if (layer == MapLayer.CLOUDS && !cloudsDone) { clouds = withTimeoutOrNull(SEEN_WAIT) { RadarSources.clouds(point) }; cloudsDone = true }
    }
    val seen = when (layer) { MapLayer.RAIN -> radar; MapLayer.CLOUDS -> clouds; else -> null }
    val seenPending = when (layer) { MapLayer.RAIN -> !radarDone; MapLayer.CLOUDS -> !cloudsDone; else -> false }

    // ---- The map view, tied to the screen's life.
    val mapView = remember {
        MapLibre.getInstance(context)
        MapTileLooks.install()
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)
            .camera(CameraPosition.Builder().target(LatLng(point.latitude, point.longitude)).zoom(START_ZOOM).build())
            .minZoomPreference(0.0).maxZoomPreference(10.5)
            .rotateGesturesEnabled(false).tiltGesturesEnabled(false).compassEnabled(false).logoEnabled(false))
            .apply { onCreate(null) }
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
        try { return grids.get(r, air).also { gridFailure = if (it == null) grids.failure else null } } finally { gridBusy-- }
    }
    // The world's: under every view, for the layers drawn from points (and the wind's streaks).
    val wantsWorldGrid = usesGrid || layer == MapLayer.WIND
    LaunchedEffect(wantsWorldGrid, layer.air) {
        if (!wantsWorldGrid) return@LaunchedEffect
        val w = world
        if (w != null && (!layer.air || w.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        // (With the air's fields always: the world's grid is asked for once, and then every layer drawn from points is
        // at hand at once. Asked for twice, the second would wait for the next minute's share of calls.)
        fetch(WeatherGrid.Region.world(), true)?.let { world = it }
    }
    // The view's own, finer, once the map comes to rest closer in than the world's grid serves.
    LaunchedEffect(idleView, layer.air, wantsWorldGrid) {
        val v = idleView ?: return@LaunchedEffect
        if (!wantsWorldGrid) return@LaunchedEffect
        val r = WeatherGrid.Region.around(v.south, v.west, v.north, v.east)
        if (r.step >= WORLD_STEP) return@LaunchedEffect
        val g0 = fine
        if (g0 != null && g0.serves(v.south, v.west, v.north, v.east, r.step * SERVE_COARSER) && (!layer.air || g0.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        delay(MOVE_SETTLE_MS)
        fetch(r, layer.air)?.let { fine = it }
    }
    LaunchedEffect(point, layer.air) {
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
    val forecastEnd = anyGrid?.time?.lastOrNull() ?: frames?.times?.last() ?: (openedAt / 3600 * 3600 + (WeatherGrids.HOURS - 1) * 3600L)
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

    // Tiles: loaded unseen, then cross-faded in over what is shown.
    LaunchedEffect(canvas, tileKey) {
        val c = canvas ?: return@LaunchedEffect
        val key = tileKey
        // (None wanted: what is shown stays until another picture takes its place, or the next effect takes it away.)
        if (key == null) return@LaunchedEffect
        // (A finger running along the bar: the hours it only passes over are not asked for.)
        if (!playing && !c.showing(key)) delay(PASSING_MS)
        c.ensureTiles(key, frames!!.url(tileIdx, tileLook!!), frames.maxZoom)
        if (!c.showing(key)) {
            delay(120)
            withTimeoutOrNull(if (playing) 2_500 else 8_000) { MapTileLooks.net.first { !it.busy(tileLook.family) } }
            delay(60)
            if (tileLook.family in MapTileLooks.net.value.refused) { set?.let { tilesBroken = tilesBroken + it }; return@LaunchedEffect }
        }
        // (Play: the next hour is loaded while this one is shown.)
        val next = if (playing && forecastTime != null) frames.nearest(timeline.steps[timeline.next(index)].time).takeIf { it != tileIdx } else null
        val keep = next?.let { n -> setOf("wx-t-${tileLook.code}-${frames.times[n]}").also { c.ensureTiles(it.first(), frames.url(n, tileLook), frames.maxZoom) } }.orEmpty()
        c.showTiles(key, WORLD_OPACITY, keep)
        c.picture(MapCanvas.WORLD, null, null, 0f); c.picture(MapCanvas.FINE, null, null, 0f)
        drawnKey = key
        MapTrace.shown("tiles $key")
        delay(MapCanvas.FADE_MS + 80)
        c.dropFaded(keep + key)
    }
    // Pictures of the grids: painted off the main thread, cross-faded in.
    LaunchedEffect(canvas, layer, gridTime, worldGrid, fineGrid, shift) {
        val c = canvas ?: return@LaunchedEffect
        val t = gridTime ?: return@LaunchedEffect
        if (worldGrid == null && fineGrid == null) return@LaunchedEffect
        if (!playing && listOfNotNull(worldGrid, fineGrid).any { !pictures.has(it, layer, t) }) delay(PASSING_MS)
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
    LaunchedEffect(canvas, wantedKey, waitingAtNow, step.seen, gridBusy > 0, worldTried) {
        val c = canvas ?: return@LaunchedEffect
        if (wantedKey != null || waitingAtNow) return@LaunchedEffect
        if (step.seen) { delay(150); withTimeoutOrNull(4_000) { MapTileLooks.net.first { !it.busy(MapTileLooks.Family.SEEN) } } }
        else if (gridBusy > 0 || (set != null && !worldTried)) return@LaunchedEffect
        c.showTiles(null, 0f)
        c.picture(MapCanvas.WORLD, null, null, 0f); c.picture(MapCanvas.FINE, null, null, 0f)
        drawnKey = null
        delay(MapCanvas.FADE_MS + 80); c.dropFaded(emptySet())
    }

    // ---- The pictures seen: every frame a layer of its own, rain's and clouds' apart, added once; the frame shown and the
    // next two load (the rest wait at none, so that the base map's tiles are not kept waiting: map round 15).
    LaunchedEffect(style, radar) { style?.let { s -> radar?.let { addSeen(s, it, RAIN_SEEN) } } }
    LaunchedEffect(style, clouds) { style?.let { s -> clouds?.let { addSeen(s, it, CLOUDS_SEEN) } } }
    // (Another layer's pictures seen stay until the new layer's picture is in: then they fade.)
    val revealed = wantedKey == null || drawnKey == wantedKey
    LaunchedEffect(canvas, radar, clouds, layer, seenFrame, playing, revealed) {
        val c = canvas ?: return@LaunchedEffect
        for ((r, prefix, on) in listOf(Triple(radar, RAIN_SEEN, layer == MapLayer.RAIN), Triple(clouds, CLOUDS_SEEN, layer == MapLayer.CLOUDS))) {
            r ?: continue
            if (!on && !revealed) continue
            for (i in r.frames.indices) {
                val o = when {
                    !on -> 0f
                    i == seenFrame -> SEEN_OPACITY
                    seenFrame >= 0 && (i - seenFrame + r.frames.size) % r.frames.size in 1..2 -> MapCanvas.PRELOAD
                    seenFrame < 0 && i >= r.frames.size - 2 -> MapCanvas.PRELOAD
                    else -> 0f
                }
                // (Play steps through the frames at once; a change of layer fades.)
                c.fade("$prefix-l$i", o, if (playing && on) 0L else MapCanvas.FADE_MS)
            }
            c.fade("$prefix-lb", if (on && seenFrame >= 0) SEEN_OPACITY else if (on) MapCanvas.PRELOAD else 0f)
            if (on && seenFrame >= 0) MapTrace.shown("seen $prefix $seenFrame")
        }
    }

    // ---- Play: the part the moment is in, round and round (MapTimeline.next); each forecast hour waits for its picture.
    LaunchedEffect(playing, timeline, layer) {
        if (!playing) return@LaunchedEffect
        while (true) {
            val i = timeline.indexOf(chosen)
            val st = timeline.steps[i]
            val nx = timeline.steps[timeline.next(i)]
            if (!nx.seen) listOfNotNull(worldGrid, fineGrid).forEach { g -> launch { pictures.get(g, layer, nx.time) } }
            delay(if (st.seen) SEEN_STEP_MS else FORECAST_STEP_MS)
            if (!st.seen) withTimeoutOrNull(2_000) { snapshotFlow { drawnKey == wantedKey }.first { it } }
            chosen = nx.time
        }
    }

    // ---- What the map says over itself.
    val tilesFailed = set != null && worldTried && frames == null
    val failure = when {
        tilesFor && netFailure != null && drawnKey != wantedKey -> netFailure
        tilesFailed && usesGrid && world == null && fine == null -> gridFailure ?: worldFailure
        usesGrid && world == null && fine == null && gridBusy == 0 && gridFailure != null -> gridFailure
        else -> null
    }
    val loadingNow = failure == null && (waitingAtNow || (wantedKey != null && drawnKey != wantedKey) || (step.seen && seenBusy) ||
        (usesGrid && gridTime != null && worldGrid == null && fineGrid == null) || (set != null && !worldTried && frames == null))
    // (Not for the first quarter of a second: stepping through hours already loaded does not flicker.)
    var loadingShown by remember { mutableStateOf(false) }
    LaunchedEffect(loadingNow) { if (loadingNow) { delay(LOADING_SHOWN_MS); loadingShown = true } else loadingShown = false }
    val status = when (failure) {
        MapTileLooks.Failure.OFFLINE -> MapStatus.OFFLINE
        MapTileLooks.Failure.REFUSED -> MapStatus.BUSY
        null -> if (loadingShown) MapStatus.LOADING else null
    }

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
                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { grids.clear(); MapTrace.note("cleared grids") }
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

    Box(Modifier.fillMaxSize().background(Color(0xFF141E30)).onSizeChanged { screen = it }) {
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

        // ---- The loading: a soft sweep of light over the map, and a capsule under the layers.
        MapLoading(status, motion, topPad = with(density) { (topInset).toDp() } + TOP_GAP + PICKER_H + 12.dp)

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
        val value = if (forecastTime == null) null else (home?.takeIf { !layer.air || it.has(WeatherGrid.Field.DUST) } ?: anyGrid)?.let { hg ->
            formatValue(layer, layer.value(hg, point.latitude, point.longitude, hg.hourIndex(forecastTime)), units)
        }
        val moment = MapMoment(title, subtitle, near != null, value, if (step.seen) seenWord else null)
        val dayMarks = remember(timeline, zone, f.locale) {
            val start = timeline.steps.first().time; val end = timeline.steps.last().time
            (0..3).mapNotNull { d ->
                val mid = Instant.ofEpochSecond(start).atZone(zone).toLocalDate().plusDays(d.toLong()).atStartOfDay(zone).toEpochSecond()
                if (mid <= start || mid >= end) null else mid to Instant.ofEpochSecond(mid).atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, f.locale)
            }
        }
        val prayerTimes = remember(prayers) { prayers.filter { it.first.isPrayer }.map { it.second.epochSecond } }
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
                MapBottomCard(moment, timeline, index, playing, seenWord, prayerTimes, dayMarks,
                    legend = { if (layer == MapLayer.RAIN && seen != null && step.seen && seen.scale == null) RadarLegend(seen, units) else Legend(layer, units) },
                    credits = credits,
                    onPlay = { playing = !playing },
                    onNow = { playing = false; chosen = null },
                    onPick = { i -> playing = false; chosen = if (i == timeline.nowIndex) null else timeline.steps[i].time })
            }
        }
    }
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
private fun addSeen(s: Style, r: Radar, prefix: String) {
    s.layers.filter { it.id.startsWith(prefix) }.forEach { s.removeLayer(it) }
    s.sources.filter { it.id.startsWith(prefix) }.forEach { s.removeSource(it) }
    fun add(id: String, tiles: String, maxZoom: Float) {
        s.addSource(RasterSource("$prefix-s$id", TileSet("2.2.0", tiles).apply { this.maxZoom = maxZoom; attribution = r.credit }, r.tileSize))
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
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GridPicture>?) = size > 10
    }
    private fun key(g: WeatherGrid, l: MapLayer, t: Long) = "${System.identityHashCode(g)}:${l.name}:$t"

    suspend fun get(g: WeatherGrid, l: MapLayer, t: Long): GridPicture {
        val k = key(g, l, t)
        synchronized(kept) { kept[k] }?.let { return it }
        val p = withContext(Dispatchers.Default) {
            val t0 = android.os.SystemClock.elapsedRealtime()
            // (The world's grid is painted widened by 150° each side, wider than its own turn of the Earth: a view
            // across ±180°, or the whole world on a phone, is covered whichever way it is moved.)
            val wide = if (g.wholeWorld) g.widened(WORLD_WIDEN) else g
            GridPicture(MapLayer.paint(wide, l, wide.hourIndex(t), if (g.wholeWorld) 900 else 640), wide).also {
                android.util.Log.i("NoorMap", "painted ${l.name} ${it.bitmap.width}x${it.bitmap.height} in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            }
        }
        synchronized(kept) { kept[k] = p }
        return p
    }

    fun has(g: WeatherGrid, l: MapLayer, t: Long) = synchronized(kept) { kept.containsKey(key(g, l, t)) }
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
private const val RAIN_SEEN = "wx-rain"
private const val CLOUDS_SEEN = "wx-cloud"
private const val WORLD_OPACITY = 0.9f
private const val GRID_OPACITY = 0.9f
private const val SEEN_OPACITY = 0.85f
/** (Map round 14) How long the map waits for the pictures seen before the layer is the forecast's alone. */
private const val SEEN_WAIT = 8_000L
private const val SEEN_STEP_MS = 550L
private const val FORECAST_STEP_MS = 320L
/** A forecast hour the finger stays on less than this is passed over, not loaded. */
private const val PASSING_MS = 60L
/** Loading shown only after this long (stepping through what is loaded does not flicker). */
private const val LOADING_SHOWN_MS = 250L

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
