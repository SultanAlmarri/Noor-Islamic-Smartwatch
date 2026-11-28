package com.noor.app.ui.opening

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The star of Minhad's mark (0.27), as the opening draws it in code: the same eight-pointed star as `star()` in
 * tools/brand/logo.py (which writes `ic_splash_mark`), point for point, and the spark of light the launch screen
 * shows in its place (`ic_splash_launch`, the same file). `MarkStarTest` reads both drawables and fails if this
 * drifts from them. Numbers are in the mark's field of 108.
 */
internal object MarkStar {
    const val FIELD = 108f
    // logo.py: the crescent's circle is centred on (54.21, 54) as written (place() rounds it); the circle that bites it
    // lies 6.88 from there at -40°, and the star 1.81 further along the same bearing, from the centre before rounding:
    // logo.py's STAR, to the hundred-thousandth.
    const val CRESCENT_X = 54.21f
    const val CRESCENT_Y = 54f
    const val X = 60.87068f
    const val Y = 48.41418f
    const val RO = 5.43f
    const val RI = 2.99f

    /** The launch screen's spark (logo.py SPARK_R, SPARK): a circle of light on the star's centre. */
    const val SPARK_R = 3.6f
    val SPARK_STOPS = floatArrayOf(0f, 0.2f, 0.45f, 1f)
    val SPARK_COLORS = listOf(Color(0xFFFFFFFF), Color(0xE6FFF8E2), Color(0x52FFE6B8), Color(0x00FFE6B8))

    /** logo.py STAR_FILL. */
    val Fill = Color(0xFFFFF8E2)
    private val Core = Color(0xFFFFFDF6)
    private val Warm = Color(0xFFFFE6B8)
    private val Amber = Color(0xFFF2A65A)

    /** The apothem of a square whose corners are on the unit circle. */
    private val APOTHEM = cos(PI / 4).toFloat()

    /**
     * The star's sixteen corners, from the top round clockwise as logo.py writes them, for a star of outer radius 1
     * round (0, 0), into [out] (x, y pairs).
     *
     * The mark's star is the khatam: two squares, one on the cardinal points and one on the diagonals, drawn a little
     * sharper. [unfold] 0 is a single square (the two lie on each other, half way between their places); as it goes
     * to 1 they turn apart, the one back and the other on, by 22.5° each, into the khatam. [sharpen] then draws the
     * inner corners in from where two squares cross (0.765) to the mark's (2.99 / 5.43). With both 1 this is `star()`.
     */
    fun corners(unfold: Float, sharpen: Float, out: FloatArray = FloatArray(32)): FloatArray {
        val s = 22.5f * (1f - unfold.coerceIn(0f, 1f))
        val k = sharpen.coerceIn(0f, 1f)
        val sharp = RI / RO
        for (i in 0 until 16) {
            val base = i * 22.5f - 90f
            val (deg, r) = when (i % 4) {
                0 -> (base + s) to 1f                    // a corner of the square on the cardinal points
                2 -> (base - s) to 1f                    // a corner of the square on the diagonals
                // Where an edge of the one crosses an edge of the other: on the bisector of their normals, which lie
                // 45° ± 2s apart (the two kinds of inner corner differ while the squares turn).
                1 -> base to lerp(APOTHEM / cos(Math.toRadians((22.5 + s).toDouble())).toFloat(), sharp, k)
                else -> base to lerp(APOTHEM / cos(Math.toRadians((22.5 - s).toDouble())).toFloat(), sharp, k)
            }
            val a = Math.toRadians(deg.toDouble())
            out[2 * i] = (r * cos(a)).toFloat()
            out[2 * i + 1] = (r * sin(a)).toFloat()
        }
        return out
    }

