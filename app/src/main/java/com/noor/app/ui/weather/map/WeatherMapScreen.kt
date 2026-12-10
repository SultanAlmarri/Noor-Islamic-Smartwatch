package com.noor.app.ui.weather.map

import android.graphics.Paint
import android.graphics.PointF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.Radar
import com.noor.app.weather.RadarSources
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import org.maplibre.android.style.sources.ImageSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle as DayStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val Panel = Color(0xF20E1728)
private val Edge = Color(0x26FFFFFF)
private val Soft = Color(0xB3FFFFFF)
private val Gold = Color(0xFFF1C878)

/** What the map shows of the screen: its edges (the map is never turned or tilted, so these are all it needs). */
private data class View(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * (0.36) The weather map, over the whole screen: the dark map, the chosen layer drawn on it from Open-Meteo's grid, the
 * wind's moving streaks on the wind layer, the place of the prayer times, and under it a time bar over two days (the
 * day's prayers marked on it) with play, the layer's scale and the layers. A touch on the map reads the weather there.
 */
@Composable
fun WeatherMapScreen(
    point: GeoPoint, zone: ZoneId, units: WxUnits, prayers: List<Pair<Prayer, Instant>>, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val f = units.f
    val arabic = f.arabic
    val grids = remember { WeatherGrids.of(context) }
    val scope = rememberCoroutineScope()

    var layer by rememberSaveable { mutableStateOf(MapLayer.RAIN) }
    var grid by remember { mutableStateOf<WeatherGrid?>(null) }
    // (Map round 13) Fine points about the place itself, for its value under the time: read from the view's grid, points
    // far apart when the whole world is in view, Dubai's air came out as the Saudi desert's.
    var home by remember { mutableStateOf<WeatherGrid?>(null) }
    // (Map round 13, seen on the emulator: zoomed out from a city, the layer was a small square in the middle of the
    // Gulf for some 20 seconds, until the view's own grid came.) The widest grid on hand, shown in place of the view's
    // own where that covers only part of the view, until the view's own is fetched.
    var wide by remember { mutableStateOf<WeatherGrid?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var hour by remember { mutableFloatStateOf(0f) }
    // (Map round 13) The moment shown follows the live one (the latest picture seen, else the hour now) until the time
    // bar or play takes it elsewhere; the Now button brings it back.
    var followLive by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<View?>(null) }
    // (Map round 13) The view where the map came to rest: the grid is fetched for it, not for every step of a move.
    var idleView by remember { mutableStateOf<View?>(null) }
    var moving by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var picked by remember { mutableStateOf<LatLng?>(null) }
    var cameraTick by remember { mutableIntStateOf(0) }
    // (Round 11) The rain radar of the last hours, where a source may be used for the place (RadarSources): shown before
    // "now" on the time bar, on the rain layer.
    var radar by remember { mutableStateOf<Radar?>(null) }
    LaunchedEffect(point) { radar = RadarSources.load(context, point) }
    // (Map round 13) The clouds seen by satellite, asked for when the clouds layer is first shown.
    var clouds by remember { mutableStateOf<Radar?>(null) }
    LaunchedEffect(point, layer == MapLayer.CLOUDS) { if (layer == MapLayer.CLOUDS && clouds == null) clouds = RadarSources.clouds(point) }

    // ---- The map view, tied to the screen's life.
    val mapView = remember {
        MapLibre.getInstance(context)
        MapTileLooks.install()
        // (Map round 13) Out to the whole world (the owner: "look at weather anywhere").
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)
            .camera(CameraPosition.Builder().target(LatLng(point.latitude, point.longitude)).zoom(5.2).build())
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
            // (Map round 13, the owner, 10 December 2026: the map's credits window "popped up by accident") No small (i)
            // button over the map: every source is credited in words under the map, the map's own among them.
            m.uiSettings.isAttributionEnabled = false
            // (Map round 13) The view's edges from the camera: its middle, its zoom (the world is 512 dp across at zoom 0)
            // and the map's size, so that longitudes run on unbroken across the date line and round the world's copies.
            fun readView() {
                val t = m.cameraPosition.target ?: return
                val d = mapView.resources.displayMetrics.density
                val wDp = mapView.width / d; val hDp = mapView.height / d
                if (wDp <= 0f || hDp <= 0f) return
                val world = 512.0 * 2.0.pow(m.cameraPosition.zoom)
                val lonSpan = wDp / world * 360.0
                val my = MapLayer.mercY(t.latitude); val dy = hDp / world * 2 * PI
                view = View(MapLayer.latOfMercY(my - dy / 2), t.longitude - lonSpan / 2, MapLayer.latOfMercY(my + dy / 2), t.longitude + lonSpan / 2)
                cameraTick++
            }
            m.addOnCameraMoveStartedListener { moving = true }
            m.addOnCameraMoveListener { readView() }
            m.addOnCameraIdleListener { moving = false; readView(); idleView = view }
            m.addOnMapClickListener { ll -> picked = if (picked != null) null else ll; true }
            m.setStyle(Style.Builder().fromJson(MapStyle.json(arabic))) { s -> style = s; readView(); idleView = view }
        }
    }

    // ---- The grid for the view: fetched when the map comes to rest outside the one on hand, or close enough in that it
    // needs finer points. (Map round 13) The picture on hand stays until the new one is ready; nothing says "loading"
    // unless there is nothing to show yet.
    LaunchedEffect(idleView, layer.air) {
        val v = idleView ?: return@LaunchedEffect
        if (grid != null) delay(450)
        val r = WeatherGrid.Region.around(v.south, v.west, v.north, v.east)
        val g0 = grid
        if (g0 != null && g0.serves(v.south, v.west, v.north, v.east, r.step * SERVE_COARSER) && (!layer.air || g0.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        loading = true
        try {
            val g = grids.get(r, layer.air)
            if (g != null) {
                failed = false; grid = g
                val w = wide
                if (w == null || (layer.air && !w.has(WeatherGrid.Field.DUST)) ||
                    (g.north - g.south) * (g.east - g.west) >= (w.north - w.south) * (w.east - w.west)) wide = g
            } else if (grid == null) failed = true
        } finally { loading = false }
    }

    LaunchedEffect(point, layer.air) {
        val h = home
        if (h != null && (!layer.air || h.has(WeatherGrid.Field.DUST))) return@LaunchedEffect
        val r = WeatherGrid.Region.around(point.latitude - HOME_REACH, point.longitude - HOME_REACH, point.latitude + HOME_REACH, point.longitude + HOME_REACH)
        grids.get(r, layer.air)?.let { home = it }
    }

    // ---- (Round 11) The time bar's span: the radar's hours before the forecast's, on the rain layer. Hours count from the
    // grid's first (the hour now begins in), so the radar's are below zero.
    val rad = when (layer) { MapLayer.RAIN -> radar; MapLayer.CLOUDS -> clouds; else -> null }
    val t0 = grid?.time?.firstOrNull() ?: (Instant.now().epochSecond / 3600 * 3600)
    val lo = rad?.let { ((it.first - t0) / 3600f).coerceAtMost(0f) } ?: 0f
    val radarEnd = rad?.let { (it.last - t0) / 3600f } ?: Float.NEGATIVE_INFINITY
    // (The radar is shown up to its latest picture; after it, the forecast.)
    val onRadar = rad != null && hour <= radarEnd + 1f / 120f
    LaunchedEffect(rad == null) { if (rad == null && hour < 0f) hour = grid?.hourIndex(Instant.now().epochSecond) ?: 0f }
    // (Round 12) The live moment: the latest radar or satellite picture of the layer, else the hour now.
    val live = if (rad != null) radarEnd else (grid?.hourIndex(Instant.now().epochSecond) ?: 0f)
    LaunchedEffect(followLive, live, grid != null) { if (followLive && grid != null) hour = live }

    // ---- The layer's picture, laid on the map under the roads, repainted as the hour or the layer changes.
    val hourQ = (if (playing) (hour * 2f).roundToInt() / 2f else (hour * 4f).roundToInt() / 4f).coerceAtLeast(0f)
    // (Map round 13) Laid where the view is: a grid fetched on the far side of the date line moves by a turn of the Earth.
    val shown = view.let { v -> shownGrid(grid, wide, v?.let { doubleArrayOf(it.south, it.west, it.north, it.east) }, layer.air) }
    val shift = shown?.let { g -> view?.let { v -> g.lonShiftFor((v.west + v.east) / 2) } } ?: 0.0
    val radarIdx = if (onRadar && rad != null) rad.indexAt(t0 + (hour * 3600).toLong()) else -1
    // (Map round 13) Whether the forecast's picture shows now, read when its layer is first made: made after the radar's
    // frames, it was laid fully over their picture and nothing hid it again until the frame changed.
    val forecastShown by rememberUpdatedState(radarIdx < 0)
    LaunchedEffect(style, shown, layer, hourQ, shift) {
        val s = style ?: return@LaunchedEffect; val g = shown ?: return@LaunchedEffect
        val w = g.west + shift; val e = g.east + shift
        val quad = LatLngQuad(LatLng(g.north, w), LatLng(g.north, e), LatLng(g.south, e), LatLng(g.south, w))
        // (Each grid counts hours from its own first: the same moment in the one shown.)
        val gv = grid
        val hq = if (g === gv || gv == null || gv.time.isEmpty()) hourQ else g.hourIndex(gv.time[0] + (hourQ * 3600f).roundToLong()).coerceAtLeast(0f)
        val bmp = withContext(Dispatchers.Default) { MapLayer.paint(g, layer, hq) }
        if (style !== s) return@LaunchedEffect
        val src = s.getSourceAs<ImageSource>(SRC)
        if (src == null) {
            s.addSource(ImageSource(SRC, quad, bmp))
            s.addLayerBelow(RasterLayer(LYR, SRC).withProperties(PropertyFactory.rasterOpacity(if (forecastShown) 0.9f else 0f), PropertyFactory.rasterResampling("linear"),
                PropertyFactory.rasterFadeDuration(0f)), MapStyle.BELOW)
        } else {
            src.setCoordinates(quad); src.setImage(bmp)
        }
    }
    // ---- (Round 11) The radar: every frame a layer of its own, loaded once and shown in turn (no reloading while it
    // plays); the forecast's picture steps aside while a radar frame is shown.
    LaunchedEffect(style, rad) {
        val s = style ?: return@LaunchedEffect
        s.layers.filter { it.id.startsWith(RADAR) }.forEach { s.removeLayer(it) }
        s.sources.filter { it.id.startsWith(RADAR) }.forEach { s.removeSource(it) }
        val r = rad ?: return@LaunchedEffect
        // (Map round 13) The picture under every frame, where the frames' own satellite does not see.
        r.backdrop?.let { b ->
            s.addSource(RasterSource("$RADAR-sb", TileSet("2.2.0", b).apply { maxZoom = RadarSources.WORLD_CLOUDS.maxZoom; attribution = r.credit }, r.tileSize))
            s.addLayerBelow(RasterLayer("$RADAR-lb", "$RADAR-sb").withProperties(PropertyFactory.rasterOpacity(0f),
                PropertyFactory.rasterFadeDuration(0f), PropertyFactory.rasterResampling("linear")), MapStyle.BELOW)
        }
        r.frames.forEachIndexed { i, fr ->
            val tiles = TileSet("2.2.0", fr.tiles).apply { maxZoom = r.maxZoom; attribution = r.credit }
            s.addSource(RasterSource("$RADAR-s$i", tiles, r.tileSize))
            s.addLayerBelow(RasterLayer("$RADAR-l$i", "$RADAR-s$i").withProperties(PropertyFactory.rasterOpacity(0f),
                PropertyFactory.rasterFadeDuration(0f), PropertyFactory.rasterResampling("linear"))
                .apply { rasterOpacityTransition = org.maplibre.android.style.layers.TransitionOptions(0, 0) }, MapStyle.BELOW)
        }
    }
    LaunchedEffect(style, rad, radarIdx) {
        val s = style ?: return@LaunchedEffect; val r = rad
        if (r != null) for (i in r.frames.indices) s.getLayer("$RADAR-l$i")?.setProperties(PropertyFactory.rasterOpacity(if (i == radarIdx) 0.85f else 0f))
        s.getLayer("$RADAR-lb")?.setProperties(PropertyFactory.rasterOpacity(if (radarIdx >= 0) 0.85f else 0f))
        s.getLayer(LYR)?.setProperties(PropertyFactory.rasterOpacity(if (radarIdx >= 0) 0f else 0.9f))
    }

    // ---- Play: two days in about twelve seconds, round again.
    LaunchedEffect(playing, grid, lo) {
        val g = grid ?: return@LaunchedEffect
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (playing) {
            withFrameNanos { t ->
                // (The radar's hours, ten-minute pictures, pass at a quarter of the forecast's pace.)
                if (last != 0L) hour += (t - last) / 1e9f * (if (hour < 0f) 1f else 4f)
                last = t
                if (hour > g.hours - 1) hour = if (lo < 0f) lo else g.hourIndex(Instant.now().epochSecond)
            }
        }
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.fillMaxSize().background(Color(0xFF141E30))) {
        AndroidView({ mapView }, Modifier.fillMaxSize())

        // ---- The wind's streaks (the wind layer), and the place of the prayer times.
        WindStreaks(grid, view, hour, layer == MapLayer.WIND && !moving, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            cameraTick
            val v = view ?: return@Canvas
            val p = screenOf(v, size.width, size.height, point.latitude, point.longitude) ?: return@Canvas
            drawCircle(Color(0x553D9BE0), 18.dp.toPx(), p)
            drawCircle(Color.White, 7.dp.toPx(), p)
            drawCircle(Color(0xFF2F7BEA), 5.dp.toPx(), p)
        }

        // ---- A touch's reading, over the place touched.
        val pk = picked; val g = grid; val v = view
        if (pk != null && g != null && v != null && !onRadar) BoxWithConstraints(Modifier.fillMaxSize()) {
            cameraTick
            val wPx = with(density) { maxWidth.toPx() }; val hPx = with(density) { maxHeight.toPx() }
            val p = screenOf(v, wPx, hPx, pk.latitude, pk.longitude)
            if (p != null) Readout(g, pk, hour, units, Modifier.offset { IntOffset((p.x - 110.dp.toPx()).roundToInt().coerceIn(8, (wPx - 228.dp.toPx()).roundToInt()), (p.y - 96.dp.toPx()).roundToInt().coerceAtLeast(topInset + 60)) })
        }

        // ---- Top: close, the title, back to the place.
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(stringResource(R.string.wx_map_close), onClose) { drawClose(it) }
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.wx_map_title), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = Color.White,
                modifier = Modifier.clip(CircleShape).background(Panel).border(0.75.dp, Edge, CircleShape).padding(horizontal = 16.dp, vertical = 9.dp))
            Spacer(Modifier.weight(1f))
            RoundButton(stringResource(R.string.wx_map_here), {
                map?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(point.latitude, point.longitude)), 600)
            }) { drawTarget(it) }
        }

        // ---- Bottom: the moment, the time bar, the scale, the layers.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Panel)
            .border(0.75.dp, Edge, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            // (A touch on the panel stays on the panel: it reached the map under it on the emulator, 9 December.)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .windowInsetsPadding(WindowInsets.navigationBars).padding(top = 14.dp, bottom = 10.dp)) {
            val at = Instant.ofEpochSecond(t0 + (hour * 3600).toLong())
            // (Round 12) The live moment: the latest radar or satellite picture on the Rain layer, else the hour now. The
            // owner, 9 December 2026: after playing and pausing "I can't return to my current time". As the best apps do
            // (Apple's and Windy's maps): a Now button whenever the map is away from it, a Now mark on the bar, and a
            // touch near that mark lands on it.
            val atLive = abs(hour - live) < 0.05f
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val near = prayers.filter { abs(it.second.epochSecond - at.epochSecond) <= 25 * 60 }.minByOrNull { abs(it.second.epochSecond - at.epochSecond) }
                    val nowIdx = g?.hourIndex(Instant.now().epochSecond) ?: 0f
                    // (On the radar, the time of the picture shown, to the minute: it is ten minutes or so old at best.)
                    val radarAt = if (onRadar && rad != null) rad.frames[rad.indexAt(at.epochSecond)].time else null
                    val title = if (radarAt != null) units.time(Instant.ofEpochSecond(radarAt), zone)
                        else if (abs(hour - nowIdx) < 0.26f) stringResource(R.string.wx_now)
                        else at.atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, f.locale) + " " + units.time(Instant.ofEpochSecond(at.epochSecond / 900 * 900), zone)
                    Text(title, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Color.White)
                    Text(near?.let { f.prayerNameShort(it.first, it.second.atZone(zone).toLocalDate()) + " · " + units.time(it.second, zone) }
                        ?: stringResource(if (layer == MapLayer.CLOUDS && rad != null) (if (onRadar) R.string.wx_map_clouds_seen else R.string.wx_map_clouds_forecast)
                            else if (onRadar) (if (rad?.kind == Radar.Kind.SATELLITE) R.string.wx_map_sat_seen else R.string.wx_map_radar_seen) else if (rad != null) R.string.wx_map_rain_forecast else layer.label),
                        style = TextStyle(fontSize = 13.sp).merge(Tabular), color = if (near != null) Gold else Soft)
                }
                // (The layer's value at the place of the prayer times, at the moment shown: on the radar, what it is.)
                if (!atLive) {
                    NowChip { playing = false; hour = live; followLive = true }
                    Spacer(Modifier.width(8.dp))
                }
                if (onRadar) RadarTag(rad?.kind == Radar.Kind.SATELLITE)
                else if (g != null) {
                    val hg = home?.takeIf { !layer.air || it.has(WeatherGrid.Field.DUST) } ?: g
                    // (Each grid counts hours from its own first: the same moment in the place's.)
                    val hh = if (hg === g || g.time.isEmpty()) hour else hg.hourIndex(g.time[0] + (hour * 3600f).roundToLong())
                    val here = layer.value(hg, point.latitude, point.longitude, hh)
                    Text(formatValue(layer, here, units), style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(stringResource(if (playing) R.string.wx_map_pause else R.string.wx_map_play), { playing = !playing; followLive = false }, light = true) { if (playing) drawPause(it) else drawPlay(it, rtl) }
                Spacer(Modifier.width(10.dp))
                TimeBar(g, hour, lo, radarEnd, rad?.kind == Radar.Kind.SATELLITE, prayers, zone, units, rtl, Modifier.weight(1f), live) { hour = it; playing = false; followLive = abs(it - live) < 0.05f }
            }
            Spacer(Modifier.height(10.dp))
            // (Map round 13) One key for the rain seen and forecast where the phone redraws the pictures in the map's own
            // colours (EUMETSAT's); a radar drawn in its own colours says so while it is shown.
            if (layer == MapLayer.RAIN && rad != null && onRadar && rad.scale == null) RadarLegend(rad, units, Modifier.padding(horizontal = 18.dp))
            else Legend(layer, units, Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.height(12.dp))
            // (Round 9) All six layers in one row of equal tabs, each its colours over a short name: the scrolling chips
            // hid Dust and Air off the edge in English.
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MapLayer.entries.forEach { l ->
                    val on = l == layer
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Color(0xFFF1E1B8) else Color(0x14FFFFFF))
                        .clickable(role = Role.Tab) { layer = l; picked = null }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(width = 22.dp, height = 6.dp).clip(CircleShape).background(Brush.horizontalGradient(l.stops.takeLast(4).map { Color(it.second or (0xFF shl 24)) })))
                        Spacer(Modifier.height(5.dp))
                        Text(stringResource(shortName(l)), style = TextStyle(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium), color = if (on) Color(0xFF1B2B44) else Color.White, maxLines = 1)
                    }
                }
            }
            Text(stringResource(R.string.wx_map_source) + (rad?.let { " " + stringResource(if (layer == MapLayer.CLOUDS) R.string.wx_map_clouds_by else R.string.wx_map_radar_by, it.credit) } ?: "") +
                " " + stringResource(R.string.wx_map_base_credit), style = TextStyle(fontSize = 11.sp), color = Color(0x80FFFFFF), modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp))
        }

        AnimatedVisibility((loading || failed) && grid == null, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(stringResource(if (failed) R.string.wx_map_failed else R.string.wx_map_loading), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Color.White,
                modifier = Modifier.clip(CircleShape).background(Panel).padding(horizontal = 16.dp, vertical = 8.dp))
        }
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

