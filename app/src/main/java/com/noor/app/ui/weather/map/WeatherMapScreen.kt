package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noor.app.R
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.Radar
import com.noor.app.weather.RadarSources
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
import org.maplibre.android.style.sources.ImageSource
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
 * (0.36; map round 14) The weather map, over the whole screen: the dark map with the chosen layer on it, the wind's moving
 * streaks on the wind layer, the place of the prayer times; at the top close, the layer button and back to the place; at
 * the bottom one card with the moment, the value at the place, play and the time bar, the key and the credits
 * ([MapControls]). Which picture a moment shows, and when the moment changes, is [MapTimeline]'s model.
 */
@Composable
fun WeatherMapScreen(
    point: GeoPoint, zone: ZoneId, units: WxUnits, prayers: List<Pair<Prayer, Instant>>, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val f = units.f
    val arabic = f.arabic
    val grids = remember { WeatherGrids.of(context) }

    var layer by rememberSaveable { mutableStateOf(MapLayer.RAIN) }
    var grid by remember { mutableStateOf<WeatherGrid?>(null) }
    // (Map round 13) Fine points about the place itself, for its value in the card.
    var home by remember { mutableStateOf<WeatherGrid?>(null) }
    // (Map round 13) The widest grid on hand, shown where the view's own covers only part of the view, until it comes.
    var wide by remember { mutableStateOf<WeatherGrid?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    // (Map round 14) The moment the map opened: Now on the time bar. The moment chosen is a time (null: Now), never a
    // place on one grid's hours, so a new grid never moves it.
    val openedAt = rememberSaveable { Instant.now().epochSecond }
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    // (Map round 14) The view, read in drawing only (a move of the map redraws the place's dot, not the whole screen).
    var view by remember { mutableStateOf<View?>(null) }
    // (Map round 13) The view where the map came to rest: the grid is fetched for it, not for every step of a move.
    var idleView by remember { mutableStateOf<View?>(null) }
    var moving by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var picked by remember { mutableStateOf<LatLng?>(null) }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    // The forecast's time whose picture is on the map now (Play waits for it before going on).
    var drawnTime by remember { mutableLongStateOf(-1L) }
    val pictures = remember { PictureCache() }

    // ---- The pictures seen, and whether they are still on their way. (Map round 14) Asked for at most [SEEN_WAIT]: till
    // then the map shows nothing for Now on that layer, so that it never turns from the forecast into the pictures seen by
    // itself; past it, the layer is the forecast's alone until the map is opened again.
    val rainMaySee = remember(point) { RadarSources.covers(point) }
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
            // (Map round 13) No (i) button over the map: every source is credited in words in the card.
            m.uiSettings.isAttributionEnabled = false
            // (Map round 14) A finger that moves a little while it touches the map is a touch, not a drag: MapLibre began
            // moving the map after 4 dp, Android's own lists after its touch slop (8 dp). On the emulator a quick touch
            // that moved 12 px (4.6 dp) moved the map instead of reading the weather, 2 times in 4.
            m.gesturesManager.moveGestureDetector.moveThreshold = android.view.ViewConfiguration.get(mapView.context).scaledTouchSlop.toFloat()
            fun readView() {
                val t = m.cameraPosition.target ?: return
                val d = mapView.resources.displayMetrics.density
                val wDp = mapView.width / d; val hDp = mapView.height / d
                if (wDp <= 0f || hDp <= 0f) return
                val world = 512.0 * 2.0.pow(m.cameraPosition.zoom)
                val lonSpan = wDp / world * 360.0
                val my = MapLayer.mercY(t.latitude); val dy = hDp / world * 2 * PI
                view = View(MapLayer.latOfMercY(my - dy / 2), t.longitude - lonSpan / 2, MapLayer.latOfMercY(my + dy / 2), t.longitude + lonSpan / 2)
            }
            m.addOnCameraMoveStartedListener { moving = true }
            m.addOnCameraMoveListener { readView() }
            m.addOnCameraIdleListener { moving = false; readView(); idleView = view }
            // (Map round 14) A touch reads the weather where it lands, every time: before, a second touch only hid the
            // reading (two touches to read another place), and on a picture seen a touch did nothing at all.
            m.addOnMapClickListener { ll -> picked = ll; true }
            m.setStyle(Style.Builder().fromJson(MapStyle.json(arabic))) { s -> style = s; readView(); idleView = view }
        }
    }

    // ---- The grid for the view: fetched when the map comes to rest outside the one on hand, or close enough in that it
    // needs finer points. The picture on hand stays until the new one is ready.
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

    // ---- The time bar (MapTimeline): the pictures seen, Now, the forecast's hours.
    val forecastEnd = grid?.time?.lastOrNull() ?: (openedAt / 3600 * 3600 + (WeatherGrids.HOURS - 1) * 3600L)
    val timeline = remember(seen, forecastEnd, openedAt) { MapTimeline(seen?.frames?.map { it.time }.orEmpty(), openedAt, forecastEnd) }
    val index = timeline.indexOf(chosen)
    val step = timeline.steps[index]
    val waitingAtNow = seenPending && index == timeline.nowIndex
    // The forecast's picture is shown on forecast steps only; on a seen step the seen picture is, alone.
    val forecastTime = if (!step.seen && !waitingAtNow) step.time else null
    val seenFrame = if (step.seen && seen != null) seen.frames.indexOfFirst { it.time == step.time } else -1

    // ---- The forecast's picture, laid on the map under the roads.
    val shown = shownGrid(grid, wide, idleView?.let { doubleArrayOf(it.south, it.west, it.north, it.east) }, layer.air)
    val shift = shown?.let { g -> idleView?.let { v -> g.lonShiftFor((v.west + v.east) / 2) } } ?: 0.0
    LaunchedEffect(style, shown, layer, forecastTime, shift) {
        val s = style ?: return@LaunchedEffect
        val g = shown
        if (forecastTime == null || g == null) { s.getLayer(LYR)?.setProperties(PropertyFactory.rasterOpacity(0f)); return@LaunchedEffect }
        val w = g.west + shift; val e = g.east + shift
        val quad = LatLngQuad(LatLng(g.north, w), LatLng(g.north, e), LatLng(g.south, e), LatLng(g.south, w))
        // (Not drawn yet: another hour, layer or grid. The picture still on the map is the last one.)
        drawnTime = -1L
        // (A finger running along the bar: the hours it only passes over are not painted.)
        if (!playing && !pictures.has(g, layer, forecastTime)) delay(PASSING_MS)
        val bmp = pictures.get(g, layer, forecastTime)
        if (style !== s) return@LaunchedEffect
        val src = s.getSourceAs<ImageSource>(SRC)
        if (src == null) {
            s.addSource(ImageSource(SRC, quad, bmp))
            s.addLayerBelow(RasterLayer(LYR, SRC).withProperties(PropertyFactory.rasterOpacity(FORECAST_OPACITY), PropertyFactory.rasterResampling("linear"),
                PropertyFactory.rasterFadeDuration(0f)).apply { rasterOpacityTransition = TransitionOptions(0, 0) }, MapStyle.BELOW)
        } else {
            src.setCoordinates(quad); src.setImage(bmp)
            s.getLayer(LYR)?.setProperties(PropertyFactory.rasterOpacity(FORECAST_OPACITY))
        }
        drawnTime = forecastTime
    }
    // While the hour chosen is still being painted, the card says so: the picture on the map is still the last hour's
    // (on the emulator, 10 December, a picture took several seconds and the card named an hour the map did not show yet).
    // Not for the first 300 ms, so that stepping through painted hours does not flicker.
    var painting by remember { mutableStateOf(false) }
    LaunchedEffect(forecastTime, drawnTime) {
        painting = false
        if (forecastTime != null && drawnTime != forecastTime) { delay(PAINTING_SHOWN_MS); painting = true }
    }
    // ---- The pictures seen: every frame a layer of its own, loaded together (each hidden frame drawn at a thousandth of
    // its strength: MapLibre loads no tiles for a layer drawn at none, so a frame shown for the first time was blank until
    // its tiles came, and Play flickered), shown in turn.
    LaunchedEffect(style, seen) {
        val s = style ?: return@LaunchedEffect
        s.layers.filter { it.id.startsWith(RADAR) }.forEach { s.removeLayer(it) }
        s.sources.filter { it.id.startsWith(RADAR) }.forEach { s.removeSource(it) }
        val r = seen ?: return@LaunchedEffect
        r.backdrop?.let { b ->
            s.addSource(RasterSource("$RADAR-sb", TileSet("2.2.0", b).apply { maxZoom = RadarSources.WORLD_CLOUDS.maxZoom; attribution = r.credit }, r.tileSize))
            s.addLayerBelow(RasterLayer("$RADAR-lb", "$RADAR-sb").withProperties(PropertyFactory.rasterOpacity(PRELOAD),
                PropertyFactory.rasterFadeDuration(0f), PropertyFactory.rasterResampling("linear")).apply { rasterOpacityTransition = TransitionOptions(0, 0) }, MapStyle.BELOW)
        }
        r.frames.forEachIndexed { i, fr ->
            val tiles = TileSet("2.2.0", fr.tiles).apply { maxZoom = r.maxZoom; attribution = r.credit }
            s.addSource(RasterSource("$RADAR-s$i", tiles, r.tileSize))
            s.addLayerBelow(RasterLayer("$RADAR-l$i", "$RADAR-s$i").withProperties(PropertyFactory.rasterOpacity(PRELOAD),
                PropertyFactory.rasterFadeDuration(0f), PropertyFactory.rasterResampling("linear"))
                .apply { rasterOpacityTransition = TransitionOptions(0, 0) }, MapStyle.BELOW)
        }
    }
    LaunchedEffect(style, seen, seenFrame) {
        val s = style ?: return@LaunchedEffect; val r = seen ?: return@LaunchedEffect
        for (i in r.frames.indices) s.getLayer("$RADAR-l$i")?.setProperties(PropertyFactory.rasterOpacity(if (i == seenFrame) SEEN_OPACITY else PRELOAD))
        s.getLayer("$RADAR-lb")?.setProperties(PropertyFactory.rasterOpacity(if (seenFrame >= 0) SEEN_OPACITY else PRELOAD))
    }

    // ---- Play: the part the moment is in, round and round (MapTimeline.next); each forecast hour waits for its picture.
    LaunchedEffect(playing, timeline, shown, layer) {
        if (!playing) return@LaunchedEffect
        while (true) {
            val i = timeline.indexOf(chosen)
            val st = timeline.steps[i]
            val nx = timeline.steps[timeline.next(i)]
            // (The next hour's picture is painted while this one is shown.)
            if (!nx.seen) shown?.let { g -> pictures.prepare(g, layer, nx.time) }
            delay(if (st.seen) SEEN_STEP_MS else FORECAST_STEP_MS)
            if (!st.seen) withTimeoutOrNull(2_000) { snapshotFlow { drawnTime }.first { it == st.time } }
            chosen = nx.time
        }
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
                i.getStringExtra("layer")?.let { n -> MapLayer.entries.firstOrNull { it.name == n }?.let { l -> playing = false; if ((chosen ?: 0L) <= openedAt) chosen = null; layer = l } }
                if (i.hasExtra("hours")) chosen = openedAt / 3600 * 3600 + i.getIntExtra("hours", 0) * 3600L
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(context, r, android.content.IntentFilter("com.noor.smartwatch.debug.MAP"), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(r) } }
    }

    BackHandler(enabled = sheetOpen) { sheetOpen = false }

    Box(Modifier.fillMaxSize().background(Color(0xFF141E30)).onSizeChanged { screen = it }) {
        AndroidView({ mapView }, Modifier.fillMaxSize())

        // ---- The wind's streaks (the wind layer, forecast steps), the place of the prayer times, the place touched.
        WindStreaks(grid, { view }, grid?.hourIndex(forecastTime ?: openedAt) ?: 0f, layer == MapLayer.WIND && forecastTime != null && !moving, Modifier.fillMaxSize())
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

        // ---- A touch's reading, over the place touched: the forecast at the moment shown (on a picture seen, at Now).
        val pk = picked; val g = grid
        if (pk != null && g != null) {
            val t = forecastTime ?: openedAt
            val caption = stringResource(R.string.wx_map_forecast_for, if (forecastTime == null || index == timeline.nowIndex) stringResource(R.string.wx_now) else dayHour(t, zone, units))
            MapReadout(g, pk.latitude, pk.longitude, g.hourIndex(t), caption, units, onHide = { picked = null },
                Modifier.offset {
                    val v = view ?: return@offset IntOffset(-10_000, 0)
                    val p = screenOf(v, screen.width.toFloat(), screen.height.toFloat(), pk.latitude, pk.longitude) ?: return@offset IntOffset(-10_000, 0)
                    readoutOffset(p.x, p.y, screen.width.toFloat(), 220.dp.toPx(), 150.dp.toPx(), topInset + 64.dp.toPx())
                })
        }

        MapTopBar(layer, onClose = onClose, onLayers = { sheetOpen = true },
            onHere = { map?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(point.latitude, point.longitude)), 600) })

        // ---- The card: the moment, what the picture is, the value at the place, play and the time bar, the key, credits.
        val seenWord = seen?.let { stringResource(if (it.kind == Radar.Kind.SATELLITE) R.string.wx_map_satellite else R.string.wx_map_radar) }
        val seenLabel = stringResource(if (layer == MapLayer.CLOUDS) R.string.wx_map_clouds_seen
            else if (seen?.kind == Radar.Kind.SATELLITE) R.string.wx_map_sat_seen else R.string.wx_map_radar_seen)
        val forecastLabel = stringResource(when (layer) { MapLayer.RAIN -> R.string.wx_map_rain_forecast; MapLayer.CLOUDS -> R.string.wx_map_clouds_forecast; else -> R.string.wx_map_forecast })
        val atNow = index == timeline.nowIndex
        val near = if (atNow) null else prayers.filter { abs(it.second.epochSecond - step.time) <= 25 * 60 }.minByOrNull { abs(it.second.epochSecond - step.time) }
        val title = when {
            atNow -> stringResource(R.string.wx_now)
            step.seen -> units.time(Instant.ofEpochSecond(step.time), zone)
            else -> dayHour(step.time, zone, units)
        }
        val subtitle = when {
            waitingAtNow || painting -> stringResource(R.string.wx_map_loading)
            near != null -> f.prayerNameShort(near.first, near.second.atZone(zone).toLocalDate()) + " · " + units.time(near.second, zone)
            step.seen && atNow -> seenLabel + " · " + units.time(Instant.ofEpochSecond(step.time), zone)
            step.seen -> seenLabel
            else -> forecastLabel
        }
        val value = if (forecastTime == null) null else (home?.takeIf { !layer.air || it.has(WeatherGrid.Field.DUST) } ?: g)?.let { hg ->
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
        val credits = stringResource(R.string.wx_map_source) + (seen?.let { " " + stringResource(if (layer == MapLayer.CLOUDS) R.string.wx_map_clouds_by else R.string.wx_map_radar_by, it.credit) } ?: "") +
            " " + stringResource(R.string.wx_map_base_credit)
        MapBottomCard(moment, timeline, index, playing, seenWord, prayerTimes, dayMarks,
            legend = { if (layer == MapLayer.RAIN && seen != null && step.seen && seen.scale == null) RadarLegend(seen, units) else Legend(layer, units) },
            credits = credits,
            onPlay = { playing = !playing },
            onNow = { playing = false; chosen = null },
            onPick = { i -> playing = false; chosen = if (i == timeline.nowIndex) null else timeline.steps[i].time },
            modifier = Modifier.align(Alignment.BottomCenter))

        val waiting = (loading || failed) && grid == null || waitingAtNow
        AnimatedVisibility(waiting, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(stringResource(if (failed && grid == null) R.string.wx_map_failed else R.string.wx_map_loading), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Color.White,
                modifier = Modifier.padding(horizontal = 24.dp).clip(CircleShape).background(Panel).padding(horizontal = 16.dp, vertical = 8.dp))
        }

        val seenLayers = buildSet {
            if (radar != null || !radarDone) add(MapLayer.RAIN)
            add(MapLayer.CLOUDS)
        }
        MapLayerSheet(sheetOpen, layer, seenLayers, onPick = { l ->
            sheetOpen = false
            if (l != layer) {
                playing = false
                // (Another layer keeps a forecast hour; a moment in the past becomes Now: MapTimeline.)
                if ((chosen ?: 0L) <= openedAt) chosen = null
                layer = l
            }
        }, onDismiss = { sheetOpen = false })
    }
}

