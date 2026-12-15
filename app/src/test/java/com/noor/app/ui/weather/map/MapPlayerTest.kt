package com.noor.app.ui.weather.map

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 17, the owner, 11 December 2026: the player "so choppy ... It doesn't even make much sense", and the map
 * "very slow".) The new player's arithmetic: the cross-fade that never lets the map show through, Play's steady clock,
 * the pictures it loops through, the thumb's position along the bar; and the tiles fetched ahead (which tiles, at which
 * addresses, kept under which name).
 */
class MapPlayerTest {
    private val now = 1_796_885_400L
    private val end = (now / 3600) * 3600 + 48 * 3600
    private val seen = (0 until 13).map { now - 20 * 60 - (12 - it) * 15 * 60L }

    @Test fun theCrossFadeAlwaysCoversAsMuchAsOnePicture() {
        for (o in listOf(0.85f, 0.9f)) {
            assertEquals(o to 0f, Crossfade.weights(0f, o))
            assertEquals(0f to o, Crossfade.weights(1f, o))
            var lastA = 2f; var lastB = -1f
            for (k in 0..100) {
                val (a, b) = Crossfade.weights(k / 100f, o)
                // Together, as much as one picture: no dip, no flash, at any point of the change.
                assertEquals("at ${k / 100f}", o, Crossfade.cover(a, b), 1e-4f)
                // The picture left only fades, the one coming only grows.
                assertTrue(a <= lastA + 1e-6f && b >= lastB - 1e-6f)
                lastA = a; lastB = b
            }
            // Halfway, both alike.
            val (a, b) = Crossfade.weights(0.5f, o)
            assertEquals(a, b, 1e-6f)
        }
    }

    @Test fun playKeepsASteadyPaceRestingThenGliding() {
        val c = PlayClock(750L)
        val n = 16
        assertEquals(16 * 750L + 1_100L, c.loopMs(n))
        // Each picture rests first (no change), then glides into the next.
        assertEquals(0 to 0f, c.at(0, n))
        assertEquals(0 to 0f, c.at((750 * 0.45f).toLong() - 1, n))
        assertEquals(3, c.at(3 * 750L + 10, n).first)
        assertEquals(0f, c.at(3 * 750L + 10, n).second)
        assertTrue(c.at(3 * 750L + 700, n).second in 0.9f..1f)
        // The glide is smooth (eased, never going back) and ends where the next picture begins.
        var last = 0f
        for (ms in 3 * 750L until 4 * 750L step 5) { val s = c.at(ms, n).second; assertTrue(s >= last - 1e-6f); last = s }
        assertEquals(4 to 0f, c.at(4 * 750L, n))
        // The last picture rests longer, then the loop starts again from the first.
        assertEquals(15 to 0f, c.at(15 * 750L + 750, n))
        assertTrue(c.at(16 * 750L + 1_099, n).second > 0.9f)
        assertEquals(0 to 0f, c.at(c.loopMs(n), n))
        // The time a picture begins, for Play to start at the moment shown.
        assertEquals(5, c.at(c.startOf(5), n).first)
        // A loop of one picture stands still.
        assertEquals(0 to 0f, PlayClock(650L).at(12_345, 1))
    }

    @Test fun playLoopsThePartTheMomentIsIn() {
        val t = MapTimeline(seen, now, end)
        // On a picture seen: every picture seen.
        assertEquals((0..12).toList(), t.loop(5, 3))
        // In the forecast: 16 steps, three hours apart (an hour for rain), from the forecast's start.
        val f = t.loop(20, playEvery(MapLayer.TEMP))
        assertEquals(PLAY_FRAMES, f.size)
        assertEquals(13, f.first())
        assertTrue(f.zipWithNext().all { (a, b) -> t.steps[b].time - t.steps[a].time == 3 * 3600L })
        val r = t.loop(20, playEvery(MapLayer.RAIN))
        assertTrue(r.zipWithNext().all { (a, b) -> b == a + 1 })
        assertTrue(r.none { t.steps[it].seen } && f.none { t.steps[it].seen })
    }

