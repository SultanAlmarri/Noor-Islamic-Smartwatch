package com.noor.app.ui.adhan

import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.noor.app.adhan.RingPlace
import com.noor.app.adhan.RingSkyPlan
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.today.Atmosphere
import com.noor.app.ui.today.BrushMemo
import com.noor.app.ui.today.Light
import com.noor.app.ui.today.LoadMoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.NightSky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SimpleLand
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyMoon
import com.noor.app.ui.today.SkyMoonPainter
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.SunSink
import com.noor.app.ui.today.drawMoon
import com.noor.app.ui.today.lightAt
import com.noor.app.ui.today.sunDiscShown
import com.noor.app.ui.today.sunGlowShown
import com.noor.app.ui.today.terrainFor
import com.noor.app.ui.theme.Sky
import com.noor.prayer.HijriDate
import com.noor.prayer.astro.Moon
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * (25 December 2026, "make it more alive") An alarm's own sky: the sky over the user's place at the moment it rings. In the
 * editor it turns with the wheels: night, the first light, the Sun up, noon, the long light, dusk, the stars.
 *
 * It is Minhad's own sky, nothing of a second kind: the air's colours are [Atmosphere]'s (with its limit for white words),
 * the Sun and the Moon stand where the home screen's stand ([SkyLook], [MoonLook]), the stars are the catalogue's at their
 * places over that town at that minute ([NightSky]), the land is the user's scenery as the low graphics draw it
 * ([SimpleLand]). No clouds: no one knows that day's.
 *
 * What a frame costs: the air, the places and the stars are worked out off the main thread, one moment at a time, the
 * newest asked for; the frame draws one small picture stretched, a few paths and points. At rest nothing is drawn again.
 */
internal object AlarmSky {
    /**
     * The window's heights (dp). The words stand at its top, in the darkest of the sky, and the Sun and the Moon pass under
     * them: neither ever stands behind a letter. (First tried with the words in the middle and the arch round them: at 9
     * o'clock the Sun stood in the tail of the 9, the full Moon behind the figures left 1.3:1. AlarmSkyReadableTest.)
     */
    const val TOP = 20f
    /** Under the words: air, the noon Sun ([ARC]), the horizon ([HORIZON]) and the land down to the window's foot. */
    const val BELOW = 100f
    private const val ARC = 24f
    private const val HORIZON = 74f
    /** The Moon at the zenith (the winter's full Moon stands higher than the noon Sun): this far under the words. */
    private const val ZENITH = 12f

    fun layout(h: Float, density: Float): SceneLayout {
        val foot = h - BELOW * density
        return SceneLayout(cloudTop = 0.08f, arcTop = (foot + ARC * density) / h, horizon = (foot + HORIZON * density) / h, ground = 1f)
    }

    /** (Draft) A card of the list: how far the strip goes on under the time's line (dp): 2, the card as high as ever, or 24. */
    var stripFoot = 2f
    /** Under the time's own figures: air to the horizon and the land's foot (dp). */
    val STRIP_BELOW get() = if (stripFoot > 6f) 24f else 11f
    private val STRIP_LAND get() = if (stripFoot > 6f) 13f else 8f
    fun stripLayout(h: Float, density: Float) = SceneLayout(cloudTop = 0.08f, arcTop = 0.12f, horizon = (h - STRIP_LAND * density) / h, ground = 1f)

    /** Where a Moon drawn at [y] by the home screen's map stands here: the heights the Sun does not reach end at [ZENITH]. */
    fun moonY(y: Float, arcTopY: Float, density: Float): Float {
        if (y >= arcTopY) return y
        val room = (ARC - ZENITH) * density
        return arcTopY - (arcTopY - y) / (0.70f * arcTopY) * room
    }
    /**
     * How the air's heights fill the window: by day as on the home screen ([SkyView.altitudeAt]). This sky is two thirds as high
     * as the home screen's, and by the same share dawn's and dusk's orange was a hard stripe: with the Sun low, the colours
     * between the glow on the horizon and the violet above (2 to 11 degrees) get about as many dp as they have there, the glow
     * itself no more than its own (measured against the home screen at the same minutes, 25 December 2026).
     */
    fun airAltitude(y: Float, horizonY: Float, elevation: Double): Double {
        val t = ((horizonY - y) / horizonY).toDouble().coerceIn(0.0, 1.0); val low = lowSun(elevation)
        return SkyView.ALT_TOP * (low * (0.32 * t + 0.68 * t * t * t) + (1 - low) * t.pow(1.25))
    }
    /** 1 with the Sun low or down, 0 from 20 degrees up, evenly between. */
    fun lowSun(elevation: Double): Float = 1f - SkyLook.smooth(6f, 20f, elevation.toFloat())
    /** How much greyer the air is made at [share] of the sky's height over the horizon, so the wider colours are not louder too. */
    fun mute(share: Float, elevation: Double): Float = 0.22f * lowSun(elevation) * (1f - SkyLook.smooth(0f, 0.35f, share))

