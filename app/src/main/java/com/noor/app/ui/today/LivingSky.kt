package com.noor.app.ui.today

import android.os.Build
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorMotion
import com.noor.app.ui.theme.Sky
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.collectAsState
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The land under the sky: the kind of country the user is in, drawn in layers that fade into the distance. */
enum class Terrain {
    /** Sand seas: long, smooth crests with a steeper slip face. */
    DUNES,
    /** Mountain ridges far away, softening into rolling hills nearby. */
    HILLS,
    /** High ranges (0.9.8): tall, sharp ridges with snow on the far peaks, forested slopes nearer. */
    MOUNTAINS,
    /** The open sea to the horizon (0.9.8), the Sun's and the moon's path on the water, a low shore in front. */
    SEA,
    /** (0.19) The forest lake's country: wooded hills under a dark treeline (the real sky's "pnw"). */
    FOREST,
    /** (0.19) The far north: snow-covered ranges over ice and dark water (the real sky's "arctic"). */
    ARCTIC,
    /** (0.19) Red rock: flat-topped mesas and buttes with sheer walls (the real sky's "canyon"). */
    CANYON;

    companion object {
        /**
         * (0.19) The scenery of the real sky drawn by the medium and low graphics: every level shows the same scenery
         * for a place (the meadow's green hills are the 0.9 hills).
         */
        fun of(biome: com.noor.app.sky.Biome): Terrain = when (biome) {
            com.noor.app.sky.Biome.DUNES -> DUNES
            com.noor.app.sky.Biome.RAINFOREST -> FOREST
            com.noor.app.sky.Biome.ARCTIC -> ARCTIC
            com.noor.app.sky.Biome.OCEAN -> SEA
            com.noor.app.sky.Biome.MEADOW -> HILLS
            com.noor.app.sky.Biome.CANYON -> CANYON
        }

        /** Arid countries of the Arabian Peninsula, the Sahara and its edges, and the Levant's deserts. */
        private val ARID = setOf(
            "AE", "SA", "QA", "KW", "BH", "OM", "YE", "IQ", "JO", "EG", "LY", "DZ", "TN", "MA", "EH", "MR", "ML", "NE", "TD", "SD", "DJ",
        )
        /** Small island countries: the sea is never far. */
        private val ISLANDS = setOf(
            "MV", "BH", "SG", "MT", "CY", "MU", "SC", "KM", "BS", "BB", "FJ", "TO", "WS", "KI", "MH", "PW", "FM", "NR", "TV", "CV", "ST",
            "AG", "DM", "GD", "KN", "LC", "VC", "TT", "BM", "KY", "VU", "SB",
        )
        /** Countries lying mostly among high mountains. */
        private val ALPINE = setOf("NP", "BT", "CH", "AT", "AF", "KG", "TJ", "LS", "AD", "LI")

        fun of(countryCode: String?): Terrain = if (countryCode?.uppercase() in ARID) DUNES else HILLS

        /**
         * The scenery that fits a place (0.9.8): high places (1,400 m and above) and alpine countries show mountains,
         * small island countries the sea, the deserts dunes, everywhere else hills.
         */
        fun auto(countryCode: String?, elevationM: Double?): Terrain {
            val cc = countryCode?.uppercase()
            return when {
                elevationM != null && elevationM >= 1400.0 -> MOUNTAINS
                cc in ISLANDS -> SEA
                cc in ARID -> DUNES
                cc in ALPINE -> MOUNTAINS
                else -> HILLS
            }
        }
    }
}

/** Everything the scene needs for one place and one day. */
@Immutable
data class SkyScene(
    val path: SunPath,
    /** Today's events in order (Fajr … Isha); missing events (polar days) are simply absent. */
    val events: List<Pair<Prayer, Instant>>,
    /** The current minute (the scene does not need seconds). */
    val now: Instant,
    val next: Prayer?,
    /** Day of the Hijri month, for the moon's phase and where it stands. */
    val hijriDay: Int,
    val southernHemisphere: Boolean,
    val terrain: Terrain = Terrain.HILLS,
    /** Varies the clouds from day to day and place to place. */
    val seed: Long = 0L,
    /** The lie of the land: fixed for a place, so home always looks like home. */
    val landSeed: Long = 0L,
    /** Where the user is (degrees): the night sky shows the stars as they stand there. */
    val latitude: Double = if (southernHemisphere) -30.0 else 30.0,
    val longitude: Double = 0.0,
    /**
     * (0.27) The horizon that is seen, where the scenery's far land closes it all across at this level (the green hills):
     * its crest's height over the true horizon, in screen widths, at even steps across the screen ([com.noor.app.sky.HorizonRim]);
     * null: the true horizon is seen. The Sun's path rises and sets on it ([SimpleArch]).
     */
    val rim: FloatArray? = null,
    /**
     * (0.37) The moment of the day (a fraction of it) the view faces, in the middle of the screen: null, noon (the home
     * screen). The ringing screen turns to the rising or setting Sun when it is near the horizon (RingScenery).
     */
    val centre: Double? = null,
) {
    /** (fraction of the day, elevation) pairs, computed once. */
    val samples: List<Pair<Double, Double>> = path.samples
    val nowFraction: Double = path.fraction(now)
    /** Solar noon, as a fraction of the day. */
    val noonFraction: Double = samples.maxByOrNull { it.second }?.first ?: 0.5
    val sunElevation: Double = path.elevationAt(now)
    /** After the highest point of the day the light turns warm. */
    val evening: Boolean = nowFraction > noonFraction

    fun elevationAt(fraction: Double): Double = interpolate(samples, fraction.coerceIn(0.0, 1.0))
    /** The clock time at a fraction of the day. */
    fun instantAt(fraction: Double): Instant =
        path.start.plusMillis(((path.end.toEpochMilli() - path.start.toEpochMilli()) * fraction.coerceIn(0.0, 1.0)).toLong())
    fun eveningAt(fraction: Double): Boolean = fraction > noonFraction
    /**
     * (25 December 2026) How far the morning has become the evening, 0..1: a half at solar noon, over the 1.7 hours on
     * either side of it, and back again round true midnight, so that a day passes into the next. For what is lit from one
     * side or coloured by the hour: until now that asked [eveningAt], and the painted land's light, the dawn's mist and
     * the horizon's colour turned over in the one frame of solar noon. NoonTurnsGentlyTest.
     */
    fun eveningShare(fraction: Double): Float {
        val side = (sin(2 * PI * (fraction - noonFraction)) / 0.4258).coerceIn(-1.0, 1.0)   // (0.4258: the sine 0.07 of a day on)
        val t = ((side + 1) / 2).toFloat()
        return t * t * (3 - 2 * t)
    }
    /** (0.23) The Sun's real path across the sky that day, as seen facing the noon Sun ([SkyGeometry]). */
    internal val panorama: SunPanorama by lazy { SunPanorama.of(this) }
}

/** Heights in the scene, as fractions of its height. */
@Immutable
data class SceneLayout(
    /** The clouds keep below this line, clear of the text written on the sky. */
    val cloudTop: Float,
    /** Where the noon Sun is drawn. */
    val arcTop: Float,
    /** Elevation zero. */
    val horizon: Float,
    /** Where the deepest point of the night part of the path is drawn. */
    val ground: Float,
    /**
     * (16 December 2026) The middle of words written lower on the sky, in the middle of it (the ringing screen's Adhan),
     * as a part of the height; 0: none. Behind them the brightest of the sky and its clouds is eased down, as behind the
     * header's text.
     */
    val words: Float = 0f,
)

/**
 * The real sky's skyline (0.11; 0.20). Until 0.19 the Sun's path stood on the scenery's own skyline where the Sun rises
 * and sets (a "lift" for each scenery), and the land hid the path where it stood in front of it. The owner (17 November
 * 2026): part of the path hidden behind the mountains, and no consistency between the sceneries. Since 0.20 the path is
 * the same arch over every scenery, on the level horizon, drawn in front of the land; the skyline only tells where the
 * land stands in front of the Sun, so that the path can show where the Sun is while the land hides it ([sunHidden]).
 */
internal object SunLift {
    /**
     * The scenery's whole skyline (RealSky.skyline): tangents over the horizon, in equal strips across the unmirrored
     * picture, its first strip on the picture's left; null on a level horizon or where the real sky is not drawn.
     */
    @Volatile var skyline: FloatArray? = null
    /** The lens of the real sky (focal length in screen widths): a tangent times this times the width is pixels. */
    const val FOCAL = 1.15f

    /**
     * The top of the land at screen x [x] (px), from [sky] (as [skyline]); [horizonY] where there is none. [rtl]: the
     * scene is drawn mirrored (it never is since 0.23: the scene has no language).
     *
     * (0.30) The picture is drawn as it is, its first strip on the left of the screen (common.glsl, `landUv`: u = x / w
     * unless mirrored; PaintedLandPainter likewise). Until 0.29 this read the skyline the other way round (a reading
     * left from the days the scene was mirrored), so over every scenery with land in front of the Sun the ring stood
     * where nothing hid the Sun and was missing where the land did: over the red rock, the Sun went behind Cathedral Rock
     * mid-afternoon and simply vanished, no ring (the owner, 29 November 2026: "when it starts setting or rising, it
     * just disappears"). `SunSkylineTest` checks the reading against the pictures themselves.
     */
    fun skylineY(sky: FloatArray?, x: Float, w: Float, horizonY: Float, rtl: Boolean): Float {
        if (sky == null || sky.isEmpty() || w <= 0f) return horizonY
        val n = sky.size
        val u = (x / w).coerceIn(0f, 0.9999f)
        val k = (u * n).toInt().coerceIn(0, n - 1)
        val v = sky[if (rtl) n - 1 - k else k]
        return if (v.isFinite()) minOf(horizonY, horizonY - v * FOCAL * w) else horizonY
    }
}

/**
 * Where the Sun is drawn on the home screen: the one Sun's path ([SimpleArch], 0.23; since 0.27 the only one: the
 * owner, 28 November 2026, "the sun path real sky option, it just should be removed"). The same arch over every
 * scenery and at every level, its ends where the Sun really rises and sets, on the horizon that is seen there
 * ([SkyScene.rim]); under the horizon, the Sun's real depth on the arch's own scale. It faces the Sun at noon and is
 * never mirrored, whatever the app's language.
 *
 * 0.22.2 to 0.26 also had the Sun's real path in an equal-angle picture (Settings → Home scenery → Sun's path → Real
 * sky); the owner did not like it and it was removed with its code in 0.27.
 */
internal class SkyGeometry(
    private val scene: SkyScene, val w: Float, val horizonY: Float, val arcTopY: Float, val groundY: Float,
    /**
     * (16 December 2026) The radius (px) of the Sun's disc as the level drawing it shows it ([SunSink], [SunDisc.radius]):
     * the path is where that disc's centre goes, so the disc, the path and its marks are one point ([SimpleArch.sunR]).
     * 0: a point Sun.
     */
    val sunR: Float = 0f,
) {
    private val p = scene.panorama
    private val simple = SimpleArch(scene, w, horizonY, arcTopY, groundY, sunR)
    /** The part of the day shown under the horizon (Fajr..Isha, see [SunPanorama.start]): the path's night is drawn there. */
    val windowStart: Double get() = p.start
    val windowEnd: Double get() = p.end
    /** Sunrise and sunset as the path has them (fractions of the day; outside 0..1 in a polar day; equal in a polar night). */
    val rise: Double get() = simple.rise
    /** (Round 12b) The fractions of the day at the screen's edges: the true midnights (SimpleArch.edgeStart). */
    val edgeStart: Double get() = simple.edgeStart
    val edgeEnd: Double get() = simple.edgeEnd
    /** (Round 12b) Whether the day is drawn as the one wave (a day with a sunrise and a sunset; SimpleArch.wave). */
    val wave: Boolean get() = simple.wave
    val set: Double get() = simple.set
    /**
     * (16 December 2026) Where the path crosses the horizon under it, morning and evening ([SimpleArch.dayFrom]): its
     * day's part is drawn between them. On a day of the wave drawn for a disc, a little after the true sunrise and before
     * the true sunset (half the disc hidden there); else [rise] and [set].
     */
    val footM: Double get() = simple.footM
    val dayFrom: Double get() = simple.dayFrom
    val dayTo: Double get() = simple.dayTo
    /** +1: the Sun moves from left to right on the screen that day; -1: right to left (the southern hemisphere). */
    val travel: Int = p.travel
    val facingNorth: Boolean = p.facingNorth
    /** (0.27) The arch's vertical scale (px per degree of the noon Sun's apparent elevation) and the night's (see [SimpleArch]). */
    val kArch: Float get() = simple.kArch
    val kNight: Float get() = simple.kNight
    /** (16 December 2026) On a day of the wave, the path's own scale (px a degree of the Sun's apparent height); else NaN. */
    val kSun: Float get() = simple.kSun
    /** (16 December 2026) How far the disc's centre stands over its place at the true sunrise and sunset (px) for the Sun's apparent height (≥ 0). */
    fun sunLiftPx(apparent: Double): Double = simple.sunLiftPx(apparent)

    /** Screen x (px) of the Sun at [fraction] of the day. */
    fun x(fraction: Double): Float = simple.x(fraction)

    /**
     * Height on screen of the Sun at [fraction] of the day (its true elevation [el] is not needed: the arch and the night's
     * depth come from the time, [SimpleArch.y]). Everything that draws the Sun or the path uses this one.
     */
    @Suppress("UNUSED_PARAMETER")
    fun y(el: Double, fraction: Double): Float = simple.y(fraction)

    /**
     * (0.31) Where the centre of the Sun's disc (radius [r] px) is drawn at [fraction] of the day: on the path, but over
     * the last radius before the horizon it sinks under it, so it goes down into the horizon whole and is under it at
     * Maghrib, and comes up the same way at Shuruq ([SunSink]). Every level draws its disc here; the path and the marks
     * stay on [y].
     */
    fun discY(fraction: Double, r: Float): Float = simple.discY(fraction, r)
    /** (Round 12) And across: the disc stays on the path's own curve ([SimpleArch.discX]). */
    fun discX(fraction: Double, r: Float): Float = simple.discX(fraction, r)

    /** (0.31) The horizon under the path at [fraction] where the Sun rises or sets through it (px), else null. */
    fun horizonUnder(fraction: Double): Float? = simple.horizonUnder(fraction)

    /** (0.31) How high the path stands over that horizon at the true sunrise or sunset (px; [SunSink]). */
    fun sinkLead(fraction: Double): Float = simple.leadAt(fraction)

    /**
     * (0.32) How far the disc has gone from the path into the horizon (0 on the path .. 1 its upper edge on it; [SunSink]).
     * (0.33) For the Sun seen at a level, of radius [r] px ([SunSink.Shape]); without it, the real sky's disc.
     */
    fun sinkAt(fraction: Double, r: Float): Float = simple.sinkAt(fraction, r)
    fun sinkAt(fraction: Double): Float = simple.sinkAt(fraction)

    /** (0.27) The seen horizon's height over the true one at screen x [x] (px; 0 but where [SkyScene.rim] is given). */
    fun rimAt(x: Float): Float = simple.rimAt(x)

    /** The width it is drawn for (px). */
    val width: Float get() = w
    /** (0.27) The map of the whole sky on the Sun's terms, for the Moon ([MoonMap]): made when first asked. */
    // (16 December 2026: on the point Sun's own path, as until now: the Moon keeps its place whatever disc a level draws.)
    internal val moonMap: MoonMap by lazy(LazyThreadSafetyMode.PUBLICATION) {
        MoonMap(scene, if (sunR == 0f) simple else SimpleArch(scene, w, horizonY, arcTopY, groundY), w, horizonY, arcTopY)
    }

    /** The fractions of the day the path is drawn through: every three minutes, and at sunrise and sunset exactly. */
    val pathFractions: DoubleArray = run {
        val fs = ArrayList<Double>()
        for (i in 0..480) fs += i / 480.0
        if (simple.rise in 0.0..1.0) fs += simple.rise
        if (simple.set in 0.0..1.0) fs += simple.set
        // (16 December 2026) And where a disc's path crosses the horizon ([dayFrom], [dayTo]), where its day part ends.
        if (simple.dayFrom in 0.0..1.0) fs += simple.dayFrom
        if (simple.dayTo in 0.0..1.0) fs += simple.dayTo
        // (26 December 2026) By the horizon every minute: there the disc's pace along the curve changes within minutes, and between
        // two of these the finger's axis is straight (every three minutes, a dragged disc stood up to 0.1 px beside the finger).
        if (simple.wave) for (c in listOf(simple.trueRise, simple.trueSet)) for (i in -50..50) (c + i / 1440.0).let { if (it > 0.0 && it < 1.0) fs += it }
        fs.sort()
        fs.distinct().toDoubleArray()
    }
    /**
     * The dragging axis: the path's x, which runs one way through the whole day (made strictly so). (Round 12b, the
     * tests: on a day of the wave, its own even time axis, not held at the screen's edges: the wave's x stops at the edge
     * for the minutes between the clock's midnight and the true one (up to an hour or more where the zone's noon is far
     * from 12:00), and the finger's axis stood still there, so those minutes could not be told apart: SunPathSimpleTest.)
     */
    private val dragU: DoubleArray = DoubleArray(pathFractions.size) { travel * (if (simple.wave) simple.axisX(pathFractions[it]) else x(pathFractions[it])).toDouble() }.also { d ->
        for (j in 1 until d.size) if (d[j] <= d[j - 1]) d[j] = d[j - 1] + 1e-4
    }

    /** The x the finger takes the Sun to [fraction] of the day at: the path's own x. */
    fun dragX(fraction: Double): Float {
        val f = fraction.coerceIn(0.0, 1.0)
        val n = pathFractions.size
        var lo = 0; var hi = n - 1
        if (f <= pathFractions[0]) return (travel * dragU[0]).toFloat()
        if (f >= pathFractions[n - 1]) return (travel * dragU[n - 1]).toFloat()
        while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (pathFractions[m] <= f) lo = m else hi = m }
        val t = (f - pathFractions[lo]) / (pathFractions[hi] - pathFractions[lo])
        return (travel * (dragU[lo] + (dragU[hi] - dragU[lo]) * t)).toFloat()
    }

    /** The fraction of the day the finger at [px] takes the Sun to (inverse of [dragX]). */
    fun fractionAt(px: Float): Double {
        val u = travel * px.toDouble()
        val n = dragU.size
        if (u <= dragU[0]) return pathFractions[0]
        if (u >= dragU[n - 1]) return pathFractions[n - 1]
        var lo = 0; var hi = n - 1
        while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (dragU[m] <= u) lo = m else hi = m }
        val t = (u - dragU[lo]) / (dragU[hi] - dragU[lo])
        return pathFractions[lo] + (pathFractions[hi] - pathFractions[lo]) * t
    }

    companion object {
        private class Made(val scene: SkyScene, val w: Float, val horizonY: Float, val arcTopY: Float, val groundY: Float, val sunR: Float, val g: SkyGeometry)
        private val made = arrayOfNulls<Made>(4)
        private var next = 0

        /**
         * (0.33) The geometry for these arguments: the one made last time they were the same (the same scene, the same
         * sizes), else a new one. It holds nothing that changes once made, so the same object serves; until 0.32 a drag
         * made one for every move of the finger (some 57 KB and 33 µs each, DragPathBenchmark), and the Canvas skies one
         * for every picture. SkyGeometryCacheTest.
         */
        fun of(scene: SkyScene, w: Float, horizonY: Float, arcTopY: Float, groundY: Float, sunR: Float = 0f): SkyGeometry = synchronized(made) {
            val tw = SimpleArch.timeWaveForTests
            for (m in made) if (m != null && m.scene === scene && m.w == w && m.horizonY == horizonY && m.arcTopY == arcTopY && m.groundY == groundY && m.sunR == sunR &&
                m.g.simple.timeWave == tw) return m.g
            val g = SkyGeometry(scene, w, horizonY, arcTopY, groundY, sunR)
            made[next] = Made(scene, w, horizonY, arcTopY, groundY, sunR, g); next = (next + 1) % made.size
            g
        }

        /**
         * The Sun as it is seen near the horizon (0.9.7): its visible upper edge, lifted by the air ([horizonLift]), so
         * that it is 0 exactly at Shuruq and at Maghrib (true −0.8333°).
         */
        fun apparent(el: Double): Double = el + horizonLift(el)
    }
}

