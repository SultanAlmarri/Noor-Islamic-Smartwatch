package com.noor.app.ui.moon

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.app.ui.today.MoonDisc
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.math.abs
import kotlin.math.max

/**
 * (December 2026) The GPU Moon ([MoonShader]) is the Moon page's picture ([MoonDisc.render] as [MoonPictures] makes it):
 * its program compiled by Android's own SkSL (Robolectric's native graphics, which also run it, on the CPU) and drawn for
 * a month of Moons on both pages, pixel for pixel against the arithmetic it was written from, on a face with detail at
 * every scale (a random map, so that a texel read wrongly or blended differently shows). Robolectric does not hand a
 * RuntimeShader's uniforms to Skia, so the test writes each frame's values ([MoonShader.uniforms], what [MoonShader.draw]
 * sets) into the program as constants.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MoonShaderTest {
    @Test fun theGpuMoonIsThePicturesMoon() {
        val w = 96; val h = 48
        val rnd = java.util.Random(0x6d6f6f6eL)
        val map = MoonFace.Map(w, h, FloatArray(w * h) { 0.15f + 2.6f * rnd.nextFloat() })
        // The program as the phone builds it: compiled, its map and uniforms set (by name: a name it lacks is an error).
        MoonShader.create(map, dialect(MoonShader.SOURCE)).draw(gpuLike(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)), 4f, 4f, 3f,
            FloatArray(MoonTimeline.LOOK).also { MoonTimeline.looks(Moon.at(Instant.parse("2026-12-11T14:05:00Z"), GeoPoint(25.2048, 55.2708, 5.0)), it) }, 1f, MoonPictures.NIGHT)
        val dubai = GeoPoint(25.2048, 55.2708, 5.0)
        val t0 = Instant.parse("2026-12-11T14:05:00Z")
        val r = 40f; val n = (r * 2).toInt() + 4
        var worstColour = 0; var worstAlpha = 0; var compared = 0
        val look = FloatArray(MoonTimeline.LOOK)
        for (k in 0 until 8) {
            val s = Moon.at(t0.plusSeconds(k * 4L * 86400 + k * 7L * 3600), dubai)
            MoonTimeline.looks(s, look)
            for (dark in listOf(true, false)) {
                val exposure = if (dark) 1f else MoonPictures.LIGHT_PAGE_EXPOSURE
                val cpu = IntArray(n * n)
                MoonDisc.render(cpu, n, r, MoonLook.lightOf(s), MoonLook.faceOf(s), night = 1f, low = 0f, illuminated = s.illuminated.toFloat(),
                    map = map, exposure = exposure, ground = MoonPictures.NIGHT)
                val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
                // The program with this frame's uniforms written into it (Robolectric's RuntimeShader does not pass
                // uniforms on to Skia; its child shaders it does): the values [MoonShader.draw] gives a phone's GPU.
                var src = MoonShader.SOURCE
                fun bake(name: String, n: Int, v: FloatArray) {
                    val type = if (n == 1) "float" else "float$n"
                    val decl = "uniform $type $name;"
                    assertTrue("the program has $decl", src.contains(decl))
                    src = src.replace(decl, "const $type $name = " + (if (n == 1) "${v[0]}" else "$type(" + v.take(n).joinToString(", ") + ")") + ";")
                }
                MoonShader.mapUniforms(map) { name, c, a, b -> bake(name, c, floatArrayOf(a, b)) }
                MoonShader.uniforms(n / 2f, n / 2f, r, look, exposure, MoonPictures.NIGHT, MoonShader.tint2()) { name, c, a, b, d -> bake(name, c, floatArrayOf(a, b, d)) }
                val rs = android.graphics.RuntimeShader(dialect(src)).apply { setInputShader("map", MoonShader.child(map)) }
                gpuLike(bmp).drawRect(n / 2f - r - 2f, n / 2f - r - 2f, n / 2f + r + 2f, n / 2f + r + 2f, android.graphics.Paint().apply { setShader(rs) })
                for (y in 0 until n) for (x in 0 until n) {
                    val c = cpu[y * n + x]; val g = bmp.getPixel(x, y)
                    val ca = c ushr 24; val ga = g ushr 24
                    worstAlpha = max(worstAlpha, abs(ca - ga))
                    if (ca < 250 || ga < 250) continue
                    compared++
                    for (sh in intArrayOf(16, 8, 0)) worstColour = max(worstColour, abs(((c shr sh) and 255) - ((g shr sh) and 255)))
                }
            }
        }
        assertTrue("pixels compared: $compared", compared > 8 * 2 * 4000)
        assertTrue("the disc's edge differs by $worstAlpha of 255", worstAlpha <= 2)
        assertTrue("a colour differs by $worstColour of 255", worstColour <= 2)
    }

    /**
     * A canvas on [bmp] that lets a RuntimeShader through: Android refuses one on a software canvas before Skia sees it
     * (a phone draws the Moon on its GPU), but Robolectric's Skia runs the program on the CPU just the same.
     */
    private fun gpuLike(bmp: Bitmap) = object : Canvas(bmp) { override fun isHardwareAccelerated() = true }

    /** Robolectric's SkSL predates AGSL's `child.eval(p)`; its spelling is `sample(child, p)` (SkyShaderCompileTest). */
    private fun dialect(src: String) = Regex("(\\w+)\\.eval\\(").replace(src) { "sample(${it.groupValues[1]}, " }
}
