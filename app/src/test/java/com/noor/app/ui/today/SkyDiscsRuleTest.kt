package com.noor.app.ui.today

import com.noor.app.sky.Biome
import com.noor.app.sky.HorizonRim
import com.noor.app.sky.RealSkyFrame
import com.noor.app.sky.SkyDirector
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (25 December 2026) What [SkyDiscs] tells of the real and the GPU skies is what they are given to draw: the real sky's
 * directions of the Sun and the Moon, back on the screen, stand in the told places through whole days, in both hemispheres,
 * far north, and mirrored; the radii are the shaders' own. How much of the Sun there is goes and comes without a step.
 * (The skies drawn on the Canvas: SkyDiscsTest, in their pictures.)
 */
class SkyDiscsRuleTest {
    private class Case(val name: String, val place: GeoPoint, val zone: String, val date: LocalDate)
    private val cases = listOf(
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 12, 25)),
        Case("London", GeoPoint(51.5072, -0.1276), "Europe/London", LocalDate.of(2026, 6, 21)),
        Case("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", LocalDate.of(2026, 12, 25)),
        Case("Tromsø, midsummer", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 6, 21)),
        Case("Tromsø, midwinter", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 12, 21)),
    )
    private val layout = SceneLayout(cloudTop = 746f / 1055f, arcTop = 766.5f / 1055f, horizon = 840f / 1055f, ground = 1039f / 1055f)

    private fun figure(file: String, before: String): Float {
        val text = listOf(File(file), File("app/$file")).first { it.exists() }.readText()
        return Regex(Regex.escape(before) + "([0-9.]+)").find(text)!!.groupValues[1].toFloat()
    }

    @Test fun theDiscsAreWhereTheShadersAreToldToDrawThem() {
        val w = 1080f; val h = 1055f; val d = 2.625f; val biome = Biome.DUNES
        val realR = figure("src/main/assets/sky2/scene.frag", "const float R = ") * biome.focal * w
        val gpuR = figure("src/main/res/raw/sky_layer.agsl", "float rd = ") * d
        var suns = 0; var moons = 0; var parts = 0
        for (c in cases) for (rtl in listOf(false, true)) {
            val path = SunPath.of(c.date, c.place, ZoneId.of(c.zone))
            val scene = SkyScene(path, emptyList(), path.start.plusSeconds(12 * 3600), Prayer.MAGHRIB, 10, false, Terrain.DUNES, 1L, 7L,
                latitude = c.place.latitude, longitude = c.place.longitude, rim = HorizonRim.of(biome, high = true))
            val year = SkyDirector.yearPhase(scene.now, false); val weather = SkyDirector.weather(7L, biome, year)
            for (real in listOf(true, false)) {
                val view = SkyView(scene, w, h, d, layout, rtl, SunDisc.radius(real, false, true, w, d))
                var last = Float.NaN
                for (k in 0..(1440 * 6)) {
                    val f = k / (1440.0 * 6); val look = SkyLook.at(scene, view, f); val what = "${c.name}${if (rtl) ", mirrored" else ""}, ${if (real) "real" else "GPU"} sky, ${"%.2f".format(f * 24)} h"
                    val sun = SkyDiscs.sun(look, real, simple = false, gpu = true, w = w, density = d, golden = 0f)
                    if (!last.isNaN()) assertTrue("$what: the Sun's share steps from $last to ${sun.visibility}", abs(sun.visibility - last) < 0.25f)
                    last = sun.visibility
                    if (sun.visibility > 0f && sun.visibility < 1f) parts++
                    if (look.elevation < -1.2) assertEquals("$what: the Sun is down", 0f, sun.visibility, 0f)
                    if (k % 12 != 0) continue
                    assertEquals("$what: the disc's radius", if (real) realR else gpuR, sun.radius, 0.02f)
                    assertTrue("$what: its near glow is round it", sun.glow > 2 * sun.radius && sun.glow < 0.12f * w)
                    val moon = SkyDiscs.moon(look, w)
                    if (!real) { assertEquals(what, look.sunDiscX(gpuR), sun.x, 0.01f); assertEquals(what, look.sunDiscY(gpuR), sun.y, 0.01f); continue }
                    val frame = RealSkyFrame.of(scene, view, look, biome, weather, year, f, scene.instantAt(f), w, h,
                        textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f), fade = 1f, busy = false, still = false, lapse = 0f)
                    fun near(who: String, dir: FloatArray, told: SkyDiscs.Disc) {
                        val x = w / 2 + (if (rtl) -1 else 1) * dir[0] / dir[2] * frame.focalPx; val y = frame.horizon - dir[1] / dir[2] * frame.focalPx
                        assertTrue("$what: $who told at ${told.x}, ${told.y}, drawn at $x, $y", hypot(x - told.x, y - told.y) < 1f)
                    }
                    if (sun.visibility > 0f) { near("the Sun", frame.sunDir, sun); suns++ }
                    if (moon != null && moon.visibility > 0f) { near("the Moon", frame.moon, moon); moons++; assertEquals("$what: the Moon's radius", 0.0135f * frame.moonSize * frame.focalPx, moon.radius, 0.05f) }
                }
            }
        }
        println("discs checked: $suns Suns, $moons Moons, $parts moments with a part of the Sun")
        assertTrue(suns > 1000 && moons > 1000 && parts > 50)
    }
}