/**
 * The light of one moment, from the Sun's height: every colour in the scene is taken from it, so sky, clouds, land and
 * mist always agree with each other and with the live sky palette the watch also uses.
 */
@Immutable
internal data class Light(
    val zenith: Color, val mid: Color, val horizon: Color,
    /** 0 in daylight, 1 in full night: stars, moon, how dark the clouds are. */
    val night: Float,
    /** 1 with the Sun low (just above or just below the horizon): warm undersides, rim light, long rays. */
    val golden: Float,
    /** 1 in full daylight. */
    val day: Float,
    /** Morning mist in the valleys. */
    val mist: Float,
    val cloudTop: Color, val cloudBase: Color, val cloudGlow: Color,
    val sunCore: Color, val sunGlow: Color,
)

/** The light with the Sun at [elevation], [evening] (0..1) of the way from the morning's to the evening's ([SkyScene.eveningShare]). */
internal fun lightAt(elevation: Double, evening: Float): Light {
    val a = lightAt(elevation, evening >= 1f)
    if (evening <= 0f || evening >= 1f) return a
    val b = lightAt(elevation, true)
    fun c(of: (Light) -> Color) = Sky.mix(of(a), of(b), evening)
    return a.copy(
        zenith = c { it.zenith }, mid = c { it.mid }, horizon = c { it.horizon }, mist = a.mist + (b.mist - a.mist) * evening,
        cloudTop = c { it.cloudTop }, cloudBase = c { it.cloudBase }, cloudGlow = c { it.cloudGlow }, sunCore = c { it.sunCore }, sunGlow = c { it.sunGlow },
    )
}

internal fun lightAt(elevation: Double, evening: Boolean): Light {
    val s = Sky.colors(elevation, evening)
    val e = elevation.toFloat()
    val day = smoothstep(-4f, 12f, e)
    val golden = smoothstep(0f, 1f, 1f - abs(e - 1f) / 10f)
    val night = s.night
    val mist = if (!evening) 0.85f * smoothstep(0f, 1f, 1f - abs(e + 1f) / 13f) + 0.18f * night else 0.22f * night + 0.12f * golden
    val white = Color.White
    val wN = night.coerceIn(0f, 1f)
    val wG = (golden * (1f - wN)).coerceIn(0f, 1f)
    val wD = (1f - wN - wG).coerceAtLeast(0f)
    fun blend(n: Color, g: Color, d: Color): Color {
        val t = wN + wG + wD
        return Color(
            (n.red * wN + g.red * wG + d.red * wD) / t, (n.green * wN + g.green * wG + d.green * wD) / t,
            (n.blue * wN + g.blue * wG + d.blue * wD) / t, 1f,
        )
    }
    val warmGlow = Color(0xFFFF9A62)
    return Light(
        zenith = s.zenith, mid = s.mid, horizon = s.horizon, night = night, golden = golden, day = day, mist = mist,
        // Day: white tops, blue-grey bases. Low sun: cool lavender tops, undersides lit coral and gold. Night: dark, faintly lit.
        // The lit side of each billow: white by day, peach and gold from a low Sun, a faint moonlit grey at night.
        cloudTop = blend(Sky.mix(s.horizon, white, 0.30f), Color(0xFFFFC9A0), Color(0xFFFFFFFF)),
        // The shaded body: blue-grey by day, dusky mauve at sunset, a little darker than the sky at night.
        // At night the vapour is a little paler than the sky around it (moonlit), so clouds never read as dark blocks.
        cloudBase = blend(Sky.mix(s.horizon, white, 0.12f), Sky.mix(Sky.mix(s.zenith, s.mid, 0.55f), Color(0xFF3A2847), 0.22f), Sky.mix(white, s.mid, 0.46f)),
        cloudGlow = Sky.mix(Sky.SunGlow, warmGlow, golden * 0.8f),
        sunCore = Sky.mix(Sky.SunCore, Color(0xFFFFC27A), golden * 0.75f),
        sunGlow = Sky.mix(Sky.SunGlow, warmGlow, golden * 0.6f),
    )
}

private fun smoothstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/**
 * The home screen's world: the sky of this moment over a natural landscape, with the day's sun path drawn across it and
 * the prayers placed on the path. Clouds drift, mist lies in the valleys at dawn, the moon rides the Sun's own arc
 * (later each day by its age), stars come out after Isha and birds cross at dawn and dusk. Nothing man-made.
 *
 * [display] is the moment shown, as a fraction of the day: now, or wherever the user has drawn the Sun to.
 * [parallax] (the page's scroll, in px) is read while drawing, never in composition, so scrolling does not recompose:
 * the sky and its clouds lag behind as the page moves, while the land, the path and the Sun stay with the page.
 * [stillTime] fixes the ambient clock when animations are off (previews and tests), so the scene can be shown at any
 * moment of its cycle.
 */