/** A day's short name and the hour, for a forecast step. */
private fun dayHour(t: Long, zone: ZoneId, units: WxUnits): String =
    Instant.ofEpochSecond(t).atZone(zone).dayOfWeek.getDisplayName(DayStyle.SHORT, units.f.locale) + " " + units.time(Instant.ofEpochSecond(t / 900 * 900), zone)

/**
 * (Map round 14) The forecast's pictures painted lately (off the main thread), so that Play and a step back show them at
 * once; [prepare] paints the next one ahead.
 */
private class PictureCache {
    private val kept = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 6
    }
    private fun key(g: WeatherGrid, l: MapLayer, t: Long) = "${System.identityHashCode(g)}:${l.name}:$t"

    suspend fun get(g: WeatherGrid, l: MapLayer, t: Long): Bitmap {
        val k = key(g, l, t)
        synchronized(kept) { kept[k] }?.let { return it }
        val b = withContext(Dispatchers.Default) { MapLayer.paint(g, l, g.hourIndex(t)) }
        synchronized(kept) { kept[k] = b }
        return b
    }

    suspend fun prepare(g: WeatherGrid, l: MapLayer, t: Long) { get(g, l, t) }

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

private const val SRC = "wx-src"
/** (Map round 13) A grid up to this much coarser than a view would be fetched at still serves it (a little zoom asks nothing). */
private const val SERVE_COARSER = 1.6
/** How far about the place (degrees) its own fine points reach: some 50 points, 0.1° apart. */
private const val HOME_REACH = 0.25
private const val RADAR = "wx-radar"
private const val LYR = "wx-layer"
private const val FORECAST_OPACITY = 0.9f
private const val SEEN_OPACITY = 0.85f
/** A hidden frame of the pictures seen: drawn at a thousandth, so that MapLibre loads its tiles before it is shown. */
private const val PRELOAD = 0.001f
/** (Map round 14) How long the map waits for the pictures seen before the layer is the forecast's alone. */
private const val SEEN_WAIT = 8_000L
private const val SEEN_STEP_MS = 550L
private const val FORECAST_STEP_MS = 260L
/** A forecast hour the finger stays on less than this is passed over, not painted. */
private const val PASSING_MS = 60L
/** A picture still being painted after this long is named in the card ("Loading the weather…"). */
private const val PAINTING_SHOWN_MS = 300L

