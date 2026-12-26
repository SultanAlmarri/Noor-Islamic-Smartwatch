package com.noor.app.ui.components.alive

import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Filmed on the emulator, 26 December 2026) A frame that took half a second swallowed a tile's whole way: the pressure gauge stood empty and was
 * then full. A sweep that loses frames takes longer; it never jumps. And a tile behind the tab bar is not in sight yet.
 */
class FirstSightTest {
    /** What a sweep of 400 ms says at the frames of [at] (ms). */
    private fun said(at: List<Long>): List<Float> = runBlocking {
        val clock = BroadcastFrameClock(); val out = ArrayList<Float>()
        val job = launch(clock + Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) { sweep(FIRST_SIGHT_MS, LinearEasing) { out += it } }
        for (t in at) { if (!job.isActive) break; clock.sendFrame(t * 1_000_000) }
        val ended = !job.isActive; job.cancel()
        out.also { assertTrue("it does not end", ended) }
    }
    private fun longest(v: List<Float>) = v.zipWithNext { a, b -> b - a }.max()

    @Test fun onAGoodScreenItTakesItsTime() {
        val v = said((0..60).map { it * 1000L / 60 })
        assertEquals(0f, v.first(), 0f); assertEquals(1f, v.last(), 0f)
        assertTrue("${v.size} frames", v.size in 24..27)
        assertTrue("it goes back", v.zipWithNext { a, b -> b >= a }.all { it })
    }

    @Test fun lostFramesDoNotSwallowTheWay() {
        val v = said(listOf(0L, 17L, 560L, 577L) + (1..60).map { 577L + it * 17 })
        assertTrue("one frame goes ${longest(v)} of the way: $v", longest(v) < 0.1f)
        assertEquals(1f, v.last(), 0f)
        // Every frame slow (a tenth of a second each): twelve of them, not four.
        assertTrue(longest(said((0..60).map { it * 100L })) < 0.1f)
    }

    @Test fun behindTheTabBarItIsNotSeen() {
        val s = FirstSight(still = false)
        s.at(top = 2100, bottom = 2300, foot = 2058); assertFalse("behind the bar", s.begun)
        s.at(top = 1980, bottom = 2180, foot = 2058); assertFalse("its middle still is", s.begun)
        s.at(top = 1940, bottom = 2140, foot = 2058); assertTrue(s.begun)
        assertEquals("with \"Remove animations\"", 1f, FirstSight(still = true).now, 0f)
    }
}