@Composable
internal fun LivingSky(
    sceneIn: SkyScene,
    layout: SceneLayout,
    display: Double,
    scrubbing: Boolean,
    page: Color,
    description: String,
    modifier: Modifier = Modifier,
    parallax: () -> Float = { 0f },
    stillTime: Float? = null,
    /** The opening's progress, 0 → 1 (1 when there is none): the scene fades in from the page, the land rises a
     *  little, the clouds run fast and settle to their real drift, and the path and its prayers draw themselves. */
    opening: () -> Float = { 1f },
    /** The real sky (0.10) draws the scene itself, behind the whole screen: here only the path and the prayers are
     *  drawn, over it. */
    real: com.noor.app.sky.RealSkySetup? = null,
    /** (0.19) The low graphics: the simplest sky ([SimpleSkyLayer]), nothing that moves by itself, for any phone. */
    simple: Boolean = false,
    /** (0.27) The Sun's path, its prayer marks and the ring for a hidden Sun drawn (Settings); null: as Settings say. */
    pathShown: Boolean? = null,
    /** (0.36) How much of the path and its prayer marks shows (0..1), read in layers only: they step back while the weather is open. */
    pathFade: () -> Float = { 1f },
    /** (0.37) The ringing screen's choice of cloud sets within the day's weather ([com.noor.app.sky.RingClouds]); null: the day's own. */
    cloudPrefer: ((Int, String) -> String)? = null,
    /** (15 December 2026) The ringing screen: called once, on the main thread, when the medium or low sky is drawn whole. */
    onWhole: (() -> Unit)? = null,
    /**
     * (25 December 2026) With [onWhole], medium graphics: told once the sky and the land are there, if the clouds are not lit
     * within a moment ([CLOUDS_GRACE_MS]) of them; the clouds then come in together ([SetCloudPainter.hold]).
     */
    cloudsLater: Boolean = false,
    /** (16 December 2026) The ringing screen: the medium graphics' painted land reaches the screen's foot (PaintedLandPainter.draw). */
    landToFoot: Boolean = false,
    /** (25 December 2026) Something opaque lies over the whole screen (the weather map): nothing here moves until it is gone. */
    covered: () -> Boolean = { false },
    /** (25 December 2026) Told where the Sun and the Moon stand, for the weather's words over them ([SkyDiscs]). */
    discs: SkyDiscs? = null,
) {
    // (0.27) The horizon that is seen at this level, where the scenery's far land closes the true one all across (the
    // green hills' crest, HorizonRim): the Sun's path rises and sets on it. Not at the low graphics (their land is flat).
    val scene = remember(sceneIn, real?.biome, simple) {
        val rim = when {
            simple -> null
            real != null -> com.noor.app.sky.HorizonRim.of(real.biome, high = true)
            PaintedLand.idOf(sceneIn.terrain) == "meadow" -> com.noor.app.sky.HorizonRim.MEADOW_MEDIUM
            else -> null
        }
        if (rim == null) sceneIn else sceneIn.copy(rim = rim)
    }
    // (0.27) Settings → Home screen → Sun's path: off, the home screen draws no path, no prayer marks on it and no ring for
    // a hidden Sun; the Sun, the sky, the scenery and dragging the sky (along the same unseen path, still catching at each
    // prayer) stay. Read here so the home screen's own code needs nothing new.
    val showPath = pathShown ?: run {
        val app = LocalContext.current.applicationContext
        val flow = remember(app) {
            (app as? com.noor.app.NoorApplication)?.let { a -> runCatching { a.container.settings.settings.map { it.sunPathShown }.distinctUntilChanged() }.getOrNull() }
                ?: kotlinx.coroutines.flow.flowOf(true)
        }
        flow.collectAsState(initial = true).value
    }
    // (Testing only, to be removed before release: the tester's options may set the moment shown. See Tester.)
    @Suppress("NAME_SHADOWING") val display = if (scrubbing) display else com.noor.app.testing.Tester.shown(display)
    @Suppress("NAME_SHADOWING") val scrubbing = scrubbing || com.noor.app.testing.Tester.moving
    // (0.23) The scene is never mirrored, whatever the app's language: the Sun's path and everything in the sky and on the
    // land are where they are in real life (the owner, 18 November 2026: "make sure the sunpath reflects real life exactly
    // (regardless of app language setting)"). Until 0.22 the whole scene was mirrored in Arabic. Text is not part of it.
    val rtl = false
    // (0.19: under the low graphics nothing moves by itself: the clocks, the breathing ring and the birds rest.)
    val ambient = LocalAmbientMotion.current && !simple
    val light = lightAt(scene.elevationAt(display), scene.eveningShare(display))
    val spec = if (scrubbing || !ambient) snap<Color>() else tween(1200)
    val zenithState = animateColorAsState(light.zenith, spec, label = "zenith")
    val zenith by zenithState
    val mid by animateColorAsState(light.mid, spec, label = "mid")
    val horizonColor by animateColorAsState(light.horizon, spec, label = "horizon")

    // The path, its prayers and the land come in with the opening.
    val pathIn: () -> Float = { smoothstep(0f, 0.45f, opening()) }
    val marksIn: () -> Float = { smoothstep(0.25f, 0.75f, opening()) }
    val landLift: () -> Float = { val o = 1f - opening(); o * o * 14f * densityOf() }

    // One slow cycle (four minutes) drives everything ambient: drifting clouds, twinkling stars, the turning of the
    // Sun's rays, birds and meteors. It ticks about 30 times a second rather than every frame: the motion is slow, and
    // the phone has better things to do with its battery. It stops with the screen (the frame clock pauses).
    val clock = remember { mutableFloatStateOf(stillTime ?: 0.13f) }
    // Height of the scene, kept outside the snapshot system: it only tells the clock whether the sky is still on screen.
    val heightPx = remember { floatArrayOf(Float.MAX_VALUE) }
    val coveredNow = rememberUpdatedState(covered)
    // (25 December 2026) And not covered: under the weather map the medium sky's clouds, stars and waves went on being
    // drawn unseen, 16 to 36 times a second (the real sky stops there since 10 December). CoveredSkyRestsTest.
    val seen: () -> Boolean = { parallax() < heightPx[0] && !coveredNow.value() }
    // (0.35) Under the real sky the renderer moves its own clouds, stars and birds, and this clock is read only by the
    // next prayer's breathing ring and the flock that crosses now and then (AmbientTick): it ticks as often as they
    // need, and not at all while neither is shown (until 0.34, about 30 times a second whatever was on screen, and each
    // tick drew the whole window again).
    val realNow = rememberUpdatedState(real != null)
    val ringNow = rememberUpdatedState(showPath && scene.next != null)
    val birdsNow = rememberUpdatedState(birdsFly(scene, display))
    if (ambient) LaunchedEffect(Unit) {
        val origin = withFrameNanos { it }
        val offset = clock.floatValue
        while (true) {
            var wait = AmbientTick.EVERY_MS
            withFrameNanos { t ->
                // Scrolled out of sight, the sky rests.
                if (seen()) {
                    val v = ((offset + (t - origin) / 1e9 / CYCLE_SECONDS) % 1.0).toFloat()
                    if (realNow.value) wait = AmbientTick.realSky(v + OpeningSky.cloudLapse(opening()) / CYCLE_SECONDS.toFloat(), birdsNow.value, ringNow.value)
                    if (wait != AmbientTick.IDLE_MS) clock.floatValue = v
                }
            }
            delay(wait)
        }
    }
    val live = ambient || stillTime != null
    val now: () -> Float = {
        val t = (if (ambient) clock.floatValue else stillTime ?: clock.floatValue) + OpeningSky.cloudLapse(opening()) / CYCLE_SECONDS.toFloat()
        (t % 1f + 1f) % 1f
    }
    // (0.18) What the path and the marks read while drawing (their layers are built once per scene and size).
    val displayNow = rememberUpdatedState(display)
    val lightNow = rememberUpdatedState(light)
    val nowNow = rememberUpdatedState(now)
    val pathInNow = rememberUpdatedState(pathIn)
    val marksInNow = rememberUpdatedState(marksIn)
    // (0.18.2) Made when first drawn: the 0.9 sky's stars, grain, dust and land are not drawn under the real sky, and
    // until 0.18.1 they were made at every return to the home screen all the same.
    val stars by remember { lazy(LazyThreadSafetyMode.NONE) { starField(150) } }
    val grainBrush by remember { lazy(LazyThreadSafetyMode.NONE) { grain() } }
    val dust by remember { lazy(LazyThreadSafetyMode.NONE) { dustField(220) } }
    val land by remember(scene.landSeed, scene.terrain) { lazy(LazyThreadSafetyMode.NONE) { landField(scene.landSeed, scene.terrain) } }
    val soils = soilsOf(scene.terrain)
    val moonPainter = remember { SkyMoonPainter() }
    val appAssets = LocalContext.current.assets
    val cloudPainter = remember { SetCloudPainter(appAssets) }
    if (real == null) LoadMoonFace()

    // 0.9.6: the sky is computed (Atmosphere) for this moment and this header, off the main thread; on Android 13 and
    // later the GPU draws it with clouds and land (ShaderSky); elsewhere the Canvas layers below draw over the same sky.
    val androidView = LocalView.current
    val resources = LocalContext.current.resources
    // Held as Any: the shader class exists only on Android 13 and later.
    val context = LocalContext.current
    val quality = remember { SkyQuality.load(context) }.let { SkyQuality.level.intValue.coerceAtLeast(0) }
    // (0.19) Built for the scenery's terrain (SkyShaders.landSource): a new scenery builds its own.
    val built: Any? = remember(real != null, simple, scene.terrain) { if (real == null && !simple && Build.VERSION.SDK_INT >= 33 && androidView.isHardwareAccelerated && !SkyShaders.failed) SkyShaders.create(resources, scene.terrain) else null }
    val shaders: Any? = built
    // Frames are watched while the Sun is dragged (not during the opening): if the GPU sky keeps the phone under about
    // 22 frames a second for three seconds, it is drawn at a lower resolution (SkyQuality). The first second of a drag
    // is not judged (a first frame can be slow for reasons of its own).
    // (0.19) And where it is already at the lower resolution, or drawn on the Canvas, and still too slow, automatic
    // graphics go down to the low graphics (SkyLevels.lower; nothing changes for a level chosen by hand).
    if (real == null && ambient && (shaders == null || quality == 0 || com.noor.app.sky.SkyLevels.choice == com.noor.app.data.SkyGraphics.AUTO)) LaunchedEffect(scrubbing, quality) {
        if (!scrubbing) return@LaunchedEffect
        // Not during the opening (read here, not in composition, so the opening does not recompose the screen).
        androidx.compose.runtime.snapshotFlow { opening() >= 1f }.first { it }
        var last = withFrameNanos { it }
        val start = last
        var ema = 16.7f
        var slowSince = -1L
        while (true) {
            val t = withFrameNanos { it }
            val ms = (t - last) / 1e6f
            last = t
            ema = ema * 0.92f + ms.coerceAtMost(200f) * 0.08f
            if (t - start < 1_000_000_000L) continue
            if (ema > 45f) {
                if (slowSince < 0) slowSince = t
                if (t - slowSince > 3_000_000_000L) {
                    if (shaders != null && quality == 0) SkyQuality.stepDown(context) else com.noor.app.sky.SkyLevels.lower(context, com.noor.app.sky.SkyLevel.MEDIUM)
                    break
                }
            } else slowSince = -1L
        }
    }
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val densityValue = LocalDensity.current.density
    densityHolder[0] = densityValue
    // (16 December 2026) The radius of the Sun's disc this level draws (SunDisc): every path, mark and disc of this sky is
    // worked out for it, so the disc is always its path's own point, its upper edge on the horizon at the true sunrise and
    // sunset.
    val gpuDisc = shaders != null
    val sunRadius: (Float) -> Float = { w -> SunDisc.radius(real != null, simple, gpuDisc, w, densityValue) }
    val skyView = remember(scene, layout, sizePx, rtl, densityValue, real != null, simple, gpuDisc) {
        if (sizePx.width == 0 || sizePx.height == 0) null else SkyView(scene, sizePx.width.toFloat(), sizePx.height.toFloat(), densityValue, layout, rtl, sunRadius(sizePx.width.toFloat()))
    }
    val look = skyView?.let { SkyLook.at(scene, it, display) }
    // (Written here and not after the composition: what draws over the sky then has it in the same frame of a drag.)
    if (discs != null) {
        discs.sun = look?.let { SkyDiscs.sun(it, real != null, simple, gpuDisc, skyView.w, densityValue, light.golden) }
        discs.moon = look?.let { SkyDiscs.moon(it, skyView.w) }
    }
    if (look != null) androidx.compose.runtime.SideEffect {
        MoonLook.shown.value = look.moon?.takeIf { it.visibility > 0f }
        MoonLook.drawnForTests = look.moon
        skyView?.let { MoonLook.viewForTests = floatArrayOf(it.w, it.h, it.horizonY, it.arcTopY) }
    }
    val capAlt = skyView?.let { it.altitudeAt(it.cloudTopY - 8 * densityValue) } ?: 90.0
    val skyLight = if (real != null || simple) null else rememberSkyLight(look, skyView, capAlt)
    val weather = remember(scene.seed, scene.terrain) { Weather.of(scene.seed, scene.terrain) }
    // (0.19.1) The medium graphics' sky is the real sky's: its director chooses the clouds (the same baked sets at the
    // same places for a place and day: SetClouds), the overcast and the rain, for the scenery's own sky.
    // (Testing only: the tester's options may set the kind of weather and the time of year. See Tester.)
    val medium = real == null && !simple
    val skyBiome = skyBiomeOf(scene.terrain)
    val tester = com.noor.app.testing.Tester
    val testKind = if (tester.on) tester.weather else null
    val testDay = if (tester.on) tester.weatherDay else 0
    val skyYear = (if (tester.on) tester.year else null) ?: skyBiome.signatureYear
    // (0.36) The real weather of the day shown, when the "Real weather" switch is on (never in the tester's hands).
    val realDay = com.noor.app.sky.Observed.today.value?.takeIf { !tester.on && it.start == scene.path.start.epochSecond }
    val skyWeather = remember(scene.seed, skyBiome, (skyYear * 24).toInt(), testKind, testDay, realDay?.key, cloudPrefer) {
        if (testKind != null) Weather.of(testKind, java.util.Random(4099L + testDay * 7919L))
        else com.noor.app.sky.SkyDirector.weather(scene.seed + testDay * 1_000_003L, skyBiome, skyYear).withReal(realDay).preferring(cloudPrefer)
    }
    val skyState = if (medium) remember(scene, display, skyWeather, skyYear, look?.mist) {
        mediumSkyState(scene, display, look?.mist ?: 0f, skyBiome, skyWeather, skyYear)
    } else null
    val skyStateNow = rememberUpdatedState(skyState)
    // The weather at the moment shown: it changes through the day, and as the Sun is dragged through it.
    // (0.19.1: for the medium graphics, the director's: the shaders draw no clouds of their own any more.)
    val weatherNow = skyState?.let { Weather.State(0f, 0f, 0f, 0f, it.overcast, it.storm, it.rain, 0f, 0f, (display * 24).toFloat()) } ?: weather.at(display)
    val landProfile by remember(scene.landSeed, scene.terrain) { lazy(LazyThreadSafetyMode.NONE) { LandProfile.of(scene.landSeed, scene.terrain) } }
    // (0.22) The medium graphics' painted sceneries, chosen by the owner (PaintedLand); the dunes keep the layered land.
    val paintedId = if (medium) PaintedLand.idOf(scene.terrain) else null
    val landPainter = remember(paintedId) { paintedId?.let { PaintedLandPainter(context.assets, it) } }
    val painted = landPainter != null && !landPainter.failed.value
    // The layers' own clocks (seconds), each layer redrawn only when its clock moves: the clouds' about 15 times a
    // second (they move less than a fifth of a dp per tick, so it looks continuous); the GPU sky's as often at night
    // (twinkling stars) but once a second by day (only the high cirrus drifts, far too slowly to see a step: 0.9.8
    // redrew the whole sky 15 times a second), 4 times under an overcast or a layer of cloud; the land's 4 times
    // (cloud shadows, mist). So the phone works a few percent of the time while the screen is simply looked at.
    val origin = remember(scene.seed) { (((scene.seed % 997) + 997) % 997).toFloat() * 3.7f }
    val cloudSeconds = remember { mutableFloatStateOf(origin + (stillTime ?: 0.13f) * CYCLE_SECONDS.toFloat()) }
    val skySeconds = remember { mutableFloatStateOf(cloudSeconds.floatValue) }
    val landSeconds = remember { mutableFloatStateOf(cloudSeconds.floatValue) }
    // (0.27) The medium graphics' Ocean: its waves move (PaintedSea), about 30 times a second while the sky is on screen;
    // still when animations are off.
    val seaSeconds = remember { mutableFloatStateOf(origin) }
    if (ambient && painted && paintedId == "ocean") LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        val base = seaSeconds.floatValue
        while (true) {
            withFrameNanos { t -> if (seen()) seaSeconds.floatValue = base + (t - start) / 1e9f }
            delay(28)
        }
    }
    val starry = rememberUpdatedState(light.night > 0f)
    // An overcast or a layer of cloud drifts overhead, where it moves fastest: then the sky ticks 4 times a second.
    val decked = rememberUpdatedState(weatherNow.overcast > 0.03f || weatherNow.layer > 0.08f)
    // (0.19.1) The medium land moves only where it has water or mist (its cloud shadows are gone): a dry, clear land is
    // drawn again only when the moment shown changes, not four times a second.
    val landMoves = rememberUpdatedState(!painted && (scene.terrain == Terrain.SEA || scene.terrain == Terrain.FOREST || scene.terrain == Terrain.ARCTIC || (look?.mist ?: 0f) > 0.001f || real != null || !medium))
    // (0.18.2) Only for the 0.9 sky: under the real sky nothing reads these clocks, and until 0.18.1 they still asked
    // for a frame fifteen times a second.
    if (ambient && real == null) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        val base = cloudSeconds.floatValue
        while (true) {
            withFrameNanos { t ->
                if (seen()) {
                    val sec = base + (t - start) / 1e9f
                    cloudSeconds.floatValue = sec
                    if (starry.value || sec - skySeconds.floatValue >= (if (decked.value) 0.25f else 1f)) skySeconds.floatValue = sec
                    if (landMoves.value && sec - landSeconds.floatValue >= 0.25f) landSeconds.floatValue = sec
                }
            }
            delay(60)
        }
    }
    val gpuInputs: () -> GpuSkyInputs? = {
        if (skyView != null && look != null && skyLight != null) GpuSkyInputs(scene, skyView, look, skyLight, weather, landProfile, page, skyView.cloudTopY - 8 * densityValue, weatherNow, scene.instantAt(display), words = layout.words * skyView.h) else null
    }
    val skyImage = remember(skyLight, skyView) { if (shaders == null && skyLight != null && skyView != null) screenSky(skyLight, skyView) else null }
    // (15 December 2026, the ringing screen) Told once when the drawn sky (medium or low) is whole: its light worked out,
    // every set of cloud of the moment lit and drawn, the painted land read. Until then what is drawn comes in without
    // fading (nobody sees it yet); after it, as on the home screen.
    if (onWhole != null && real == null) {
        val inputsNow = rememberUpdatedState(gpuInputs)
        val wholeNow = rememberUpdatedState(onWhole)
        LaunchedEffect(Unit) {
            cloudPainter.instant = true; landPainter?.instant = true
            val began = android.os.SystemClock.uptimeMillis()
            var lit = -1L
            var grounded = 0L
            while (true) {
                val land = landPainter
                if (lit < 0 && inputsNow.value() != null) lit = android.os.SystemClock.uptimeMillis() - began
                val ground = simple || (inputsNow.value() != null && (land == null || land.failed.value || land.whole))
                if (ground && (simple || cloudPainter.whole)) break
                if (ground && cloudsLater) {
                    if (grounded == 0L) grounded = android.os.SystemClock.uptimeMillis()
                    if (android.os.SystemClock.uptimeMillis() - grounded >= CLOUDS_GRACE_MS) { cloudPainter.hold(); break }
                }
                delay(32)
            }
            android.util.Log.i("NoorSky", "Drawn sky whole after ${android.os.SystemClock.uptimeMillis() - began} ms (its light after $lit ms)")
            // (One frame more, so the picture drawn whole is the one on the screen.)
            withFrameNanos { }
            cloudPainter.instant = false; landPainter?.instant = false
            wholeNow.value()
        }
    }

    if (real != null) {
        // The real sky: hand the renderer everything this moment's picture needs (it is told only when that changes).
        // (The time of year: the real one where the seasons are followed, otherwise the one each scenery looks best in.)
        // (Testing only: the tester's options may set the time of year and the kind of weather. See Tester.)
        val tester = com.noor.app.testing.Tester
        val testYear = if (tester.on) tester.year else null
        val testKind = if (tester.on) tester.weather else null
        val testDay = if (tester.on) tester.weatherDay else 0
        val year = remember(scene.now, scene.southernHemisphere, real.seasons, real.biome, testYear) {
            testYear ?: if (real.seasons) com.noor.app.sky.SkyDirector.yearPhase(scene.now, scene.southernHemisphere) else real.biome.signatureYear
        }
        val wx = remember(scene.seed, real.biome, (year * 24).toInt(), testKind, testDay, realDay?.key, cloudPrefer) {
            if (testKind != null) Weather.of(testKind, java.util.Random(4099L + testDay * 7919L))
            else com.noor.app.sky.SkyDirector.weather(scene.seed + testDay * 1_000_003L, real.biome, year).withReal(realDay).preferring(cloudPrefer)
        }
        // (The blur behind the weather's cards follows the finger: every frame counts while it changes, and a moment more.)
        val blurSeen = remember { floatArrayOf(0f, 0f) }
        // (Polish hunt, 15 December 2026) The page's panel follows the weather opening and closing at every frame too.
        // Until now nothing made the renderer draw while it moved: the prayers' light page stood still over the bottom
        // of the weather for a third of a second, a hard band, then vanished at a stroke (seen on the emulator).
        val panelSeen = remember { floatArrayOf(Float.NaN, 0f) }
        val frame: () -> com.noor.app.sky.RealSkyFrame? = {
            val v = skyView; val l = look
            val blur = real.weatherBlur().coerceIn(0f, 1f)
            val open = real.weatherOpen().coerceIn(0f, 1f)
            val nowMs = android.os.SystemClock.uptimeMillis().toFloat()
            if (kotlin.math.abs(blur - blurSeen[0]) > 0.0005f) { blurSeen[0] = blur; blurSeen[1] = nowMs }
            if (panelMoved(panelSeen[0], open)) { panelSeen[0] = open; panelSeen[1] = nowMs }
            val blurring = nowMs - blurSeen[1] < 300f || nowMs - panelSeen[1] < 300f
            // (16 December 2026) The page's glass goes with the day's times, as they fade (WxMotion.prayersGone), where
            // it stands: it slid down the screen over the whole opening, a pale band behind the weather's cards.
            val shown = 1f - WxMotion.prayersGone(open)
            if (v == null || l == null || real.w <= 0f) null else {
                val o = opening()
                com.noor.app.sky.RealSkyFrame.of(
                    scene, v, l, real.biome, wx, year, display, scene.instantAt(display), real.w, real.h,
                    textBottom = v.cloudTopY - 8 * densityValue, panelTop = if (shown > 0f) real.panelTop else real.h + real.radius * 4f, panelRadius = real.radius, lightGlass = real.lightGlass, tint = real.tint,
                    fade = smoothstep(0f, 0.38f, o), busy = scrubbing || o < 1f || blurring, still = !ambient, lapse = OpeningSky.cloudLapse(o), trueStars = real.trueStars,
                    fogShown = if (tester.on) tester.fog else null, words = layout.words * v.h,
                ).also { it.sceneBlur = blur; it.panelShown = shown }
            }
        }
        androidx.compose.runtime.SideEffect { real.bridge.frame.value = frame }
    }
    // (0.27) A tap on the Moon opens the Moon page (com.noor.app.ui.moon): a touch within a generous ring round its drawn
    // disc, lifted without moving. It never takes the sky's drag: the down is not consumed, and a drag (the header's own
    // detector consumes its moves) or a scroll cancels it; only the tap's own lift is consumed.
    val openMoon = com.noor.app.ui.moon.LocalOpenMoon.current
    val moonNow = rememberUpdatedState(look?.moon)
    val moonLabel = androidx.compose.ui.res.stringResource(com.noor.app.R.string.moon_open)
    // (0.27 review) Where the Moon stands behind the header's text (the place, the prayer, the countdown and its words, all
    // above the clouds' top), only a touch on its disc itself opens the page: a tap on the text near it does not.
    val textBottomNow = rememberUpdatedState(skyView?.let { it.cloudTopY - 8 * densityValue } ?: 0f)
    val moonTap = if (openMoon == null) Modifier else Modifier.pointerInput(openMoon) {
        val far = 30.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val m = moonNow.value ?: return@awaitEachGesture
            if (m.visibility <= 0f) return@awaitEachGesture
            val dx = down.position.x - m.x; val dy = down.position.y - (m.y + parallax() * 0.5f)
            val reach = if (down.position.y < textBottomNow.value) (m.radius + 4.dp.toPx()) else far
            if (dx * dx + dy * dy > reach * reach) return@awaitEachGesture
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
            up.consume()
            openMoon()
        }
    }.semantics { onClick(label = moonLabel) { openMoon(); true } }
    Box(modifier.clipToBounds().onSizeChanged { heightPx[0] = it.height.toFloat(); sizePx = it }.semantics { contentDescription = description }.then(moonTap)
        .graphicsLayer { alpha = smoothstep(0f, 0.38f, opening()) }) {
        if (real == null && shaders != null && Build.VERSION.SDK_INT >= 33) GpuSkyLayer(shaders as SkyShaders, gpuInputs, { skySeconds.floatValue + OpeningSky.cloudLapse(opening()) }, parallax, quality)
        // 1 · Sky, warm air round a low Sun, stars, the moon. Farthest away, so it lags most when the page scrolls.
        // (0.19) The low graphics: the sky and the land in their simplest form, drawn again only when the moment changes.
        if (simple) SimpleSkyLayer(scene, layout, display, page, rtl, parallax, Modifier.fillMaxSize())
        if (real == null && shaders == null && !simple) Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = parallax() * 0.5f }) {
            val w = size.width; val h = size.height
            val g = SkyGeometry.of(scene, w, h * layout.horizon, h * layout.arcTop, h * layout.ground, sunRadius(w))
            // The clock is read only when there is something to move, so a daytime sky is not redrawn for nothing.
            val time = if (light.night > 0f && live) now() else 0.13f
            val hy = h * layout.horizon
            // The sky of this moment, as the atmosphere model computed it (the same table the GPU renderer uses).
            if (skyImage != null) drawImage(skyImage, dstSize = IntSize(w.toInt() + 1, h.toInt() + 1), filterQuality = FilterQuality.Low)
            else drawRect(Brush.verticalGradient(0f to zenith, layout.horizon * 0.58f to mid, layout.horizon to horizonColor, 1f to horizonColor))
            if (light.night > 0f) {
                // Far from city lights the Milky Way shows: a faint river of light with fine dust along it.
                val dark = smoothstep(0.55f, 1f, light.night)
                if (dark > 0f) {
                    val pivot = Offset(w * 0.5f, hy * 0.42f)
                    withTransform({ rotate(MILKY_WAY_TILT, pivot); scale(3.6f, 1f, pivot) }) {
                        val r = hy * 0.30f
                        drawCircle(Brush.radialGradient(0f to Color(0xFFC9D2FF).copy(alpha = 0.14f * dark), 0.5f to Color(0xFFB8C4F0).copy(alpha = 0.07f * dark), 1f to Color.Transparent,
                            center = pivot, radius = r), r, pivot)
                    }
                    val cosT = cos(MILKY_WAY_TILT * PI.toFloat() / 180f); val sinT = sin(MILKY_WAY_TILT * PI.toFloat() / 180f)
                    dust.forEach { d ->
                        val along = d.x * w * 0.62f; val across = d.y * hy * 0.10f
                        val px = pivot.x + along * cosT - across * sinT; val py = pivot.y + along * sinT + across * cosT
                        if (py < hy && py > 0f) drawCircle(Color.White.copy(alpha = dark * d.brightness * 0.55f * extinction(py / hy)), d.r * density * 0.7f, Offset(px, py))
                    }
                }
                // Stars over the whole sky, thinning towards the horizon as the air thickens (no line where they stop),
                // and twinkling more down there.
                stars.forEach { s ->
                    val y = s.y * hy
                    val low = s.y.coerceIn(0f, 1f)
                    val tw = if (live) 1f - (0.30f + 0.25f * low) * (0.5f + 0.5f * sin(2 * PI * (time * 70f + s.phase)).toFloat()) else 0.85f
                    drawCircle(Color.White.copy(alpha = light.night * s.brightness * tw * extinction(low)), radius = s.r * density, center = Offset(s.x * w, y))
                }
                if (live) shootingStar(time, light.night, w, h * layout.cloudTop)
            }
            // A fine grain over the sky, so slow gradients (deep night blues above all) do not show steps.
            drawRect(grainBrush, alpha = 0.05f, blendMode = BlendMode.Overlay)
            // (0.27) The true Moon for the place and the moment (MoonLook): where it stands on the Sun's own map, its
            // phase, the tilt of its lit side and its face. Until 0.26 it rode the Sun's path by the Hijri day.
            // (0.27 review: here only its light in the air; its disc is drawn over the clouds, as seen through them.)
            drawMoonGlow(look?.moon ?: MoonLook.at(scene, g, display, light.night), moonPainter, SkyMoon.radiusPx(size.width), light.night, SkyMoon.skyOf(light.zenith, light.mid, light.night))
        }
        // (0.27) Over the GPU sky (Android 13+), the same Moon, drawn with the Canvas levels' own disc (its real face,
        // which the shader's procedural one did not have); the shader keeps its glow. Behind the land.
        // (0.27 review: here its light in the air; its disc over the clouds, as seen through them: SetCloudLayer's over.)
        if (real == null && shaders != null && !simple) Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = parallax() * 0.5f }) {
            look?.moon?.let { drawMoonGlow(it, moonPainter, SkyMoon.radiusPx(size.width), light.night, SkyMoon.skyOf(light.zenith, light.mid, light.night)) }
        }

        // 2 · Clouds (0.19.1: the real sky's baked sets, SetClouds): the same on every phone, drifting with the wind
        // (still when animations are off).
        // (0.27 review) The Moon's disc over them, as it is seen through them (drawMoonOverClouds): under them a thin
        // twilight veil hid a full Moon that the Low graphics drew.
        if (medium) SetCloudLayer(gpuInputs, { skyStateNow.value }, { displayNow.value }, { cloudSeconds.floatValue + OpeningSky.cloudLapse(opening()) }, parallax,
            // (0.32) The seconds from the moment shown to the clock's: since the Sun moves on each second (TodayScreen's
            // nowShown), not the seconds into the minute (the moment shown is no longer the minute's start).
            intoMinute = { if (scrubbing || !ambient) 0f else ((System.currentTimeMillis() - scene.instantAt(displayNow.value).toEpochMilli()) / 1000f).coerceIn(0f, 120f) },
            shared = cloudPainter,
            over = { cover ->
                // (22 December 2026) The Sun seen through the clouds in front of it (SunThroughCloud): the GPU sky draws
                // its disc under them; the Canvas sky's Sun layer does this itself, over them.
                if (shaders != null) gpuInputs()?.let { i -> drawSunThroughClouds(i, cloudPainter) }
                moonNow.value?.let { drawMoonOverClouds(it, moonPainter, SkyMoon.radiusPx(size.width), lightNow.value.night, lightNow.value.let { l -> SkyMoon.skyOf(l.zenith, l.mid, l.night) }, cover) }
            })

        // 3 · The Sun's rays and halo and the Sun, where the renderer does not draw them itself (the Canvas sky): behind
        // the land, as the Sun is. (Built once per scene and size; the moment is read while drawing.)
        val drawnSun = real != null || shaders != null || simple
        if (!drawnSun) {
            val sunLayer = remember(scene, layout, rtl) {
                Modifier.fillMaxSize().drawWithCache {
                    val w = size.width; val h = size.height
                    val hy = h * layout.horizon
                    val g = SkyGeometry(scene, w, hy, h * layout.arcTop, h * layout.ground, sunRadius(w))
                    onDrawBehind {
                        val shownF = displayNow.value
                        val light = lightNow.value
                        val sunEl = scene.elevationAt(shownF)
                        // (0.31) The disc sinks into the horizon over its last radius, under it at Maghrib (SunSink).
                        // (0.33, round 3) What sinks is the Sun as it is seen here: the white core (SunSink.CORE_DP), its
                        // upper edge on the horizon at the true sunset; the pale disc round it, like the halo, is its glow.
                        val coreR = SunSink.CORE_DP.dp.toPx()
                        // (Tests' before and after, SunSink.ruleForTests: 0.32 and round 2 sank the 7 dp disc, the core at its centre.)
                        val sinkR = if (SunSink.ruleForTests == SunSink.Rule.VISIBLE || SunSink.ruleForTests == SunSink.Rule.ON_PATH || SunSink.ruleForTests == SunSink.Rule.CENTRE) coreR else ((7f + 1.5f * light.golden) * SunDisc.SCALE).dp.toPx()
                        val sun = Offset(g.discX(shownF, sinkR), g.discY(shownF, sinkR))
                        // The Sun fades as it sinks below the horizon (no sudden switch at sunrise or sunset). (0.30: its
                        // disc whole until the moment of sunset, sunDiscShown; its glow a little longer, sunGlowShown.
                        // 0.31: the glow goes under with the disc, SunSink.glow.)
                        val up = sunGlowShown(sunEl) * (g.horizonUnder(shownF)?.let { SunSink.glow(SunSink.seen(sun.y, it, sinkR)) } ?: 1f)
                        val disc = sunDiscShown(sunEl)
                        if (up > 0f || disc > 0f) clipRect(0f, 0f, w, hy + 2.dp.toPx()) {
                            // Long, faint rays, turning slowly; longer and warmer when the Sun is low.
                            val rays = 14
                            val len = w * (0.20f + 0.24f * light.golden) * SunDisc.GLOW
                            val turn = nowNow.value() * 2 * PI.toFloat() * 3f
                            for (i in 0 until rays) {
                                val a = turn + i * 2 * PI.toFloat() / rays
                                val l = len * (if (i % 2 == 0) 1f else 0.62f)
                                val end = Offset(sun.x + l * cos(a), sun.y + l * sin(a))
                                drawLine(Brush.linearGradient(listOf(light.sunGlow.copy(alpha = (0.13f + 0.10f * light.golden) * up), Color.Transparent), sun, end),
                                    sun, end, strokeWidth = (if (i % 2 == 0) 3.dp else 1.5.dp).toPx(), cap = StrokeCap.Round)
                            }
                            val halo = ((52 + 18 * light.golden) * SunDisc.GLOW).dp.toPx()
                            drawCircle(Brush.radialGradient(listOf(light.sunGlow.copy(alpha = 0.62f * up), light.sunGlow.copy(alpha = 0.14f * up), Color.Transparent), center = sun, radius = halo), halo, sun)
                            // (22 December 2026) Low in the sky: a warm bloom close round it and the disc white-hot
                            // (SunDisc.lowBloom), the brightest thing by the horizon; by day as before.
                            val pale = ((7f + 1.5f * light.golden) * SunDisc.SCALE).dp.toPx()
                            val low = light.golden.coerceIn(0f, 1f)
                            if (low > 0.01f && up > 0f) drawCircle(SunDisc.lowBloom(low * up, sun, pale * SunDisc.BLOOM_REACH), pale * SunDisc.BLOOM_REACH, sun)
                            // (22 December 2026) Under the medium clouds it is seen through them, as the GPU sky's
                            // (SunThroughCloud): no longer a disc pasted over the cloud; only its glow lies over it.
                            val seenThrough = if (medium) 1f - SunThroughCloud.coverOver(sun.x, sun.y, pale) { x, y -> cloudPainter.coverNear(x, y) } else 1f
                            drawCircle(SunDisc.hot(light.sunCore, low).copy(alpha = disc * seenThrough), pale, sun)
                            drawCircle(Color.White.copy(alpha = 0.92f * disc * seenThrough), coreR, sun)
                            if (medium) with(SunThroughCloud) {
                                drawSunThroughCloud(sun, pale, SunDisc.hot(light.sunCore, low), disc, hy) { x, y -> cloudPainter.coverNear(x, y) }
                            }
                        }
                    }
                }
            }
            Box(sunLayer)
        }

        // 4 · The land: far ridges pale with distance, near ones darker, the nearest one the page itself.
        if (real != null || simple) Unit
        else if (painted) PaintedLandLayer(landPainter!!, gpuInputs, { displayNow.value }, landLift, page, { seaSeconds.floatValue }, toFoot = landToFoot)
        else if (shaders != null && Build.VERSION.SDK_INT >= 33) GpuLandLayer(shaders as SkyShaders, gpuInputs, landLift, quality) { landSeconds.floatValue + OpeningSky.cloudLapse(opening()) }
        else Box(Modifier.fillMaxSize().graphicsLayer { translationY = landLift() }.drawWithCache {
            val w = size.width; val h = size.height
            // (0.20: every skyline natural; the land no longer opens where the Sun rises and sets. 22 December 2026: the
            // far land meets the true horizon there, SunMeet.)
            val g = SkyGeometry.of(scene, w, h * layout.horizon, h * layout.arcTop, h * layout.ground, sunRadius(w))
            val meet = SunMeet.x(scene, g)
            val shapes = land.paths(w, h * layout.horizon, h, density, meet.first, meet.second)

            onDrawBehind {
                drawLand(shapes, light, horizonColor, mid, zenith, page, soils, g.x(display), w)
            }
        })

        // Rain falling here (0.9.9), in front of the land.
        if (real == null && !simple) RainLayer(gpuInputs, ambient, seen)

        // 4b · The Sun's path (0.20): in front of the land, the same arch over every scenery and at every level. Until
        // 0.19 the land hid it where it stood in front (the owner: "part of it gets hidden behind mountains"). Where the
        // land stands in front of the Sun itself, a ring on the path shows where the Sun is, behind it.
        // (The painted land's skyline is in the real sky's form: the ring shows where it hides the Sun.)
        landPainter?.version?.intValue
        val skyline = if (real != null) SunLift.skyline else if (painted) landPainter?.skyline else null
        val gpuSun = shaders != null
        val pathLayer = remember(scene, layout, rtl, real != null, simple, skyline, showPath, gpuSun) {
            Modifier.fillMaxSize().drawWithCache {
                val w = size.width; val h = size.height
                val hy = h * layout.horizon
                val g = SkyGeometry(scene, w, hy, h * layout.arcTop, h * layout.ground, sunRadius(w))
                // (0.27) The day's arch (sunrise to sunset) and the night's parts (Fajr to sunrise, sunset to Isha) are
                // told apart by the time, not by the horizon line: where the seen horizon stands over the true one (the
                // green hills, SkyScene.rim) the arch ends on it, over the true horizon.
                // (16 December 2026) Where the path, now the disc's centre's own, crosses that horizon (g.dayFrom): the
                // stretch from there to Shuruq and Maghrib, just under the horizon, is the night's (drawn over the land);
                // the day's part is clipped at the horizon and would leave a gap there.
                val dayFrom = g.dayFrom.coerceIn(0.0, 1.0); val dayTo = g.dayTo.coerceIn(0.0, 1.0)
                val hasDay = dayTo > dayFrom + 1e-6
                val path = if (hasDay) sunPath(scene, g, upTo = dayTo, from = dayFrom) else Path()
                val passed = Path()
                // (Round 12, the owner, 9 December 2026: "continue like dotted lines, even below the horizon, until the
                // edge", as the weather page's Sun path does.) Under the horizon the path goes on, dotted, from midnight at
                // one edge of the screen to midnight at the other, through Fajr and Isha; until now it stopped at their marks.
                // (Round 12b) From the true midnight at one edge to the next at the other: the whole wave.
                val night = Path().apply {
                    if (dayFrom > g.edgeStart) addPath(sunPath(scene, g, upTo = dayFrom, from = g.edgeStart))
                    if (dayTo < g.edgeEnd) addPath(sunPath(scene, g, upTo = g.edgeEnd, from = dayTo))
                }
                val nightPassed = Path()
                val hole = Path(); val holeScratch = Path()
                // The land's top at x (px): the real sky's skyline; the painted land's (0.27: until then the medium
                // graphics' paintings were asked the 0.9 sky's ridges, LandProfile.skylineY, which they do not draw);
                // the 0.9 sky's ridges; none for the simplest sky, which keeps its land under the path.
                val landTop: ((Float) -> Float)? = when {
                    real != null -> skyline?.let { sky -> { x -> SunLift.skylineY(sky, x, w, hy, rtl) } }
                    simple -> null
                    painted -> skyline?.let { sky -> { x -> SunLift.skylineY(sky, x, w, hy, rtl) } }
                    else -> {
                        val geo = landProfile.geometry(hy, h, density)
                        val top: (Float) -> Float = { x -> landProfile.skylineY(x, w, geo) }
                        top
                    }
                }
                val stroke = 1.6.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))
                val dashed = Stroke(stroke * 0.8f, cap = StrokeCap.Round, pathEffect = dash)
                // (Round 12b) The way still to go: a fine string of round dots (a dash of no length, round capped).
                val dotted = Stroke(stroke * 1.1f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 5.5.dp.toPx())))
                // (26 December 2026) Each dot of the day still to come in a dark edge that falls off softly (SunDots): on a bright cloud gold
                // alone was not to be seen, and the path looked as if it ended at the Sun.
                val dottedShade = SunDots.WIDER_DP.map { Stroke(dotted.width + 2 * it.dp.toPx(), cap = StrokeCap.Round, pathEffect = dotted.pathEffect) }
                val overDots = Stroke(dottedShade.maxOf { it.width } + 1.dp.toPx(), cap = StrokeCap.Butt)
                val nightCore = Stroke(stroke * 0.9f, cap = StrokeCap.Round)
                val nightGlow = Stroke(stroke * 3.2f, cap = StrokeCap.Round)
                val dashShade = Stroke(stroke * 2.4f, cap = StrokeCap.Round)
                val glowStroke = Stroke(stroke * 4f, cap = StrokeCap.Round)
                val coreStroke = Stroke(stroke, cap = StrokeCap.Round)
                val ringStroke = Stroke(1.6.dp.toPx())
                // The Sun's disc as the renderer draws it (scene.frag: 0.0135 of the focal length), or the Canvas Sun.
                val disc = if (real != null) (SunSink.DISC_RADIUS * w).toFloat() else (7f * SunDisc.SCALE).dp.toPx()
                // (0.33, round 3) The Sun as it is seen at this level, which is what sinks (SunSink): the real sky's disc,
                // the GPU sky's 7.5 dp disc, the Canvas sky's white core; the low graphics' pale disc (with the light).
                val seenFixed = when { real != null -> disc; simple -> Float.NaN; gpuSun -> SunSink.GPU_DISC_DP.dp.toPx()
                    SunSink.ruleForTests == SunSink.Rule.VISIBLE || SunSink.ruleForTests == SunSink.Rule.ON_PATH || SunSink.ruleForTests == SunSink.Rule.CENTRE -> SunSink.CORE_DP.dp.toPx(); else -> disc }
                // The disc as drawn at this level, which the lines are cut round ([shownDisc]): the Canvas sky's pale disc
                // round its white core, not the core alone.
                val cutR = when { real != null -> disc; simple -> g.sunR; gpuSun -> SunSink.GPU_DISC_DP.dp.toPx(); else -> disc }
                // (The path's own layer: from a little over the top of its arch down to the horizon, the width of the screen.)
                val layerBounds = Rect(0f, (path.getBounds().top - stroke * 4f).coerceIn(0f, hy), w, hy)
                // (Round 12, the owner, 9 December 2026: the weather page's Sun path "is actually quite beautiful ... I want
                // you to implement that same sun path on the prayer home screen".) As there: the day's arch in gold, from
                // pale at its top to deep at the horizon, over a faint golden light that fills it down to the horizon.
                val archTop = path.getBounds().top
                // (Round 12b, the owner: "the portion of the sun path which the sun had already crossed would be different
                // from the path which the sun is going to cross".) A trail of light: the way the Sun has come is drawn, in
                // gold by day (and the sky under it fills with its light, the day so far), in moonlight silver by night,
                // brightest just behind the Sun; the way still to go is only a fine string of dots, lit as it passes.
                val tail = Path()
                val archBrush = Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB23F)), archTop, hy)
                val archStroke = Stroke(stroke * 1.4f, cap = StrokeCap.Round)
                onDrawBehind {
                    if (!showPath) return@onDrawBehind
                    val shownF = displayNow.value
                    val light = lightNow.value
                    val sunEl = scene.elevationAt(shownF)
                    val pathAlpha = pathInNow.value()
                    val sun = Offset(g.x(shownF), g.y(sunEl, shownF))
                    // (0.18) The line meets the Sun softly: it thins out towards the disc and is gone under it, instead
                    // of being cut square across the Sun's middle; the dashes of the hours to come leave the Sun the same
                    // room. And a soft shade under the line, stronger by day, so that it reads on a bright hazy sky, on
                    // dark land and on light sand alike.
                    val reach = disc * 3.2f
                    // (The strokes are in plain colours in a layer of their own and the fade is taken out around the
                    // Sun with one gradient-filled circle: a gradient along a dashed stroke killed the emulator's
                    // graphics, 0.18.0.)
                    val shade = Color.Black.copy(alpha = (0.07f + 0.08f * light.day) * pathAlpha)
                    drawContext.canvas.saveLayer(layerBounds, Paint())
                    clipRect(0f, 0f, w, hy) {
                        // The day still to come: dots.
                        for (k in dottedShade.indices) drawPath(path, MarkRing.copy(alpha = SunDots.DARK[k] * pathAlpha), style = dottedShade[k])
                        val bright = SunDots.bright(sunEl)
                        drawPath(path, Color(0xFFFFD98A), alpha = SunDots.gold(bright) * pathAlpha,   // (plain colour: a gradient on a dashed stroke broke the emulator, 0.18)
                            style = Stroke(dotted.width + 2 * SunDots.GROWS_DP.dp.toPx() * bright, cap = StrokeCap.Round, pathEffect = dotted.pathEffect))
                        // (0.23) The day so far, in gold: the path up to the Sun (not a side of the screen: the real path
                        // can turn back on itself in the tropics, and runs right to left in the southern hemisphere).
                        if (hasDay && shownF > dayFrom) sunPath(scene, g, minOf(shownF, dayTo), passed, from = dayFrom) else passed.rewind()
                        if (!passed.isEmpty) {
                            val upTo = minOf(shownF, dayTo)
                            // (10 December 2026, the owner: "the sun seems to have a very weird visual bug. It has a line
                            // coming down from the sun and some weird colors ... like the completed section is a different
                            // color".) The light that filled the day so far down to the horizon ended in an upright edge
                            // under the Sun: gone. The way the Sun has come is told by its gold line alone.
                            // (26 December 2026) No dots under the way the Sun has come: their dark edge would show beside its gold line.
                            // (Taken out of this layer, not left undrawn: the dots ahead must stand still while the Sun moves.)
                            drawPath(passed, Color.Black, style = overDots, blendMode = BlendMode.Clear)
                            drawPath(passed, shade, style = dashShade)
                            drawPath(passed, archBrush, alpha = 0.9f * pathAlpha, style = archStroke)
                            // Brightest just behind the Sun: the last hour and a half of its way, in steps that grow brighter.
                            // (26 December 2026) With the Sun gone it goes too, over the next minutes: it had stayed all
                            // night, a pale piece with a blunt beginning on the gold line by Maghrib's mark.
                            val left = 1f - smoothstep(0f, TAIL_GOES, (shownF - dayTo).toFloat())
                            if (left > 0f) for (k in 0 until 4) {
                                val a = maxOf(dayFrom, upTo - (4 - k) * TAIL_STEP)
                                if (a >= upTo) continue
                                sunPath(scene, g, upTo, tail, from = a)
                                drawPath(tail, light.sunGlow.copy(alpha = 0.10f * pathAlpha * left), style = glowStroke)
                            }
                            if (left > 0f) drawPath(tail, light.sunCore.copy(alpha = 0.85f * pathAlpha * left), style = coreStroke)
                        }
                    }
                    // (What is left of the line: nothing within 0.24 of the reach, all of it from 0.62 on. 0.31: round the
                    // disc where it is drawn, g.discY, a little under the path as it sinks into the horizon.)
                    // (16 December 2026: the low graphics' disc on its path's own point, SunDisc.LOW_DP.)
                    val seen = if (seenFixed.isNaN()) g.sunR else seenFixed
                    val discAt = Offset(g.discX(shownF, seen), g.discY(shownF, seen))
                    drawCircle(Brush.radialGradient(0f to Color.Black, 0.24f to Color.Black, 0.62f to Color.Transparent, 1f to Color.Transparent, center = discAt, radius = reach),
                        reach, discAt, blendMode = BlendMode.DstOut)
                    drawContext.canvas.restore()
                    // (0.23) Under the horizon, from Fajr to sunrise and from sunset to Isha, the path goes on at the Sun's
                    // real depth, faint and dashed, to the marks of Fajr and Isha.
                    // The night still to come: dots; the night the Sun has gone through: a silver line, as moonlight.
                    // (16 December 2026) Behind the disc while any of it shows, never across it: the path is now the disc's
                    // centre's own, so its night part runs from the horizon down to the disc's middle while the disc
                    // rises out of the land and sinks into it, and its silver line lay across the part of the disc over
                    // the land (the device recordings of 16 December, every level). As the welcome cover's path (16bd3b82).
                    shownDisc(hole, holeScratch, g, shownF, seen, cutR)
                    clipPath(hole, ClipOp.Difference) {
                        drawPath(night, Color.White.copy(alpha = 0.42f * pathAlpha), style = dotted)
                        nightPassed.rewind()
                        if (shownF > g.edgeStart) nightPassed.addPath(sunPath(scene, g, minOf(shownF, if (hasDay) dayFrom else g.edgeEnd), from = g.edgeStart))
                        if (hasDay && shownF > dayTo) nightPassed.addPath(sunPath(scene, g, minOf(shownF, g.edgeEnd), from = dayTo))
                        if (!nightPassed.isEmpty) {
                            drawPath(nightPassed, NightSilver.copy(alpha = 0.16f * pathAlpha), style = nightGlow)
                            drawPath(nightPassed, NightSilver.copy(alpha = 0.72f * pathAlpha), style = nightCore)
                        }
                    }
                    // The Sun behind the land: a ring where it is, as bright as the land hides it.
                    val top = landTop?.invoke(sun.x)
                    if (top != null && sunEl > -1.0) {
                        // (0.31, the review) Not while the Sun goes down into the horizon itself: over the path's last
                        // radius the disc is seen sinking (SunSink), and a ring hung there under the horizon.
                        // (0.32: and while the disc leaves the path for the horizon, SimpleArch.sinkAt, which since 0.32
                        // is measured in time and may begin before the path is within a radius of the horizon.)
                        val sinking = minOf(g.horizonUnder(shownF)?.let { smoothstep(0f, disc, it - sun.y) } ?: 1f, 1f - g.sinkAt(shownF, seen))
                        val hidden = sunHidden(sun.y, top, disc, sunEl) * pathAlpha * sinking
                        if (hidden > 0.01f) {
                            drawCircle(Color.Black.copy(alpha = 0.16f * hidden), disc * 1.9f, sun)
                            drawCircle(light.sunGlow.copy(alpha = 0.30f * hidden), disc * 1.6f, sun)
                            drawCircle(light.sunCore.copy(alpha = 0.95f * hidden), disc * 1.15f, sun, style = ringStroke)
                            drawCircle(Color.White.copy(alpha = 0.85f * hidden), disc * 0.32f, sun)
                        }
                    }
                }
            }
        }
        Box(Modifier.graphicsLayer { alpha = pathFade() }.then(pathLayer))

        // 5 · Over the land: the night part of the path, the prayers on it, and the birds. (Built once per scene and
        // size, like the path; the moment is read while drawing.)
        val marksLayer = remember(scene, layout, rtl, live, ambient, showPath, real != null, simple, gpuSun) {
            Modifier.fillMaxSize().drawWithCache {
                val w = size.width; val h = size.height
                val hy = h * layout.horizon
                val g = SkyGeometry(scene, w, hy, h * layout.arcTop, h * layout.ground, sunRadius(w))
                // Each prayer at the Sun's real position at its moment: in the sky on the path, on the horizon at Shuruq
                // and Maghrib, below it (in the land) at Fajr and Isha.
                val marks = scene.events.map { (p, t) ->
                    val f = scene.path.fraction(t)
                    Triple(p, f, prayerMark(scene, g, f))
                }
                // (16 December 2026) The disc as seen and drawn at this level (as the path's layer): the marks are cut round
                // the part of it over the land, never drawn across it.
                val seenR = when { real != null -> (SunSink.DISC_RADIUS * w).toFloat(); simple -> g.sunR; gpuSun -> SunSink.GPU_DISC_DP.dp.toPx(); else -> SunSink.CORE_DP.dp.toPx() }
                val cutR = when { real != null -> seenR; simple -> g.sunR; gpuSun -> seenR; else -> 7.dp.toPx() }
                val hole = Path(); val holeScratch = Path()
                onDrawBehind {
                    val shownF = displayNow.value
                    val marksIn = marksInNow.value()
                    // A mark fills as the Sun passes it, over a few minutes of the day, rather than switching.
                    val soft = 4.0 / (24 * 60)
                    // (0.30) Where the Sun's disc stands on a mark (Shuruq and Maghrib at the arch's ends, a prayer the
                    // Sun is dragged to), the mark gives way to it: drawn over it, the next prayer's gold ring turned
                    // the setting Sun into a ring, and it seemed to vanish as it reached the horizon (the owner, 29
                    // November 2026: "when it sets ... it just disappears"). Not where the Sun is not drawn (night).
                    val sunEl = scene.elevationAt(shownF)
                    val sunAt = Offset(g.x(shownF), g.y(sunEl, shownF))
                    val sunShown = sunDiscShown(sunEl)
                    val near = 9.dp.toPx(); val clear = 20.dp.toPx()
                    // (11 December 2026, the owner, of 10 December's 15 dp ring round a mark the Sun reached: "that circle
                    // is huge ... that smaller circle in the middle should be there, shouldn't disappear. But it should be
                    // just a little different because the sun has passed through it.") The mark stays, at its own size,
                    // and lights up where the Sun's disc stands on it: a dot filled with the Sun's own light, a thin gold
                    // rim at the mark's edge and a soft glow no wider than twice the mark ([PrayerMarkLook]).
                    val glowR = PrayerMarkLook.GLOW_DP.dp.toPx()
                    val edgeR = PrayerMarkLook.EDGE_DP.dp.toPx()
                    val dotR = PrayerMarkLook.DOT_DP.dp.toPx()
                    val rimStroke = Stroke(PrayerMarkLook.RIM_STROKE_DP.dp.toPx())
                    // (26 December 2026) Cut to the disc itself, no wider: the disc whole in front, the mark whole behind it, coming out
                    // from under it. (Cut 2.5 dp round the disc, as the lines are, a bite was gone from the top of Maghrib's mark.)
                    shownDisc(hole, holeScratch, g, shownF, seenR, cutR, room = 0.dp)
                    if (showPath) clipPath(hole, ClipOp.Difference) { marks.forEach { (p, f, pt) ->
                        // (16 December 2026, the lead, of the device recordings) A mark under the horizon (Maghrib's a few
                        // minutes after the true sunset, Fajr, Isha) is a small, quiet mark in the land, as the night's
                        // dots: no glow, no light of the Sun on it, the next prayer's ring thin and still. Now that the
                        // path is the disc's centre's, Maghrib's mark lies just under the sinking disc, and lit and
                        // glowing there it read as a second Sun under the Sun. Its full look over the horizon only.
                        val inLand = smoothstep(hy - 1.dp.toPx(), hy + 3.dp.toPx(), pt.y)
                        val onSun = sunShown * (1f - smoothstep(near, clear, (pt - sunAt).getDistance())) * (1f - inLand)
                        val passed = smoothstep(-1f, 1f, ((shownF - f) / soft).toFloat())
                        val look = PrayerMarkLook.of(onSun, passed)
                        // (16 December 2026, the lead, of the device's 3x crops) With the disc 0.6 of its old size
                        // (SunDisc.SCALE) a mark (4.6 dp) is larger than the Sun's disc: the lit look of one it stood on, its
                        // gold rim and glow, showed round the disc as a gold crescent, a second Sun. Near the Sun the rim, the
                        // glow and the next prayer's ring fade; the mark's dot (lit by the Sun) and its dark ring stay (the
                        // owner, 11 December 2026: the mark stays, a little different for the Sun's passing), and the path
                        // and the marks are cut 2.5 dp round the disc (shownDisc).
                        val nearSun = 1f - onSun
                        // (21 December 2026, the device's 3x crops) The mark's dark ring (4.6 dp) still showed round the cut as a
                        // dark crescent hugging the disc: a mark the cut round the disc overlaps is behind the Sun, and fades
                        // out until the disc has passed it by 2 dp, then is back, as it is (the Sun is in front of the path).
                        val behind = sunShown * (1f - inLand) * (1f - smoothstep(cutR + 2.5.dp.toPx() + edgeR, cutR + 4.5.dp.toPx() + edgeR,
                            (pt - Offset(g.discX(shownF, seenR), g.discY(shownF, seenR))).getDistance()))
                        val markAlpha = marksIn * (1f - behind)
                        val dotColour = androidx.compose.ui.graphics.lerp(MarkGold, MarkLit, look.dotLit)
                        if (look.glowAlpha * nearSun > 0.01f) drawCircle(Brush.radialGradient(0f to MarkLit.copy(alpha = look.glowAlpha * nearSun * markAlpha),
                            0.45f to MarkLit.copy(alpha = 0.45f * look.glowAlpha * nearSun * markAlpha), 1f to Color.Transparent, center = pt, radius = glowR), glowR, pt)

                        // Below the horizon a mark sits on the land: a little shade, no wider than the mark, keeps it readable.
                        if (inLand > 0.01f) drawCircle(Color.Black.copy(alpha = 0.26f * markAlpha * inLand), edgeR + 1.dp.toPx(), pt)
                        when {
                            p == scene.next -> {
                                // The next prayer's ring breathes, slowly, while it waits (and holds still on the Sun); in the
                                // land only a thin ring on the dark mark.
                                val breath = if (ambient) 0.5f + 0.5f * sin(2 * PI * nowNow.value() * 40).toFloat() else 0.5f
                                drawCircle(Sky.GoldOnSky.copy(alpha = (0.16f + 0.16f * breath) * markAlpha * (1f - onSun) * (1f - inLand)), ((9f + 3f * breath) * NEXT_HALO).dp.toPx(), pt)
                                if (inLand > 0.01f) drawCircle(MarkRing.copy(alpha = 0.8f * markAlpha * inLand), edgeR, pt)
                                // (26 December 2026) On a bright cloud the gold ring has the dots' soft dark edge, as the other marks have theirs.
                                for (k in SunDots.DARK.indices) drawCircle(MarkRing.copy(alpha = SunDots.DARK[k] * markAlpha * nearSun * (1f - inLand)),
                                    PrayerMarkLook.NEXT_RING_DP.dp.toPx(), pt, style = Stroke((1.8f + 2 * SunDots.WIDER_DP[k]).dp.toPx()))
                                drawCircle(Sky.GoldOnSky.copy(alpha = markAlpha * nearSun * (1f - 0.25f * inLand)), PrayerMarkLook.NEXT_RING_DP.dp.toPx() - 1.2f * inLand * density,
                                    pt, style = Stroke((1.8f - 0.7f * inLand).dp.toPx()))
                                if (onSun > 0.01f) drawCircle(dotColour.copy(alpha = onSun * markAlpha), dotR, pt)
                            }
                            else -> {
                                // (Round 12) As on the weather page's Sun path: a gold dot in a dark ring; the prayers
                                // still to come a little paler than those the Sun has passed.
                                // (Round 12b) Passed: a gold dot in a dark ring, as the trail of light has reached it. To
                                // come: an empty ring on the dots, waiting to be lit.
                                // (16 December 2026, the lead) In the land a passed mark is as dark and muted as the rest: its
                                // gold dot, filled and pale, lay right under the rising Sun at Shuruq and read as a second Sun
                                // in the dunes. Dimmed there to a small, dull gold in the dark mark; the waiting marks' gold
                                // ring dimmed the same. The full look over the horizon only.
                                drawCircle(MarkRing.copy(alpha = maxOf(look.edgeAlpha, 0.8f * inLand) * markAlpha), edgeR, pt)
                                val landDim = 1f - 0.72f * inLand
                                if (look.dotAlpha > 0f) drawCircle(dotColour.copy(alpha = look.dotAlpha * markAlpha * landDim), dotR * (1f - 0.3f * inLand), pt)
                                if (look.hollowAlpha > 0f) drawCircle(MarkGold.copy(alpha = look.hollowAlpha * markAlpha * landDim), PrayerMarkLook.HOLLOW_DP.dp.toPx(), pt, style = Stroke(1.3.dp.toPx()))
                                if (look.rimAlpha * nearSun > 0.01f) drawCircle(MarkGold.copy(alpha = look.rimAlpha * nearSun * markAlpha), edgeR, pt, style = rimStroke)
                            }
                        }
                    } }
                    // (26 December 2026) By night a small quiet point says where the Sun is on its path under the land; until then
                    // the travelled line only ended there. It comes once the Sun is well under the horizon, clear of Maghrib's mark.
                    if (showPath) {
                        val at = Offset(g.discX(shownF, seenR), g.discY(shownF, seenR))
                        val here = marksIn * smoothstep(3.dp.toPx(), 9.dp.toPx(), at.y - seenR - (g.horizonUnder(shownF) ?: hy))
                        if (here > 0.01f) {
                            drawCircle(NightSilver.copy(alpha = 0.16f * here), NightPoint.HALO_DP.dp.toPx(), at)
                            drawCircle(MarkRing.copy(alpha = 0.55f * here), NightPoint.RING_DP.dp.toPx(), at)
                            drawCircle(NightSilver.copy(alpha = 0.92f * here), NightPoint.DOT_DP.dp.toPx(), at)
                        }
                    }
                    if (live && birdsFly(scene, shownF)) birds(nowNow.value(), scene, shownF, lightNow.value, w, h * layout.cloudTop, hy, rtl)
                }
            }
        }
        Box(Modifier.graphicsLayer { alpha = pathFade() }.then(marksLayer))
    }
}

