package com.noor.app.adhan

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.noor.app.ui.today.Atmosphere
import com.noor.app.ui.today.SunLift
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * (16 December 2026, the coordinator: at Asr the screen opened on a dark dusk-blue sky with a pale band, which read as
 * night, and the scene came in over it) The ringing screen's own sky under its scene: what shows when the screen is up
 * before the scene is whole, and what the scene comes in over. It is the scene's own sky of the moment, from the sky
 * model the drawn skies use ([Atmosphere]: the same zenith and horizon colours for the Sun's height, seen through the
 * scene's camera), not the app's palette deepened for text ([RingSky], which is for the screen without a scene): Dhuhr
 * and Asr a daylight blue, Maghrib the sunset, Isha and Fajr night or the dark before dawn; under the horizon the land in
 * that light. So the scene coming in over it is a sharpening, never a change of the hour. No Moon and no stars: the scene
 * brings its own, where it shows them, and a Moon drawn here would stand somewhere else and move as the scene came in.
 *
 * (16 December 2026, the coordinator, after it: "not perfect" yet in three ways, each now the scene's own)
 * - Its Sun stands where the scene draws it ([Sun]: across the view and over or under the horizon), not turned a
 *   quarter away: the glow the sky model gives round a Sun under the horizon is there too, low on its side, as in the
 *   scene. Fajr's pre-dawn glow, low on the side of the coming Sun, and Isha's last light on the other.
 * - Its land is the user's scenery's own ([RingBaseTables.LAND]: what the scene itself shows of that land, near the
 *   horizon and at the foot of the screen, by the Sun's height), not one sandy colour for every scenery.
 * - Its sky has the day's weather of the moment ([Cover], the scene's own weather: SkyDirector): under a closed deck
 *   the scene's grey (red at sunset) of [RingBaseTables.DECK], under a high veil its milky white of
 *   [RingBaseTables.VEIL], as far as each covers the sky; so an overcast or a veiled day does not open blue and then
 *   turn white as the scene comes in.
 *
 * [sky]: the sky's display colour (ARGB), [Atmosphere.NX] across the view and [Atmosphere.NY] rows at the altitudes of
 * [Atmosphere]'s table (row 0 at the horizon); [land] and [foot]: the land near the horizon and at the screen's foot.
 */
@Immutable
internal class RingBase(private val sky: IntArray, val land: Color, val foot: Color) {
    /**
     * (16 December 2026) The land where it meets the sky: half way to the sky's own colour just over the horizon, as the
     * farthest land is seen through the air. The land is drawn from it down to [land] (drawRingBase): a hard line at the
     * horizon, the sky's colour straight onto the land's, read as a slab laid under the sky.
     */
    val far: Color by lazy {
        val s = skyAt(0.5)
        fun mid(a: Float, b: Float) = Atmosphere.srgb((Atmosphere.linear(a.toDouble()) + Atmosphere.linear(b.toDouble())) * 0.5).toFloat().coerceIn(0f, 1f)
        Color(mid(land.red, s.red), mid(land.green, s.green), mid(land.blue, s.blue))
    }

    /** The sky's colour at [altDeg] degrees over the horizon, across the whole view (averaged in light). */
    fun skyAt(altDeg: Double): Color {
        val s = DoubleArray(3)
        for (i in 0 until Atmosphere.NX) { val c = at(i, altDeg); for (k in 0..2) s[k] += Atmosphere.linear(c[k]) }
        fun ch(k: Int) = Atmosphere.srgb(s[k] / Atmosphere.NX).toFloat().coerceIn(0f, 1f)
        return Color(ch(0), ch(1), ch(2))
    }

    /** The sky's colour at [altDeg] degrees over the horizon, [u] of the way across the view (0 left .. 1 right). */
    fun skyAt(u: Double, altDeg: Double): Color {
        val x = u.coerceIn(0.0, 1.0) * (Atmosphere.NX - 1)
        val i = x.toInt().coerceAtMost(Atmosphere.NX - 2); val t = x - i
        val a = at(i, altDeg); val b = at(i + 1, altDeg)
        return Color((a[0] + (b[0] - a[0]) * t).toFloat(), (a[1] + (b[1] - a[1]) * t).toFloat(), (a[2] + (b[2] - a[2]) * t).toFloat())
    }

    private fun at(i: Int, altDeg: Double): DoubleArray {
        val v = Atmosphere.rowOf(altDeg) * (Atmosphere.NY - 1)
        val j = v.toInt().coerceIn(0, Atmosphere.NY - 2)
        val t = (v - j).coerceIn(0.0, 1.0)
        val a = sky[j * Atmosphere.NX + i]; val b = sky[(j + 1) * Atmosphere.NX + i]
        return DoubleArray(3) { k -> val sh = 16 - 8 * k; val p = ((a shr sh) and 0xFF) / 255.0; val q = ((b shr sh) and 0xFF) / 255.0; p + (q - p) * t }
    }

    /** The sky laid out on a screen [w] wide with its horizon at [horizonY] (px), as a small picture; the last one kept. */
    @Volatile private var laid: Pair<Long, ImageBitmap>? = null

    internal fun picture(w: Float, horizonY: Float): ImageBitmap {
        val key = (w.roundToInt().toLong() shl 32) or horizonY.roundToInt().toLong()
        laid?.let { if (it.first == key) return it.second }
        val focal = SunLift.FOCAL * w
        val px = IntArray(Atmosphere.NX * ROWS)
        for (r in 0 until ROWS) {
            val alt = Math.toDegrees(atan(((1.0 - (r + 0.5) / ROWS) * horizonY / focal)))
            for (i in 0 until Atmosphere.NX) {
                val c = at(i, alt)
                px[r * Atmosphere.NX + i] = (0xFF shl 24) or (ch(c[0]) shl 16) or (ch(c[1]) shl 8) or ch(c[2])
            }
        }
        val img = android.graphics.Bitmap.createBitmap(px, Atmosphere.NX, ROWS, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
        laid = key to img
        return img
    }

    /**
     * Where the scene draws its Sun: [azimuth] (radians) to the right of the middle of the view, [drawAltitude] (radians)
     * over the horizon (where the glow round it is), as the real sky's frame stands it (RealSkyFrame.of: the ray through
     * its disc, or its true height where that is higher under the horizon).
     */
    class Sun(val azimuth: Double, val drawAltitude: Double)

    /**
     * The day's weather over the scene at the moment (the scene's own SkyState): [overcast] how much of the sky a closed
     * deck covers (0..1), [veil] how much of a high veil of ice is over it (its halo, 0..1).
     */
    class Cover(val overcast: Float, val veil: Float) { companion object { val CLEAR = Cover(0f, 0f) } }

    companion object {
        /** The scene's camera: the screen's width over this is its focal length (SunLift.FOCAL, the shaders' own). */
        private val FOCAL = SunLift.FOCAL.toDouble()
        /** The view across, in radians. */
        private val FOV = 2 * atan(0.5 / FOCAL)
        /** The rows of the laid-out sky (smooth: it is stretched with filtering). */
        private const val ROWS = 48

        /**
         * Without the scene's own view (the screen's base before its scene is laid out): the Sun faced when it is low
         * (as the scene does, RingSkyPlan.facing: within 12 degrees of the horizon) and turned a quarter from it otherwise,
         * turning smoothly between, so that no height of the Sun changes the sky at a stroke.
         */
        fun turned(elevationDeg: Double): Sun {
            val turn = ((abs(elevationDeg) - 8.0) / 8.0).coerceIn(0.0, 1.0)
            return Sun(PI / 2 * turn * turn * (3 - 2 * turn), Math.toRadians(max(elevationDeg, -2.0)))
        }

        /**
         * The base for the Sun at [elevationDeg] (true elevation), standing in the scene at [sun], over the land
         * [landId] (assets/sky2/land/<id>: com.noor.app.sky.Biome.id), under the weather [cover].
         */
        fun of(elevationDeg: Double, sun: Sun = turned(elevationDeg), landId: String = "dunes", cover: Cover = Cover.CLEAR): RingBase {
            val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
            Atmosphere.frame(elevationDeg, sun.azimuth, sun.drawAltitude, FOV, 90.0, lut)
            val deck = cover.overcast.toDouble().coerceIn(0.0, 1.0)
            val veil = cover.veil.toDouble().coerceIn(0.0, 1.0) * (1 - deck)
            if (deck > 0.001 || veil > 0.001) {
                val e = cell(elevationDeg)
                for (j in 0 until Atmosphere.NY) {
                    val alt = (j / (Atmosphere.NY - 1.0)).let { Math.pow(it, Atmosphere.LUT_POW) } * 90
                    val d = table(RingBaseTables.DECK, e, alt); val v = table(RingBaseTables.VEIL, e, alt)
                    for (i in 0 until Atmosphere.NX) {
                        val o = j * Atmosphere.NX + i
                        val c = lut[o]
                        val m = DoubleArray(3) { k ->
                            val clear = Atmosphere.linear(((c shr (16 - 8 * k)) and 0xFF) / 255.0)
                            val veiled = clear + (v[k] - clear) * veil
                            veiled + (d[k] - veiled) * deck
                        }
                        lut[o] = (0xFF shl 24) or (ch(Atmosphere.srgb(m[0])) shl 16) or (ch(Atmosphere.srgb(m[1])) shl 8) or ch(Atmosphere.srgb(m[2]))
                    }
                }
            }
            // The land: the scene's own, near the horizon and at the foot, clear and under the deck.
            val t = RingBaseTables.LAND[landId] ?: RingBaseTables.LAND.getValue("dunes")
            val e = cell(elevationDeg)
            fun land(clear: IntArray, under: IntArray, near: Boolean): Color {
                val a = series(clear, e); val b = series(under, e)
                val m = DoubleArray(3) { k -> a[k] + (b[k] - a[k]) * deck }
                // (16 December 2026) Under a deck the scene's land near the horizon is greyer than the bench's measure of
                // it: on the emulator, Asr under 0.83 of a deck, the dunes there were (147, 116, 87) where the table gave
                // (158, 114, 63), an orange slab. Two fifths of the way to its own grey, at a closed deck. (Not at the
                // foot, which matched: greyed too, the land between went grey-brown.)
                if (near) {
                    val y = 0.2126 * m[0] + 0.7152 * m[1] + 0.0722 * m[2]
                    for (k in 0..2) m[k] += (y - m[k]) * 0.4 * deck
                }
                return Color(Atmosphere.srgb(m[0]).toFloat().coerceIn(0f, 1f), Atmosphere.srgb(m[1]).toFloat().coerceIn(0f, 1f), Atmosphere.srgb(m[2]).toFloat().coerceIn(0f, 1f))
            }
            return RingBase(lut, land(t[0], t[2], near = true), land(t[1], t[3], near = false))
        }

        /** Where [el] stands among [RingBaseTables.ELS]: the cell below it and how far up it, 0..1. */
        private fun cell(el: Double): Pair<Int, Double> {
            val els = RingBaseTables.ELS
            if (el <= els[0]) return 0 to 0.0
            for (i in 1 until els.size) if (el <= els[i]) return (i - 1) to (el - els[i - 1]) / (els[i] - els[i - 1])
            return (els.size - 2) to 1.0
        }

        /** A colour of a series by the Sun's height (linear light), between its two neighbours. */
        private fun series(s: IntArray, e: Pair<Int, Double>): DoubleArray {
            val a = s[e.first]; val b = s[e.first + 1]
            return DoubleArray(3) { k ->
                val sh = 16 - 8 * k
                val p = Atmosphere.linear(((a shr sh) and 0xFF) / 255.0); val q = Atmosphere.linear(((b shr sh) and 0xFF) / 255.0)
                p + (q - p) * e.second
            }
        }

        /**
         * A sky table's colour (linear) at the Sun's height [e] and the altitude [alt] (degrees): along the altitudes a
         * smooth curve through the measured heights (Catmull-Rom), not straight lines, whose bends showed as bands.
         */
        private fun table(rows: Array<IntArray>, e: Pair<Int, Double>, alt: Double): DoubleArray {
            val alts = RingBaseTables.ALTS
            var j = 0
            while (j < alts.size - 2 && alt > alts[j + 1]) j++
            val u = ((alt - alts[j]) / (alts[j + 1] - alts[j])).coerceIn(0.0, 1.0)
            fun at(n: Int) = series(IntArray(rows.size) { rows[it][n.coerceIn(0, alts.size - 1)] }, e)
            val p0 = at(j - 1); val p1 = at(j); val p2 = at(j + 1); val p3 = at(j + 2)
            val u2 = u * u; val u3 = u2 * u
            return DoubleArray(3) { k ->
                val v = 0.5 * (2 * p1[k] + (p2[k] - p0[k]) * u + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * u2 + (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * u3)
                // (Never outside its two neighbours: the curve must not invent a band of its own.)
                v.coerceIn(minOf(p1[k], p2[k]), maxOf(p1[k], p2[k]))
            }
        }

        private fun ch(x: Double): Int = (x.coerceIn(0.0, 1.0) * 255 + 0.5).toInt()
    }
}

/** The base over the whole screen, its horizon at [horizonY] (the scene's), seen as the scene sees it. */
internal fun DrawScope.drawRingBase(base: RingBase, horizonY: Float) {
    val w = size.width; val h = size.height
    if (horizonY > 0f && w > 0f) {
        val img = base.picture(w, horizonY)
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset.Zero, IntSize(w.roundToInt(), horizonY.roundToInt()), filterQuality = FilterQuality.Low)
    }
    if (horizonY < h) {
        // (16 December 2026) From the far land's hazed colour at the horizon to the land's own within 3% of the height
        // (the scene's own haze: about 70 px on a 2400 px screen).
        val near = (0.03f * h / (h - horizonY)).coerceIn(0.01f, 0.5f)
        drawRect(Brush.verticalGradient(0f to base.far, near to base.land, 1f to base.foot, startY = horizonY, endY = h), topLeft = Offset(0f, horizonY), size = Size(w, h - horizonY))
    }
}
