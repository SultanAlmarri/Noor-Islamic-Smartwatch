package com.noor.wear.ui

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import com.noor.prayer.Prayer
import com.noor.prayer.sky.SkyPalette
import java.time.Duration
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin

/**
 * 0.38: what moves in the watch's app, and when:
 * - the ring draws itself to now when the app is opened;
 * - the ring and the words pass on when a prayer comes in while the page is looked at;
 * - the light goes once through the signs of the day's times when they are first turned to;
 * - the sky stands back as the page is turned away with the crown;
 * - a bead goes over the thread at each count of the tasbih.
 * Each ends by itself; at rest nothing is drawn again. With Android's animations off or the battery saver on ([on] false)
 * every page is finished and still from its first frame.
 */
@Stable
internal class Alive {
    /** Whether anything may move: read again at each opening. */
    var on by mutableStateOf(false)
    /** Counts the openings: the app come to the front, not a page of it come back to. */
    var openings by mutableIntStateOf(0)
    /** The opening whose entrance has been shown already. */
    var shown = 0
}

/** Without [aliveApp] around it (a test, a preview) a page is at rest. */
internal val LocalAlive = staticCompositionLocalOf { Alive() }

/** The app's own [Alive], that follows its openings. */
@Composable
internal fun aliveApp(): Alive {
    val alive = remember { Alive() }
    val context = LocalContext.current
    LifecycleStartEffect(Unit) {
        alive.on = ValueAnimator.areAnimatorsEnabled() && context.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true
        alive.openings++
        onStopOrDispose { }
    }
    return alive
}

/** Quick away, slow to its place; no bounce. */
internal val Settle = CubicBezierEasing(0.16f, 0.84f, 0.28f, 1f)

/** 0 to 1 once at each opening of the app, in [ms] (1 at rest). Read it while drawing, not while composing. */
@Composable
internal fun rememberEntrance(ms: Int = 400): Animatable<Float, *> {
    val alive = LocalAlive.current
    val entrance = remember { Animatable(if (alive.on && alive.shown != alive.openings) 0f else 1f) }
    LaunchedEffect(alive.openings) {
        if (!alive.on || alive.shown == alive.openings) { entrance.snapTo(1f); return@LaunchedEffect }
        alive.shown = alive.openings
        entrance.snapTo(0f)
        // (The first picture stands before anything moves: a start still at work would swallow the movement.)
        withFrameNanos { }; withFrameNanos { }
        entrance.animateTo(1f, tween(ms, easing = Settle))
    }
    return entrance
}

/** 0 to 1 once at each opening, when the day's times are first turned to ([away]): the light goes through their signs. */
@Composable
internal fun rememberDayLight(away: Boolean): Animatable<Float, *> {
    val alive = LocalAlive.current
    val light = remember(alive.openings) { Animatable(if (alive.on) 0f else 1f) }
    LaunchedEffect(light, away) { if (away && light.value < 1f) light.animateTo(1f, tween(420, easing = LinearEasing)) }
    return light
}

/**
 * 0 to 1 when a time of prayer comes in while the page is looked at ([at]: the time that has just begun; not when the page
 * is opened later, nor when the place or the settings change it), else 1. Read it while drawing.
 */