/** (16 December 2026) The next prayer's breathing halo against its old 9 to 12 dp, as its ring ([PrayerMarkLook.NEXT_RING_DP]: 5.5 to 4.5). */
private const val NEXT_HALO = 4.5f / 5.5f

private const val CYCLE_SECONDS = 240.0
/** How long the ringing screen's sky and land wait for the clouds before they are shown without them ([LivingSky]'s cloudsLater). */
private const val CLOUDS_GRACE_MS = 1_000L

/**
 * (16 December 2026) Into [hole]: the part of the Sun's disc (centre on its path at [f] for the seen radius [seenR], drawn
 * [cutR] px across, [room] more) that stands over the horizon under it, which the path's lines and the prayers' marks are cut
 * round, never drawn across. Under the horizon the land hides the disc, and the night's path and the marks go on there.
 * Empty when none of the disc shows.
 */
private fun DrawScope.shownDisc(hole: Path, scratch: Path, g: SkyGeometry, f: Double, seenR: Float, cutR: Float, room: androidx.compose.ui.unit.Dp = 2.5.dp) {
    hole.rewind()
    if (g.sinkAt(f, seenR) >= 0.999f) return
    val c = Offset(g.discX(f, seenR), g.discY(f, seenR))
    val r = cutR + room.toPx()   // (16 December 2026: 2.5 dp round the disc, was 1, its glow's core: no gold touches its edge)
    hole.addOval(Rect(c, r))
    val horizon = g.horizonUnder(f) ?: return
    if (c.y + r <= horizon) return
    // (Into a path of its own, not one of the two operands: the rest of the disc over the horizon.)
    scratch.rewind()
    scratch.addRect(Rect(c.x - r, c.y - r, c.x + r, horizon + 1.dp.toPx()))
    val circle = Path().apply { addOval(Rect(c, r)) }
    hole.rewind()
    hole.op(circle, scratch, PathOperation.Intersect)
}

