package com.noor.app.sky

import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.Terrain
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.30) A tap on the sky leaves the water alone (the owner, 29 November 2026: "When I tap the screen, for some reason,
 * the water goes crazy. I don't like that. Fix that bug."). A tap sends a breath of wind through the real sky
 * ([RealSky.gust]); until 0.29 it also roughened the water, and since the waves' length follows the roughness while
 * their phase runs on the renderer's clock, the swell raced for seconds after every tap.
 */
class SkyTouchTest {
    private val dubai = ZoneId.of("Asia/Dubai")
    private val date = LocalDate.of(2026, 11, 4)
    private fun at(h: Int, m: Int) = ZonedDateTime.of(date.atTime(h, m), dubai).toInstant()

    private fun frame(biome: Biome): RealSkyFrame {
        val path = SunPath.of(date, GeoPoint(25.2048, 55.2708), dubai)
        val scene = SkyScene(
            path, listOf(Prayer.FAJR to at(5, 9), Prayer.SHURUQ to at(6, 25), Prayer.DHUHR to at(12, 5), Prayer.ASR to at(15, 14), Prayer.MAGHRIB to at(17, 40), Prayer.ISHA to at(18, 55)),
            now = at(16, 10), next = Prayer.MAGHRIB, hijriDay = 24, southernHemisphere = false, terrain = Terrain.SEA, latitude = 25.2, longitude = 55.27,
        )
        val view = SkyView(scene, 1080f, 2340f, 2.625f, SceneLayout(cloudTop = 0.22f, arcTop = 0.25f, horizon = 0.39f, ground = 0.47f), false)
        val display = path.fraction(at(16, 10))
        val look = SkyLook.at(scene, view, display)
        val year = SkyDirector.yearPhase(scene.now, false)
        val weather = SkyDirector.weather(7L, biome, year)
        return RealSkyFrame.of(
            scene, view, look, biome, weather, year, display, scene.instantAt(display), 1080f, 2340f,
            textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f),
            fade = 1f, busy = false, still = false, lapse = 0f,
        )
    }

    private fun uniforms(f: RealSkyFrame, gust: Float): HashMap<String, FloatArray> {
        val u = HashMap<String, FloatArray>(); val ui = HashMap<String, Int>()
        f.fill(u, ui, 1080f, 2340f, time = 5000f, gust = gust, travel = 0f)
        return u
    }

    @Test fun aTapDoesNotStirTheWater() {
        for (biome in Biome.entries) {
            val f = frame(biome)
            for (gust in listOf(0.3f, 0.7f, 1f)) {
                assertArrayEquals("$biome, gust $gust: the water", uniforms(f, 0f).getValue("uWater"), uniforms(f, gust).getValue("uWater"), 0f)
                // (The breath of wind itself is still there, for the clouds and the grass.)
                assertNotEquals("$biome, gust $gust: the wind", uniforms(f, 0f).getValue("uAir")[2], uniforms(f, gust).getValue("uAir")[2])
            }
        }
    }

    /** No uniform for a touch reaches the scene's shader at all: `uTouch` is declared and never read. */
    @Test fun theSceneShaderReadsNoTouch() {
        val src = listOf(File("src/main/assets/sky2/scene.frag"), File("app/src/main/assets/sky2/scene.frag")).first { it.isFile }.readText()
        val uses = Regex("\\buTouch\\b").findAll(src).count()
        assertEquals("uTouch is only declared in scene.frag", 1, uses)
    }

    private fun assertEquals(msg: String, a: Int, b: Int) = org.junit.Assert.assertEquals(msg, a.toLong(), b.toLong())
}
