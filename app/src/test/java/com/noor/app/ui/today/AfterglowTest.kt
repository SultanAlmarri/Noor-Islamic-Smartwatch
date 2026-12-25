package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * (25 December 2026) After sunset the sky darkens once and evenly, and before sunrise it grows light once: the horizon came
 * up again to nearly its brightness at sunset with the Sun fourteen degrees down, an hour after Maghrib, on the high and
 * the medium graphics alike (measured there on the emulator, and on the design bench for all six sceneries).
 */
class AfterglowTest {
    private val step = 0.1
    private val heights = listOf(1.0, 6.0, 15.0, 35.0)
    /** The sky's luma (0..255) at each of [heights] (degrees up), across the view, for every tenth of a degree the Sun is down. */
    private val dusk: List<DoubleArray> by lazy {
        val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
        List(((23.0 + step) / step).roundToInt()) { n ->
            val el = -n * step
            Atmosphere.frame(el, 0.35, max(el, -20.0) * PI / 180, 60 * PI / 180, 28.0, lut)
            DoubleArray(heights.size) { h ->
                val j = ((heights[h] / 90).pow(1 / Atmosphere.LUT_POW) * (Atmosphere.NY - 1)).roundToInt()
                (0 until Atmosphere.NX).sumOf { i ->
                    val c = lut[j * Atmosphere.NX + i]
                    0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)
                } / Atmosphere.NX
            }
        }
    }
    private fun luma(el: Double, h: Int): Double {
        val x = (-el / step).coerceIn(0.0, dusk.size - 1.001); val i = x.toInt()
        return dusk[i][h] + (dusk[i + 1][h] - dusk[i][h]) * (x - i)
    }

    @Test fun theSkyDarkensOnceAndEvenlyAfterSunsetAnywhere() {
        // The Sun's height each minute from sunset (its hour angle turns by a quarter of a degree a minute): the equator,
        // Dubai, London, Reykjavik and Sydney, at the solstices and the equinox. Sunrise is the same run backwards.
        for (lat in listOf(0.0, 25.2, 51.5, 64.1, -33.9)) for (decl in listOf(-23.4, 0.0, 23.4)) {
            fun el(m: Int, set: Double) = Math.toDegrees(asin(sin(Math.toRadians(lat)) * sin(Math.toRadians(decl)) +
                cos(Math.toRadians(lat)) * cos(Math.toRadians(decl)) * cos(Math.toRadians(set + m * 0.25))))
            val set = generateSequence(0.0) { it + 0.05 }.takeWhile { it < 180 }.firstOrNull { el(0, it) < -0.833 } ?: continue
            for (h in heights.indices) {
                var least = luma(el(0, set), h); var before = least
                for (m in 1..95) {
                    val now = luma(el(m, set), h)
                    val where = "latitude $lat, the Sun's declination $decl, $m minutes after sunset, ${heights[h]} degrees up"
                    // (Under three of 255 is under what an eye tells apart between two pictures, let alone over ten minutes.)
                    assertTrue("$where: brighter again by ${now - least} of 255", now - least < 3.0)
                    assertTrue("$where: ${abs(now - before)} of 255 in a minute", abs(now - before) < 6.0)
                    least = min(least, now); before = now
                }
            }
        }
    }

    @Test fun theHighGraphicsHoldTheirTwilightByTheSameRule() {
        val rule = Regex("([0-9.]+) \\* exp\\(([0-9.]+) \\* \\((?:uSunEl|sunEl) \\+ 8")
        fun of(path: String) = rule.find(File(path).readText())?.destructured?.toList()
        val medium = of("src/main/java/com/noor/app/ui/today/Atmosphere.kt")
        assertTrue("the medium sky's rule is found", medium != null)
        assertEquals(medium, of("src/main/assets/sky2/meter.frag"))
    }
}
