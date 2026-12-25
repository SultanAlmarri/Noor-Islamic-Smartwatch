package com.noor.app.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (25 December 2026) The sea does not race when the weather roughens it. The length of the waves follows the roughness
 * (scene.frag, `waterSlope`), and their pace follows their length; until now the shader multiplied that pace by the
 * renderer's whole clock (hours, on a phone where Minhad stays open), so while the roughness changed (the Sun dragged
 * through a day with a storm in it, a storm coming in) every wave was thrown on by hours times the change of its pace:
 * the owner's "the water goes crazy" of a tap (0.30), by another way in. [WaveClock] now adds up the time the waves have
 * run, each moment at its own pace.
 */
class WavesKeepTheirPaceTest {
    /** The shader's seven trains: their lengths (m) at full roughness, and how much of it they have at [rough]. */
    private val lengths = DoubleArray(7) { 38.0 + (1.4 - 38.0) * (it / 6.0).pow(0.6) }
    private fun share(rough: Double) = 0.35 + 0.65 * rough
    /** How fast a train's phase runs in deep water (radians a second): the square root of g·k. */
    private fun pace(length: Double, rough: Double) = sqrt(9.8 * 2 * PI / (length * share(rough)))

    @Test fun aRougherSeaNeverThrowsTheWavesOn() {
        for (open in listOf(5f, 600f, 7200f)) {                       // seconds since the sky was made
            val clock = WaveClock()
            var before = clock.at(open, 0.4f)
            val dt = 1f / 30
            for (i in 1..90) {
                // A drag from a calm hour to a storm in two seconds, then the storm held for one.
                val rough = 0.4f + 0.5f * (i / 60f).coerceAtMost(1f)
                val now = clock.at(open + i * dt, rough)
                for (l in lengths) {
                    val run = (now - before) * sqrt(9.8 * 2 * PI / l)
                    val fastest = pace(l, 0.4) * dt; val slowest = pace(l, 0.9) * dt
                    assertTrue("open for $open s, frame $i, a wave of ${l.toInt()} m: its phase ran $run rad in a frame, not $slowest..$fastest",
                        run in slowest * 0.97..fastest * 1.03)
                }
                before = now
            }
        }
    }

    @Test fun aSteadySeaRunsAsItDid() {
        // At one roughness: the phase the shader worked out before, t·√(g·k), to a thousandth of a turn.
        for (rough in listOf(0.15f, 0.5f, 1f)) {
            val clock = WaveClock()
            for (t in listOf(0f, 1f, 10f, 100f, 100.5f, 130f))
                for (l in lengths) assertEquals(t * pace(l, rough.toDouble()), clock.at(t, rough) * sqrt(9.8 * 2 * PI / l), 0.006)
        }
        // (Animations off: the clock stands at 100 s, and the water with it.)
        val still = WaveClock()
        val a = still.at(100f, 0.5f)
        assertEquals(a, still.at(100f, 0.5f), 0f)
    }

    @Test fun theShaderRunsTheWavesOnThatClock() {
        fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
        val src = read("src/main/assets/sky2/scene.frag", "app/src/main/assets/sky2/scene.frag")
        assertFalse("the renderer's whole clock times a pace that follows the weather", Regex("uTime\\s*\\*\\s*sqrt").containsMatchIn(src))
        assertTrue("the waves run on uWater.z", src.contains("uWater.z * sqrt(9.8 * 2.0 * PI / long0)"))
        // (The design bench runs the same shader: it gives the same uniform.)
        val bench = listOf("../tools/sky3d/bench.js", "tools/sky3d/bench.js").map { File(it) }.firstOrNull { it.isFile }?.readText()
        if (bench != null) assertTrue("the bench gives the waves their clock", bench.contains("uWater: [P.waterRough, P.waterClear, P.time / Math.sqrt(0.35 + 0.65 * P.waterRough), 0]"))
    }
}
