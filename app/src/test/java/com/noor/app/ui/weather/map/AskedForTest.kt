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
 * one of its own ([MapTileLooks.asked]). Plain JUnit.
 */
class AskedForTest {
    private val held = MutableStateFlow(false)
    /** Whether the wait is over before, and after [step]. */
    private fun waiting(online: Boolean = true, step: () -> Unit): List<Boolean> = runBlocking {
        MapTileLooks.net.value = Net(emptyMap(), null)
        val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.get()
        val wait = async { MapTileLooks.asked(Family.TEMP, had, lost, held, online) }
        delay(200); val before = wait.isCompleted
        step(); delay(200)
        listOf(before, wait.isCompleted).also { wait.cancel() }
    }

    @After fun clean() { MapTileLooks.net.value = Net(emptyMap(), null) }

    @Test fun aTileNotYetAskedForIsWaitedFor() = assertEquals(listOf(false, false), waiting { })
    @Test fun aTileAskedForEndsTheWait() = assertEquals(listOf(false, true), waiting { MapTileLooks.net.value = Net(mapOf(Family.TEMP to 4), null) })
    @Test fun anotherLayersTileDoesNot() = assertEquals(listOf(false, false), waiting { MapTileLooks.net.value = Net(mapOf(Family.SEEN to 4), null) })
    /** Held by MapLibre itself: it asks for nothing. (Not "a frame with nothing missing": with the base map's service down none ever came.) */
    @Test fun aTileOfItsOwnEndsIt() = assertEquals(listOf(false, true), waiting { held.value = true })
    /** Offline MapLibre asks for nothing: the wait had no end, and the last layer's clouds stayed on the map under the new layer's name. */
    @Test fun withoutAConnectionThereIsNoWait() = assertEquals(listOf(true, true), waiting(online = false) { })
    /** Nor for tiles that were on their way when the connection went: they fail, or never come. */
    @Test fun norForTilesCutOffOnTheirWay() = runBlocking {
        for (state in listOf(Net(mapOf(Family.TEMP to 3), null), Net(emptyMap(), Failure.OFFLINE))) {
            MapTileLooks.net.value = state
            val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.getAndIncrement()
            val wait = async { MapTileLooks.firstTile(Family.TEMP, had, lost, every = 50, online = false) { } }
            delay(200); assertEquals("${state.pending} ${state.failure}", true, wait.isCompleted); wait.cancel()
        }
    }
    /** MapLibre had some tiles in its own store and asked for others: the layer is on the map, whatever becomes of the others. */
    @Test fun aTileOfMapLibresOwnIsAFirstTile() = runBlocking {
        MapTileLooks.net.value = Net(mapOf(Family.TEMP to 3), null); held.value = false
        val had = MapTileLooks.given.get(); val lost = MapTileLooks.failed.get()
        val wait = async { MapTileLooks.firstTile(Family.TEMP, had, lost, held = held) { } }
        delay(200); assertEquals("none yet", false, wait.isCompleted)
        held.value = true; delay(200); assertEquals("one of its own", true, wait.isCompleted); wait.cancel()
    }
    /** What failed without a connection is no word on the tiles asked for once it is back; a service's refusal stays. */
    @Test fun theOldFailureIsForgottenWhenTheConnectionIsBack() {
        MapTileLooks.net.value = Net(mapOf(Family.TEMP to 2), Failure.OFFLINE, setOf(Family.WIND)); MapTileLooks.backOnline()
        assertEquals(null, MapTileLooks.net.value.failure); assertEquals(true, MapTileLooks.net.value.busy(Family.TEMP)); assertEquals(setOf(Family.WIND), MapTileLooks.net.value.refused)
        MapTileLooks.net.value = Net(emptyMap(), Failure.REFUSED); MapTileLooks.backOnline()
        assertEquals(Failure.REFUSED, MapTileLooks.net.value.failure)
    }
    @Test fun aServiceThatRefusesEndsIt() = assertEquals(listOf(false, true), waiting { MapTileLooks.net.value = Net(emptyMap(), Failure.REFUSED, setOf(Family.TEMP)) })
    @Test fun aTileThatFailedAtOnceEndsIt() = assertEquals(listOf(false, true), waiting { MapTileLooks.failed.incrementAndGet(); MapTileLooks.net.value = Net(emptyMap(), Failure.OFFLINE) })
}
