package com.noor.app.ui.weather.map

import com.noor.app.ui.weather.map.MapPrefetch.Tile
import com.noor.app.ui.weather.map.MapTileLooks.Failure
import com.noor.app.ui.weather.map.MapTileLooks.Family
import com.noor.app.ui.weather.map.MapTileLooks.Net
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (Night hunt, 25 December 2026, seen on the emulator) The wind's map, loaded over the Gulf, was moved to Australia in airplane mode. The
 * connection came back: "No connection" went, and for more than ten seconds the map was empty and said nothing, the tiles being on
 * their way. While nothing of a layer lies where one looks, the map says that it is loading, or why it cannot ([MapTileLooks.bare]).
 * Plain JUnit.
 */
class BareMapTest {
    private val wind = "wx-t-yw1-1798221600"
    private val gulf = View(17.0, 49.0, 33.0, 62.0); private val australia = View(-38.0, 128.0, -21.0, 142.0)
    private val loaded = MutableStateFlow(mapOf(wind to setOf(Tile(1, 1, 0), Tile(5, 20, 13))))
    private fun net(vararg onTheWay: Pair<Family, Int>, failure: Failure? = null, refused: Set<Family> = emptySet()) { MapTileLooks.net.value = Net(mapOf(*onTheWay), failure, refused) }
    private fun says(v: View, key: String = wind): MapStatus? = runBlocking { MapTileLooks.bare(loaded, key, Family.WIND, v).first() }

    @After fun clean() { MapTileLooks.net.value = Net(emptyMap(), null) }

    @Test fun movedOfflineAndBack() {
        net(Family.WIND to 9)
        assertEquals("over the Gulf, drawn", null, says(gulf))
        assertEquals("Australia, on its way", MapStatus.LOADING, says(australia))
        loaded.value = mapOf(wind to loaded.value.getValue(wind) + Tile(5, 28, 18))
        assertEquals("Australia, drawn, others on their way", null, says(australia))
    }
    /** A tile of a zoom out is drawn there, if blurred: the whole south-east quarter of the world. */
    @Test fun aBlurredOneIsAPictureToo() { loaded.value = mapOf(wind to setOf(Tile(1, 1, 1))); net(Family.WIND to 9); assertEquals(null, says(australia)); assertEquals(MapStatus.LOADING, says(gulf)) }
    @Test fun whyItCannotBeHad() {
        net(failure = Failure.OFFLINE); assertEquals(MapStatus.OFFLINE, says(australia)); assertEquals(null, says(gulf))
        net(failure = Failure.REFUSED, refused = setOf(Family.WIND)); assertEquals(MapStatus.BUSY, says(australia)); assertEquals(null, says(gulf))
    }
    @Test fun anotherLayersTilesAreNoWordOnThisOne() { net(Family.SEEN to 4); assertEquals(null, says(australia)) }
    /** Not one tile of it yet: [MapTileLooks.firstTile] sees to it. */
    @Test fun aLayerNotYetDrawnIsNotItsBusiness() { net(Family.WIND to 9); assertEquals(null, says(gulf, "wx-t-yt1-1798221600")) }
    /** The map turned past the date line: 190° east is 170° west. */
    @Test fun pastTheDateLine() {
        val fiji = View(-25.0, 183.0, -10.0, 197.0); net(Family.WIND to 9)
        loaded.value = mapOf(wind to setOf(Tile(3, 0, 4))); assertEquals(null, says(fiji))
        loaded.value = mapOf(wind to setOf(Tile(3, 7, 4))); assertEquals(MapStatus.LOADING, says(fiji))
    }
    /** What of a view is looked at is its middle; the tiles asked for over it hold that middle. */
    @Test fun theTilesOfAViewCoverIt() { for (v in listOf(gulf, australia)) for (z in 0..5) assertEquals("$v at $z", true, MapPrefetch.covers(MapPrefetch.cover(v, z.toDouble(), 256, 5f), v)) }
}
