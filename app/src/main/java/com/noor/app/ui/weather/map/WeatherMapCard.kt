package com.noor.app.ui.weather.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.withStarted
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.ImageSource
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt

/** The zoom the card shows the region at (a few hundred kilometres around the place). */
private const val CARD_ZOOM = 5.6
/** How long after a failure the card asks for its picture again. */
private const val CARD_AGAIN_MS = 60_000L

/**
 * (0.36) The map's card on the weather page (Apple's and Samsung's): a still picture of the region around the place,
 * now, with rain on it if any falls in the coming hours and the temperature otherwise, the place marked; a touch opens
 * the weather map.
 */
@Composable
fun WeatherMapCard(point: GeoPoint, units: WxUnits, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lang = units.f.lang
    // (26 December 2026) What it shows, the newest last: each comes softly over what stood there, which goes once it is covered. The weather's
    // colours first, as soon as they are there; the whole map when its ground has come. (It was an empty dark box until all of it had come.)
    val sheets = remember(point) { mutableStateListOf<CardSheet>() }
    // (What could not be had: the ground under the weather, or the weather itself.)
    var missing by remember(point) { mutableStateOf<MapStatus?>(null) }
    val motion = LocalAmbientMotion.current
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf(MapLayer.TEMP) }
    val shape = RoundedCornerShape(26.dp)
    // (Map round 17) The map's lists (the world forecast's hours, the pictures seen of rain and clouds) asked for now, so
    // that the map, opened from here, has them at once. The same services the map asks; each list kept a while.
    // (26 December 2026) Once someone goes down the page, not before: most openings never come to the card, and each of them asked
    // OpenFreeMap for its map and the forecast's services for theirs. (Only once it was seen, it was an empty box on arrival.)
    var wanted by remember(point) { mutableStateOf(false) }
    val down = com.noor.app.ui.weather.LocalWxScroll.current
    val lowest = remember(point) { intArrayOf(Int.MAX_VALUE) }
    LaunchedEffect(point, wanted) { if (wanted) { android.util.Log.i("NoorCard", "wanted"); val t = System.nanoTime(); MapPrefetch.lists(context, point); android.util.Log.i("NoorCard", "lists and MapLibre set up on the main thread: ${(System.nanoTime() - t) / 1000} us") } }
    // (The same lit glass as the page's other cards.)
    Column(modifier.onGloballyPositioned { c ->
        // (Another place's page, waiting beside the screen while one swipes, asks nothing.)
        if (!wanted && c.positionInWindow().x + c.size.width / 2f in 0f..c.findRootCoordinates().size.width.toFloat()) {
            val at = down()
            if (at > lowest[0] || !c.boundsInWindow().isEmpty) wanted = true else lowest[0] = at
        }
    }.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x14FFFFFF))))
        .border(0.75.dp, Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x0FFFFFFF))), shape)
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_map_open), onClick = onOpen)) {
        // (Polish hunt, emulator, 21 December 2026) The link goes under the card's name where the two do not fit one line:
        // with large text they ran into each other ("Map · Temperatureweather map ›", Urdu likewise at 2.0).
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.noor.app.ui.weather.GlyphIcon(com.noor.app.ui.weather.Glyph.MAP)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.wx_map_card) + " · " + stringResource(shown.label), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Color(0xB8FFFFFF), maxLines = 1)
            }
            Text(stringResource(R.string.wx_map_open) + " ›", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Color(0xFFF1E1B8))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.6f).padding(start = 10.dp, end = 10.dp, bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Ground)) {
            val wDp = maxWidth.value.toDouble(); val hDp = maxHeight.value.toDouble()
            // (Night hunt, 25 December 2026) The picture is of now: drawn anew once the hour has turned (within a quarter of an hour
            // of it, as the map's own Now moves: [rememberMapNow]), and asked for
            // again a minute after it could not be had, while the page is on the screen. It was drawn once: opened without a
            // connection the card stayed an empty dark box, and a page left open showed the morning's temperatures at night.
            val hour = rememberMapNow(moving = false) / 3600
            var tries by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(point, wDp, hDp, lang, hour, tries, wanted) {
                if (!wanted) return@LaunchedEffect
                // (The view's edges at the card's zoom: the world is 512 × 2^zoom dp across.)
                val world = 512.0 * 2.0.pow(CARD_ZOOM)
                val lonSpan = wDp / world * 360.0
                val my = MapLayer.mercY(point.latitude); val dy = hDp / world * 2 * PI
                val north = MapLayer.latOfMercY(my + dy / 2); val south = MapLayer.latOfMercY(my - dy / 2)
                val r = WeatherGrid.Region.around(south, point.longitude - lonSpan / 2, north, point.longitude + lonSpan / 2)
                val grids = WeatherGrids.of(context)
                fun lay(x: CardSheet) {
                    sheets += x; android.util.Log.i("NoorCard", if (x.whole != null) "laid: the whole map" else "laid: colours of ${x.grid.fetchedAt}")
                    scope.launch {
                        if (motion) x.there.animateTo(1f, tween(CARD_SOFT_MS)) else x.there.snapTo(1f)
                        val under = sheets.indexOf(x); if (under > 0) sheets.removeRange(0, under)
                    }
                }
                suspend fun colours(g: WeatherGrid): CardSheet {
                    val now = g.hourIndex(Instant.now().epochSecond)
                    return withContext(Dispatchers.Default) {
                        // (Rain on the card if any is forecast in the region in the next six hours; the temperature otherwise.)
                        var wet = false
                        for (k in 0..6) for (i in 0 until 12) for (j in 0 until 12) {
                            val v = g.sample(WeatherGrid.Field.RAIN, g.south + (g.north - g.south) * i / 11, g.west + (g.east - g.west) * j / 11, now + k)
                            if (v >= 0.2f) { wet = true; break }
                        }
                        val layer = if (wet) MapLayer.RAIN else MapLayer.TEMP
                        CardSheet(layer, g, hour, MapLayer.paint(g, layer, now))
                    }
                }
                suspend fun againLater() { kotlinx.coroutines.delay(CARD_AGAIN_MS); lifecycle.withStarted { tries++ } }
                // (Nothing on the card yet: what the phone still has of this hour, while the newest is on its way.)
                if (sheets.isEmpty()) grids.onHand(r)?.let { val c = colours(it); shown = c.layer; lay(c) }
                val g = grids.get(r, false); android.util.Log.i("NoorCard", "grid: ${g?.fetchedAt} ${grids.failure}")
                if (g == null) {
                    if (sheets.isEmpty()) missing = if (grids.failure == MapTileLooks.Failure.REFUSED) MapStatus.BUSY else MapStatus.OFFLINE
                    againLater(); return@LaunchedEffect
                }
                val sky = colours(g); val layer = sky.layer; val field = sky.field
                shown = layer; cardLayer = layer
                // (A whole map of the hour before stays until this hour's is drawn: its coasts would go and come again.)
                if (sheets.lastOrNull()?.let { it.whole != null || it.of == sky.of } != true) lay(sky)
                if (missing != MapStatus.GROUND) missing = null
                // (The weather's picture goes into the style as a file: MapLibre's snapshotter cannot take a picture added
                // to its style in code; it stopped the app on the emulator, 9 December.)
                val file = withContext(Dispatchers.IO) {
                    val dir = java.io.File(context.cacheDir, "wx-card").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    java.io.File(dir, "${g.fetchedAt}_${layer.name}.png").also { out -> out.outputStream().use { field.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
                }
                val style = MapStyle.json(lang, MapStyle.Overlay("file://" + file.absolutePath, g.west, MapLayer.northOf(g), g.east, MapLayer.southOf(g)),
                    clearAt = point.longitude to point.latitude)
                android.util.Log.i("NoorCard", "file written, the ground is asked for")
                val drawn = CardMap.draw(context, point, wDp.toInt().coerceAtLeast(64), hDp.toInt().coerceAtLeast(64), density, style)
                if (drawn != null) { lay(sky.with(drawn)); missing = null; return@LaunchedEffect }
                // (Without its ground the weather of now stands alone, also over the whole map of an hour gone by.)
                if (sheets.lastOrNull()?.whole != null) lay(sky)
                missing = MapStatus.GROUND; android.util.Log.i("NoorCard", "no ground")
                againLater()
            }
            for (x in sheets) key(x) {
                val soft = Modifier.fillMaxSize().graphicsLayer { alpha = x.there.value }
                if (x.whole != null) Image(x.whole, null, soft, contentScale = ContentScale.Crop) else Canvas(soft) { drawColours(x, point) }
            }
            // (The place of the prayer times, in the middle, as on the map.)
            Canvas(Modifier.align(Alignment.Center).size(28.dp)) {
                drawCircle(Color(0x553D9BE0), size.minDimension / 2)
                drawCircle(Color.White, 7.dp.toPx())
                drawCircle(Color(0xFF2F7BEA), 5.dp.toPx())
            }
            CardWord(missing)
        }
    }
}