@Composable
internal fun rememberPassing(at: Instant?, now: () -> Instant): Animatable<Float, *> {
    val alive = LocalAlive.current
    val seen = remember { arrayOfNulls<Instant>(1) }
    val passing = remember(at) {
        val before = seen[0]; seen[0] = at
        val comes = alive.on && before != null && at != null && at > before && Duration.between(at, now()).seconds in 0..59
        Animatable(if (comes) 0f else 1f)
    }
    LaunchedEffect(passing) { if (passing.value < 1f) passing.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    return passing
}

/**
 * The sign of a time of prayer: a small round window on the sky as it is then, in the app's own sky colours
 * ([SkyPalette]). Fajr: the band of light and the last star; Shuruq: the Sun coming over the land; Dhuhr: at its height;
 * Asr: lower, the light long; Maghrib: going down; Isha: the crescent and the stars. [arrived] 0..1: how far the Sun or
 * Moon has come to its place.
 */
@Composable
internal fun PrayerSky(p: Prayer, modifier: Modifier = Modifier, alpha: Float = 1f, arrived: () -> Float = { 1f }) {
    val sky = remember(p) { PrayerSkies.of(p) }
    val land = remember { Path() }; val round = remember { Path() }; val crescent = remember { Path() }; val bite = remember { Path() }
    Canvas(modifier) { with(sky) { paint(land, round, crescent, bite, alpha, arrived()) } }
}

internal object PrayerSkies {
    private val all: Map<Prayer, PrayerSkyOf> = Prayer.entries.associateWith { p ->
        when (p) {
            Prayer.FAJR -> PrayerSkyOf(p, -7.0, false, 0f, 0f)
            Prayer.SHURUQ -> PrayerSkyOf(p, 1.0, false, 0.50f, 0.68f)
            Prayer.DHUHR -> PrayerSkyOf(p, 60.0, false, 0.50f, 0.32f)
            Prayer.ASR -> PrayerSkyOf(p, 13.0, true, 0.70f, 0.46f)
            Prayer.MAGHRIB -> PrayerSkyOf(p, -1.0, true, 0.50f, 0.74f)
            Prayer.ISHA -> PrayerSkyOf(p, -17.0, true, 0.52f, 0.40f)
        }
    }
    fun of(p: Prayer): PrayerSkyOf = all.getValue(p)
}

/** One [PrayerSky]: the Sun's height, morning or [evening], and where the Sun or Moon stands (parts of the round window). */
internal class PrayerSkyOf(private val p: Prayer, elevation: Double, private val evening: Boolean, private val x: Float, private val y: Float) {
    private val c = SkyPalette.colors(elevation, evening)
    private val top = Color(c.zenith); private val mid = Color(c.mid); private val low = Color(c.horizon)
    private val ground = Color(SkyPalette.mix(c.horizon, 0xFF05070C.toInt(), 0.78f))

    fun DrawScope.paint(land: Path, round: Path, crescent: Path, bite: Path, alpha: Float, arrived: Float) {
        val d = size.minDimension; val r = d / 2f
        round.rewind(); round.addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, Size(d, d)))
        clipPath(round) {
            val foot = 0.76f * d
            drawRect(Brush.verticalGradient(0f to top, 0.45f to mid, 1f to low, startY = 0f, endY = foot), alpha = alpha)
            when (p) {
                // The light before the Sun: a band low over the land.
                Prayer.FAJR -> {
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xFFF0B48C), 1f to Color(0xFFFFE3BE), startY = foot - 0.36f * d * arrived, endY = foot),
                        topLeft = Offset(0f, foot - 0.36f * d * arrived), size = Size(d, 0.36f * d * arrived + 1f), alpha = alpha * (0.35f + 0.6f * arrived))
                    drawCircle(Color.White, 0.045f * d, Offset(0.68f * d, 0.24f * d), alpha = alpha * 0.95f)
                }
                Prayer.ISHA -> {
                    val at = Offset(x * d, (y + 0.22f * (1f - arrived)) * d); val m = 0.235f * d
                    crescent.rewind(); crescent.addOval(androidx.compose.ui.geometry.Rect(at, m))
                    bite.rewind(); bite.addOval(androidx.compose.ui.geometry.Rect(at + Offset(-0.42f * m, -0.30f * m), 0.92f * m))
                    crescent.op(crescent, bite, androidx.compose.ui.graphics.PathOperation.Difference)
                    drawPath(crescent, Color(0xFFFFF1CF), alpha = alpha)
                    drawCircle(Color.White, 0.035f * d, Offset(0.24f * d, 0.42f * d), alpha = alpha * 0.85f)
                    drawCircle(Color.White, 0.028f * d, Offset(0.33f * d, 0.20f * d), alpha = alpha * 0.7f)
                }
                else -> {
                    val rises = p == Prayer.SHURUQ || p == Prayer.DHUHR
                    val at = Offset(x * d, (y + (if (rises) 0.26f else -0.26f) * (1f - arrived)) * d)
                    val sun = if (p == Prayer.SHURUQ || p == Prayer.MAGHRIB) Color(0xFFFFD79A) else Color(0xFFFFF6DC)
                    val glow = if (evening || p == Prayer.SHURUQ) Color(0xFFFFB56B) else Color(0xFFFFF3CF)
                    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.75f), Color.Transparent), at, 0.52f * d), 0.52f * d, at, alpha = alpha, blendMode = BlendMode.Screen)
                    drawCircle(sun, (if (p == Prayer.DHUHR) 0.165f else 0.19f) * d, at, alpha = alpha)
                }
            }
            land.rewind(); land.moveTo(0f, 0.80f * d)
            land.cubicTo(0.24f * d, 0.70f * d, 0.44f * d, 0.72f * d, 0.60f * d, 0.78f * d)
            land.cubicTo(0.76f * d, 0.83f * d, 0.88f * d, 0.80f * d, d, 0.75f * d)
            land.lineTo(d, d); land.lineTo(0f, d); land.close()
            drawPath(land, ground, alpha = alpha)
        }
    }
}