/** (26 December 2026) The point that says where the Sun is on its path by night: a small silver dot in a dark ring, half a mark's size, with a faint halo. */
internal object NightPoint { const val DOT_DP = 2.3f; const val RING_DP = 3.6f; const val HALO_DP = 6f }

/** (Round 12) The prayers' marks on the Sun's path, as the weather page's Sun card draws them. */
private val MarkRing = Color(0xFF1B2B44)
private val MarkGold = Color(0xFFF1C878)
/** (11 December 2026) A mark the Sun stands on, lit: the Sun's own warm white. */
private val MarkLit = Color(0xFFFFF4D8)

/**
 * (11 December 2026) How a prayer's mark on the Sun's path is drawn: [onSun] how far the Sun's disc stands on it (0..1),
 * [passed] how far the Sun has gone past it (0..1). Away from the Sun exactly round 12b's mark (a dark disc [EDGE_DP], a
 * gold dot [DOT_DP] once passed, an empty gold ring [HOLLOW_DP] before). On the Sun it stays, at the same size, and only
 * lights up: the dot filled in the Sun's light ([dotLit]), a thin gold rim on its edge, a soft glow out to [GLOW_DP].
 */
internal data class PrayerMarkLook(
    val edgeAlpha: Float, val dotAlpha: Float, val dotLit: Float, val hollowAlpha: Float, val rimAlpha: Float, val glowAlpha: Float,
) {
    companion object {
        const val EDGE_DP = 4.6f
        const val DOT_DP = 3.1f
        const val HOLLOW_DP = 2.9f
        /** (16 December 2026: 4.5, from 5.5, so the Sun's disc and glow, 0.6 and 0.8 of theirs (SunDisc), stay clearly the larger.) */
        const val NEXT_RING_DP = 4.5f
        const val RIM_STROKE_DP = 1.1f
        const val GLOW_DP = 8.5f
        /** The widest thing drawn for a mark because the Sun is on it (10 December's ring was 15 dp, 17 with its shade). */
        val LARGEST_DP = maxOf(GLOW_DP, EDGE_DP + RIM_STROKE_DP / 2f, NEXT_RING_DP + 0.9f)

        fun of(onSun: Float, passed: Float): PrayerMarkLook {
            val s = onSun.coerceIn(0f, 1f); val p = passed.coerceIn(0f, 1f)
            return PrayerMarkLook(
                edgeAlpha = (0.55f + 0.35f * p) * (1f - 0.6f * s),
                dotAlpha = p + (1f - p) * s,
                dotLit = s,
                hollowAlpha = 0.9f * (1f - p) * (1f - s),
                rimAlpha = s,
                glowAlpha = 0.5f * s,
            )
        }
    }
}