    @Test fun theThumbFollowsTheFingerBetweenSteps() {
        val t = MapTimeline(seen, now, end)
        // A step's own place is that step.
        for (i in 0..t.last) assertEquals(i.toFloat(), t.positionAt(t.fraction(i)), 1e-3f)
        // Between two places: between the two steps, in proportion, and back again.
        val mid = (t.fraction(20) + t.fraction(21)) / 2
        assertEquals(20.5f, t.positionAt(mid), 1e-3f)
        assertEquals(mid, t.fractionAt(20.5f), 1e-5f)
        val b = t.between(20.25f)
        assertEquals(20, b.a); assertEquals(21, b.b); assertEquals(0.25f, b.s, 1e-5f); assertEquals(20, b.nearest)
        assertEquals(21, t.between(20.75f).nearest)
        // The ends, and Now within reach of the finger.
        assertEquals(0f, t.positionAt(-0.2f)); assertEquals(t.last.toFloat(), t.positionAt(1.3f))
        val b2 = t.between(t.last.toFloat()); assertEquals(t.last, b2.a); assertEquals(t.last, b2.b)
        assertEquals(t.nowIndex.toFloat(), t.positionAt(t.fraction(t.nowIndex) + 0.01f, snapNow = 0.02f))
        // The position moves steadily with the finger.
        var last = -1f
        for (k in 0..200) { val p = t.positionAt(k / 200f); assertTrue(p >= last); last = p }
    }

    @Test fun theTilesFetchedAheadAreTheOnesTheMapAsksFor() {
        // The view round Dubai at the map's opening zoom: 512-pixel tiles at the map's zoom rounded, 256-pixel ones a zoom
        // closer, and two zooms out of each (MapLibre asks for those first), the zooms out first.
        val v = View(18.0, 45.0, 32.0, 62.0)
        val big = MapPrefetch.cover(v, 4.4, 512, 12f)
        assertEquals(setOf(4, 3, 2), big.map { it.z }.toSet())
        assertEquals(2, big.first().z)
        // The pictures seen: one zoom out, as their sources let MapLibre ask (the satellites' wider pictures take seconds).
        assertEquals(setOf(4, 3), MapPrefetch.cover(v, 4.4, 512, 12f, parents = MapPrefetch.SEEN_PARENTS).map { it.z }.toSet())
        val small = MapPrefetch.cover(v, 4.4, 256, 12f)
        assertEquals(setOf(5, 4, 3), small.map { it.z }.toSet())
        // Never past what the source has.
        assertEquals(setOf(3, 2, 1), MapPrefetch.cover(v, 8.0, 256, 3f).map { it.z }.toSet())
        // Dubai's tile at zoom 4 is (10, 6).
        assertTrue(big.any { it.z == 4 && it.x == 10 && it.y == 6 })
        // Across the date line, the columns wrap.
        val across = MapPrefetch.cover(View(-10.0, 170.0, 10.0, 190.0), 3.0, 512, 12f).filter { it.z == 3 }
        assertTrue(across.any { it.x == 7 } && across.any { it.x == 0 })

        val t = MapPrefetch.Tile(1, 1, 0)
        assertEquals("https://x/1/1/0.png", MapPrefetch.url("https://x/{z}/{x}/{y}.png", t))
        assertEquals("https://w/wms?bbox=0.000000,0.000000,20037508.342789,20037508.342789&width=512",
            MapPrefetch.url("https://w/wms?bbox={bbox-epsg-3857}&width=512", t))
    }

    @Test fun aTileIsKeptUnderOneNameHoweverItIsAskedFor() {
        // MapLibre writes a box's corners with more digits than are needed: the same tile is the same tile.
        val a = TileStore.key("https://view.eumetsat.int/wms?layers=a&bbox=0.000000,0.000000,20037508.342789,20037508.342789&minhad=ci2".toHttpUrl())
        val b = TileStore.key("https://view.eumetsat.int/wms?minhad=ci2&bbox=0.0,0,20037508.3427892,20037508.34278924&layers=a".toHttpUrl())
        assertEquals(a, b)
        // Another picture, another look, another tile: another name.
        assertNotEquals(a, TileStore.key("https://view.eumetsat.int/wms?layers=b&bbox=0,0,20037508.342789,20037508.342789&minhad=ci2".toHttpUrl()))
        assertNotEquals(a, TileStore.key("https://view.eumetsat.int/wms?layers=a&bbox=0,0,20037508.342789,20037508.342789&minhad=ri2".toHttpUrl()))
        assertNotEquals(a, TileStore.key("https://view.eumetsat.int/wms?layers=a&bbox=0,0,10018754.171394,20037508.342789&minhad=ci2".toHttpUrl()))
        // How long each is kept: a forecast tile (its run is replaced within hours) less than a picture seen; unmarked, never.
        assertEquals(0L, TileStore.ttlSeconds(null))
        assertTrue(TileStore.ttlSeconds(MapTileLooks.Look.entries.first { it.world }) < TileStore.ttlSeconds(MapTileLooks.Look.entries.first { !it.world }))
    }
}