private const val SRC = "wx-src"
/** (Map round 13) A grid up to this much coarser than a view would be fetched at still serves it (a little zoom asks nothing). */
private const val SERVE_COARSER = 1.6
/** How far about the place (degrees) its own fine points reach: some 50 points, 0.1° apart. */
private const val HOME_REACH = 0.25
private const val RADAR = "wx-radar"
private const val LYR = "wx-layer"

/** (Round 11) "Radar", where the forecast's value stands: a radar picture is seen, not a figure. */
/** (Round 12) Back to the live moment: shown whenever the map is away from it (after playing, pausing or dragging). */
@Composable
private fun NowChip(onClick: () -> Unit) {
    Row(Modifier.clip(CircleShape).background(Color.White).clickable(onClickLabel = stringResource(R.string.wx_now), onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.dp)) {
            val r = size.minDimension / 2
            drawArc(Color(0xFF1B2B44), -60f, 300f, false, Offset.Zero, size, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color(0xFF1B2B44), 1.6.dp.toPx(), Offset(r, r))
        }
        Spacer(Modifier.width(5.dp))
        Text(stringResource(R.string.wx_now), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFF1B2B44))
    }
}

@Composable
private fun RadarTag(satellite: Boolean) {
    Row(Modifier.clip(CircleShape).background(Color(0x332F7BEA)).border(0.75.dp, Color(0x662F7BEA), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF6FB7FF)))
        Spacer(Modifier.width(7.dp))
        Text(stringResource(if (satellite) R.string.wx_map_satellite else R.string.wx_map_radar), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color.White)
    }
}