/**
 * (26 December 2026) The dots of the day still to come. Their dark edge falls off softly, in three steps laid over one
 * another (as does the next prayer's ring's): one hard edge made a small grey ring of each dot. By day their gold is full,
 * for the shade under it showed through as a dull middle; in the dark it is as quiet as it always was.
 */
internal object SunDots {
    /** The edge's steps: how much wider than the dot on each side, and how dark. */
    val WIDER_DP = floatArrayOf(1.15f, 0.8f, 0.45f)
    val DARK = floatArrayOf(0.07f, 0.09f, 0.25f)
    /** How much larger the gold is on each side by day. */
    const val GROWS_DP = 0.1f
    /** How bright the sky behind the path is, by the Sun's height: 0 until 4 degrees under the horizon, 1 from 3 degrees up. */
    fun bright(elevation: Double): Float = smoothstep(-4f, 3f, elevation.toFloat())
    /** How strong the gold is. */
    fun gold(bright: Float): Float = 0.70f + 0.27f * bright
}

/** (Round 12b) The night's way that the Sun has gone through, in moonlight. */
private val NightSilver = Color(0xFFC9D8F2)
/** (Round 12b) The bright tail behind the Sun: four steps of this much of the day (22 minutes each). */
private const val TAIL_STEP = 22.0 / (24 * 60)
/** (26 December 2026) How long after the Sun its tail is gone (of the day: 12 minutes). */
private const val TAIL_GOES = 12f / (24 * 60)

/**
 * Where the Sun rises and sets, the land opens onto the true horizon (0.9.7): within about 34 dp of those points no
 * layer of land stands above the horizon line, so the Sun meets the horizon exactly at the moment of Shuruq and of
 * Maghrib, where their marks are. Returns 1 at the opening, 0 away from it. Shared by both renderers (the land shader
 * has the same rule, `openAt`) and the tests.
 */
/**
 * How much higher the Sun's visible upper edge stands than its centre's true elevation [el] (degrees): its radius
 * (16') plus refraction, scaled so that at the standard sunrise and sunset elevation (−50') the edge is exactly on the
 * horizon, and fading out between there and 4° below, where nothing is seen.
 */
/**
 * (Polish hunt, 15 December 2026) Whether the weather's opening has moved since the real sky last saw it at [seen] (NaN:
 * never seen): while it moves the page's panel in the picture moves with it, so every frame must be drawn.
 */
internal fun panelMoved(seen: Float, open: Float): Boolean = seen.isNaN() || kotlin.math.abs(open - seen) > 0.0005f

/**
 * (0.20; 0.23) How much the land hides the Sun's disc (0 seen .. 1 hidden): the Sun at [sunY] (px, its centre), the land's
 * top at its x [landTop], the disc's radius [disc], its true elevation [el]. The Sun itself is drawn behind the land at
 * every level (hidden as in real life, the owner's choice, 18 November 2026); this says how strongly the ring on the path
 * shows where it is: softly, over a little more than the disc's height as it goes behind the skyline, never at a stroke.
 */
