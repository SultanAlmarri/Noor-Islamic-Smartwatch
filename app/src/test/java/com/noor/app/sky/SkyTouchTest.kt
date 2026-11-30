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
        f.fill(u, ui, 1080f, 2340f, time = 5000f, gust = gust)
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

    /**
     * (0.33) A tap does not sweep the snow: its drift runs with the renderer's clock times the wind, so it reads the wind
     * without the touch's breath (uFog.y), the same as uAir.z when nothing is touched. Nothing that runs with the clock
     * reads the touched wind.
     */
    @Test fun aTapDoesNotSweepTheSnow() {
        for (biome in Biome.entries) {
            val f = frame(biome)
            assertArrayEquals("$biome: untouched, the drift's wind is the wind", floatArrayOf(uniforms(f, 0f).getValue("uAir")[2]), floatArrayOf(uniforms(f, 0f).getValue("uFog")[1]), 0f)
            for (gust in listOf(0.3f, 1f)) assertArrayEquals("$biome, gust $gust: uFog", uniforms(f, 0f).getValue("uFog"), uniforms(f, gust).getValue("uFog"), 0f)
        }
        val src = listOf(File("src/main/assets/sky2/scene.frag"), File("app/src/main/assets/sky2/scene.frag")).first { it.isFile }.readText()
        org.junit.Assert.assertFalse("no phase of the clock times the touched wind", Regex("uTime\\s*\\*\\s*\\([^;]*uAir\\.z").containsMatchIn(src))
        org.junit.Assert.assertTrue("the snow drifts with the untouched wind", src.contains("uTime * (0.12 + 0.5 * uFog.y)"))
    }

    /**
     * (0.33) Taps never move the clouds (the owner, 30 November 2026: "when I repeatedly keep tapping the screen, the
     * clouds seem to move quickly"): until 0.32 each touch carried every set on by a third of a degree for good, ten
     * seconds of a low set's drift. Ten taps in a second: every set stands where it stands with none, at every moment
     * of the seconds after them; and the clouds still glide with the clock.
     */
    @Test fun tapsNeverMoveTheClouds() {
        val f = frame(Biome.OCEAN)
        val legs = f.state.clouds.flatten()
        check(legs.isNotEmpty()) { "the test's sky has clouds" }
        val t0 = f.shownAtMs
        fun places(clock: Long) = legs.map { RealSkyEngine.cloudPlace(it, f, clock) }.toFloatArray()
        val calm = (0..80).map { places(t0 + it * 100L) }
        RealSky.gustAt = 0L; RealSky.gusts = 0
        for (i in 1..10) { RealSky.gustAt = i * 100L; RealSky.gusts++ }
        val tapped = (0..80).map { places(t0 + it * 100L) }
        for (i in calm.indices) assertArrayEquals("${i * 100} ms after ten taps", calm[i], tapped[i], 0f)
        // (Real time still moves them: a low set a thirtieth of a degree a second.)
        val low = legs.indices.filter { legs[it] in f.state.clouds[2] }
        for (k in low) assertNotEquals("the low clouds glide", calm[0][k], calm[80][k])
        RealSky.gustAt = 0L; RealSky.gusts = 0
        // (And the renderer draws every set where cloudPlace puts it, with nothing of a touch added.)
        val engine = listOf(File("src/main/java/com/noor/app/sky/RealSkyEngine.kt"), File("app/src/main/java/com/noor/app/sky/RealSkyEngine.kt")).first { it.isFile }.readText()
        val calls = Regex("drawSet\\(b, slot, i, leg, ([^\\n]*), f\\.flip, now\\)").findAll(engine).map { it.groupValues[1] }.toList()
        org.junit.Assert.assertEquals("the sets' place", listOf("cloudPlace(leg, f, clockMs)"), calls)
        val body = engine.substringAfter("internal fun cloudPlace(").substringBefore("\n        }\n")
        org.junit.Assert.assertFalse("cloudPlace reads no touch", Regex("gust|RealSky\\.").containsMatchIn(body))
    }

    /** No uniform for a touch reaches the scene's shader at all: `uTouch` is declared and never read. */
    @Test fun theSceneShaderReadsNoTouch() {
        val src = listOf(File("src/main/assets/sky2/scene.frag"), File("app/src/main/assets/sky2/scene.frag")).first { it.isFile }.readText()
        val uses = Regex("\\buTouch\\b").findAll(src).count()
        assertEquals("uTouch is only declared in scene.frag", 1, uses)
    }

    private fun assertEquals(msg: String, a: Int, b: Int) = org.junit.Assert.assertEquals(msg, a.toLong(), b.toLong())
}
