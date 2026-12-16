package com.noor.app.adhan

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.noor.app.ui.today.Atmosphere
import com.noor.app.ui.today.SunLift
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.sin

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
 * [rows]: the sky's colour (ARGB) at the altitudes of [Atmosphere]'s table rows, averaged across the view; [land]: the
 * land's, as lit by this moment.
 */
@Immutable
internal class RingBase(private val rows: IntArray, val land: Color) {
    /** The sky's colour at [altDeg] degrees over the horizon. */
    fun skyAt(altDeg: Double): Color {
        val v = Atmosphere.rowOf(altDeg) * (Atmosphere.NY - 1)
        val j = v.toInt().coerceIn(0, Atmosphere.NY - 2)
        val t = (v - j).toFloat().coerceIn(0f, 1f)
        val a = Color(rows[j]); val b = Color(rows[j + 1])
        return Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)
    }

    companion object {
        /** The scene's camera: the screen's width over this is its focal length (SunLift.FOCAL, the shaders' own). */
        private val FOCAL = SunLift.FOCAL.toDouble()
        /** The view across, in radians. */
        private val FOV = 2 * atan(0.5 / FOCAL)
        /** The light the land gives back (linear): a sandy earth, between the sceneries' own. */
        private val ALBEDO = doubleArrayOf(0.26, 0.21, 0.15)

        /**
         * The base for the Sun at [elevationDeg] (true elevation). The view faces the Sun when it is low (as the scene's
         * does, RingSkyPlan.facing: within 12 degrees of the horizon), and is turned from it otherwise (turning smoothly
         * between, so that no height of the Sun changes the sky at a stroke).
         */
        fun of(elevationDeg: Double): RingBase {
            val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
            val turn = ((abs(elevationDeg) - 8.0) / 8.0).coerceIn(0.0, 1.0)
            val az = PI / 2 * turn * turn * (3 - 2 * turn)
            val light = Atmosphere.frame(elevationDeg, az, Math.toRadians(max(elevationDeg, -2.0)), FOV, 90.0, lut)
            val rows = IntArray(Atmosphere.NY) { j ->
                // (Averaged in light, not in display values.)
                val sum = DoubleArray(3)
                for (i in 0 until Atmosphere.NX) {
                    val c = lut[j * Atmosphere.NX + i]
                    sum[0] += Atmosphere.linear(((c shr 16) and 0xFF) / 255.0)
                    sum[1] += Atmosphere.linear(((c shr 8) and 0xFF) / 255.0)
                    sum[2] += Atmosphere.linear((c and 0xFF) / 255.0)
                }
                fun ch(k: Int) = (Atmosphere.srgb(sum[k] / Atmosphere.NX).coerceIn(0.0, 1.0) * 255 + 0.5).toInt()
                (0xFF shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
            }
            // The land: lit by the Sun (by its height) and by the sky over the horizon, as the drawn land is.
            val s = max(sin(Math.toRadians(elevationDeg)), 0.0)
            val c = DoubleArray(3) { ALBEDO[it] * (light.sunGround[it] * s + light.ambLow[it]) }
            val out = DoubleArray(3)
            Atmosphere.tone(c, out)
            return RingBase(rows, Color(out[0].toFloat().coerceIn(0f, 1f), out[1].toFloat().coerceIn(0f, 1f), out[2].toFloat().coerceIn(0f, 1f)))
        }

        /** How many even steps the sky is drawn in, top of the screen to the horizon. */
        const val STEPS = 24
    }
}

/** The base over the whole screen, its horizon at [horizonY] (the scene's), seen as the scene sees it. */
internal fun DrawScope.drawRingBase(base: RingBase, horizonY: Float) {
    val w = size.width; val h = size.height
    if (horizonY > 0f) {
        val focal = SunLift.FOCAL * w
        val stops = Array(RingBase.STEPS + 1) { i ->
            val f = i / RingBase.STEPS.toFloat()
            val alt = Math.toDegrees(atan(((1f - f) * horizonY / focal).toDouble()))
            f to base.skyAt(alt)
        }
        drawRect(Brush.verticalGradient(*stops, startY = 0f, endY = horizonY), size = Size(w, horizonY))
    }
    if (horizonY < h) {
        val foot = Color(base.land.red * 0.55f, base.land.green * 0.55f, base.land.blue * 0.55f)
        drawRect(Brush.verticalGradient(0f to base.land, 1f to foot, startY = horizonY, endY = h), topLeft = Offset(0f, horizonY), size = Size(w, h - horizonY))
    }
}