    /** The soft shade under the words, as on the home screen's sky. */
    val WordShade = Shadow(Color(0x59081530), Offset(0f, 1.5f), 10f)

    /** The day over [place] on [date], as the home screen's scene has it. */
    fun scene(place: RingPlace, date: LocalDate): SkyScene {
        val path = SunPaths.of(date, place.point, place.zone)
        return SkyScene(path, RingSkyPlan.sunEvents(path, date, place.zone), path.start.plusSeconds(12 * 3600L), null,
            hijriDay = HijriDate.of(date, place.hijriAdjust).day, southernHemisphere = place.point.latitude < 0,
            terrain = terrainFor(place.scenery), seed = place.landSeed * 1_000_003L + date.toEpochDay(), landSeed = place.landSeed,
            latitude = place.point.latitude, longitude = place.point.longitude)
    }

    /** From [from] (days, unwound) to the time of day [to] (0..1), the shorter way round the clock. */
    fun shortWay(from: Double, to: Double): Double {
        var d = (to - from) % 1.0
        if (d > 0.5) d -= 1.0
        if (d < -0.5) d += 1.0
        return from + d
    }
}

/**
 * The moment an alarm's sky shows, travelling to the one it is to show: along the time, the shorter way round the clock, as a
 * weight on a spring that arrives without a bounce (some 400 ms); a new moment asked for on the way carries its speed on.
 *
 * [turn]: days since the midnight that began [first]; its fraction is the time of day. The date is apart ([shift], whole days
 * at rest): from tonight's Isha to tomorrow's Fajr the hours go the short way while the date, by which the Moon stands, goes
 * its own.
 */
@Stable
internal class SkyTravel(private val place: RingPlace, at: Instant) {
    private val first: LocalDate = at.atZone(place.zone).toLocalDate()
    /** The day whose Sun and land are drawn. */
    var scene by mutableStateOf(AlarmSky.scene(place, first))
        private set
    private val hours = Animatable(turnOf(at, scene).toFloat(), 1e-6f)
    private val date = Animatable(0f, 1e-4f)
    private var goal = hours.value.toDouble()

    val turn: Double get() = hours.value.toDouble()
    val shift: Double get() = date.value.toDouble()

    private fun turnOf(at: Instant, s: SkyScene) = ChronoUnit.DAYS.between(first, s.path.date) + s.path.fraction(at)

    /** Goes to [at]; at once where nothing may move. */
    suspend fun go(at: Instant, motion: Boolean) {
        val day = at.atZone(place.zone).toLocalDate()
        val s = if (day == scene.path.date) scene else withContext(Dispatchers.Default) { AlarmSky.scene(place, day) }
        scene = s
        val to = turnOf(at, s)
        goal = if (motion) AlarmSky.shortWay(turn, to) else to
        val days = to - goal
        if (!motion) { hours.snapTo(goal.toFloat()); date.snapTo(days.toFloat()); return }
        kotlinx.coroutines.coroutineScope {
            launch { date.animateTo(days.toFloat(), spring(1f, STIFFNESS, 1e-4f)) }
            hours.animateTo(goal.toFloat(), spring(1f, STIFFNESS, 1e-6f))
        }
    }

    /** The true moment the Moon and the stars stand at, seconds since 1970, for [turn] and [shift]. */
    fun seconds(turn: Double, shift: Double, s: SkyScene): Double {
        val a = s.path.start.epochSecond.toDouble(); val b = s.path.end.epochSecond.toDouble()
        return a + (turn + shift - ChronoUnit.DAYS.between(first, s.path.date)) * (b - a)
    }

