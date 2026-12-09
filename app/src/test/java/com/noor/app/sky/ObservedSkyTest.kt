package com.noor.app.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * (0.36) The sky following the real weather (Observed): it shows the cloud it is given, and still never changes at a
 * stroke, however sharply the forecast's hours change (a squall from a clear sky within the hour).
 */
class ObservedSkyTest {
    private fun sunEl(f: Double) = 70.0 * sin(2 * PI * (f - 0.25))

    private fun day(low: (Int) -> Float, mid: (Int) -> Float = { 0f }, high: (Int) -> Float = { 0f }, rain: (Int) -> Float = { 0f },
                    thunder: (Int) -> Float = { 0f }, fog: (Int) -> Float = { 0f }, dust: (Int) -> Float = { 0f }) =
        Observed(0L, FloatArray(25) { low(it) }, FloatArray(25) { mid(it) }, FloatArray(25) { high(it) }, FloatArray(25) { rain(it) },
            FloatArray(25) { thunder(it) }, FloatArray(25) { 0f }, FloatArray(25) { fog(it) }, FloatArray(25) { dust(it) })

    private val days = listOf(
        "clear" to day({ 0f }),
        "overcast" to day({ 0.97f }, { 0.6f }),
        "fair" to day({ h -> if (h in 10..17) 0.3f else 0.05f }, high = { 0.4f }),
        "squall" to day({ h -> if (h >= 15) 1f else 0f }, rain = { h -> if (h in 15..17) 0.9f else 0f }, thunder = { h -> if (h == 16) 1f else 0f }),
        "layered" to day({ 0.1f }, { h -> if (h % 6 < 3) 0.9f else 0f }, { 0.6f }),
        "foggy dawn" to day({ 0.2f }, fog = { h -> if (h in 4..7) 0.9f else 0f }),
        "dust" to day({ 0f }, dust = { h -> if (h in 9..20) 1f else 0f }),
    )

    @Test fun itNeverChangesAtAStroke() {
        for (biome in Biome.entries) for ((name, obs) in days) for (seed in 0 until 4) {
            val w = SkyDirector.weather(seed * 613L + biome.ordinal, biome, biome.signatureYear).withReal(obs)
            fun at(f: Double) = SkyDirector.at(biome, w, f, sunEl(f), biome.signatureYear, 0.2f)
            val minute = 1.0 / 1440
            var f = 2 * minute
            var before = at(f)
            while (f < 1.0 - 3 * minute) {
                f += minute
                val now = at(f)
                val where = "$biome $name $seed ${"%.4f".format(f)}"
                for (level in 0..2) {
                    val was = before.clouds[level]; val isNow = now.clouds[level]
                    for (a in was) {
                        val moved = a.speed * 60f
                        val b = isNow.firstOrNull { it.set == a.set && abs(it.offset - a.offset - moved) < 0.05f }
                        if (b == null) assertTrue("$where ${a.set} gone from the middle of the view", SkyDirector.share(a.offset) < 0.05f)
                        else assertTrue("$where ${a.set} by ${abs(b.weight - a.weight)}", abs(b.weight - a.weight) < 0.08f)
                    }
                    for (b in isNow) {
                        val moved = b.speed * 60f
                        if (was.none { it.set == b.set && abs(b.offset - it.offset - moved) < 0.05f })
                            assertTrue("$where ${b.set} appeared in the middle of the view", SkyDirector.share(b.offset) < 0.05f)
                    }
                }
                assertTrue("$where the Sun's window", abs(now.sunPart - before.sunPart) < 0.2f)
                assertTrue("$where the overcast", abs(now.overcast - before.overcast) < 0.1f)
                assertTrue("$where the rain", abs(now.rain - before.rain) < 0.1f)
                assertTrue("$where the fog", abs(now.fog - before.fog) < 0.1f)
                assertTrue("$where the dust", abs(now.dust - before.dust) < 0.1f)
                before = now
            }
        }
    }

    @Test fun itShowsTheCloudItIsGiven() {
        val biome = Biome.MEADOW
        fun state(obs: Observed, f: Double, seed: Long = 5L) =
            SkyDirector.at(biome, SkyDirector.weather(seed, biome, biome.signatureYear).withReal(obs), f, sunEl(f), biome.signatureYear, 0.2f)
        for (seed in 0L until 8L) {
            // A clear day: no low cloud to be seen, and no middle or high either.
            val clear = state(days[0].second, 0.5, seed)
            assertTrue("clear $seed low", clear.clouds[2].sumOf { (it.weight * SkyDirector.share(it.offset)).toDouble() } < 0.01)
            assertTrue("clear $seed mid", clear.clouds[1].isEmpty() || clear.clouds[1].all { it.weight < 0.01f })
            assertEquals("clear $seed rain", 0f, clear.rain, 0.001f)
            // An overcast day is overcast at noon and at night, and the Sun is behind it.
            for (f in listOf(0.1, 0.5, 0.9)) {
                val oc = state(days[1].second, f, seed)
                assertTrue("overcast $seed $f: ${oc.overcast}", oc.overcast > 0.6f)
                assertTrue("overcast $seed $f sun ${oc.sunPart}", oc.sunPart < 0.4f)
            }
        }
        // It rains in the squall's hours, under its closed sky, and not before.
        val squall = days[3].second
        assertEquals(0f, state(squall, 12.0 / 24).rain, 0.001f)
        assertTrue(state(squall, 16.5 / 24).rain > 0.4f)
        // Fog at dawn on the foggy day; dust in the dusty hours.
        assertTrue(state(days[5].second, 5.5 / 24).fog > 0.5f)
        assertTrue(state(days[6].second, 14.0 / 24).dust > 0.5f)
    }

    @Test fun aNewerForecastKeepsTheHoursOnShow() {
        val old = days[0].second; val new = days[1].second
        val kept = new.keeping(old, 10.5f)
        for (h in 0..11) assertEquals(old.low[h], kept.low[h])
        for (h in 12..24) assertEquals(new.low[h], kept.low[h])
        assertNull(Observed.today.value)
    }

    @Test fun theRainLevels() {
        assertEquals(0f, Observed.rainLevel(0f)); assertEquals(0f, Observed.rainLevel(Float.NaN))
        assertTrue(Observed.rainLevel(0.2f) in 0.05f..0.2f)
        assertTrue(Observed.rainLevel(5f) > 0.9f)
        assertEquals(0f, SkyDirector.closedOf(0f)); assertEquals(5f, SkyDirector.closedOf(1f))
    }
}
