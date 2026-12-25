package com.noor.app.ui.weather.map

import com.noor.app.ui.weather.map.MapTileLooks.Failure
import com.noor.app.ui.weather.map.MapTileLooks.Family
import com.noor.app.ui.weather.map.MapTileLooks.Net
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * (Night hunt, 25 December 2026, seen on the emulator) With a connection on which nothing can be reached, the map's tiles
 * fail after ten seconds; the map had called its empty wind layer "Now, forecast" after one and a half, said nothing, and
 * asked for nothing more. It is called drawn once a tile has come ([MapTileLooks.firstTile]). Plain JUnit.
 */
class FirstTileTest {
    private val wind = mapOf(Family.WIND to 8)
    private fun given() { MapTileLooks.given.incrementAndGet(); MapTileLooks.net.value = Net(emptyMap(), null) }
    private fun failed() { MapTileLooks.failed.incrementAndGet(); MapTileLooks.net.value = Net(emptyMap(), Failure.OFFLINE) }

    /** Waits as the map does from now on: whether it is over after each of [steps], and how often the tiles were asked anew. */
    private fun waiting(vararg steps: () -> Unit): Pair<List<Boolean>, Int> = runBlocking {
        val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.get(); var asked = 0
        steps.first()()
        val asking = CompletableDeferred<Unit>()
        val wait = async { MapTileLooks.firstTile(Family.WIND, had, lost, every = 40) { asked++; asking.complete(Unit) } }
        val over = ArrayList<Boolean>()
        for ((i, s) in steps.withIndex()) {
            if (i > 0) s()
            // (Failed: long enough to have asked again, however slow the computer is.)
            if (MapTileLooks.net.value.failure != null && !wait.isCompleted) withTimeout(20_000) { while (!wait.isCompleted && !asking.isCompleted) delay(5) }
            delay(200); over += wait.isCompleted
        }
        wait.cancel(); over to asked
    }

    @After fun clean() { MapTileLooks.net.value = Net(emptyMap(), null) }

    @Test fun aSlowTileIsWaitedFor() {
        assertEquals(listOf(false, true) to 0, waiting({ MapTileLooks.net.value = Net(wind, null) }, ::given))
    }

    @Test fun whileAllFailItWaitsAndAsksAgain() {
        val (over, asked) = waiting({ MapTileLooks.net.value = Net(wind, null) }, ::failed, ::given)
        assertEquals(listOf(false, false, true), over)
        assertFalse("asked for them again", asked == 0)
    }

    /** From the phone, or held by MapLibre while the phone is offline: nothing is on its way and nothing failed. */
    @Test fun withNothingAskedItIsDrawn() {
        assertEquals(listOf(true) to 0, waiting({ MapTileLooks.net.value = Net(emptyMap(), Failure.OFFLINE) }))
    }

    /** A service that refuses: the map draws the layer another way, at once. */
    @Test fun aRefusalEndsTheWait() {
        assertEquals(listOf(true) to 0, waiting({ MapTileLooks.failed.incrementAndGet(); MapTileLooks.net.value = Net(emptyMap(), Failure.REFUSED, setOf(Family.WIND)) }))
    }
}
