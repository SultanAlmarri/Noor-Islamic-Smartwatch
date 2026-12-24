package com.noor.app.sky

import kotlin.math.sqrt

/**
 * (25 December 2026) How far the sea's waves have run (scene.frag, `waterSlope`: uWater.z). A wave's length follows the
 * roughness of the water, and its pace its length; the time is added up here, every moment at its own pace, so a change
 * of the weather changes how fast the waves run from then on and never where they are. (Until then the shader multiplied
 * the pace of the moment by the renderer's whole clock: after an hour, a storm coming in threw every wave on by an
 * hour's worth of the difference.) WavesKeepTheirPaceTest.
 */
internal class WaveClock {
    private var sum = 0.0
    private var last = Float.NaN

    /** At [t] seconds of the renderer's clock, the water [rough] (0..1): the time the waves have run at full length, in seconds. */
    fun at(t: Float, rough: Float): Float {
        val pace = 1.0 / sqrt(0.35 + 0.65 * rough.coerceIn(0f, 1f))
        sum = if (last.isNaN()) t * pace else sum + (t - last).toDouble() * pace
        last = t
        return sum.toFloat()
    }
}