/**
 * The counter's ring as a string of beads: the thread round the edge from one side of the clock to the other, the beads
 * said (gold) at its beginning, those to come at its end, and a little free thread between them. Counting takes one bead
 * over the free thread. [said]: how many have gone over, with the part of the one on its way; [turned] 1..0: a new phrase,
 * the whole string goes back.
 */
internal fun DrawScope.beads(n: Int, said: Float, turned: Float, stroke: Float, gapDeg: Float) {
    val d = size.minDimension - stroke; val r = d / 2f
    val start = -90f + gapDeg / 2f; val sweep = 360f - gapDeg
    val pitchMost = Math.toDegrees((stroke * 1.12f / r).toDouble()).toFloat()
    val free = (pitchMost * 2.2f).coerceIn(9f, 16f)
    val pitch = (sweep - free) / n
    val size = minOf(stroke, Math.toRadians(pitch.toDouble()).toFloat() * r * 0.84f) / 2f
    val thread = Color.White.copy(alpha = 0.16f)
    drawArc(thread, start, sweep, false, Offset((this.size.width - d) / 2f, (this.size.height - d) / 2f), Size(d, d), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 0.16f))
    /** Where bead [i] is when it has gone [over]: 0 to come, 1 said. */
    fun at(i: Int, over: Float): Offset {
        val a = Math.toRadians((start + (i + 0.5f) * pitch + free * (1f - over)).toDouble())
        return Offset(this.size.width / 2f + (r * cos(a)).toFloat(), this.size.height / 2f + (r * sin(a)).toFloat())
    }
    // (All the beads that stand alike in one stroke: a hundred of them are three strokes, not two hundred.)
    fun row(beads: IntRange, over: Float) {
        if (beads.isEmpty()) return
        val wide = 2f * size * (1f + 0.18f * (1f - kotlin.math.abs(2f * over - 1f))); val places = beads.map { at(it, over) }
        drawPoints(places, PointMode.Points, androidx.compose.ui.graphics.lerp(Color(0xFF55565C), Gold, over), wide, StrokeCap.Round)
        if (over > 0f && size > 2f) drawPoints(places.map { it + Offset(-size * 0.28f, -size * 0.32f) }, PointMode.Points, Color.White, size * 0.60f, StrokeCap.Round, alpha = 0.55f * over)
    }
    val whole = said.toInt().coerceIn(0, n); val way = if (whole < n) said - whole else 0f
    row(0 until whole, 1f)
    // (A string going back: all were said, and are to come again.)
    if (way > turned) { row(whole..whole, way); row(whole + 1 until n, turned) } else row(whole until n, turned)
}