    private companion object { const val STIFFNESS = 220f }
}

/** What stays the same while the hours turn: the day, the window's size, the land's shapes. */
private class Stage(val scene: SkyScene, val w: Float, val h: Float, val density: Float, /** A card of the list: [AlarmSkyStrip]. */ val strip: Boolean = false) {
    val view = SkyView(scene, w, h, density, if (strip) AlarmSky.stripLayout(h, density) else AlarmSky.layout(h, density), rtl = false, sunR = SunDisc.LOW_DP * density)
    val land = SimpleLand.build(scene.terrain, scene.landSeed, scene, view.geometry, w, view.horizonY, h, density, rtl = false)
    /** Where the words end (px). */
    val wordsFoot = h - (if (strip) AlarmSky.STRIP_BELOW else AlarmSky.BELOW) * density
    /**
     * The window's lower edge: the card itself is the nearest dune. (A melting edge was tried: dark land at night fading into
     * the light theme's white card looked like smoke.)
     */
    val front = Path().apply {
        val u = density * if (strip) (if (AlarmSky.stripFoot > 6f) 0.6f else 0.38f) else 1f
        moveTo(0f, h - 13f * u)
        cubicTo(w * 0.22f, h - 19f * u, w * 0.40f, h - 3f * u, w * 0.62f, h - 4f * u)
        cubicTo(w * 0.80f, h - 5f * u, w * 0.90f, h - 13f * u, w, h - 11f * u)
        lineTo(w, h + 1f); lineTo(0f, h + 1f); close()
    }

    /**
     * How strongly a star at [x], [y] ([alt] degrees high) shines (0..[DIM] steps): fainter behind the words, so no point is read
     * as a dot, and from there evenly to its own light, with no edge; low down the air dims it, as it does; and none stands
     * before the Moon, which is drawn larger than it is.
     */
    fun starStep(x: Float, y: Float, alt: Double, moonX: Float, moonY: Float): Int {
        // (In the list the words stand at both ends: a few stars, faint alike.)
        if (strip) return if (y > view.horizonY - 4f * density || (y > wordsFoot - 34f * density && (x < 0.44f * w || x > 0.56f * w))) 0 else DIM / 2
        val mid = (AlarmSky.TOP * density + wordsFoot) / 2
        val off = kotlin.math.hypot((x - w / 2) / (0.36f * w), (y - mid) / (wordsFoot - mid))
        val words = 0.25f + 0.75f * SkyLook.smooth(0.6f, 1.7f, off)
        val air = 0.45f + 0.55f * SkyLook.smooth(0f, 16f, alt.toFloat())
        val moon = SkyLook.smooth(1.3f, 3f, kotlin.math.hypot(x - moonX, y - moonY) / moonR)
        return (words * air * moon * DIM).roundToInt()
    }
    val moonR = SkyMoon.radiusPx(w) * 1.25f
    companion object { const val DIM = 8 }
}

