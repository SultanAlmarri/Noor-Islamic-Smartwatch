package com.noor.app.sky

import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyLight
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.Terrain
import com.noor.app.ui.today.lightAt
import com.noor.app.ui.today.mediumSkyState
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) What the home screen works out for each moment while the Sun is dragged, replayed on the JVM: a sweep of 600
 * moments across a day through each stage of the frame-building path, timed (µs per moment, after a warm-up). Not an
 * assertion on time (machines differ): it prints, so before and after can be compared on one machine.
 */
class DragPathBenchmark {
    private val dubai = ZoneId.of("Asia/Dubai")
    private val date = LocalDate.of(2026, 11, 14)
    private fun at(h: Int, m: Int) = ZonedDateTime.of(date.atTime(h, m), dubai).toInstant()

    @Test fun replayADrag() {
        val path = SunPath.of(date, GeoPoint(25.2048, 55.2708), dubai)
        val scene = SkyScene(
            path, listOf(Prayer.FAJR to at(5, 9), Prayer.SHURUQ to at(6, 25), Prayer.DHUHR to at(12, 5), Prayer.ASR to at(15, 14), Prayer.MAGHRIB to at(17, 40), Prayer.ISHA to at(18, 55)),
            now = at(10, 0), next = Prayer.DHUHR, hijriDay = 24, southernHemisphere = false, terrain = Terrain.DUNES, latitude = 25.2, longitude = 55.27,
        )
        val view = SkyView(scene, 1080f, 2340f, 2.625f, SceneLayout(cloudTop = 0.22f, arcTop = 0.25f, horizon = 0.39f, ground = 0.47f), false)
        val biome = Biome.DUNES
        val year = SkyDirector.yearPhase(scene.now, false)
        val weather = SkyDirector.weather(7L, biome, year)
        val moments = DoubleArray(600) { 0.2 + 0.6 * it / 599.0 }
        val stages = linkedMapOf<String, (Double) -> Any?>(
            "scene.instantAt" to { d -> scene.instantAt(d) },
            "SkyLook.at" to { d -> SkyLook.at(scene, view, d) },
            "lightAt" to { d -> lightAt(scene.elevationAt(d), scene.eveningAt(d)) },
            "SkyDirector.at (medium)" to { d -> mediumSkyState(scene, d, 0.1f, biome, weather, year) },
            "SkyLight key+compute" to { d -> SkyLight.compute(SkyLight.key(SkyLook.at(scene, view, d), view, 70.0)) },
            "SkyGeometry(...) (scrubTo, per event)" to { _ -> com.noor.app.ui.today.SkyGeometry(scene, 1080f, 900f, 580f, 1100f) },
            "SkyDirector.at (high)" to { d -> SkyDirector.at(biome, weather, d, scene.elevationAt(d), year, 0.1f) },
            "SkyDirector.ahead x3" to { d -> List(3) { SkyDirector.ahead(weather, it, (d * 24).toFloat(), biome, year) } },
            "RealSkyFrame.of (incl. SkyLook)" to { d ->
                val look = SkyLook.at(scene, view, d)
                RealSkyFrame.of(scene, view, look, biome, weather, year, d, scene.instantAt(d), 1080f, 2340f,
                    textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f),
                    fade = 1f, busy = true, still = false, lapse = 0f)
            },
        )
        val out = StringBuilder("Drag replay, 600 moments (µs and bytes allocated per moment):\n")
        // (The JVM's count of bytes this thread has allocated, by reflection: the unit tests compile against Android's classes.)
        val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val allocated = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val me = Thread.currentThread().id
        fun bytesNow() = allocated.invoke(mx, me) as Long
        for ((name, f) in stages) {
            repeat(3) { for (d in moments) f(d) }                       // warm-up
            val runs = 5
            val b0 = bytesNow()
            val t0 = System.nanoTime()
            repeat(runs) { for (d in moments) f(d) }
            val us = (System.nanoTime() - t0) / 1000.0 / (runs * moments.size)
            val bytes = (bytesNow() - b0) / (runs * moments.size)
            out.append("  %-40s %9.1f us %9d B\n".format(name, us, bytes))
        }
        println(out)
    }
}