internal fun sunHidden(sunY: Float, landTop: Float, disc: Float, el: Double): Float =
    // (0.30: from a fifth of the disc over the land, not three fifths: while most of the disc still shows over the land,
    // a ring drawn on it made the setting Sun look like a ring.)
    smoothstep(-disc * 0.2f, disc * 1.4f, sunY - landTop) * smoothstep(-1.0f, -0.4f, el.toFloat())

/**
 * (0.30) How much of the Sun's disc the medium and the low graphics draw, for its true elevation [el] (degrees): all of
 * it until the moment of sunset (−0.83°: Maghrib, its upper edge on the horizon), gone a minute or so later (−1.10°),
 * and the same at sunrise the other way; as the real sky's disc (scene.frag, `sunLight`). The land in front of it hides
 * it as it goes. Until 0.29 the disc faded with its glow from 0.5° up (some three minutes before Maghrib) and was at half
 * strength at the moment of sunset: the Sun seemed to go as soon as it began to set (the owner, 29 November 2026: "when
 * it starts setting or rising, it just disappears ... It should be visible all the way down until it fully sets").
 */
internal fun sunDiscShown(el: Double): Float = smoothstep(-1.10f, -0.80f, el.toFloat())

/**
 * (0.30) How much of the Sun's glow (its halo and rays) is drawn: all of it until the Sun is half a degree from setting,
 * then fading with the light of the air to nothing at 2.5° below (it lingers a little after the disc, as the glow does).
 */
internal fun sunGlowShown(el: Double): Float = smoothstep(-2.5f, -0.5f, el.toFloat())

internal fun horizonLift(el: Double): Double {
    val r0 = Atmosphere.refraction(-0.8333)
    if (el >= -0.8333) return Atmosphere.refraction(el) * (0.5667 / r0) + 0.2667
    val t = ((el + 4.0) / (4.0 - 0.8333)).coerceIn(0.0, 1.0)
    return 0.8333 * t * t * (3 - 2 * t)
}

internal fun horizonOpening(x: Float, riseX: Float, setX: Float, density: Float): Float {
    fun one(c: Float): Float { val d = abs(x - c) / density; return 1f - smoothstep(12f, 34f, d) }
    return max(one(riseX), one(setX))
}

/**
 * (22 December 2026) Where the Sun rises and sets, the farthest land meets the true horizon: across the disc and its
 * glow, easing back to the natural skyline on either side. Every level but the real sky cuts its disc at the true horizon
 * (or draws it whole behind the land), so that it is gone at the true sunset; where the far land lay a few dp under that
 * horizon (the medium dunes' far humps, by up to 4 dp since the dunes of ad4b71e4 and 2e72022b, and the Canvas and low
 * dunes' far plain by up to 2 dp), a strip of sky showed between the disc's cut edge and the land, and the disc's last sliver floated in
 * the air (the lead, of the medium stills, 22 December). The land is only ever lifted to the horizon, never lowered:
 * a skyline standing over it (a range, a treeline, a dune) stays as it is, and the Sun goes behind it there.
 * The land shader does the same (land_layer.agsl, `sunMeet`); `SunMeetsTheLandTest` locks it.
 */
internal object SunMeet {
    /** Full within this distance of where the disc meets the horizon (dp): the disc's drift as it sinks, and its bloom. */
    const val CORE_DP = 34f   // (26 December 2026: 30 until then; on the constant curve a low arch's glow reaches 33 dp from the crossing)
    /** Back to the natural skyline at this distance (dp). */
    const val EASE_DP = 60f

    fun weight(x: Float, riseX: Float, setX: Float, density: Float): Float =
        1f - smoothstep(CORE_DP, EASE_DP, min(abs(x - riseX), abs(x - setX)) / density)

    /** The farthest land's top [y] at [x] (px), lifted to the true horizon [horizonY] where the Sun rises and sets. */
    fun top(y: Float, x: Float, horizonY: Float, riseX: Float, setX: Float, density: Float): Float =
        if (y <= horizonY) y else y + (horizonY - y) * weight(x, riseX, setX, density)

    /**
     * Where the disc meets the horizon as it rises and sets (px): its centre's x where its path crosses the horizon
     * ([SkyGeometry.dayFrom], [SkyGeometry.dayTo]; on a day of the wave half the disc is hidden there). Not the marks'
     * x ([sunriseSunsetX]): a calculation's minutes of caution put Maghrib up to 7 minutes after the true sunset, 4 dp
     * on. Far off screen where the Sun does not rise or set.
     */
    fun x(scene: SkyScene, g: SkyGeometry): Pair<Float, Float> {
        val rises = scene.events.any { it.first == Prayer.SHURUQ }; val sets = scene.events.any { it.first == Prayer.MAGHRIB }
        return (if (rises) g.discX(g.dayFrom, g.sunR) else -1e5f) to (if (sets) g.discX(g.dayTo, g.sunR) else -1e5f)
    }
}

/** Where on screen the Sun rises and sets today (far off screen when it does not, as in polar day or night). */
internal fun sunriseSunsetX(scene: SkyScene, g: SkyGeometry): Pair<Float, Float> {
    val rise = scene.events.firstOrNull { it.first == Prayer.SHURUQ }?.let { g.x(scene.path.fraction(it.second)) } ?: -1e5f
    val set = scene.events.firstOrNull { it.first == Prayer.MAGHRIB }?.let { g.x(scene.path.fraction(it.second)) } ?: -1e5f
    return rise to set
}

/**
 * Where a prayer's mark sits (0.9.7): at the Sun's real position at that moment, on the same scale as the path. So
 * Shuruq and Maghrib (the Sun's upper edge on the horizon, 0.83° below it) sit on the horizon itself, which the land
 * leaves open there, and Fajr and Isha (the Sun 15–20° down) sit below the horizon, in the land, where the Sun is.
 */
internal fun prayerMark(scene: SkyScene, g: SkyGeometry, f: Double): Offset = Offset(g.x(f), g.y(scene.elevationAt(f), f))

private val densityHolder = floatArrayOf(2.625f)
private fun densityOf() = densityHolder[0]

/** Tests render without a GPU and need each frame's sky at once; the app computes it off the main thread. */
internal object SkyCompute {
    @Volatile var synchronous = false
}

/**
 * The atmosphere table for the moment shown: the first one at once (so the first frame is right), then each new one
 * computed off the main thread, the latest request winning, while the previous table stays on screen.
 */
@Composable
private fun rememberSkyLight(look: SkyLook?, view: SkyView?, capAlt: Double): SkyLight? {
    val key = if (look != null && view != null) SkyLight.key(look, view, capAlt) else null
    if (SkyCompute.synchronous) return remember(key) { key?.let { SkyLight.compute(it) } }
    val first = remember(key == null) { key?.let { SkyLight.compute(it) } }
    var latest by remember { mutableStateOf<SkyLight?>(null) }
    val keyState = rememberUpdatedState(key)
    LaunchedEffect(Unit) {
        snapshotFlow { keyState.value }.filterNotNull().distinctUntilChanged().conflate().collect { k ->
            if (latest?.key != k) latest = withContext(Dispatchers.Default) { SkyLight.compute(k) }
        }
    }
    return latest ?: first
}

/** The computed sky laid out on the screen (for the Canvas renderer): a small image stretched over the header. */
private fun screenSky(light: SkyLight, view: SkyView): ImageBitmap {
    val cols = Atmosphere.NX; val rows = 64
    val px = IntArray(cols * rows)
    for (y in 0 until rows) {
        val alt = view.altitudeAt((y + 0.5f) / rows * view.h)
        val v = Atmosphere.rowOf(alt)
        for (x in 0 until cols) px[y * cols + x] = Atmosphere.sample(light.lut, x / (cols - 1.0), v)
    }
    return android.graphics.Bitmap.createBitmap(px, cols, rows, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

internal fun interpolate(samples: List<Pair<Double, Double>>, f: Double): Double {
    // Samples are in time order: find the last one at or before f.
    var lo = 0; var hi = samples.size - 1
    while (lo < hi) { val m = (lo + hi + 1) / 2; if (samples[m].first <= f) lo = m else hi = m - 1 }
    val i = lo.coerceIn(0, samples.size - 2)
    val (f0, e0) = samples[i]; val (f1, e1) = samples[i + 1]
    return if (f1 == f0) e0 else e0 + (e1 - e0) * ((f - f0) / (f1 - f0))
}

/** The Sun's path from [from] to [upTo] (fractions of the day), through the geometry's own points, into [into]. */
internal fun sunPath(scene: SkyScene, g: SkyGeometry, upTo: Double = 1.0, into: Path = Path(), from: Double = 0.0): Path = into.apply {
    rewind()
    var first = true
    fun to(f: Double) { val x = g.x(f); val y = g.y(scene.elevationAt(f), f); if (first) { moveTo(x, y); first = false } else lineTo(x, y) }
    to(from)
    // (Round 12b) The wave runs from midnight to midnight, which may lie a little before or after the clock's day.
    if (from < 0.0) { var f = from + 0.004; while (f < minOf(0.0, upTo)) { to(f); f += 0.004 } }
    for (f in g.pathFractions) { if (f >= upTo) break; if (f > from) to(f) }
    if (upTo > 1.0) { var f = maxOf(1.0, from) + 0.004; while (f < upTo) { to(f); f += 0.004 } }
    to(upTo)
}

// ---------------------------------------------------------------------------------------------------------------------
// Stars, moon, shooting stars

private class Star(val x: Float, val y: Float, val r: Float, val brightness: Float, val phase: Float)

/** A fixed field, so the sky does not reshuffle between frames or screens. */
private fun starField(n: Int): List<Star> {
    val rnd = java.util.Random(1448)
    return List(n) {
        val big = rnd.nextFloat() < 0.10f
        Star(rnd.nextFloat(), rnd.nextFloat(), if (big) 1.3f else 0.5f + rnd.nextFloat() * 0.5f,
            if (big) 0.95f else 0.3f + rnd.nextFloat() * 0.5f, rnd.nextFloat())
    }
}

private const val MILKY_WAY_TILT = -24f

/** How much of a star's light reaches us at a height in the sky (0 = top of the scene, 1 = horizon). */
private fun extinction(low: Float): Float = 1f - smoothstep(0.45f, 1f, low)

/** A tile of fine random grain, repeated over the sky. Made once. */
private fun grain(): ShaderBrush {
    val n = 64
    val rnd = java.util.Random(7)
    val px = IntArray(n * n) { val v = 96 + rnd.nextInt(64); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
    val bmp = android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
}

/** Fine stars gathered along the Milky Way: x along the band (−1…1), y across it (roughly −1…1, most near the middle). */
private fun dustField(n: Int): List<Star> {
    val rnd = java.util.Random(2718)
    return List(n) {
        val across = (rnd.nextGaussian() * 0.45).toFloat().coerceIn(-1.2f, 1.2f)
        Star(rnd.nextFloat() * 2f - 1f, across, 0.35f + rnd.nextFloat() * 0.4f, 0.25f + rnd.nextFloat() * 0.6f, rnd.nextFloat())
    }
}

/** Now and then, on a dark night, a meteor: a short bright streak high in the sky. */
private fun DrawScope.shootingStar(time: Float, night: Float, w: Float, maxY: Float) {
    if (night < 0.8f) return
    // Rare, as they are: one in every other minute of the cycle (about every two minutes), lasting about a second.
    val period = 1f / 4f
    val k = (time / period).toInt()
    if (k % 2 == 1) return
    val local = (time - k * period) / period
    if (local > 0.02f) return
    val rnd = java.util.Random(k * 7919L + 3)
    val p = local / 0.02f
    // High up and off to one side, clear of the countdown, falling across the corner of the sky.
    // (25 December 2026: and under the top row's buttons, beside which it read as a scratch in the screen.)
    val start = Offset(w * (0.70f + rnd.nextFloat() * 0.25f), 108.dp.toPx() + maxY * rnd.nextFloat() * 0.22f)
    val dir = Offset(-0.85f, 0.52f)
    val len = w * 0.22f
    val head = start + dir * (len * p)
    val tail = start + dir * (len * max(0f, p - 0.35f))
    val fade = sin(PI * p).toFloat()
    drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * fade)), tail, head), tail, head, 1.6.dp.toPx(), StrokeCap.Round)
}

// ---------------------------------------------------------------------------------------------------------------------
// Land

/** One layer of land: its top edge as a function of position, in [0, 1] (1 = highest). */
internal class Ridge(val heightDp: Float, val baseDp: Float, val shape: (Float) -> Float, val neverOver: Boolean = false)

/** The layers of land for a place, far to near, with crests that differ from place to place; [stepDp] apart along the crests. */
internal class LandField(private val ridges: List<Ridge>, private val stepDp: Float = 3f) {
    class Shapes(val fills: List<Path>, val edges: List<Path>, val bases: List<Float>, private val skyline: FloatArray, private val step: Float) {
        /** The top of the land at [x]: where it meets the sky. */
        fun skylineAt(x: Float): Float = skyline[(x / step).toInt().coerceIn(0, skyline.size - 1)]
    }

    /** [riseX], [setX]: where the Sun's disc meets the horizon as it rises and sets ([SunMeet.x]); far off: nowhere. */
    fun paths(w: Float, horizonY: Float, h: Float, density: Float, riseX: Float = -1e5f, setX: Float = -1e5f): Shapes {
        val fills = ArrayList<Path>(); val edges = ArrayList<Path>(); val bases = ArrayList<Float>()
        val step = stepDp * density
        val skyline = FloatArray((w / step).toInt() + 3) { Float.MAX_VALUE }
        // The layers spread over the depth the header gives the land, so the nearest one always fades into the page.
        val deepest = ridges.maxOf { it.baseDp }
        val spread = ((h - horizonY) / density - 12f) / deepest
        ridges.forEachIndexed { layer, r ->
            val amp = r.heightDp * density
            // (0.27) The dunes never rise over the true horizon (LandProfile.neverOverHorizon), as the GPU land.
            val base = (horizonY + r.baseDp * spread.coerceIn(0.55f, 1.4f) * density).let { if (r.neverOver) max(it, horizonY + amp) else it }
            val fill = Path(); val edge = Path()
            fill.moveTo(0f, h + 2f)
            var x = 0f
            var first = true
            while (x <= w + step) {
                // (22 December 2026) The farthest land meets the true horizon where the Sun rises and sets (SunMeet; until
                // 0.20 every layer was opened there to a dp under it, horizonOpening).
                val y0 = base - amp * r.shape(x / w)
                val y = if (layer == 0) SunMeet.top(y0, x, horizonY, riseX, setX, density) else y0
                fill.lineTo(x, y)
                val k = (x / step).toInt().coerceIn(0, skyline.size - 1)
                if (y < skyline[k]) skyline[k] = y
                if (first) { edge.moveTo(x, y); first = false } else edge.lineTo(x, y)
                x += step
            }
            fill.lineTo(w + step, h + 2f); fill.close()
            fills += fill; edges += edge; bases += base
        }
        return Shapes(fills, edges, bases, skyline, step)
    }
}