/** One moment, worked out whole: everything the frame draws agrees, whatever moment is asked for meanwhile. */
private class Air(val picture: ImageBitmap, val look: SkyLook, val moon: MoonLook, val light: Light, val stars: List<FloatArray>, val starLight: Float) {
    companion object {
        private const val ROWS = 48
        /** The catalogue down to this magnitude: what is seen in a window this small. */
        private const val FAINTEST = 4.6f
        /** The stars' sizes (dp) and strengths, brightest first, and the magnitude each group ends at. */
        val SIZES = floatArrayOf(2.5f, 1.8f, 1.3f, 1.0f)
        val STRENGTH = floatArrayOf(1f, 0.86f, 0.66f, 0.42f)
        private val TO = floatArrayOf(1.2f, 2.4f, 3.5f, FAINTEST)

        fun of(stage: Stage, travel: SkyTravel, turn: Double, shift: Double, res: Resources): Air = of(stage, turn, travel.seconds(turn, shift, stage.scene), res)

        /** The air of [stage] at [turn] (its fraction: the time of day); [at]: the true moment (s since 1970), for the Moon and the stars. */
        fun of(stage: Stage, turn: Double, at: Double, res: Resources): Air {
            val s = stage.scene; val view = stage.view
            val f = turn - floor(turn)
            val look = SkyLook.at(s, view, f)
            val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
            // (The glow where the Sun is drawn, by this window's own map; under the horizon at its true depth: SkyLook.at.)
            val drawn = Math.toRadians(AlarmSky.airAltitude(look.sunY, view.horizonY, look.elevation) + minOf(look.elevation, 0.0))
            Atmosphere.frame(look.elevation.toDouble(), look.sunAzimuth.toDouble(), drawn, view.fov, NO_LIMIT, lut)
            val px = IntArray(Atmosphere.NX * ROWS)
            for (r in 0 until ROWS) {
                val v = Atmosphere.rowOf(AlarmSky.airAltitude((r + 0.5f) / ROWS * view.horizonY, view.horizonY, look.elevation))
                val grey = AlarmSky.mute(1f - (r + 0.5f) / ROWS, look.elevation)
                for (i in 0 until Atmosphere.NX) px[r * Atmosphere.NX + i] = greyer(Atmosphere.sample(lut, i / (Atmosphere.NX - 1.0), v), grey)
            }
            quieten(px, stage)
            fun mean(row: Int): Color {
                var a = 0; var b = 0; var c = 0
                for (i in 0 until Atmosphere.NX) { val p = px[row * Atmosphere.NX + i]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }
                val n = Atmosphere.NX * 255f
                return Color(a / n, b / n, c / n)
            }
            // The land in the light of the same air: its haze and its shade take the colours the sky really has here.
            val light = lightAt(look.elevation, s.eveningShare(f)).copy(zenith = mean(0), mid = mean((ROWS * 0.58f).toInt()), horizon = mean(ROWS - 1))
            val moon = MoonLook.of(Moon.at(at, s.latitude, s.longitude), view.geometry, look.night)
            val starLight = SkyLook.smooth(0.35f, 1f, look.night)
            return Air(Bitmap.createBitmap(px, Atmosphere.NX, ROWS, Bitmap.Config.ARGB_8888).asImageBitmap(), look, moon, light,
                if (starLight > 0.01f || stage.strip) stars(stage, at, moon, res) else emptyList(), starLight)
        }

        /** [p] taken [k] (0..1) of the way to the grey as light as itself. */
        private fun greyer(p: Int, k: Float): Int {
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            fun to(c: Int) = (c + (l - c) * k).roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (to(r) shl 16) or (to(g) shl 8) or to(b)
        }

        /** (The table's own limit for text lifts within 15 degrees, a step in a window this low: [quieten] instead.) */
        private const val NO_LIMIT = 120.0
        /** White has 4.5:1 up to a luminance of 0.183; the Sun's glow and the rounding take their part. */
        private const val WORDS_LUMINANCE = 0.160
        private val LINEAR = DoubleArray(256) { val c = it / 255.0; if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        private fun coded(l: Double): Int = ((if (l <= 0.0031308) l * 12.92 else 1.055 * l.pow(1 / 2.4) - 0.055) * 255).roundToInt().coerceIn(0, 255)

        /**
         * The sky behind the words as dark as white letters need, whatever the hour: its light taken down there by one measure
         * (the colour stays), and from the words' foot to the horizon evenly back to the whole, so no edge is seen. A sky that
         * is dark enough by itself stays as it is.
         */
        private fun quieten(px: IntArray, stage: Stage) {
            val nx = Atmosphere.NX; val row = stage.view.horizonY / ROWS
            var most = 0.0
            for (r in 0 until ROWS) if (r * row <= stage.wordsFoot) for (i in 0 until nx) {
                val p = px[r * nx + i]
                most = maxOf(most, 0.2126 * LINEAR[p shr 16 and 255] + 0.7152 * LINEAR[p shr 8 and 255] + 0.0722 * LINEAR[p and 255])
            }
            if (most <= WORDS_LUMINANCE) return
            val least = WORDS_LUMINANCE / most
            for (r in 0 until ROWS) {
                val k = least + (1 - least) * SkyLook.smooth(stage.wordsFoot, stage.view.horizonY, (r + 0.5f) * row)
                for (i in 0 until nx) {
                    val p = px[r * nx + i]
                    px[r * nx + i] = (0xFF shl 24) or (coded(LINEAR[p shr 16 and 255] * k) shl 16) or (coded(LINEAR[p shr 8 and 255] * k) shl 8) or coded(LINEAR[p and 255] * k)
                }
            }
        }

        private fun stars(stage: Stage, at: Double, moon: MoonLook, res: Resources): List<FloatArray> {
            val moonY = AlarmSky.moonY(moon.y, stage.view.arcTopY, stage.density)
            val moonX = if (moon.visibility > 0f) moon.x else -1e6f
            val view = stage.view
            val axes = NightSky.axes(stage.scene, view, Instant.ofEpochMilli((at * 1000).toLong()))
            val x = axes.celX; val y = axes.celY; val z = axes.celZ
            val out = List(TO.size * (Stage.DIM + 1)) { ArrayList<Float>(32) }
            for (star in NightSky.stars(res)) {
                if (star.mag > if (stage.strip) TO[2] else FAINTEST) continue
                val ra = Math.toRadians(star.ra); val de = Math.toRadians(star.dec)
                val a = (kotlin.math.cos(de) * kotlin.math.cos(ra)).toFloat(); val b = (kotlin.math.cos(de) * kotlin.math.sin(ra)).toFloat(); val c = kotlin.math.sin(de).toFloat()
                val up = a * x[1] + b * y[1] + c * z[1]
                if (up < 0.05f) continue
                val alt = Math.toDegrees(asin(up.coerceAtMost(1f).toDouble()))
                if (alt >= SkyView.ALT_TOP) continue
                val az = atan2((a * x[0] + b * y[0] + c * z[0]).toDouble(), (a * x[2] + b * y[2] + c * z[2]).toDouble())
                if (kotlin.math.abs(az) > view.fov / 2) continue
                val sx = (view.w * (0.5 + az / view.fov)).toFloat()
                val sy = (view.horizonY * (1 - (alt / SkyView.ALT_TOP).pow(1 / SkyView.ALT_POW))).toFloat()
                val g = out[TO.indexOfFirst { star.mag <= it } * (Stage.DIM + 1) + stage.starStep(sx, sy, alt, moonX, moonY)]
                g += sx; g += sy
            }
            return out.map { it.toFloatArray() }
        }
    }
}

/** The sky of [at] over [place], behind an alarm's words ([AlarmSky]). It says nothing to TalkBack: the words over it do. */
@Composable
internal fun AlarmSkyWindow(place: RingPlace, at: Instant, modifier: Modifier = Modifier) {
    val motion = LocalAmbientMotion.current
    val res = LocalContext.current.resources
    val density = LocalDensity.current.density
    val travel = remember(place) { SkyTravel(place, at) }
    LaunchedEffect(travel, at, motion) { travel.go(at, motion) }
    LoadMoonFace()
    BoxWithConstraints(modifier.clearAndSetSemantics { }) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        // The first moment is there in the first frame; those after it are worked out aside, the newest asked for.
        var stage by remember(travel, w, h) { mutableStateOf(Stage(travel.scene, w, h, density)) }
        var air by remember(travel, w, h) { mutableStateOf(Air.of(stage, travel, travel.turn, travel.shift, res)) }
        LaunchedEffect(travel, w, h) {
            snapshotFlow { Triple(travel.scene, travel.turn, travel.shift) }.collect { (s, turn, shift) ->
                withContext(Dispatchers.Default) {
                    val st = if (stage.scene === s) stage else Stage(s, w, h, density)
                    st to Air.of(st, travel, turn, shift, res)
                }.let { (st, a) -> androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { stage = st; air = a } }
            }
        }
        Spacer(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val moon = SkyMoonPainter()
            val dots = Paint().apply { strokeCap = StrokeCap.Round }
            val sun = Sun(this.density)
            val a1 = BrushMemo(); val a2 = BrushMemo(); val a3 = BrushMemo()
            onDrawBehind {
                val st = stage; val a = air
                val hy = st.view.horizonY
                drawImage(a.picture, IntOffset.Zero, IntSize(a.picture.width, a.picture.height), IntOffset.Zero, IntSize(size.width.roundToInt(), hy.roundToInt() + 1), filterQuality = FilterQuality.Low)
                drawRect(a.light.horizon, Offset(0f, hy), Size(size.width, size.height - hy))
                drawStars(a, dots, a.starLight)
                translate(0f, AlarmSky.moonY(a.moon.y, st.view.arcTopY, this.density) - a.moon.y) {
                    drawMoon(a.moon, moon, st.moonR, a.look.night, SkyMoon.skyOf(a.light.zenith, a.light.mid, a.look.night))
                }
                val r = SunDisc.LOW_DP * this.density
                val sunAt = Offset(a.look.sunDiscX(r), a.look.sunDiscY(r))
                val disc = sunDiscShown(a.look.elevation)
                val up = sunGlowShown(a.look.elevation) * (a.look.sunHorizon?.let { SunSink.glow(SunSink.seen(sunAt.y, it, r)) } ?: 1f)
                if (up > 0f || disc > 0f) with(sun) { draw(sunAt, a.light, up, disc) }
                val moonOn = if (a.moon.visibility > 0f) a.light.night * (1f - a.moon.low) * a.moon.illumination else 0f
                st.land.draw(this, a.light, landFoot(a.light), a1, a2, a3, sunAt.x, up, a.moon.x, moonOn)
                drawPath(st.front, Color.Black, blendMode = BlendMode.DstOut)
            }
        })
    }
}

