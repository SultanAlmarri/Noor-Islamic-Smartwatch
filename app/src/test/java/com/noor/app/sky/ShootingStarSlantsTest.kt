package com.noor.app.sky

import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.Terrain
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * (25 December 2026) A shooting star of the real sky falls aslant and in the open sky. One stood exactly upright beside
 * the du'a button (emulator, 06:02) and read as a scratch in the screen: its bearing was any, straight down included, and
 * it could set out behind the top row's buttons.
 */
class ShootingStarSlantsTest {
    @Test fun itFallsAslantInTheOpenSky() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 12, 25); val here = GeoPoint(25.2048, 55.2708)
        val path = SunPath.of(date, here, zone)
        val at = date.atTime(23, 0).atZone(zone).toInstant()
        val wrong = ArrayList<String>(); var seen = 0; val ways = HashSet<Boolean>()
        for (seed in listOf(5L, 77L, 1234L, 99_991L)) {
            val scene = SkyScene(path, emptyList(), at, Prayer.FAJR, 16, false, Terrain.DUNES, seed, 77L, latitude = here.latitude, longitude = here.longitude)
            val view = SkyView(scene, 1080f, 2340f, 2.625f, SceneLayout(cloudTop = 0.22f, arcTop = 0.25f, horizon = 0.39f, ground = 0.47f), false)
            val display = path.fraction(at); val look = SkyLook.at(scene, view, display)
            val year = SkyDirector.yearPhase(scene.now, false)
            val f = RealSkyFrame.of(scene, view, look, Biome.DUNES, SkyDirector.weather(seed, Biome.DUNES, year), year, display, scene.instantAt(display), 1080f, 2340f,
                textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f), fade = 1f, busy = false, still = false, lapse = 0f)
            for (k in 1..200) {
                val u = HashMap<String, FloatArray>(); val ui = HashMap<String, Int>()
                f.fill(u, ui, 1080f, 2340f, time = k * 38f + 0.4f)
                val m = u.getValue("uMeteor")
                if (m[0] <= 0f) continue
                seen++
                val slant = 90 - Math.toDegrees(abs(m[3]).toDouble())            // from level; the shader's bearing is from straight down
                ways += m[3] > 0
                // (The top row: a status bar of up to 52 dp, then the buttons to 54 dp under it, on a phone 412 dp wide.)
                val endX = m[1] + 0.30f * sin(m[3]); val endY = m[2] + 0.30f * cos(m[3])
                if (slant !in 19.5..60.5) wrong += "seed $seed, $k: ${slant.toInt()} degrees from level"
                if (m[2] < 106f / 412f) wrong += "seed $seed, $k: sets out ${(m[2] * 412).toInt()} dp from the top, behind the buttons' row"
                if (m[1] !in 0.02f..0.98f || endX !in 0.02f..0.98f || endY > 0.39f * 2340f / 1080f) wrong += "seed $seed, $k: leaves the sky (${m[1]}, ${m[2]} to $endX, $endY of the width)"
            }
        }
        assertTrue("some were seen ($seen)", seen > 100)
        assertTrue("${wrong.size} of $seen:\n" + wrong.take(20).joinToString("\n"), wrong.isEmpty())
        assertTrue("to either side", ways.size == 2)
    }
}