/**
 * (Round 11) The key of a radar or satellite picture: the source's own colours in its own steps, with its values (mm/h),
 * so that it matches the picture; where the source's scale is not known, a line saying the colours are its own.
 */
@Composable
private fun RadarLegend(r: Radar, units: WxUnits, modifier: Modifier) {
    val scale = r.scale
    if (scale == null) {
        Text(stringResource(R.string.wx_map_radar_colours, r.credit), style = TextStyle(fontSize = 12.sp), color = Soft, modifier = modifier.height(25.dp))
        return
    }
    val shown = listOf(0f, 2f, 5f, 10f, 20f, 50f)
    val rtlScale = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(8.dp).graphicsLayer { scaleX = rtlScale }) {
            // (The steps evenly spaced, as the source's own key spaces them by its labels.)
            val n = scale.size
            scale.forEachIndexed { i, (_, c) -> drawRect(Color(c), Offset(size.width * i / n, 0f), androidx.compose.ui.geometry.Size(size.width / n + 1f, size.height)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
            val n = scale.size
            shown.forEachIndexed { k, v ->
                val label = (if (units.fahrenheit) units.f.decimal(String.format(java.util.Locale.ROOT, "%.1f", v / 25.4f)) else units.f.number(v.roundToInt())) + if (k == shown.size - 1) "+" else ""
                Text(label, style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp).merge(Tabular), color = Soft, maxLines = 1,
                    textAlign = if (k == 0) androidx.compose.ui.text.style.TextAlign.Start else if (k == shown.size - 1) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(if (k == 0 || k == shown.size - 1) 0.75f else 1f))
            }
            Text(" " + stringResource(if (units.fahrenheit) R.string.wx_map_unit_inh else R.string.wx_map_unit_mmh), style = TextStyle(fontSize = 11.sp), color = Soft)
        }
    }
}