/** The skies of the list's cards, kept while the app runs: a card back in sight is there at once ([AlarmSkyStrip]). */
private val strips = android.util.LruCache<Any, Pair<Stage, Air>>(com.noor.prayer.alerts.PrayerAlarm.MAX + 4)

/**
 * (26 December 2026) The sky of an alarm's own time at the head of its card in the list, quieter than the editor's: the light
 * of the hour, a few stars, the land's line; no Sun or Moon, which would pass behind the time and the switch. An alarm that is
 * off ([on] false) has its night: it falls, and lifts again, in 350 ms. Nothing else in it moves; at rest nothing is drawn.
 */
@Composable
internal fun AlarmSkyStrip(place: RingPlace, at: Instant, on: Boolean, modifier: Modifier = Modifier) {
    val motion = LocalAmbientMotion.current
    val res = LocalContext.current.resources
    val density = LocalDensity.current.density
    val night by androidx.compose.animation.core.animateFloatAsState(if (on) 0f else 1f,
        if (motion) androidx.compose.animation.core.tween(350) else androidx.compose.animation.core.snap(), label = "alarm's night")
    BoxWithConstraints(modifier.clearAndSetSemantics { }) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        val (stage, air) = remember(place, at, w, h, density) {
            val key = listOf(place, at, w, h, density)
            strips.get(key) ?: run {
                val s = AlarmSky.scene(place, at.atZone(place.zone).toLocalDate())
                val st = Stage(s, w, h, density, strip = true)
                (st to Air.of(st, s.path.fraction(at).toDouble(), at.epochSecond.toDouble(), res)).also { strips.put(key, it) }
            }
        }
        Spacer(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val dots = Paint().apply { strokeCap = StrokeCap.Round }
            val a1 = BrushMemo(); val a2 = BrushMemo(); val a3 = BrushMemo()
            onDrawBehind {
                val hy = stage.view.horizonY
                drawImage(air.picture, IntOffset.Zero, IntSize(air.picture.width, air.picture.height), IntOffset.Zero, IntSize(size.width.roundToInt(), hy.roundToInt() + 1), filterQuality = FilterQuality.Low)
                drawRect(air.light.horizon, Offset(0f, hy), Size(size.width, size.height - hy))
                stage.land.draw(this, air.light, landFoot(air.light), a1, a2, a3, air.look.sunX, 0f, air.moon.x, 0f)
                if (night > 0f) drawRect(NIGHT, alpha = 0.80f * night)
                drawStars(air, dots, maxOf(air.starLight, night))
                drawPath(stage.front, Color.Black, blendMode = BlendMode.DstOut)
            }
        })
    }
}
private val NIGHT = Color(0xFF0B1226)