/** What the card could not have, small at its foot. (The words stay as they are while they fade.) */
@Composable
private fun BoxScope.CardWord(missing: MapStatus?) {
    val said = remember { arrayOf(MapStatus.GROUND) }
    if (missing != null) said[0] = missing
    // (Nearer to the foot with large text: three lines on the smallest phone reached up over the place.)
    val foot = if (LocalDensity.current.fontScale > 1.15f) 6.dp else 12.dp
    AnimatedVisibility(missing != null, Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = foot), enter = fadeIn(tween(CARD_SOFT_MS)), exit = fadeOut(tween(CARD_SOFT_MS))) {
        MapWord(stringResource(when (said[0]) { MapStatus.BUSY -> R.string.wx_busy; MapStatus.GROUND -> R.string.wx_map_no_ground; else -> R.string.wx_map_failed }),
            RoundedCornerShape(18.dp), k = CARD_WORD, lines = Int.MAX_VALUE)
    }
}

/** How long a new picture takes to come over the last. */
private const val CARD_SOFT_MS = 300
/** The card's words against the big map's: 11.5 sp, the size of the page's other small words. */
private const val CARD_WORD = 11.5f / 14f

/** A picture on the card: the weather's colours ([field]) of [grid] at [hour] alone, or all of the map ([whole]) with them in it. */
private class CardSheet(val layer: MapLayer, val grid: WeatherGrid, val hour: Long, val field: android.graphics.Bitmap, val whole: ImageBitmap? = null) {
    /** How much of it has come, 0 to 1. */
    val there = Animatable(0f)
    /** Which weather it shows. */
    val of get() = Triple(grid.fetchedAt, hour, layer)
    val colours = field.asImageBitmap()
    fun with(map: ImageBitmap) = CardSheet(layer, grid, hour, field, map)
}

