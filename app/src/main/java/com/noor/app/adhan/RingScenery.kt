package com.noor.app.adhan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.sky.Biome
import com.noor.app.sky.RealSky
import com.noor.app.sky.RealSkyBridge
import com.noor.app.sky.RealSkyLayer
import com.noor.app.sky.RealSkySetup
import com.noor.app.sky.SkyLevel
import com.noor.app.sky.SkyLevels
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.today.LivingSky
import com.noor.app.ui.today.OpeningSky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.terrainFor
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * (0.37, the owner on the first draft: "why does the screen still look so bland and empty and dead") The ringing screen's
 * scene: the home screen's own sky and scenery (the user's, at the graphics level the home screen uses: the real sky where
 * the phone runs it, else the 0.9 sky, else the simplest), the whole screen behind the words, at the prayer's moment at the
 * user's place: the dawn light coming up at Fajr, the high Sun at Dhuhr, the long warm light at Asr, the Sun going down
 * into a burning sky at Maghrib, night, stars and the Moon at Isha. Clouds drift, stars twinkle: the renderer's own life.
 *
 * As the screen opens the scene comes in from the night's glass ([opening], 0..1: the home screen's own opening, which also
 * lets the clouds run and settle) while the sky runs through the last minutes up to the moment ([RUN_MIN]): at Maghrib
 * the Sun is seen going down, at Fajr the light is seen coming. Without animations: the moment itself, still.
 *
 * [horizon]: where the land's edge stands, as a part of the screen's height (the ringing screen's foot stands on it).
 */
@Composable
internal fun RingScenery(at: Instant, point: GeoPoint, zone: ZoneId, scenery: Scenery, graphics: SkyGraphics, hijriAdjust: Int,
                         horizon: Float, opening: () -> Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val motion = LocalAmbientMotion.current
    val level = SkyLevels.resolve(context, graphics)
    val real = level == SkyLevel.HIGH && RealSky.usable(context, graphics) && RealSky.unusable.intValue == 0
    val simple = level == SkyLevel.LOW
    val date = at.atZone(zone).toLocalDate()
    val path = remember(date, point, zone) { SunPaths.of(date, point, zone) }
    val minute = remember(at) { Instant.ofEpochSecond(at.epochSecond / 60 * 60) }
    val scene = remember(path, minute, scenery, point, hijriAdjust) {
        val seed = (point.latitude * 1000).roundToLong() * 7919L + (point.longitude * 1000).roundToLong()
        SkyScene(path, emptyList(), minute, null, hijriDay = HijriDate.of(date, hijriAdjust).day, southernHemisphere = point.latitude < 0,
            terrain = terrainFor(scenery), seed = seed * 1_000_003L + date.toEpochDay(), landSeed = seed,
            latitude = point.latitude, longitude = point.longitude)
    }
    // The last minutes before the moment, run through as the screen opens.
    val end = path.fraction(at).coerceIn(0.0, 1.0).toFloat()
    val start = path.fraction(at.minusSeconds(RUN_MIN * 60L)).coerceIn(0.0, 1.0).toFloat()
    val shown = remember { Animatable(if (motion) start else end) }
    LaunchedEffect(end) { if (motion) shown.animateTo(end, tween(RUN_MS, easing = OpeningSky.Ease)) else shown.snapTo(end) }
    val layout = remember(horizon) {
        SceneLayout(cloudTop = 0.10f, arcTop = 0.16f, horizon = horizon.coerceIn(0.45f, 0.9f), ground = (horizon + 0.22f).coerceAtMost(0.98f))
    }
    val bridge = remember { RealSkyBridge() }
    val density = LocalDensity.current
    Box(modifier.clearAndSetSemantics { }) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val radius = with(density) { 28.dp.toPx() }
            val setup = if (real) remember(bridge, scenery, w, h) {
                // (No glass under the sky here: its top is under the screen's foot.)
                RealSkySetup(bridge, Biome.of(scenery), w, h, h + radius * 4f, radius, false, floatArrayOf(PAGE.red, PAGE.green, PAGE.blue))
            } else null
            if (setup != null) {
                // (0.37 review of the second draft: a real Adhan mostly rings in a process just started, where the real
                // sky needs a moment for its first picture.) Until it has one, the ringing screen's own sky of the moment
                // shows through (drawn at once, under this); the live scene comes over it as soon as it is there.
                val reveal = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    val began = kotlinx.coroutines.withTimeoutOrNull(500) { snapshotFlow { RealSky.waitingForPicture.value }.first { it } }
                    if (began != null) kotlinx.coroutines.withTimeoutOrNull(8000) { snapshotFlow { RealSky.waitingForPicture.value }.first { !it } }
                    // (A few of its first frames, which come in out of the page's colour, then the scene over the sky.)
                    kotlinx.coroutines.delay(260)
                    reveal.animateTo(1f, tween(if (motion) 900 else 0))
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }) {
                    RealSkyLayer(Modifier.fillMaxSize()) { bridge.frame.value?.invoke() }
                }
            }
            LivingSky(scene, layout, display = shown.value.toDouble(), scrubbing = false, page = PAGE, description = "",
                modifier = Modifier.fillMaxSize(), opening = opening, real = setup, simple = simple, pathShown = false)
        }
    }
}

/** How many minutes of the sky the screen's opening runs through, and in how long. */
private const val RUN_MIN = 18
private const val RUN_MS = 3200
/** The page the scene comes in from: the night's own blue (the window's dark, then the sky). */
private val PAGE = Color(0xFF0B1426)