private fun DrawScope.drawStars(a: Air, dots: Paint, light: Float) {
    if (light > 0.01f) drawIntoCanvas { c ->
        for (i in a.stars.indices) {
            if (a.stars[i].isEmpty() || i % (Stage.DIM + 1) == 0) continue
            val k = i / (Stage.DIM + 1)
            dots.color = Color.White.copy(alpha = light * Air.STRENGTH[k] * (i % (Stage.DIM + 1)) / Stage.DIM); dots.strokeWidth = Air.SIZES[k] * this.density
            c.drawRawPoints(PointMode.Points, a.stars[i], dots)
        }
    }
}

/**
 * The head of an alarm's card: its [words] (given their inks: the time's, the line's, a warning's, and the shade under them)
 * under the sky of the moment it rings; on the card's own glass, as until 0.37, where no place or no moment is known.
 */
@Composable
internal fun AlarmSkyHead(place: RingPlace?, at: Instant?, words: @Composable androidx.compose.foundation.layout.ColumnScope.(Color, Color, Color, Shadow?) -> Unit) {
    val c = com.noor.app.ui.theme.NoorTheme.colors
    val sky = place != null && at != null
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
        if (place != null && at != null) AlarmSkyWindow(place, at, Modifier.matchParentSize())
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().then(if (sky) Modifier.padding(top = AlarmSky.TOP.dp, bottom = AlarmSky.BELOW.dp) else Modifier.padding(top = 22.dp, bottom = 12.dp)).padding(horizontal = 12.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            // (On the sky all three are white, the line whole: at 85% the small letters lose a sixth of their contrast.)
            if (sky) words(Color.White, Color.White, Color.White, AlarmSky.WordShade) else words(c.textPrimary, c.textSecondary, c.danger, null)
        }
    }
}