    /** The corners in the mark's field (the coordinates logo.py writes), for the finished star. */
    fun fieldCorners(): FloatArray {
        val c = corners(1f, 1f)
        for (i in 0 until 16) { c[2 * i] = X + RO * c[2 * i]; c[2 * i + 1] = Y + RO * c[2 * i + 1] }
        return c
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun span(t: Float, from: Float, length: Float) = ((t - from) / length).coerceIn(0f, 1f)

    /** (0.27 review) The newborn star's glow: its own shape this much larger, this bright (added, as light is). */
    private val SOFT = listOf(2.4f to 0.30f, 1.5f to 0.35f)

    /** Gentle in, long soft landing (the opening's own Settle, a little softer at the start). */
    private val Bloom = CubicBezierEasing(0.3f, 0f, 0.15f, 1f)

    /** How long the star takes to be born, from the spark to the mark's star, in the full opening (ms). */
    const val BIRTH_MS = 640f
    /** From here nothing of the birth is left: the star is the mark's, still, with no light round it. */
    const val SETTLED_MS = 1100f

    /**
     * The star at [t] ms of its birth (0: the launch screen's spark; [BIRTH_MS]: the mark's star, with the last of its
     * glint going out a little after).
     *
     * - 0–160: the spark brightens, as an evening star does when the sky round it darkens.
     * - 40–460: out of it the star opens: one small square that grows, and from 170 to 600 parts into two turning
     *   apart, the one back and the other on (the khatam), as it reaches its size.
     * - 360–620: its points sharpen to the mark's.
     * - 400–880: a glint runs out along its points as it settles, and goes out; by 1100 its light has gone too.
     *
     * (0.27 review: at 240 ms the newborn star was a plain white square.) While it is newborn it is still light: soft at
     * its edges, glowing round its shape ([Moment.soft], gone by 460), with four fine rays of starlight across it
     * ([Moment.rays], 40–440) that hand over to the glint.
     */
    fun at(t: Float, out: Moment = Moment()): Moment {
        val rise = FastOutSlowInEasing.transform(span(t, 0f, 160f))
        val grow = FastOutSlowInEasing.transform(span(t, 40f, 420f))
        out.spark = 1f + 0.35f * rise - 0.35f * grow
        out.sparkAlpha = 1f - FastOutSlowInEasing.transform(span(t, 260f, 320f))
        out.scale = grow
        out.unfold = Bloom.transform(span(t, 170f, 430f))
        out.sharpen = FastOutSlowInEasing.transform(span(t, 360f, 260f))
        val g = span(t, 400f, 480f)
        out.glint = if (g <= 0f || g >= 1f) 0f else sin(PI * g.toDouble()).toFloat().let { it * it }
        out.glintReach = 1.2f + 1.3f * FastOutSlowInEasing.transform(g)
        out.halo = (0.4f * rise + 0.35f * out.glint).coerceAtMost(1f) * (1f - FastOutSlowInEasing.transform(span(t, 640f, SETTLED_MS - 640f)))
        out.soft = 1f - FastOutSlowInEasing.transform(span(t, 180f, 280f))
        val e = span(t, 40f, 400f)
        out.rays = if (e <= 0f || e >= 1f) 0f else sin(PI * e.toDouble()).toFloat().let { 0.85f * it * it }
        return out
    }

    /** The launch screen's spark alone, still. */
    val Spark: Moment = at(0f)

    class Moment {
        /** The spark's size (1 = the launch screen's) and how much of it shows. */
        var spark = 1f
        var sparkAlpha = 1f
        /** The star's size (1 = the mark's), how far its squares have parted, how sharp its points are. */
        var scale = 0f
        var unfold = 0f
        var sharpen = 0f
        /** The glint along its points: how bright, how far it reaches (in the star's outer radii). */
        var glint = 0f
        var glintReach = 1f
        /** The soft light round it. */
        var halo = 0f
        /** (0.27 review) How much of it is still light rather than a shape: its edges soft, glowing round it (1 .. 0). */
        var soft = 0f
        /** (0.27 review) The newborn star's four rays of starlight (0 .. 1). */
        var rays = 0f
    }

    /** Brushes and paths reused from frame to frame. */
    class Ink {
        val star = Path()
        val glow = Path()
        val ray = Path()
        val corners = FloatArray(32)
    }

    /**
     * Draws the star (with its spark, glint and light) in the moment [m], its centre at [at], [unit] px for one unit
     * of the mark's field, at [alpha]. Only fills: nothing is stroked (a gradient on a stroke has killed an emulator's
     * graphics, 0.18).
     */
    fun DrawScope.drawStar(m: Moment, at: Offset, unit: Float, alpha: Float, ink: Ink, grow: Float = 1f) {
        if (alpha <= 0f) return
        val ro = RO * unit * grow
        // The soft light round it (added to what is under it, as light is).
        if (m.halo > 0f) {
            val r = ro * 3.4f
            drawCircle(Brush.radialGradient(0f to Warm.copy(alpha = 0.55f * m.halo * alpha), 0.35f to Amber.copy(alpha = 0.18f * m.halo * alpha), 1f to Color.Transparent,
                center = at, radius = r), r, at, blendMode = BlendMode.Plus)
        }
        // The spark (at the start exactly the launch screen's).
        val sa = m.sparkAlpha * alpha
        if (sa > 0f) {
            val r = SPARK_R * unit * m.spark * grow
            drawCircle(Brush.radialGradient(*Array(4) { SPARK_STOPS[it] to SPARK_COLORS[it] }, center = at, radius = r), r, at, alpha = sa)
        }
        // The star.
        if (m.scale > 0f) {
            val c = corners(m.unfold, m.sharpen, ink.corners)
            val s = ro * m.scale
            ink.star.rewind()
            for (i in 0 until 16) {
                val x = at.x + s * c[2 * i]; val y = at.y + s * c[2 * i + 1]
                if (i == 0) ink.star.moveTo(x, y) else ink.star.lineTo(x, y)
            }
            ink.star.close()
            // (While it is small it is still mostly light: it takes the mark's colour as it reaches its size.)
            val white = 1f - m.scale
            // (0.27 review) Newborn, its edges are light: its own shape, larger and fainter, glowing round it, and the
            // shape itself not yet solid; by 460 ms it is the crisp star.
            if (m.soft > 0f) for ((grow, a) in SOFT) {
                ink.glow.rewind()
                for (i in 0 until 16) {
                    val x = at.x + s * grow * c[2 * i]; val y = at.y + s * grow * c[2 * i + 1]
                    if (i == 0) ink.glow.moveTo(x, y) else ink.glow.lineTo(x, y)
                }
                ink.glow.close()
                // (Each larger copy fades out towards its own edges: a soft light, never a stack of outlines.)
                val gr = s * grow
                drawPath(ink.glow, Brush.radialGradient(0f to Core.copy(alpha = a * m.soft * alpha), 0.45f to Warm.copy(alpha = 0.6f * a * m.soft * alpha),
                    1f to Color.Transparent, center = at, radius = gr), blendMode = BlendMode.Plus)
            }
            drawPath(ink.star, Fill, alpha = alpha * (0.35f + 0.65f * Bloom.transform(m.scale.coerceIn(0f, 1f))) * (1f - 0.55f * m.soft))
            if (white > 0f) drawPath(ink.star, Core, alpha = alpha * white * 0.8f * (1f - 0.4f * m.soft), blendMode = BlendMode.Plus)
        }
        // (0.27 review) The newborn star's rays: four fine lines of starlight, up, down and across, longer than it.
        if (m.rays > 0f) {
            val ga = m.rays * alpha
            for (j in 0 until 2) {
                val deg = j * 90f - 90f
                val reach = ro * (0.9f + 1.6f * m.rays)
                val half = ro * 0.07f
                val a = Math.toRadians(deg.toDouble()); val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                ink.ray.rewind()
                ink.ray.moveTo(at.x + dx * reach, at.y + dy * reach)
                ink.ray.lineTo(at.x - dy * half, at.y + dx * half)
                ink.ray.lineTo(at.x - dx * reach, at.y - dy * reach)
                ink.ray.lineTo(at.x + dy * half, at.y - dx * half)
                ink.ray.close()
                drawPath(ink.ray, Brush.radialGradient(0f to Core.copy(alpha = 0.75f * ga), 0.35f to Warm.copy(alpha = 0.28f * ga), 1f to Color.Transparent,
                    center = at, radius = reach), blendMode = BlendMode.Plus)
            }
        }
        // The glint: a fine ray of light out along each point, longer on the four that stand up, down and across (each
        // ray runs through the centre, so four make eight).
        if (m.glint > 0f) {
            val ga = m.glint * alpha
            for (j in 0 until 4) {
                val deg = j * 45f - 90f
                val long = j % 2 == 0
                val reach = ro * m.glintReach * (if (long) 1f else 0.6f)
                val half = ro * (if (long) 0.12f else 0.085f)
                val a = Math.toRadians(deg.toDouble()); val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                ink.ray.rewind()
                ink.ray.moveTo(at.x + dx * reach, at.y + dy * reach)
                ink.ray.lineTo(at.x - dy * half, at.y + dx * half)
                ink.ray.lineTo(at.x - dx * reach, at.y - dy * reach)
                ink.ray.lineTo(at.x + dy * half, at.y - dx * half)
                ink.ray.close()
                drawPath(ink.ray, Brush.radialGradient(0f to Core.copy(alpha = (if (long) 0.8f else 0.55f) * ga), 0.3f to Warm.copy(alpha = 0.32f * ga), 1f to Color.Transparent,
                    center = at, radius = reach), blendMode = BlendMode.Plus)
            }
        }
    }
}