/** A place's point on the screen, for a view [v] drawn over [w]×[h] (Mercator, north up); null off the screen. */
private fun screenOf(v: View, w: Float, h: Float, lat: Double, lon0: Double): Offset? {
    // (Map round 13) The place's longitude taken round the world to the view's (which may run past 180°).
    val lon = lon0 + Math.round(((v.west + v.east) / 2 - lon0) / 360.0) * 360.0
    val x = ((lon - v.west) / (v.east - v.west) * w).toFloat()
    val yN = MapLayer.mercY(v.north); val yS = MapLayer.mercY(v.south)
    val y = ((yN - MapLayer.mercY(lat)) / (yN - yS) * h).toFloat()
    return if (x < -40 || y < -40 || x > w + 40 || y > h + 40) null else Offset(x, y)
}

@Composable
private fun formatValue(layer: MapLayer, v: Float, units: WxUnits): String {
    val f = units.f
    if (v.isNaN()) return "–"
    return when (layer) {
        MapLayer.TEMP -> units.temp(v)
        MapLayer.WIND -> units.speed(v) + " " + stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
        MapLayer.RAIN -> stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm,
            f.decimal(String.format(java.util.Locale.ROOT, if (units.fahrenheit) "%.2f" else "%.1f", if (units.fahrenheit) v / 25.4f else v)))
        MapLayer.CLOUDS -> f.percent(v.roundToInt())
        MapLayer.DUST -> f.number(v.roundToInt()) + " " + stringResource(R.string.wx_map_unit_ug)
        MapLayer.AIR -> f.number(v.roundToInt()) + " " + stringResource(R.string.wx_map_unit_aqi)
    }
}