/** What the nearest dune darkens into at its foot: sand in shade by day, dusk's brown, the night's blue. */
private fun landFoot(l: Light): Color {
    val n = l.night.coerceIn(0f, 1f); val g = (l.golden * (1f - n)).coerceIn(0f, 1f)
    return Sky.mix(Sky.mix(Color(0xFF6E563C), Color(0xFF4A2F30), g), Color(0xFF10172A), n)
}

/** The low graphics' Sun (SimpleSky's own, which is private to it): the glow, the warm bloom when it is low, the soft disc. */
private class Sun(private val density: Float) {
    private val glowR = 54f * SunDisc.GLOW * density
    // (Paler and falling off without an edge: Home's yellow, on so small and so deep a blue, stood there as a brown disc.)
    private val halo = Sky.mix(Sky.SunGlow, Color.White, 0.55f)
    private val dayGlow = Brush.radialGradient(0f to halo.copy(alpha = 0.60f), 0.18f to halo.copy(alpha = 0.30f), 0.40f to halo.copy(alpha = 0.10f), 0.70f to halo.copy(alpha = 0.025f), 1f to halo.copy(alpha = 0f), center = Offset.Zero, radius = glowR)
    private val lowGlow = Brush.radialGradient(0f to Color(0xFFFF9A62).copy(alpha = 0.70f), 0.4f to Color(0xFFFF9A62).copy(alpha = 0.20f), 1f to Color.Transparent, center = Offset.Zero, radius = glowR)

    fun DrawScope.draw(at: Offset, l: Light, up: Float, disc: Float) {
        drawContext.transform.translate(at.x, at.y)
        val warm = l.golden.coerceIn(0f, 1f)
        if (warm < 0.99f) drawCircle(dayGlow, glowR, Offset.Zero, alpha = up * (1f - warm))
        if (warm > 0.01f) drawCircle(lowGlow, glowR, Offset.Zero, alpha = up * warm)
        val r = (7f + 1.5f * l.golden) * SunDisc.SCALE * density
        if (warm > 0.01f && up > 0f) drawCircle(SunDisc.lowBloom(0.55f * warm * up, Offset.Zero, r * SunDisc.BLOOM_REACH), r * SunDisc.BLOOM_REACH, Offset.Zero)
        if (disc > 0.001f) {
            val core = 3.2f * SunDisc.SCALE * density / (r * 1.12f)
            val pale = SunDisc.hot(l.sunCore, warm).copy(alpha = disc)
            drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.92f * disc), core * 0.8f to Color.White.copy(alpha = 0.92f * disc),
                core * 1.6f to pale, 0.78f to pale, 0.9f to pale.copy(alpha = 0.55f * disc), 1f to pale.copy(alpha = 0f), center = Offset.Zero, radius = r * 1.12f), r * 1.12f, Offset.Zero)
        }
        drawContext.transform.translate(-at.x, -at.y)
    }
}