/** A place's point on the screen, for a view [v] drawn over [w]×[h] (Mercator, north up); null off the screen. */
private fun screenOf(v: View, w: Float, h: Float, lat: Double, lon0: Double): Offset? {
    // (Map round 13) The place's longitude taken round the world to the view's (which may run past 180°).
    val lon = lon0 + Math.round(((v.west + v.east) / 2 - lon0) / 360.0) * 360.0
    val x = ((lon - v.west) / (v.east - v.west) * w).toFloat()
    val yN = MapLayer.mercY(v.north); val yS = MapLayer.mercY(v.south)
    val y = ((yN - MapLayer.mercY(lat)) / (yN - yS) * h).toFloat()
    return if (x < -40 || y < -40 || x > w + 40 || y > h + 40) null else Offset(x, y)
}

/**
 * The wind, moving: some two thousand short streaks carried by the grid's wind at the moment shown, each living a few
 * seconds and fading along its tail (Windy's and earth.nullschool's way of showing it). Hidden while the map moves.
 * (Map round 14) The view is read while drawing, not passed in: a move of the map no longer recomposes the screen.
 */
@Composable
private fun WindStreaks(g: WeatherGrid?, view: () -> View?, hour: Float, on: Boolean, modifier: Modifier) {
    if (!on || g == null) return
    val density = LocalDensity.current.density
    val state = remember { StreakState() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(g) { state.reset() }
    LaunchedEffect(Unit) { while (true) withFrameNanos { frame++ } }
    val paint = remember { Paint().apply { color = android.graphics.Color.WHITE; strokeWidth = 1.6f * density; isAntiAlias = true; strokeCap = Paint.Cap.ROUND } }
    Canvas(modifier) {
        frame
        val v = view() ?: return@Canvas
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
    private var lastView: View? = null

    fun reset() { n = 0 }

    private fun spawn(i: Int) {
        val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
        for (k in 0 until T) { xs[i * T + k] = x; ys[i * T + k] = y }
        age[i] = 0; life[i] = 50 + rnd.nextInt(110)
    }

    fun step(g: WeatherGrid, v: View, hour: Float, width: Float, height: Float, k: Float) {
        // (A new view: the streaks start again over it.)
        if (v != lastView) { lastView = v; n = 0 }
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