internal fun landField(seed: Long, terrain: Terrain): LandField {
    val rnd = java.util.Random(seed * 31 + 17)
    fun ph() = rnd.nextFloat() * 6.283f
    return when (terrain) {
        Terrain.DUNES -> {
            // A dune: a long gentle windward slope and a steeper slip face; nearer dunes are bigger and wider apart.
            fun dune(freq: Float, p: Float, p2: Float): (Float) -> Float = { u ->
                val t = 2 * PI.toFloat() * freq * u + p
                val v = sin(t) + 0.36f * sin(2 * t + 0.9f) + 0.12f * sin(5.3f * freq * u + p2)
                ((v + 1.3f) / 2.6f).coerceIn(0f, 1f).pow(1.25f)
            }
            // (0.27) A far plain on the true horizon and no dune over it (LandProfile.neverOverHorizon), as the GPU land.
            val far = ph(); ph()
            LandField(listOf(
                Ridge(1.5f, 1.5f, { u -> 0.5f + 0.5f * sin(2 * PI.toFloat() * 3.1f * u + far) }, neverOver = true),
                Ridge(20f, 20f, dune(1.9f, ph(), ph()), neverOver = true),
                Ridge(24f, 40f, dune(1.35f, ph(), ph()), neverOver = true),
                Ridge(26f, 66f, dune(0.95f, ph(), ph()), neverOver = true),
            ))
        }
        Terrain.HILLS -> profileField(seed, terrain, rnd)
        Terrain.MOUNTAINS -> {
            // Tall, sharp ranges far away; forested ridges and foothills nearer.
            fun peaks(p1: Float, p2: Float, p3: Float, k: Float): (Float) -> Float = { u ->
                val a = 1f - abs(sin(2.1f * PI.toFloat() * u * k + p1))
                val b = 1f - abs(sin(4.7f * PI.toFloat() * u * k + p2))
                val c = 1f - abs(sin(10.9f * PI.toFloat() * u * k + p3))
                (0.55f * a * a * a + 0.32f * b * b + 0.13f * c).coerceIn(0f, 1f)
            }
            fun rolling(freq: Float, p1: Float, p2: Float): (Float) -> Float = { u ->
                val v = 0.62f * sin(2 * PI.toFloat() * freq * u + p1) + 0.38f * sin(2 * PI.toFloat() * freq * 2.3f * u + p2)
                ((v + 1f) / 2f).coerceIn(0f, 1f)
            }
            LandField(listOf(
                Ridge(56f, 4f, peaks(ph(), ph(), ph(), 1f)),
                Ridge(34f, 20f, peaks(ph(), ph(), ph(), 1.4f)),
                Ridge(22f, 42f, rolling(1.15f, ph(), ph())),
                Ridge(22f, 68f, rolling(0.8f, ph(), ph())),
            ))
        }
        // (0.21) The green hills, the forest lake, the far north and the red rock: the very shapes the land shader draws
        // (LandProfile), the forest's treelines added, as the Canvas can draw them.
        Terrain.FOREST, Terrain.ARCTIC, Terrain.CANYON -> profileField(seed, terrain, rnd)
        Terrain.SEA -> {
            // Flat water to the horizon, a low shore in front.
            fun shore(freq: Float, p1: Float): (Float) -> Float = { u -> ((0.6f * sin(2 * PI.toFloat() * freq * u + p1) + 1f) / 2f).coerceIn(0f, 1f) }
            LandField(listOf(
                Ridge(0.5f, 0f, { 0f }),
                Ridge(0.5f, 20f, { 0f }),
                Ridge(12f, 50f, shore(1.4f, ph())),
                Ridge(16f, 70f, shore(0.8f, ph())),
            ))
        }
    }
}

private fun smooth01(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** (0.21) The Canvas land from the land shader's own profile (LandProfile): five layers, the forest's treelines on them. */
private fun profileField(seed: Long, terrain: Terrain, rnd: java.util.Random): LandField {
    val p = LandProfile.of(seed, terrain)
    val spec = p.specDp()
    return LandField(List(LandProfile.LAYERS) { l ->
        val ground: (Float) -> Float = { u -> p.height(l, u) }
        val shape = if (terrain == Terrain.FOREST && (l == 1 || l == 3)) conifers(ground, if (l == 1) 0.0065f else 0.016f, 0.42f, rnd.nextInt()) else ground
        Ridge(spec[l][0], spec[l][1], shape, LandProfile.neverOverHorizon(terrain))
    }, stepDp = if (terrain == Terrain.FOREST || terrain == Terrain.CANYON) 1f else 2f)
}

/** Ridged peaks (the mountains' crest). */
private fun peaks(p1: Float, p2: Float, p3: Float, k: Float): (Float) -> Float = { u ->
    val a = 1f - abs(sin(2.1f * PI.toFloat() * u * k + p1))
    val b = 1f - abs(sin(4.7f * PI.toFloat() * u * k + p2))
    val c = 1f - abs(sin(10.9f * PI.toFloat() * u * k + p3))
    (0.55f * a * a * a + 0.32f * b * b + 0.13f * c).coerceIn(0f, 1f)
}

private fun rolling(freq: Float, p1: Float, p2: Float): (Float) -> Float = { u ->
    val v = 0.62f * sin(2 * PI.toFloat() * freq * u + p1) + 0.38f * sin(2 * PI.toFloat() * freq * 2.3f * u + p2)
    ((v + 1f) / 2f).coerceIn(0f, 1f)
}

/**
 * (0.19) A treeline of conifers on [ground]: a pointed crown every [spacing] of the width, up to [tall] of the layer's
 * height, standing where the ground rises above a fifth of it.
 */
private fun conifers(ground: (Float) -> Float, spacing: Float, tall: Float, seed: Int): (Float) -> Float = { u ->
    val g = ground(u)
    val x = u / spacing; val i = kotlin.math.floor(x)
    var best = 0f
    for (k in -1..1) {
        val c = i + k
        val hh = ((c.toInt() * 73_856_093 xor seed) and 0xFFFF) / 65535f
        val cx = c + 0.5f + (hh - 0.5f) * 0.5f
        val t = 1f - abs(x - cx) / (0.9f + 0.3f * hh)
        best = max(best, t.coerceAtLeast(0f) * (0.55f + 0.45f * hh))
    }
    (g + tall * best * smooth01((g - 0.12f) / 0.15f)).coerceIn(0f, 1f)
}

/** The ground's own colour in plain daylight: warm sand, the sage of grass and scrub, grey-green mountains, the sea. */
private fun soilOf(terrain: Terrain): Color = when (terrain) {
    Terrain.DUNES -> Color(0xFFD9B07A)
    Terrain.HILLS -> Color(0xFF7F9A78)
    Terrain.MOUNTAINS -> Color(0xFF7D8A86)
    else -> Color(0xFF4F7F96)
}

/**
 * Each layer's own colour, far to near (0.19): the four older sceneries one colour throughout; the forest's snowy
 * range, dark conifers and the lake; the snow and the fjord; the red rock.
 */
private fun soilsOf(terrain: Terrain): List<Color> = when (terrain) {
    // (0.21: five layers, as the land shader's: the far one, the next, the water, the near shore, the bank.)
    Terrain.HILLS -> listOf(Color(0xFF8FA584), Color(0xFF6E8A5A), Color(0xFF5E7F8E), Color(0xFF6E8E4A), Color(0xFF55703A))
    Terrain.FOREST -> listOf(Color(0xFFB4BEC6), Color(0xFF2E4A3A), Color(0xFF46697A), Color(0xFF29412F), Color(0xFF22352A))
    Terrain.ARCTIC -> listOf(Color(0xFFE4EAF0), Color(0xFFD8E0E8), Color(0xFF40606F), Color(0xFF3A3E44), Color(0xFFE0E6EC))
    Terrain.CANYON -> listOf(Color(0xFFB06A4E), Color(0xFFB8532E), Color(0xFF9A6A3A), Color(0xFFC27A4E), Color(0xFFC88A5A))
    else -> List(4) { soilOf(terrain) }
}

internal object LandFoot {
    /**
     * (25 December 2026) How far above the header's foot the land begins to melt into a light page. Until then the nearest
     * land alone took the page's colour, from its crest down: over the light theme's page it was a pale strip before dark
     * dunes at dusk and at night, like snow. Over a dark page the nearest land still flows into it, as it did.
     */
    const val FADE_DP = 28f
    /** 1 over a light page, 0 over a dark one (land_layer.agsl's lightPage). */
    fun lightPage(page: Color): Float {
        val t = ((0.2126f * page.red + 0.7152f * page.green + 0.0722f * page.blue - 0.35f) / 0.20f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Atmospheric perspective: the farthest land is nearly the colour of the air at the horizon, each nearer layer shows
 * more of the ground's own colour (as the light of the moment colours it) and is closer to the page colour, and the
 * nearest fades into the page itself, so the land flows into the day's times beneath it. Mist lies in the valleys at
 * dawn; the crests facing a low Sun catch its light.
 */
private fun DrawScope.drawLand(shapes: LandField.Shapes, light: Light, horizon: Color, mid: Color, zenith: Color, page: Color, soils: List<Color>, sunX: Float, w: Float) {
    val n = shapes.fills.size
    val dark = page.luminance() < 0.3f
    // The ground as the light of this moment shows it.
    val wN = light.night.coerceIn(0f, 1f)
    val wG = (light.golden * (1f - wN)).coerceIn(0f, 1f)
    val wD = (1f - wN - wG).coerceAtLeast(0f)
    fun groundOf(soil: Color): Color {
        val dayGround = Sky.mix(soil, horizon, 0.12f)
        val goldGround = Sky.mix(Sky.mix(soil, Color(0xFFE0855A), 0.38f), Color(0xFF2A1830), 0.28f)
        val nightGround = Sky.mix(Sky.mix(soil, zenith, 0.78f), Color.Black, 0.30f)
        val t = wN + wG + wD
        return Color(
            (nightGround.red * wN + goldGround.red * wG + dayGround.red * wD) / t,
            (nightGround.green * wN + goldGround.green * wG + dayGround.green * wD) / t,
            (nightGround.blue * wN + goldGround.blue * wG + dayGround.blue * wD) / t,
        )
    }
    val air = Sky.mix(horizon, mid, 0.28f)
    val haze = if (n == 5) floatArrayOf(0.58f, 0.36f, 0.22f, 0.10f, 0.03f) else floatArrayOf(0.58f, 0.32f, 0.14f, 0.04f)
    val toPage = if (n == 5) (if (dark) floatArrayOf(0.02f, 0.16f, 0.30f, 0.52f, 0.8f) else floatArrayOf(0.0f, 0.10f, 0.22f, 0.40f, 0.62f))
    else if (dark) floatArrayOf(0.02f, 0.24f, 0.52f, 0.8f) else floatArrayOf(0.0f, 0.14f, 0.36f, 0.62f)
    // Over a light page only by day, when the land is light itself.
    val own = LandFoot.lightPage(page)
    val paling = 1f - own * (1f - wD)
    val mistColor = Sky.mix(horizon, Color.White, 0.5f)
    shapes.fills.forEachIndexed { i, fill ->
        val ground = groundOf(soils.getOrElse(i) { soils.last() })
        val crest = Sky.mix(Sky.mix(ground, air, haze.getOrElse(i) { 0f }), page, toPage.getOrElse(i) { 1f } * paling)
        val nearest = i == n - 1
        val base = shapes.bases[i]
        val top = base - 40.dp.toPx()
        val foot = Sky.mix(crest, page, (if (nearest) 1f else 0.45f) * paling)
        drawPath(fill, Brush.verticalGradient(listOf(crest, foot), startY = top, endY = base + (if (nearest) 14.dp else 56.dp).toPx()))
        // Light along the crest: warm towards a low Sun, a whisper by day, faint moonlight at night.
        val rimAlpha = (0.9f * light.golden + 0.14f * light.day + 0.12f * light.night) * (1f - 0.2f * i)
        if (rimAlpha > 0.02f) {
            val rimColor = if (light.golden > 0.15f) light.sunGlow else Color.White
            drawPath(shapes.edges[i], Brush.radialGradient(listOf(rimColor.copy(alpha = rimAlpha), rimColor.copy(alpha = rimAlpha * 0.12f)),
                center = Offset(sunX, base), radius = w * 0.75f), style = Stroke(1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Mist settling in the valley in front of this layer.
        if (i < n - 1 && light.mist > 0.03f) {
            val y = shapes.bases[i + 1] - 8.dp.toPx()
            val a = light.mist * (0.7f - 0.16f * i)
            val hgt = 34.dp.toPx()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.7f to mistColor.copy(alpha = a), 1f to Color.Transparent, startY = y - hgt, endY = y + 8.dp.toPx()),
                topLeft = Offset(0f, y - hgt), size = Size(w, hgt + 8.dp.toPx()))
        }
    }
    if (own > 0f) {
        val fade = LandFoot.FADE_DP * density
        drawRect(Brush.verticalGradient(listOf(page.copy(alpha = 0f), page.copy(alpha = own)), startY = size.height - fade, endY = size.height),
            topLeft = Offset(0f, size.height - fade), size = Size(w, fade))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Birds

/** Birds are about in the hours after sunrise and in the late afternoon until just after sunset. */
/**
 * (0.35) How often LivingSky's ambient clock ticks, ms. Under the 0.9 and medium skies, [EVERY_MS] (their clouds, stars,
 * rays and birds read it). Under the real sky only the Compose birds and the next prayer's breathing ring read it:
 * a flock's wings beat about 1.6 times a second, so while one crosses (and from just before) every [EVERY_MS]; the ring
 * breathes once in 6 s, and at [RING_MS] it moves by about a tenth of a dp a tick (a third of a pixel: the same to the
 * eye); with neither, the clock is only looked at every [IDLE_MS] and not written, so nothing is drawn for it.
 */
internal object AmbientTick {
    const val EVERY_MS = 24L
    const val RING_MS = 66L
    const val IDLE_MS = 250L
    /** [time]: the ambient cycle's fraction, as [birds] reads it; [birds]: whether birds may fly now; [ring]: whether the ring is shown. */
    fun realSky(time: Float, birds: Boolean, ring: Boolean): Long {
        val t = (time % 1f + 1f) % 1f
        // birds(): six flights a cycle, each in the first 0.34 of its sixth; from 1 % before it (0.4 s) the clock is ready.
        val local = (t * 6f) % 1f
        return when {
            birds && (local <= 0.345f || local >= 0.99f) -> EVERY_MS
            ring -> RING_MS
            else -> IDLE_MS
        }
    }
}

private fun birdsFly(scene: SkyScene, display: Double): Boolean {
    val el = scene.elevationAt(display)
    return if (scene.eveningAt(display)) el in -3.0..24.0 else el in -3.0..18.0
}

/**
 * Now and then, a small flock crossing the sky: a few strokes, wings beating, drifting in a loose V. Never at night,
 * never in the text above.
 */
private fun DrawScope.birds(time: Float, scene: SkyScene, display: Double, light: Light, w: Float, top: Float, horizonY: Float, rtl: Boolean) {
    val period = 1f / 6f // six flights a cycle (about every 40 s), each crossing in a third of it
    val k = (time / period).toInt()
    val local = (time - k * period) / period
    if (local > 0.34f) return
    val rnd = java.util.Random(k * 104729L + scene.seed)
    val p = local / 0.34f
    val y0 = top + (horizonY - top) * (0.25f + rnd.nextFloat() * 0.35f)
    val dir = if (rtl) -1f else 1f
    val startX = if (rtl) w * 1.1f else -w * 0.1f
    val lead = Offset(startX + dir * w * 1.2f * p, y0 - 18.dp.toPx() * p + 4.dp.toPx() * sin(p * 9f))
    val color = Sky.mix(light.zenith, Color.Black, 0.6f).copy(alpha = 0.42f + 0.2f * light.golden)
    val count = 3 + rnd.nextInt(3)
    for (i in 0 until count) {
        val row = (i + 1) / 2
        val sideSign = if (i % 2 == 0) 1f else -1f
        val pos = lead + Offset(-dir * row * 14.dp.toPx(), sideSign * row * 7.dp.toPx() + (if (i == 0) 0f else 0f))
        val flap = sin((time * 2400f + i * 1.7f).toDouble()).toFloat()
        val span = (4.2f + rnd.nextFloat() * 1.2f).dp.toPx()
        val lift = span * (0.25f + 0.35f * flap)
        val b = Path().apply {
            moveTo(pos.x - span, pos.y - lift)
            quadraticTo(pos.x - span * 0.4f, pos.y - lift * 0.2f, pos.x, pos.y)
            quadraticTo(pos.x + span * 0.4f, pos.y - lift * 0.2f, pos.x + span, pos.y - lift)
        }
        drawPath(b, color, style = Stroke(1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private operator fun Offset.times(f: Float) = Offset(x * f, y * f)