/** The layer's scale: its colours along a bar, a few values under it, its unit at the end. */
private fun shortName(l: MapLayer) = when (l) {
    MapLayer.RAIN -> R.string.wx_map_l_rain; MapLayer.TEMP -> R.string.wx_map_l_temp; MapLayer.WIND -> R.string.wx_map_l_wind
    MapLayer.CLOUDS -> R.string.wx_map_l_clouds; MapLayer.DUST -> R.string.wx_map_l_dust; MapLayer.AIR -> R.string.wx_map_l_air
}

@Composable
private fun Legend(layer: MapLayer, units: WxUnits, modifier: Modifier) {
    val ticks: List<Float> = when (layer) {
        MapLayer.RAIN -> listOf(0.2f, 1f, 5f, 10f, 25f)
        MapLayer.TEMP -> listOf(-10f, 0f, 10f, 20f, 30f, 40f)
        MapLayer.WIND -> listOf(0f, 20f, 40f, 60f, 80f)
        MapLayer.CLOUDS -> listOf(0f, 25f, 50f, 75f, 100f)
        MapLayer.DUST -> listOf(50f, 150f, 400f, 1000f)
        MapLayer.AIR -> listOf(0f, 50f, 100f, 150f, 200f, 300f)
    }
    val unit = when (layer) {
        MapLayer.RAIN -> stringResource(if (units.fahrenheit) R.string.wx_map_unit_inh else R.string.wx_map_unit_mmh)
        MapLayer.TEMP -> if (units.fahrenheit) "°F" else "°C"
        MapLayer.WIND -> stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
        MapLayer.CLOUDS -> "%"
        MapLayer.DUST -> stringResource(R.string.wx_map_unit_ug)
        MapLayer.AIR -> stringResource(R.string.wx_map_unit_aqi)
    }
    Column(modifier.fillMaxWidth()) {
        // (Evenly spaced in the ticks' order, as the national services' scales: rain's steps are not even in mm.)
        // (In Arabic the numbers run from the right, so the colours do too.)
        val rtlScale = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
        Canvas(Modifier.fillMaxWidth().height(8.dp).graphicsLayer { scaleX = rtlScale }) {
            val n = 64
            for (k in 0 until n) {
                val pos = k / (n - 1f) * (ticks.size - 1); val i = pos.toInt().coerceAtMost(ticks.size - 2); val t = pos - i
                val v = ticks[i] + (ticks[i + 1] - ticks[i]) * t
                val c = layer.color(v)
                drawRect(Color(c or (0xFF shl 24)), Offset(size.width * k / n, 0f), androidx.compose.ui.geometry.Size(size.width / n + 1f, size.height))
            }
        }
        // (Round 9) Each number under its own colour: the ticks sit where the scale's colours are, the first and last at
        // the ends; the unit after the last. Before, equal columns put them beside their colours.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 3.dp).height(14.dp)) {
            val w = maxWidth
            ticks.forEachIndexed { i, t ->
                val label = when (layer) {
                    MapLayer.TEMP -> units.f.number(units.t(t))
                    MapLayer.WIND -> units.speed(t)
                    MapLayer.RAIN -> if (units.fahrenheit) units.f.decimal(String.format(java.util.Locale.ROOT, "%.2f", t / 25.4f)) else units.f.digits(if (t < 1f) t.toString() else t.roundToInt().toString())
                    else -> units.f.number(t.roundToInt())
                }
                val frac = i / (ticks.size - 1f)
                val align = when (i) { 0 -> Alignment.CenterStart; ticks.size - 1 -> Alignment.CenterEnd; else -> Alignment.Center }
                Box(Modifier.fillMaxSize(), contentAlignment = align) {
                    // (The unit is with the value above, not crowding the last number.)
                    Text(label, style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp).merge(Tabular), color = Soft, maxLines = 1,
                        modifier = if (i == 0 || i == ticks.size - 1) Modifier else Modifier.offset(x = w * (frac - 0.5f)))
                }
            }
        }
    }
}

