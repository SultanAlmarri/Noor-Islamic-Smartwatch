package com.noor.app.ui.today

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.app.sky.CloudLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max

/**
 * (15 December 2026) The owner, on the ringing screen's medium sky: "the top of the clouds look so horrible, it looks
 * cropped". The ringing screen's low horizon shows the sky to some 50 degrees, over the top of a set's window (40): there
 * every layer now goes on as a deck of its own kind (SetClouds.deck). So, for every kind of set, at noon and at sunset,
 * on the ringing screen's view: no hard line across the sky where the window ends (row after row, the clouds change
 * gently), no straight edge down the sky where a set's picture ends, and the deck reaches the top of the screen. On the
 * home screen's view (its top under the window's top) nothing changes: no deck rows. Writes each set, laid over a plain
 * sky, to `app/build/design/ring-deck-<set>-<light>.png` to look at.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SetCloudsDeckTest {
    @Test fun theCloudsGoOnOverTheWindowsTopWithoutALineOrAnEdge() {
        val assets = RuntimeEnvironment.getApplication().assets
        // The ringing screen on a 1080 x 2400 phone: its horizon at 65 % of the height (RingScreen's RING_HORIZON, with its land).
        val w = 1080f; val hy = 1560f; val focal = SetClouds.FOCAL * w; val dp = 2.625f
        val ring = CloudView(w, hy, focal, false) { y -> SkyView.ALT_TOP * ((hy - y) / hy).toDouble().coerceIn(0.0, 1.0).let { Math.pow(it, SkyView.ALT_POW) } }
        // The home screen's header (SetCloudsTest's): its view ends under the window's top.
        val hw = 412 * dp; val hh = 318 * dp
        val home = CloudView(hw, hh, SetClouds.FOCAL * hw, false) { y -> SkyView.ALT_TOP * ((hh - y) / hh).toDouble().coerceIn(0.0, 1.0).let { Math.pow(it, SkyView.ALT_POW) } }
        val out = File("build/design").apply { mkdirs() }
        for (name in listOf("hi_wisps", "hi_mixed", "hi_sprays", "mi_veil", "lo_broken", "lo_front", "lo_towers")) {
            val set = CloudSets.load(assets, name)
            assertNotNull("$name must load", set); set!!
            for ((light, el) in listOf("noon" to 60.0, "sunset" to 1.0)) {
                val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
                val lt = Atmosphere.frame(el, 0.3, Math.toRadians(maxOf(el, 2.0)), 2.1, 60.0, lut)
                fun lightFor(v: CloudView) = CloudLight(
                    el = el, sunAz = 0.2, sunElSeen = maxOf(el, 2.0), side = 0.5,
                    moonLight = false, moonEl = 30.0, moonW = 0.0, moon = doubleArrayOf(0.04, 0.05, 0.08),
                    glow = if (el < 12) 1.0 else 0.0, light = lt, lut = lut, haze = 1.0, sunPart = 0.6,
                    sunX = v.w * 0.5f, sunY = v.hy - focal * 0.3f, dp = dp, glare = 0.6, glareColor = doubleArrayOf(1.0, 0.9, 0.7),
                    textY = 380f, textR = 120f, textCap = SetClouds.TEXT_CAP,
                )
                val leg = CloudLeg(name, 0f, 1f)
                val t0 = System.nanoTime()
                val lit = SetClouds.compose(set, lightFor(ring), leg, 0f, ring)
                println("$name at $light on the ringing screen: ${(System.nanoTime() - t0) / 1_000_000} ms, ${lit.w} x ${lit.h}")
                // It reaches over the top of the screen.
                assertTrue("$name $light: the picture reaches the top of the screen (${lit.y0})", lit.y0 <= 0f)
                // Where the screen is: its columns and rows.
                val x0 = ((0f - lit.x0) / (lit.x1 - lit.x0) * lit.w).toInt().coerceIn(0, lit.w - 1)
                val x1 = ((w - lit.x0) / (lit.x1 - lit.x0) * lit.w).toInt().coerceIn(0, lit.w - 1)
                val yOf = { sy: Float -> ((sy - lit.y0) / (lit.y1 - lit.y0) * lit.h).toInt().coerceIn(0, lit.h - 1) }
                val yTop = yOf(0f); val yWin = yOf(hy - focal * Math.tan(Math.toRadians(30.0)).toFloat())
                fun a(x: Int, y: Int) = (lit.px[y * lit.w + x] ushr 24) / 255.0
                // No line across: the mean opacity of a row, row after row, never jumps (a cut at the window's top did, from
                // the clouds' full opacity to nothing).
                var rowJump = 0.0
                var prev = -1.0
                for (y in yTop..yWin) {
                    var s = 0.0
                    for (x in x0..x1) s += a(x, y)
                    val m = s / (x1 - x0 + 1)
                    if (prev >= 0) rowJump = max(rowJump, abs(m - prev))
                    prev = m
                }
                // No edge down: over the deck, the mean opacity of a column, column after column, never jumps.
                var colJump = 0.0
                prev = -1.0
                for (x in 0 until lit.w) {
                    var s = 0.0
                    for (y in yTop..yWin) s += a(x, y)
                    val m = s / (yWin - yTop + 1)
                    if (prev >= 0) colJump = max(colJump, abs(m - prev))
                    prev = m
                }
                println("  largest step from row to row ${"%.3f".format(rowJump)}, from column to column ${"%.3f".format(colJump)}")
                write(lit, File(out, "ring-deck-$name-$light.png"))
                // (A cloud's own flat base or top changes a row's mean by some hundredths; the window's top, cut, by tenths.)
                assertTrue("$name $light: a line across the sky (a row's opacity changes by $rowJump at once)", rowJump < 0.06)
                assertTrue("$name $light: an edge down the sky (a column's opacity changes by $colJump at once)", colJump < 0.03)
                // The home screen: no deck, the window as it was.
                val h = SetClouds.compose(set, lightFor(home), leg, 0f, home)
                assertEquals("$name $light: the home screen's set has the window's rows alone", set.h, h.h)
            }
        }
    }

    /** The set laid over a plain sky (as on the screen: the picture's colours are not premultiplied). */
    private fun write(lit: LitCloudSet, f: File) {
        val px = IntArray(lit.w * lit.h)
        val sky = intArrayOf(70, 120, 190)
        for (i in px.indices) {
            val p = lit.px[i]
            val a = (p ushr 24) / 255.0
            val c = IntArray(3) { k -> (((p shr (16 - 8 * k)) and 0xFF) * a + sky[k] * (1 - a)).toInt().coerceIn(0, 255) }
            px[i] = (0xFF shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
        }
        val img = android.graphics.Bitmap.createBitmap(px, lit.w, lit.h, android.graphics.Bitmap.Config.ARGB_8888)
        f.outputStream().use { img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
