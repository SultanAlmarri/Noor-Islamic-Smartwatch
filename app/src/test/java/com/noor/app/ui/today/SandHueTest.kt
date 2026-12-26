package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * (26 December 2026) The sand the low Sun lights goes from orange straight to tan, and at sunrise from tan straight to
 * orange. On the medium graphics it went through a salmon pink on its way, from about 24 to 9 minutes before Maghrib and
 * from about 10 to 25 minutes after Shuruq (measured on the emulator's films: hue 31, down to 12, up to 29). No sand
 * does: in photographs of Gulf dunes its lit side stays between orange and tan (DESIGN.md), hue 25 and more.
 *
 * The land's own program is run by Android's SkSL in Robolectric's native graphics with every value the app gives it, for
 * Dubai, from the Sun 10 degrees up to 6 under the horizon, in the evening and in the morning. (Robolectric does not pass a
 * RuntimeShader's uniforms on to Skia: they are written into the program, as in SunMeetsTheLandTest.)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SandHueTest {
    private val d = 2.625f
    private val w = 1080f; private val h = 1055f
    private val layout = SceneLayout(cloudTop = 746f / 1055f, arcTop = 766.5f / 1055f, horizon = 840f / 1055f, ground = 1039f / 1055f)
    private val point = GeoPoint(25.2048, 55.2708)
    private val zone = ZoneId.of("Asia/Dubai")

    private val scene: SkyScene = run {
        val date = LocalDate.of(2026, 12, 26)
        val day = WatchConfig(point = point, zoneId = zone.id, placeEn = "Dubai", placeAr = null, fromGps = false, profileId = Profiles.DUBAI_IACAD.id,
            asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en",
            arabicDigits = false, use24h = false, updatedAtEpochMs = 0L).day(date)
        val path = SunPath.of(date, point, zone)
        SkyScene(path, Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, false,
            Terrain.DUNES, 1L, 7L, latitude = point.latitude, longitude = point.longitude)
    }

    /** The part of the day at which the Sun stands [el] degrees high, in the evening or in the morning. */
    private fun at(el: Double, evening: Boolean): Double {
        var lo = if (evening) scene.noonFraction else 0.0; var hi = if (evening) 1.0 else scene.noonFraction
        repeat(50) { val mid = (lo + hi) / 2; if ((scene.elevationAt(mid) < el) == evening) hi = mid else lo = mid }
        return (lo + hi) / 2
    }

    private val ridges = RidgeShaderCache()
    private val s = 0.5f
    private val bmp = Bitmap.createBitmap((w * s).toInt(), (h * s).toInt(), Bitmap.Config.ARGB_8888)

    /** The land at the moment [f], as [GpuLandLayer] draws it on a clear day in the dark theme. */
    private fun draw(source: String, f: Double) {
        val view = SkyView(scene, w, h, d, layout, false, SunDisc.radius(false, false, true, w, d))
        val look = SkyLook.at(scene, view, f)
        val light = SkyLight.compute(SkyLight.key(look, view, view.altitudeAt(view.cloudTopY - 8 * d)))
        val land = LandProfile.of(scene.landSeed, Terrain.DUNES)
        val u = HashMap<String, FloatArray>()
        fun u(name: String, vararg v: Float) { u[name] = v }
        fun u3(name: String, v: DoubleArray) { u[name] = FloatArray(3) { v[it].toFloat() } }
        landShapeUniforms(w * s, h * s, view, land, scene.landSeed, s) { name, v -> u[name] = v }
        u("uAltTop", SkyView.ALT_TOP.toFloat()); u("uAltPow", SkyView.ALT_POW.toFloat())
        u("uMoonL", look.moonX * s, look.moonY * s, look.moonVisibility, look.moonIllumination)
        u("uFov", view.fov.toFloat())
        u("uSunPos", look.sunX * s, look.sunY * s)
        u("uSunEl", look.elevation.toFloat())
        u3("uSunGround", light.light.sunGround); u3("uAmbTop", light.light.ambTop); u3("uAmbLow", light.light.ambLow)
        u("uPage", 0.043f, 0.075f, 0.125f)
        u("uMist", look.mist); u("uNight", look.night); u("uTime", 0f)
        u("uWeather", 0f, 0f, 3f, 5f); u("uWx", 0f, 0f, 0f, 0f); u("uWind", 0f)
        u("uLutSize", Atmosphere.NX.toFloat(), Atmosphere.NY.toFloat()); u("uLutPow", Atmosphere.LUT_POW.toFloat())
        val src = Regex("uniform (float\\d?) (\\w+);").replace(source) { m ->
            val type = m.groupValues[1]; val name = m.groupValues[2]
            val v = checkNotNull(u[name]) { "the land's program asks for $name" }
            "const $type $name = " + (if (type == "float") "${v[0]}" else "$type(" + v.joinToString(", ") + ")") + ";"
        }
        val rs = RuntimeShader(src.replace(Regex("(\\w+)\\.eval\\("), "sample($1, "))
        rs.setInputShader("skyLut", LutShaderCache().shaderFor(light)); rs.setInputShader("ridges", ridges.shaderFor(land))
        bmp.eraseColor(0)
        val canvas = object : Canvas(bmp) { override fun isHardwareAccelerated() = true }
        canvas.drawRect(0f, view.horizonY * s - 6f, w * s, h * s, Paint().apply { shader = rs })
    }

    /** The lit sand: the brighter quarter of the near dunes' pixels. Its mean colour, that colour's hue, and the hue a tenth of it lies under. */
    private fun litSand(): Triple<Int, Float, Float> {
        val px = ArrayList<Int>()
        val top = ((h * layout.horizon + 16f * d) * s).toInt(); val bottom = ((h * layout.horizon + 56f * d) * s).toInt()
        for (y in top until bottom) for (x in 0 until bmp.width) { val c = bmp.getPixel(x, y); if (c ushr 24 > 250) px += c }
        fun luma(c: Int) = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)
        px.sortByDescending { luma(it) }
        val lit = px.subList(0, px.size / 4)
        // (Not cut to whole steps of 255 before the hue is taken: on dark sand one step is most of a degree.)
        fun mean(sh: Int) = lit.sumOf { (it shr sh and 255).toDouble() } / lit.size
        val r = mean(16); val g = mean(8); val b = mean(0)
        check(r >= g && r > b) { "not sand: $r $g $b" }
        return Triple(Color.rgb(r.toInt(), g.toInt(), b.toInt()), (60 * (g - b) / (r - b)).toFloat(), lit.map { hue(it) }.sorted()[lit.size / 10])
    }

    /** The hue in degrees, reds under 0 counted as such (350 is -10: pinker, not greener). */
    private fun hue(c: Int): Float { val v = FloatArray(3); Color.colorToHSV(c, v); return if (v[0] > 180) v[0] - 360 else v[0] }

    @Test fun theLitSandGoesFromOrangeStraightToTan() {
        val source = SkyShaders.landSource(RuntimeEnvironment.getApplication().resources, Terrain.DUNES)
        val heights = listOf(10.0, 8.0, 7.0, 6.0, 5.0, 4.5, 4.0, 3.5, 3.0, 2.5, 2.0, 1.5, 1.0, 0.6, 0.3, 0.0, -0.4, -0.8, -1.5, -2.5, -4.0, -6.0)
        val report = StringBuilder(); val wrong = ArrayList<String>()
        for (evening in listOf(true, false)) {
            val strip = Bitmap.createBitmap(bmp.width * 4, 112 * ((heights.size + 3) / 4), Bitmap.Config.ARGB_8888); val sheet = Canvas(strip)
            for ((k, el) in heights.withIndex()) {
                draw(source, at(el, evening))
                sheet.drawBitmap(bmp, android.graphics.Rect(0, bmp.height - 110, bmp.width, bmp.height),
                    android.graphics.Rect(k % 4 * bmp.width, k / 4 * 112, (k % 4 + 1) * bmp.width, k / 4 * 112 + 110), null)
                val (mean, hue, low) = litSand()
                val line = String.format("%s Sun %5.1f: %3d %3d %3d hue %5.1f, a tenth under %5.1f", if (evening) "evening" else "morning", el,
                    Color.red(mean), Color.green(mean), Color.blue(mean), hue, low)
                report.append("SAND ").append(line).append('\n')
                if (hue < 25f) wrong += line
            }
            File("build/design").mkdirs()
            File("build/design/sunpath_sand_${if (evening) "evening" else "morning"}.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        println(report)
        assertTrue("the lit sand is pink:\n" + wrong.joinToString("\n") + "\n\n$report", wrong.isEmpty())
    }
}