/**
 * The two days as a bar: day names at midnight, the prayers as gold marks, now as a white line, the moment shown as a
 * knob. Dragging or tapping along it moves the moment.
 */
@Composable
private fun TimeBar(g: WeatherGrid?, hour: Float, lo: Float, radarEnd: Float, satellite: Boolean, prayers: List<Pair<Prayer, Instant>>, zone: ZoneId, units: WxUnits, rtl: Boolean, modifier: Modifier, live: Float = 0f, onHour: (Float) -> Unit) {
    val f = units.f
    val total = ((g?.hours ?: 49) - 1).toFloat()
    val t0 = g?.time?.firstOrNull() ?: (Instant.now().epochSecond / 3600 * 3600)
    val dayNames = remember(t0, zone, f.locale) {
        (0..2).mapNotNull { d ->
            val mid = Instant.ofEpochSecond(t0).atZone(zone).toLocalDate().plusDays(d.toLong()).atStartOfDay(zone).toEpochSecond()
            val h = (mid - t0) / 3600f
            if (h <= 0f || h >= total) null else h to Instant.ofEpochSecond(mid).atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, f.locale)
        }
    }
    val marks = prayers.filter { it.first.isPrayer }.map { (it.second.epochSecond - t0) / 3600f }.filter { it in lo..total }
    val nowH = (Instant.now().epochSecond - t0) / 3600f
    // (Round 11) The bar runs from [lo] (the radar's first picture, before now) to the forecast's last hour.
    val span = total - lo
    val radarWord = stringResource(if (satellite) R.string.wx_map_satellite else R.string.wx_map_radar); val forecastWord = stringResource(R.string.wx_map_forecast)
    val nowWord = stringResource(R.string.wx_now)
    val dayLabel = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // (The radar's hours get at least a fifth of the bar: three hours among fifty were too thin to touch.)
    val past = if (lo < 0f) maxOf(-lo / span, 0.2f) else 0f
    fun frac(h: Float) = if (h < 0f && lo < 0f) (h - lo) / -lo * past else past + h.coerceAtLeast(0f) / total * (1f - past)
    fun hourOf(fr: Float) = if (fr < past && lo < 0f) lo + fr / past * -lo else (fr - past) / (1f - past) * total
    fun xOf(h: Float, w: Float) = frac(h).coerceIn(0f, 1f) * w
    // (Round 12) A touch within 12 dp of the live moment lands on it exactly.
    fun pick(x: Float, width: Float, snap: Float): Float =
        if (live in lo..total && abs(x - xOf(live, width)) < snap) live else hourOf(x / width).coerceIn(lo, total)
    Canvas(modifier.height(44.dp)
        .pointerInput(total, lo, rtl, live) {
            detectTapGestures { p -> val x = if (rtl) size.width - p.x else p.x; onHour(pick(x, size.width.toFloat(), 12.dp.toPx())) }
        }
        .pointerInput(total, lo, rtl, live) {
            detectDragGestures { c, _ -> val x = if (rtl) size.width - c.position.x else c.position.x; onHour(pick(x, size.width.toFloat(), 12.dp.toPx())) }
        }) {
        val w = size.width; val mid = size.height * 0.62f
        fun X(h: Float) = xOf(h, w).let { if (rtl) w - it else it }
        drawLine(Color(0x33FFFFFF), Offset(0f, mid), Offset(w, mid), 4.dp.toPx(), StrokeCap.Round)
        // (The radar's stretch in the radar's blue, named; the forecast after it, named, from now.)
        if (lo < 0f) {
            drawLine(Color(0x806FB7FF), Offset(X(lo), mid), Offset(X(minOf(radarEnd, hour).coerceAtLeast(lo)), mid), 4.dp.toPx(), StrokeCap.Round)
            val rl = measurer.measure(radarWord, dayLabel); val fl = measurer.measure(forecastWord, dayLabel)
            val a = X(lo); val b = X(nowH.coerceIn(lo, total))
            drawText(rl, Color(0xCC9CCBFF), Offset(((a + b) / 2f - rl.size.width / 2f).coerceIn(0f, w - rl.size.width), 0f))
            val fx = if (rtl) b - 8.dp.toPx() - fl.size.width else b + 8.dp.toPx()
            if (dayNames.none { abs(X(it.first) - (fx + fl.size.width / 2f)) < fl.size.width }) drawText(fl, Color(0xB3FFFFFF), Offset(fx.coerceIn(0f, w - fl.size.width), 0f))
        }
        if (hour > 0f) drawLine(Color(0xCCF1E1B8), Offset(X(0f), mid), Offset(X(hour), mid), 4.dp.toPx(), StrokeCap.Round)
        dayNames.forEach { (h, name) ->
            drawLine(Color(0x66FFFFFF), Offset(X(h), mid - 9.dp.toPx()), Offset(X(h), mid + 6.dp.toPx()), 1.dp.toPx())
            val tl = measurer.measure(name, dayLabel)
            drawText(tl, Color(0xB3FFFFFF), Offset(X(h) - tl.size.width / 2f, 0f))
        }
        marks.forEach { h -> drawCircle(Gold, 2.6.dp.toPx(), Offset(X(h), mid)) }
        if (nowH in lo..total) drawLine(Color.White, Offset(X(nowH), mid - 7.dp.toPx()), Offset(X(nowH), mid + 7.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        // (Round 12) The live moment's mark, named "Now" under the bar when the map is away from it.
        if (live in lo..total && abs(hour - live) >= 0.05f) {
            drawCircle(Color.White, 3.5.dp.toPx(), Offset(X(live), mid))
            val nl = measurer.measure(nowWord, dayLabel)
            drawText(nl, Color.White, Offset((X(live) - nl.size.width / 2f).coerceIn(0f, w - nl.size.width), mid + 8.dp.toPx()))
        }
        drawCircle(Color(0x55000000), 11.dp.toPx(), Offset(X(hour), mid + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(X(hour), mid))
        drawCircle(Color(0xFF1B2B44), 4.dp.toPx(), Offset(X(hour), mid))
    }
}

/** The weather at a touched place: temperature, wind, rain and cloud, and the dust and air when the grid has them. */
@Composable
private fun Readout(g: WeatherGrid, at: LatLng, hour: Float, units: WxUnits, modifier: Modifier) {
    val f = units.f
    val lat = at.latitude; val lon = at.longitude
    val t = g.sample(WeatherGrid.Field.TEMP, lat, lon, hour)
    val ws = g.windSpeed(lat, lon, hour); val wf = g.windFrom(lat, lon, hour)
    val rain = g.sample(WeatherGrid.Field.RAIN, lat, lon, hour); val cloud = g.sample(WeatherGrid.Field.CLOUD, lat, lon, hour)
    val dust = g.sample(WeatherGrid.Field.DUST, lat, lon, hour); val aqi = g.sample(WeatherGrid.Field.AQI, lat, lon, hour)
    if (t.isNaN()) return
    Column(modifier.width(220.dp).clip(RoundedCornerShape(18.dp)).background(Panel).border(0.75.dp, Edge, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(units.temp(t), style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White)
            Spacer(Modifier.width(12.dp))
            Canvas(Modifier.size(18.dp)) {
                rotate(wf + 180f) {
                    val c = center; val r = size.minDimension / 2
                    drawPath(Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.55f, c.y + r * 0.75f); lineTo(c.x, c.y + r * 0.35f); lineTo(c.x - r * 0.55f, c.y + r * 0.75f); close() }, Color.White)
                }
            }
            Spacer(Modifier.width(5.dp))
            Text(units.speed(ws) + " " + stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh), style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Color.White)
        }
        val rows = buildList {
            add(stringResource(R.string.wx_layer_rain) to formatValueRaw(MapLayer.RAIN, rain, units))
            add(stringResource(R.string.wx_clouds) to (if (cloud.isNaN()) "–" else f.percent(cloud.roundToInt())))
            if (!dust.isNaN()) add(stringResource(R.string.wx_ins_dust) to f.number(dust.roundToInt()) + " " + stringResource(R.string.wx_map_unit_ug))
            if (!aqi.isNaN()) add(stringResource(R.string.wx_layer_air) to f.number(aqi.roundToInt()))
        }
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                Text(k, style = TextStyle(fontSize = 13.sp), color = Soft, modifier = Modifier.weight(1f))
                Text(v, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White)
            }
        }
    }
}

