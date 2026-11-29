package com.noor.app.ui.today

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * (0.30) Where the real sky's land stands in front of the Sun, the app knows it from the scenery's skyline
 * ([SunLift.skylineY]): the ring on the path shows the Sun behind the land. Here the skyline, as the app reads it, is
 * checked against the land's own picture (its geometry picture, g.png: the sky is one colour), drawn as the renderer
 * draws it (common.glsl, `landUv`: the picture as it is, its first column on the left of the screen). Until 0.29 the app
 * read the skyline reversed: the ring stood where nothing hid the Sun, and where the land did hide it (the red rock
 * mid-afternoon, the forest, the dunes' crest at sunset) the Sun simply vanished (the owner, 29 November 2026: "when it
 * starts setting or rising, it just disappears").
 */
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
            val g = Png.read(File(land, "$id/g.png"))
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

/** A plain PNG (8-bit RGB, not interlaced, as the land's g.png is) read without Android or AWT. */
private class Png(val width: Int, val height: Int, private val px: ByteArray) {
    fun rgb(x: Int, y: Int): Int { val o = (y * width + x) * 3; return ((px[o].toInt() and 255) shl 16) or ((px[o + 1].toInt() and 255) shl 8) or (px[o + 2].toInt() and 255) }

    companion object {
        fun read(f: File): Png {
            val d = java.io.DataInputStream(f.inputStream().buffered())
            d.skipBytes(8)
            var w = 0; var h = 0
            val idat = java.io.ByteArrayOutputStream()
            while (true) {
                val len = d.readInt(); val type = ByteArray(4).also { d.readFully(it) }.toString(Charsets.US_ASCII)
                val data = ByteArray(len).also { d.readFully(it) }; d.readInt()
                when (type) {
                    "IHDR" -> {
                        val b = java.nio.ByteBuffer.wrap(data); w = b.int; h = b.int
                        require(data[8].toInt() == 8 && data[9].toInt() == 2 && data[12].toInt() == 0) { "${f.name}: not 8-bit RGB" }
                    }
                    "IDAT" -> idat.write(data)
                    "IEND" -> break
                }
            }
            val raw = java.util.zip.InflaterInputStream(idat.toByteArray().inputStream()).readBytes()
            val stride = w * 3
            val out = ByteArray(stride * h)
            for (y in 0 until h) {
                val ft = raw[y * (stride + 1)].toInt()
                for (i in 0 until stride) {
                    val x = raw[y * (stride + 1) + 1 + i].toInt() and 255
                    val a = if (i >= 3) out[y * stride + i - 3].toInt() and 255 else 0
                    val b = if (y > 0) out[(y - 1) * stride + i].toInt() and 255 else 0
                    val c = if (i >= 3 && y > 0) out[(y - 1) * stride + i - 3].toInt() and 255 else 0
                    val v = when (ft) {
                        0 -> x; 1 -> x + a; 2 -> x + b; 3 -> x + (a + b) / 2
                        else -> { val p = a + b - c; val pa = kotlin.math.abs(p - a); val pb = kotlin.math.abs(p - b); val pc = kotlin.math.abs(p - c); x + if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c }
                    }
                    out[y * stride + i] = v.toByte()
                }
            }
            return Png(w, h, out)
        }
    }
}
