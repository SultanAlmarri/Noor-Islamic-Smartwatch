package com.noor.app.ui.weather.map

import com.noor.app.ui.weather.map.MapTileLooks.Failure
import com.noor.app.ui.weather.map.MapTileLooks.Family
import com.noor.app.ui.weather.map.MapTileLooks.Net
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (Night hunt, 25 December 2026, seen on the emulator on a very slow line) MapLibre asked for the first tile of the opened map
 * later than the map looked for it; "nothing asked for" was taken for "it has them itself", and an empty dark map stood as "Now,
 * forecast" for fourteen seconds, with no loading line. Nothing is taken for granted until a tile is asked for, or MapLibre has
 * drawn a frame with nothing missing ([MapTileLooks.asked]). Plain JUnit.
 */
class AskedForTest {
    private val whole = MutableStateFlow(false)
    /** Whether the wait is over before, and after [step]. */
    private fun waiting(step: () -> Unit): List<Boolean> = runBlocking {
        MapTileLooks.net.value = Net(emptyMap(), null)
        val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.get()
        val wait = async { MapTileLooks.asked(Family.TEMP, had, lost, whole) }
        delay(200); val before = wait.isCompleted
        step(); delay(200)
        listOf(before, wait.isCompleted).also { wait.cancel() }
    }

    @After fun clean() { MapTileLooks.net.value = Net(emptyMap(), null) }

    @Test fun aTileNotYetAskedForIsWaitedFor() = assertEquals(listOf(false, false), waiting { })
    @Test fun aTileAskedForEndsTheWait() = assertEquals(listOf(false, true), waiting { MapTileLooks.net.value = Net(mapOf(Family.TEMP to 4), null) })
    @Test fun anotherLayersTileDoesNot() = assertEquals(listOf(false, false), waiting { MapTileLooks.net.value = Net(mapOf(Family.SEEN to 4), null) })
    /** Held by MapLibre itself: it asks for nothing and has all it needs. */
    @Test fun aWholeFrameEndsIt() = assertEquals(listOf(false, true), waiting { whole.value = true })
    @Test fun aTileThatFailedAtOnceEndsIt() = assertEquals(listOf(false, true), waiting { MapTileLooks.failed.incrementAndGet(); MapTileLooks.net.value = Net(emptyMap(), Failure.OFFLINE) })
}