@Composable
private fun formatValueRaw(layer: MapLayer, v: Float, units: WxUnits) = formatValue(layer, if (v.isNaN()) 0f else v, units)

@Composable
private fun RoundButton(desc: String, onClick: () -> Unit, light: Boolean = false, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit) {
    val fg = if (light) Color(0xFF1B2B44) else Color.White
    Box(Modifier.size(44.dp).clip(CircleShape).background(if (light) Color(0xFFF1E1B8) else Panel).border(0.75.dp, if (light) Color.Transparent else Edge, CircleShape)
        .clickable(role = Role.Button, onClickLabel = desc, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) { draw(fg) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClose(c: Color) {
    val s = size.minDimension; val w = 2.2.dp.toPx()
    drawLine(c, Offset(s * 0.15f, s * 0.15f), Offset(s * 0.85f, s * 0.85f), w, StrokeCap.Round)
    drawLine(c, Offset(s * 0.85f, s * 0.15f), Offset(s * 0.15f, s * 0.85f), w, StrokeCap.Round)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTarget(c: Color) {
    val s = size.minDimension; val w = 2.dp.toPx()
    drawCircle(c, s * 0.32f, center, style = Stroke(w))
    drawCircle(c, s * 0.12f, center)
    for (k in 0 until 4) {
        val a = Math.toRadians(90.0 * k); val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
        drawLine(c, center + Offset(dx * s * 0.34f, dy * s * 0.34f), center + Offset(dx * s * 0.5f, dy * s * 0.5f), w, StrokeCap.Round)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlay(c: Color, rtl: Boolean) {
    val s = size.minDimension
    val p = if (!rtl) Path().apply { moveTo(s * 0.25f, s * 0.12f); lineTo(s * 0.9f, s * 0.5f); lineTo(s * 0.25f, s * 0.88f); close() }
        else Path().apply { moveTo(s * 0.75f, s * 0.12f); lineTo(s * 0.1f, s * 0.5f); lineTo(s * 0.75f, s * 0.88f); close() }
    drawPath(p, c)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPause(c: Color) {
    val s = size.minDimension; val w = s * 0.2f
    drawRoundRect(c, Offset(s * 0.22f, s * 0.14f), androidx.compose.ui.geometry.Size(w, s * 0.72f), androidx.compose.ui.geometry.CornerRadius(2f))
    drawRoundRect(c, Offset(s * 0.58f, s * 0.14f), androidx.compose.ui.geometry.Size(w, s * 0.72f), androidx.compose.ui.geometry.CornerRadius(2f))
}

/**
 * The wind, moving: some two thousand short streaks carried by the grid's wind at the moment shown, each living a few
 * seconds and fading along its tail (Windy's and earth.nullschool's way of showing it). Hidden while the map moves.
 */
@Composable
private fun WindStreaks(g: WeatherGrid?, v: View?, hour: Float, on: Boolean, modifier: Modifier) {
    if (!on || g == null || v == null) return
    val density = LocalDensity.current.density
    val state = remember { StreakState() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(g, v) { state.reset() }
    LaunchedEffect(Unit) { while (true) withFrameNanos { frame++ } }
    val paint = remember { Paint().apply { color = android.graphics.Color.WHITE; strokeWidth = 1.6f * density; isAntiAlias = true; strokeCap = Paint.Cap.ROUND } }
    Canvas(modifier) {
        frame
        state.step(g, v, hour, size.width, size.height, 0.032f * density)
        state.draw(drawContext.canvas.nativeCanvas, paint)
    }
}

private class StreakState {
    private val T = 8
    private var n = 0
    private var xs = FloatArray(0); private var ys = FloatArray(0)
    private var age = IntArray(0); private var life = IntArray(0)
    private var head = 0
    private var w = 0f; private var h = 0f
    private val rnd = java.util.Random(7)
    private var lines = FloatArray(0)

    fun reset() { n = 0 }

    private fun spawn(i: Int) {
        val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
        for (k in 0 until T) { xs[i * T + k] = x; ys[i * T + k] = y }
        age[i] = 0; life[i] = 50 + rnd.nextInt(110)
    }

    fun step(g: WeatherGrid, v: View, hour: Float, width: Float, height: Float, k: Float) {
        if (n == 0 || width != w || height != h) {
            w = width; h = height
            n = (w * h / (1080f * 2000f) * 2000f).toInt().coerceIn(500, 2600)
            xs = FloatArray(n * T); ys = FloatArray(n * T); age = IntArray(n); life = IntArray(n); lines = FloatArray(n * 4)
            for (i in 0 until n) { spawn(i); age[i] = rnd.nextInt(life[i]) }
        }
        val prev = head; head = (head + 1) % T
        val yN = MapLayer.mercY(v.north); val yS = MapLayer.mercY(v.south)
        for (i in 0 until n) {
            val x = xs[i * T + prev]; val y = ys[i * T + prev]
            val lon = v.west + (v.east - v.west) * x / w
            val lat = MapLayer.latOfMercY(yN - (yN - yS) * y / h)
            val u = g.sample(WeatherGrid.Field.WIND_U, lat, lon, hour); val vv = g.sample(WeatherGrid.Field.WIND_V, lat, lon, hour)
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
}
