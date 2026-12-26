package com.noor.app.adhan

import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SunPaths
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** (26 December 2026) [RingSkyPlan.clearOfName] through two months of nights and days, for an alarm's words and an Adhan's. */
class ClearOfNameTest {
    private class Place(val name: String, val point: GeoPoint, val zone: String)
    private val places = listOf(Place("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"), Place("London", GeoPoint(51.5074, -0.1278), "Europe/London"),
        Place("Jakarta", GeoPoint(-6.2088, 106.8456), "Asia/Jakarta"), Place("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney"))
    private val w = 1080f; private val h = 2400f; private val horizon = 0.67f

    @Test fun nothingWhereItIsClearAndTheNearestWhereItIsNot() {
        assertEquals(0.31f, RingSkyPlan.clearOfName(0.31f, horizon) { 0f }, 0f)
        // Covered from 0.25 to 0.40: the nearest clear one is just over or under.
        val t = RingSkyPlan.clearOfName(0.36f, horizon) { t -> if (t > 0.25f && t < 0.40f) 0.02f else 0f }
        assertTrue("$t", t >= 0.40f && t <= 0.43f)
        // Covered everywhere: where it is least.
        val least = RingSkyPlan.clearOfName(0.36f, horizon) { t -> 0.05f + kotlin.math.abs(t - 0.2f) }
        assertTrue("$least", kotlin.math.abs(least - 0.2f) < 0.011f)
    }

    @Test fun theLayoutKeptByAnOlderVersionIsReadAndANewOneReadsBack() {
        val old = RingPicture.Frame.decode("1080,2400,0.65,0.19,1014.3,false")!!
        assertNull(old.box); assertEquals("1080,2400,0.65,0.19,1014.3,false", old.encode())
        val new = old.copy(box = RingWordsBox(0.2f, 0.46f, 0.5f))
        assertEquals(new, RingPicture.Frame.decode(new.encode()))
    }

    @Test fun throughTwoMonthsNoMoonAndNoSunOnTheWords() {
        // An alarm's words (its sign, a name, the time, a line) and an Adhan's (a name and a line; the Adhan's words under them).
        val kinds = listOf(Triple("alarm", RingWordsBox(0.20f, 0.462f, 0.5f), 0f), Triple("adhan", RingWordsBox(0.075f, 0.135f, 0.3f), 0.40f))
        var worst = 0L
        for ((kind, box, words) in kinds) for (pl in places) {
            var seen = 0; var was = 0; var left = 0; val still = ArrayList<String>()
            val zone = ZoneId.of(pl.zone)
            for (d in 0 until 60 step 2) for (hour in 0..23) {
                val date = LocalDate.of(2026, 12, 15).plusDays(d.toLong())
                val at: Instant = date.atTime(hour, 34).atZone(zone).toInstant()
                val path = SunPaths.of(date, pl.point, zone); val events = RingSkyPlan.sunEvents(path, date, zone)
                val scene = SkyScene(path, events, at, null, 10, pl.point.latitude < 0, latitude = pl.point.latitude, longitude = pl.point.longitude,
                    centre = RingSkyPlan.facing(path, events, at))
                val display = path.fraction(at).coerceIn(0.0, 1.0)
                val base = SceneLayout(cloudTop = 0.10f, arcTop = RingSkyPlan.arcTop(box.foot, horizon), horizon = horizon, ground = 0.89f)
                val geometry = { t: Float -> SkyGeometry(scene, w, h * horizon, h * t, h * base.ground, 0.0135f * 1.15f * w) }
                val top0 = if (words <= 0f) base.arcTop else RingSkyPlan.clearOfWords(base.arcTop, horizon, words, box.foot) { geometry(it).y(0.0, display) / h }
                val covered = RingSkyPlan.covered(scene, display, w, h, box, words, geometry)
                val before = covered(top0); val t0 = System.nanoTime()
                val top = RingSkyPlan.clearOfName(top0, horizon, covered); worst = maxOf(worst, System.nanoTime() - t0)
                val after = covered(top)
                seen++; if (before > 0f) was++ else assertEquals("$kind ${pl.name} $at: clear already, the arch as it was", top0, top, 0f)
                assertTrue("$kind ${pl.name} $at: never worse ($before, $after)", after <= before + 1e-6f)
                assertTrue("the arch within its bounds ($top)", top >= RingSkyPlan.HIGHEST_TOP - 1e-6f && horizon - top >= RingSkyPlan.ARCH_LEAST - 1e-6f)
                if (after > 0f) { left++; val m = MoonLook.at(scene, geometry(top), display, 1f); still += "$at ${"%.3f".format(after)} (moon ${m.y / h}, ${"%.0f".format(m.state.apparentAltitude)} deg)" }
            }
            println("CLEAR $kind ${pl.name}: of $seen moments $was had the Moon or the Sun on words, $left still: ${still.take(12)}")
            assertTrue("$kind ${pl.name}: most of them clear ($left of $was still)", left * 4 <= was)
        }
        println("CLEAR longest search ${worst / 1_000_000.0} ms")
    }
}
