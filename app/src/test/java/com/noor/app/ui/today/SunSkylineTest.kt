package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * (0.30) Where the real sky's land stands in front of the Sun, the app knows it from the scenery's skyline
 * ([SunLift.skylineY]): the ring on the path shows the Sun behind the land. Here the skyline, as the app reads it, is
 * checked against the land's own picture (its geometry picture, g.webp: the sky is one colour), drawn as the renderer
 * draws it (common.glsl, `landUv`: the picture as it is, its first column on the left of the screen). Until 0.29 the app
 * read the skyline reversed: the ring stood where nothing hid the Sun, and where the land did hide it (the red rock
 * mid-afternoon, the forest, the dunes' crest at sunset) the Sun simply vanished (the owner, 29 November 2026: "when it
 * starts setting or rising, it just disappears").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunSkylineTest {
    private val land = listOf(File("src/main/assets/sky2/land"), File("app/src/main/assets/sky2/land")).first { it.isDirectory }

    private fun num(text: String, key: String) = Regex("\"$key\"\\s*:\\s*([-0-9.eE]+)").find(text)!!.groupValues[1].toDouble()
    private fun skyline(text: String): FloatArray {
        val body = Regex("\"skyline\"\\s*:\\s*\\[([^\\]]*)\\]").find(text)!!.groupValues[1]
        return body.split(',').map { it.trim().toFloat() }.toFloatArray()
    }

    @Test fun theAppReadsTheSkylineAsTheLandIsDrawn() {
        val report = StringBuilder()
        for (id in listOf("arctic", "canyon", "dunes", "meadow", "pnw")) {
            val text = File(land, "$id/land.json").readText()
            val sky = skyline(text)
            val width = num(text, "width"); val height = num(text, "height"); val top = num(text, "top"); val horizon = num(text, "horizon")
            val focal = num(text, "focal")
            val g = Picture.read(File(land, "$id/g.webp"))
            // The land's top in each column of the picture, as a tangent over the horizon (the sky is (250, 114, 0)).
            fun topAt(u: Double): Double {
                val c = (u * g.width).toInt().coerceIn(0, g.width - 1)
                var r = 0
                while (r < g.height && g.rgb(c, r) == 0xFA7200) r++
                val row = r * height / g.height
                return ((horizon - top) - row) / (focal * width)
            }
            // The screen: 1000 px wide, its horizon at 500 px; the lens as the renderer's (SunLift.FOCAL).
            val w = 1000f; val hy = 500f
            var err = 0.0; var errMirrored = 0.0; var n = 0
            var x = 5f
            while (x < w) {
                val truth = hy - topAt(x / w.toDouble()).coerceAtLeast(0.0) * SunLift.FOCAL * w
                err += abs(SunLift.skylineY(sky, x, w, hy, rtl = false) - truth)
                errMirrored += abs(SunLift.skylineY(sky, w - x, w, hy, rtl = false) - truth)
                n++; x += 10f
            }
            err /= n; errMirrored /= n
            report.append(String.format("%-7s: the app's land top is %.1f px from the picture's on average (read mirrored: %.1f px)\n", id, err, errMirrored))
            assertTrue("$id: the skyline as the app reads it is not the land drawn ($err px off on average)", err < 2.0)
        }
        println(report)
    }
}

/**
 * The land's distance picture (g.webp, a lossless WebP since 0.35; a PNG until 0.34) decoded by Android's own decoder
 * (Robolectric's native graphics) with the options the renderer uses (RealSkyEngine.decode: not premultiplied, 8 bits a
 * channel, full size).
 */
private class Picture(val width: Int, val height: Int, private val px: IntArray) {
    fun rgb(x: Int, y: Int): Int = px[y * width + x] and 0xFFFFFF

    companion object {
        fun read(f: File): Picture {
            val opts = BitmapFactory.Options().apply { inPremultiplied = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bmp = requireNotNull(BitmapFactory.decodeFile(f.path, opts)) { "${f.name}: unreadable" }
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            return Picture(bmp.width, bmp.height, px)
        }
    }
}
