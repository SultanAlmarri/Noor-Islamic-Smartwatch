package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.35, bug hunt A.4) Under the real sky LivingSky's ambient clock ticks only as often as the Compose birds and the
 * next prayer's breathing ring need ([AmbientTick]). A day of ticks is played through as LaunchedEffect runs them (a
 * wait, then the next frame of a 60 or 120 Hz display): every frame the birds are drawn in comes from a full-rate tick, and
 * the clock is written far less often than before.
 */
class AmbientTickTest {
    private val cycleSeconds = 240.0

    /** Plays [seconds] of ticks; returns (writes, frames with birds drawn that followed a slow tick). */
    private fun play(seconds: Double, birds: Boolean, ring: Boolean, real: Boolean = true, hz: Int = 60): Pair<Int, Int> {
        val frameMs = 1000.0 / hz
        var ms = 0.0
        var writes = 0
        var lateBirds = 0
        var lastWait = AmbientTick.EVERY_MS
        while (ms < seconds * 1000) {
            val v = ((ms / 1000 / cycleSeconds) % 1.0).toFloat()
            val wait = if (real) AmbientTick.realSky(v, birds, ring) else AmbientTick.EVERY_MS
            if (wait != AmbientTick.IDLE_MS) writes++
            // birds() draws a flock while the flight's local time is at most 0.34.
            val local = (v * 6f) % 1f
            if (birds && local <= 0.34f && lastWait != AmbientTick.EVERY_MS) lateBirds++
            lastWait = wait
            ms += Math.ceil(wait / frameMs - 1e-9) * frameMs    // the wait, then the next vsync
        }
        return writes to lateBirds
    }

    @Test
    fun theClockTicksOnlyAsOftenAsWhatReadsIt() {
        val hour = 3600.0
        for (hz in intArrayOf(60, 120)) {
            val before = play(hour, birds = true, ring = true, real = false, hz = hz).first
            val birdsAndRing = play(hour, birds = true, ring = true, hz = hz)
            val ringOnly = play(hour, birds = false, ring = true, hz = hz)
            val nothing = play(hour, birds = false, ring = false, hz = hz)
            println("$hz Hz, ambient clock writes in an hour: before $before; real sky with birds and ring ${birdsAndRing.first}, " +
                "ring only ${ringOnly.first}, neither ${nothing.first}")
            // Not one frame of a flight is drawn from a slow tick, from the flight's first frame.
            assertEquals(0, birdsAndRing.second)
            assertEquals(0, play(hour, birds = true, ring = false, hz = hz).second)
            // The ring alone: half the ticks at most; nothing to move: none.
            assertTrue(ringOnly.first * 2 <= before + 2)
            assertEquals(0, nothing.first)
            assertTrue(birdsAndRing.first < before)
        }
    }
}
