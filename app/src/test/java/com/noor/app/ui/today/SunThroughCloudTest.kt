package com.noor.app.ui.today

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.app.sky.CloudLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.hypot

/**
 * (22 December 2026, the lead) On the medium graphics the Sun must always be findable at the line's end while it is over
 * the horizon, seen through cloud as real cloud shows it ([SunThroughCloud]). On every baked cloud set, the Sun high,
 * half way and low, at places behind thin, middling and thick cloud: the sky (the medium sky's air and its disc), the
 * set lit for the moment over it as the phone draws it (SetClouds.compose), and the Sun's light through the cloud over
 * that. Within the disc the picture must be brighter than the cloud and sky round it (7 to 9 disc radii away, over the
 * horizon, the median) by [MARGIN] in L* (CIE lightness, 0..100); without the light through the cloud it often is not ("before",
 * printed). And it adds nothing where the Sun is clear, and comes in with the cloud without a step.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunThroughCloudTest {
    private val sets = listOf("hi_mixed", "hi_ripples", "hi_sprays", "hi_veil", "hi_wisps", "lo_broken", "lo_cb_far", "lo_cb_line", "lo_congestus",
        "lo_few", "lo_front", "lo_overcast", "lo_overcast_breaks", "lo_scattered", "lo_storm", "lo_towers", "mi_bands", "mi_patches", "mi_sheet", "mi_veil")

    private fun lstar(r: Double, g: Double, b: Double): Double {
        val y = 0.2126 * Atmosphere.linear(r) + 0.7152 * Atmosphere.linear(g) + 0.0722 * Atmosphere.linear(b)
        return if (y > 216.0 / 24389) 116 * cbrt(y) - 16 else y * 24389 / 27
    }

    @Test fun theSunIsFoundThroughEveryCloud() {
        // Nothing where the Sun is clear; no step as the cloud comes.
        for (r in listOf(0f, 0.5f, 1f, 2f, 5f)) {
            assertEquals(0f, SunThroughCloud.at(r, 0f), 0f); assertEquals(0f, SunThroughCloud.at(r, 0.019f), 0f)
            var c = 0f; var last = 0f; var step = 0f
            while (c < 0.995f) { val v = SunThroughCloud.at(r, c); step = maxOf(step, abs(v - last)); last = v; c += 0.001f }
            assertTrue("a step of $step at r $r", step < 0.012f)
        }

        val assets = RuntimeEnvironment.getApplication().assets
        val dp = 2.625f; val w = 411 * dp; val h = 2340f; val hy = 340 * dp; val focal = SetClouds.FOCAL * w
        val view = CloudView(w, hy, focal, false) { y -> SkyView.ALT_TOP * ((hy - y) / hy).toDouble().coerceIn(0.0, 1.0).let { Math.pow(it, SkyView.ALT_POW) } }
        val rd = SunSink.GPU_DISC_DP * dp
        val textBottom = hy - 82 * dp - 16 * dp
        class Worst(var after: Double = 1e9, var before: Double = 1e9, var what: String = "", var n: Int = 0)
        val buckets = linkedMapOf("thin" to Worst(), "middling" to Worst(), "thick" to Worst())
        val failures = ArrayList<String>()
        val heights = linkedMapOf("high" to doubleArrayOf(1e9, 0.0), "mid" to doubleArrayOf(1e9, 0.0), "low" to doubleArrayOf(1e9, 0.0))
        for (id in sets) {
            val set = CloudSets.load(assets, id) ?: error("$id must load")
            // The Sun at the arch's top at noon, half way down in the afternoon, low before sunset.
            for ((when_, el, sy) in listOf(Triple("high", 70.0, hy - 82 * dp), Triple("mid", 30.0, hy - 55 * dp), Triple("low", 6.0, hy - 14 * dp))) {
                val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
                val light = Atmosphere.frame(el, 0.3, Math.toRadians(el), 2.1, 60.0, lut)
                val color = sunThroughColor(light)
                val dc = DoubleArray(3).also { Atmosphere.tone(light.sunDisc.copyOf(), it) }
                val sx0 = w * 0.62f
                val l = CloudLight(
                    el = el, sunAz = ((sx0 - w / 2) / focal).toDouble(), sunElSeen = Math.toDegrees(kotlin.math.atan(((hy - sy) / focal).toDouble())), side = 0.5,
                    moonLight = false, moonEl = 30.0, moonW = 0.0, moon = doubleArrayOf(0.0, 0.0, 0.0),
                    glow = ((12 - el) / 10).coerceIn(0.0, 1.0), light = light, lut = lut, haze = 1.0, sunPart = 0.6,
                    sunX = sx0, sunY = sy, dp = dp, glare = SetClouds.GLARE, glareColor = DoubleArray(3).also { Atmosphere.tone(light.sunGlow.copyOf(), it) },
                    textY = textBottom - 0.085f * h, textR = 0.125f * h, textCap = SetClouds.TEXT_CAP,
                )
                for (offset in listOf(0f, 9f, 18f, 27f)) {
                    val lit = SetClouds.compose(set, l, CloudLeg(id, 0f, 1f), offset, view)
                    fun px(x: Float, y: Float): Int? {
                        if (x < lit.x0 || x >= lit.x1 || y < lit.y0 || y >= lit.y1) return null
                        val u = ((x - lit.x0) / (lit.x1 - lit.x0) * lit.w).toInt().coerceIn(0, lit.w - 1)
                        val v = ((y - lit.y0) / (lit.y1 - lit.y0) * lit.h).toInt().coerceIn(0, lit.h - 1)
                        return lit.px[v * lit.w + u]
                    }
                    fun cover(x: Float, y: Float): Float = px(x, y)?.let { (it ushr 24) / 255f } ?: 0f
                    // The picture at (x, y) with the Sun at (cx, cy): the sky, its disc, the cloud over them, the light through it.
                    fun seen(x: Float, y: Float, cx: Float, cy: Float, c: Float, through: Boolean): Double {
                        val alt = view.altitudeAt(y)
                        val s = Atmosphere.sample(lut, (x / w).toDouble().coerceIn(0.0, 1.0), Atmosphere.rowOf(alt))
                        val sky = doubleArrayOf(((s shr 16) and 0xFF) / 255.0, ((s shr 8) and 0xFF) / 255.0, (s and 0xFF) / 255.0)
                        val r = hypot(x - cx, y - cy) / rd
                        if (r < 1f) for (k in 0..2) sky[k] = 1 - (1 - sky[k]) * (1 - dc[k].coerceIn(0.0, 1.0))
                        val p = px(x, y) ?: 0
                        val a = (p ushr 24) / 255.0
                        val col = doubleArrayOf(((p shr 16) and 0xFF) / 255.0, ((p shr 8) and 0xFF) / 255.0, (p and 0xFF) / 255.0)
                        for (k in 0..2) col[k] = col[k] * a + sky[k] * (1 - a)
                        if (through) {
                            val add = SunThroughCloud.at(r, c)
                            val sc = floatArrayOf(color.red, color.green, color.blue)
                            for (k in 0..2) col[k] = 1 - (1 - col[k]) * (1 - sc[k] * add)
                        }
                        return lstar(col[0], col[1], col[2])
                    }
                    // Sun places round where it was lit, along its row.
                    var x = sx0 - 60 * dp
                    while (x <= sx0 + 60 * dp) {
                        val c = SunThroughCloud.coverOver(x, sy, rd, ::cover)
                        val bucket = when { c < 0.15f -> null; c < 0.5f -> "thin"; c < 0.9f -> "middling"; else -> "thick" }
                        if (bucket != null) {
                            fun margin(through: Boolean): Double {
                                var inner = 0.0; var n = 0
                                val ring = ArrayList<Double>()
                                var oy = -9f
                                while (oy <= 9f) {
                                    var ox = -9f
                                    while (ox <= 9f) {
                                        val d = hypot(ox, oy)
                                        // (Under the horizon is the land, drawn over all this: not the sky round the Sun.)
                                        if (d <= 0.9f) { inner += seen(x + ox * rd, sy + oy * rd, x, sy, c, through); n++ }
                                        else if (d in 7f..9f && sy + oy * rd < hy - dp) ring += seen(x + ox * rd, sy + oy * rd, x, sy, c, through)
                                        ox += 1f
                                    }
                                    oy += 1f
                                }
                                ring.sort()
                                return inner / n - ring[ring.size / 2]
                            }
                            val after = margin(true); val before = margin(false)
                            val wb = buckets.getValue(bucket); wb.n++
                            val wh = heights.getValue(when_); if (after < wh[0]) { wh[0] = after; wh[1] = before }
                            if (after < wb.after) { wb.after = after; wb.before = before; wb.what = "$id $when_ offset $offset at ${(x / dp).toInt()} dp, cover ${"%.2f".format(c)}" }
                            if (after < MARGIN) failures += "$id $when_ offset $offset at ${(x / dp).toInt()} dp (cover ${"%.2f".format(c)}): only ${"%.1f".format(after)} L* brighter (before ${"%.1f".format(before)})"
                        }
                        x += 12 * dp
                    }
                }
            }
        }
        for ((k, v) in buckets) println("SunThroughCloudTest $k (${v.n} places): the least ${"%.1f".format(v.after)} L* brighter than round it (before ${"%.1f".format(v.before)}), ${v.what}")
        for ((k, v) in heights) println("SunThroughCloudTest the Sun $k: the least ${"%.1f".format(v[0])} L* (before ${"%.1f".format(v[1])})")
        assertTrue(failures.take(30).joinToString("\n"), failures.isEmpty())
        assertTrue("every kind of cloud met", buckets.values.all { it.n >= 20 })
    }

    /**
     * (25 December 2026) The real sky's crown of glare round the Sun by day (final.frag), where the white disc was lost in
     * white sky: it grows in and goes with the Sun's height without a step, is gone well before the Sun nears the horizon
     * (the disc must not look larger there), keeps close round the disc, and gives way under an overcast.
     */
    @Test fun theRealSkysCrownComesAndGoesGently() {
        val shader = java.io.File("src/main/assets/sky2/final.frag").readText()
        fun numbers(rule: String) = Regex(rule).find(shader)?.destructured?.toList()?.map { it.toDouble() } ?: error("not found in final.frag: $rule")
        val n = "([0-9.]+)"
        val (low, high, overcast) = numbers("smoothstep\\($n, $n, uSunEl\\) \\* mix\\(1\\.0, $n, uSunPart\\.w\\);")
        val (start, width, power) = numbers("exp\\(-pow\\(max\\(sd - $n, 0\\.0\\) / $n, $n\\)\\)")
        val (strength) = numbers("$n \\* crown \\*")
        assertTrue("no crown with the Sun under $low degrees", low >= 5.0)
        assertTrue("under an overcast $overcast of it", overcast <= 0.5)
        val far = Math.exp(-Math.pow((7.0 - start) / width, power)) * strength
        assertTrue("seven of the disc's radii out $far of it is left", far < 0.03)
        fun crown(el: Double): Double { val t = ((el - low) / (high - low)).coerceIn(0.0, 1.0); return t * t * (3 - 2 * t) * strength }
        for (lat in listOf(0.0, 25.2, 51.5, 64.1, -33.9)) for (decl in listOf(-23.4, 0.0, 23.4)) {
            fun el(m: Int) = Math.toDegrees(Math.asin(Math.sin(Math.toRadians(lat)) * Math.sin(Math.toRadians(decl)) +
                Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(decl)) * Math.cos(Math.toRadians((m - 720) * 0.25))))
            for (m in 1..1440) {
                val step = abs(crown(el(m)) - crown(el(m - 1)))
                assertTrue("latitude $lat, declination $decl, minute $m: the crown changes by $step", step < 0.06)
            }
        }
    }

    private companion object {
        /** The least the Sun's place may be brighter than round it, L*: locked from the device frames judged good. */
        const val MARGIN = 6.0
    }
}