/** The weather's colours over the bare ground, where the whole map will have them: the same view round [point], the same projection, the same strength. */
private fun DrawScope.drawColours(x: CardSheet, point: GeoPoint) {
    drawRect(Ground)
    val g = x.grid; val world = 512.0 * 2.0.pow(CARD_ZOOM) * density
    val lon = g.wrapLon(point.longitude); val y0 = MapLayer.mercY(point.latitude)
    fun px(l: Double) = (size.width / 2 + (l - lon) / 360.0 * world).roundToInt()
    fun py(lat: Double) = (size.height / 2 - (MapLayer.mercY(lat) - y0) / (2 * PI) * world).roundToInt()
    val top = py(MapLayer.northOf(g)); val foot = py(MapLayer.southOf(g))
    // (Beside it the same a whole turn of the Earth away: a grid of all the world ends at 180 degrees, the view may not.)
    for (turn in -1..1) {
        val from = px(g.west + 360.0 * turn); val to = px(g.east + 360.0 * turn)
        if (to > 0 && from < size.width) drawImage(x.colours, dstOffset = IntOffset(from, top), dstSize = IntSize(to - from, foot - top), alpha = MapStyle.OVERLAY, filterQuality = FilterQuality.Low)
    }
}
/** The ground's colour under the map ([MapStyle]'s background). */
private val Ground = Color(0xFF141E30)

/** All of the card's map (the ground, the weather in it, the names), drawn by MapLibre. */
internal object CardMap {
    /** The still map of [style] around a place, so many dp wide and high; null when it could not be had. (Tests put their own here.) */
    @Volatile var draw: suspend (android.content.Context, GeoPoint, Int, Int, Float, String) -> ImageBitmap? = ::drawn

    private suspend fun drawn(context: android.content.Context, point: GeoPoint, w: Int, h: Int, density: Float, style: String): ImageBitmap? {
        val t0 = System.nanoTime(); MapLibre.getInstance(context); val t1 = System.nanoTime()
        val opts = MapSnapshotter.Options(w, h).withPixelRatio(density).withLogo(false)
            .withCameraPosition(CameraPosition.Builder().target(LatLng(point.latitude, point.longitude)).zoom(CARD_ZOOM).build())
            .withStyleBuilder(Style.Builder().fromJson(style))
        return runCatching {
            suspendCancellableCoroutine<ImageBitmap?> { cont ->
                val t2 = System.nanoTime(); val snap = MapSnapshotter(context, opts); val t3 = System.nanoTime()
                cont.invokeOnCancellation { snap.cancel() }
                snap.start({ s -> if (cont.isActive) cont.resume(s.bitmap.asImageBitmap()) }, { e -> android.util.Log.i("NoorCard", "MapLibre: $e"); if (cont.isActive) cont.resume(null) })
                android.util.Log.i("NoorCard", "on the main thread: getInstance ${(t1 - t0) / 1000} us, style and options ${(t2 - t1) / 1000}, snapshotter ${(t3 - t2) / 1000}, start ${(System.nanoTime() - t3) / 1000}")
            }
        }.getOrNull()
    }
}

/** (Map round 15) The layer the card last showed: the map opens on it, so the card's "Map · Temperature" opens temperature. */
@Volatile internal var cardLayer: MapLayer = MapLayer.TEMP
