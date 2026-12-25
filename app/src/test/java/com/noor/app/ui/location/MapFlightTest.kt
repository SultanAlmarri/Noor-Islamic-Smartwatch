package com.noor.app.ui.location

import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.MotionDurationScale
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

/**
 * (26 December 2026) The location map on its way to a found place: from one frame to the next a part of the picture stays
 * on the screen, so that the eye can follow it. It went straight across at the height of the street: from Dubai to Tokyo
 * hundreds of screens in one frame, over ground that nobody could have loaded.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MapFlightTest {
    private class Frame(val x: Double, val y: Double, val zoom: Double)
    private val dubai = GeoPoint(25.2048, 55.2708); private val tokyo = GeoPoint(35.6895, 139.6917); private val fiji = GeoPoint(-18.1416, 178.4419); private val samoa = GeoPoint(-13.8333, -171.7667)

    /** Every frame of the way, sixty a second; [scale] 0: "Remove animations". */
    private fun way(from: GeoPoint, z0: Double, to: GeoPoint, z1: Double, scale: Float = 1f): List<Frame> = runBlocking {
        val state = MapState(from, z0).apply { size = IntSize(1080, 2200); tilePx = 256f * 2.625f / 1.5f }
        val clock = BroadcastFrameClock(); val frames = ArrayList<Frame>().apply { add(Frame(state.x, state.y, state.zoom)) }
        val job = launch(clock + object : MotionDurationScale { override val scaleFactor = scale }) { state.animateTo(to, z1) }
        var t = 0L
        while (!job.isCompleted) {
            yield(); if (clock.hasAwaiters) { clock.sendFrame(t); t += 16_666_667L; yield(); frames += Frame(state.x, state.y, state.zoom) }
            assertTrue("it ends", t < 5_000_000_000L)
        }
        frames
    }

    /** How far the ground moves from one frame to the next, in widths of the screen (of the wider look of the two). */
    private fun step(a: Frame, b: Frame): Double {
        val screen = 1080 / (256f * 2.625f / 1.5f * 2.0.pow(minOf(a.zoom, b.zoom)))
        val dx = abs(a.x - b.x).let { minOf(it, 1 - it) }
        return hypot(dx, b.y - a.y) / screen
    }

    @Test fun theEyeCanFollow() {
        val wrong = mutableListOf<String>()
        for ((name, a, b) in listOf(Triple("Dubai to Tokyo", dubai, tokyo), Triple("Tokyo to Dubai", tokyo, dubai), Triple("Fiji to Samoa, over the date line", fiji, samoa), Triple("Dubai to Sharjah", dubai, GeoPoint(25.3463, 55.4209))))
            for ((z0, z1) in listOf(16.0 to 12.0, 12.0 to 16.5, 14.0 to 14.0)) {
                val w = way(a, z0, b, z1)
                val worst = w.zipWithNext().maxOf { (p, q) -> step(p, q) }; val zooms = w.zipWithNext().maxOf { (p, q) -> abs(p.zoom - q.zoom) }
                println("FLIGHT $name $z0 to $z1: ${w.size} frames, at most ${"%.2f".format(worst)} screens and ${"%.2f".format(zooms)} zoom levels a frame, lowest zoom ${"%.1f".format(w.minOf { it.zoom })}")
                if (worst > 0.6) wrong += "$name $z0 to $z1: ${"%.1f".format(worst)} screens in one frame"
                if (zooms > 1.0) wrong += "$name $z0 to $z1: ${"%.1f".format(zooms)} zoom levels in one frame"
                if (w.size * 16.7 > 1100) wrong += "$name $z0 to $z1: ${w.size} frames"
                val end = w.last()
                if (abs(end.x - Mercator.x(b.longitude)) > 1e-9 || abs(end.y - Mercator.y(b.latitude)) > 1e-9 || abs(end.zoom - z1) > 1e-9) wrong += "$name $z0 to $z1: it does not arrive (${end.x}, ${end.y}, ${end.zoom})"
            }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun aShortWayAndTheButtonsStayAsTheyWere() {
        // Within the picture on show: straight there, never higher than either end.
        val near = GeoPoint(25.2060, 55.2720)
        for ((b, z1) in listOf(near to 16.0, dubai to 15.0, dubai to 17.0)) {
            val w = way(dubai, 16.0, b, z1)
            assertTrue("${w.minOf { it.zoom }}", w.minOf { it.zoom } >= minOf(16.0, z1) - 1e-9)
            assertTrue("${w.size} frames", w.size in 38..42)
        }
    }

    @Test fun withoutAnimationsItIsThereAtOnce() {
        val w = way(dubai, 16.0, tokyo, 12.0, scale = 0f)
        assertEquals(12.0, w.last().zoom, 1e-9); assertEquals(Mercator.x(tokyo.longitude), w.last().x, 1e-9)
        assertTrue("${w.size} frames", w.size <= 3)
        assertTrue("no look on the way", w.all { it.zoom == 16.0 || it.zoom == 12.0 })
    }

    @Test fun itAsksOnlyForWhatWillBeSeenAndAFingerStopsIt() = runBlocking {
        val state = MapState(dubai, 16.0).apply { size = IntSize(1080, 2200); tilePx = 256f * 2.625f / 1.5f }
        val clock = BroadcastFrameClock()
        val job = launch(clock) { state.animateTo(tokyo, 12.0) }
        var t = 0L
        repeat(30) { yield(); clock.sendFrame(t); t += 16_666_667L; yield() }
        val asked = state.passing!!.tiles.filter { it.want != null }
        // The place itself: what the screen covers there at rest.
        val n = 1 shl 12; val w = 1080 / (state.tilePx * n) / 2; val h = 2200 / (state.tilePx * n) / 2
        val x = Mercator.x(tokyo.longitude); val y = Mercator.y(tokyo.latitude)
        val place = (((y - h) * n).toInt()..((y + h) * n).toInt()).flatMap { ty -> (((x - w) * n).toInt()..((x + w) * n).toInt()).map { it to ty } }
        println("FLIGHT asks for ${asked.size} tiles of the ground: ${asked.groupBy { it.z }.mapValues { it.value.size }}, the place itself ${place.size}")
        assertTrue("the whole place", asked.filter { it.z == 12 }.map { it.x to it.y }.containsAll(place))
        assertTrue("${asked.size} tiles for a place of ${place.size}", asked.size <= place.size + 40)
        assertTrue("the ground from the top comes first", asked.minBy { it.want!! }.z <= 4)
        // What is seen at rest is drawn whole; what has grown small is gone, and nothing jumps between.
        assertEquals(1f, Passing.clear(1f), 0f); assertEquals(1f, Passing.clear(0.5f), 1e-6f); assertEquals(0f, Passing.clear(0.2f), 0f)
        assertTrue((0..100).map { Passing.clear(it / 100f) }.zipWithNext().all { (a, b) -> b >= a && b - a < 0.06f })
        // A finger on the map: it stays where it is.
        assertTrue(state.zoom < 10); val at = Frame(state.x, state.y, state.zoom)
        state.stop()
        repeat(5) { yield(); clock.sendFrame(t); t += 16_666_667L; yield() }
        assertTrue("it has ended", job.isCompleted)
        assertEquals(at.x, state.x, 0.0); assertEquals(at.zoom, state.zoom, 0.0); assertEquals(null, state.passing)
    }
}
