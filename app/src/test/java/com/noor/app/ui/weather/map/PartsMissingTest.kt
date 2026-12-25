package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.ui.weather.map.MapPrefetch.Tile
import com.noor.app.ui.weather.map.MapTileLooks.Family
import com.noor.app.ui.weather.map.MapTileLooks.Net
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (26 December 2026) The map's loading line went as soon as one tile was there, over a map with holes in it. It stays until every part of what one looks at has
 * a picture, and does not flicker while the tiles come in handfuls. Robolectric for the clock of the line.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PartsMissingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val wind = "wx-t-yw1-1798221600"; private val gulf = View(17.0, 49.0, 33.0, 62.0)
    private val all = MapPrefetch.cover(gulf, 5.0, 512, 5f, parents = 0)
    private fun missing(tiles: Collection<Tile>, v: View = gulf, busy: Int = 3, family: Family = Family.WIND): Boolean {
        MapTileLooks.net.value = Net(mapOf(family to busy), null)
        return runBlocking { MapTileLooks.partsMissing(MutableStateFlow(mapOf(wind to tiles.toSet())), wind, Family.WIND, v).first() }
    }
    @After fun clean() { MapTileLooks.net.value = Net(emptyMap(), null) }

    @Test fun untilEveryPartHasItsPicture() {
        assertEquals("more than one tile over the Gulf", true, all.size >= 4)
        for (t in all) assertEquals("without $t", true, missing(all - t))
        assertEquals("all there", false, missing(all))
        assertEquals("a blurred one of a zoom out under a hole", false, missing(all - all.first() + MapPrefetch.cover(gulf, 0.0, 512, 5f, parents = 0)))
        assertEquals("nothing on its way", false, missing(all - all.first(), busy = 0))
        assertEquals("another layer's on their way", false, missing(all - all.first(), family = Family.RAIN))
        // The map turned past the date line, and as far north as it goes.
        for (v in listOf(View(-25.0, 170.0, -10.0, 197.0), View(60.0, -20.0, 85.05, 40.0))) for (z in 1..5)
            assertEquals("$v at $z", false, missing(MapPrefetch.cover(v, z.toDouble(), 512, 5f, parents = 0), v))
    }

    @Test fun theLineDoesNotFlicker() {
        var loading by mutableStateOf(false); var shown = false; val turns = mutableListOf<Boolean>()
        rule.mainClock.autoAdvance = false
        rule.setContent { val s = steadyLoading(loading); shown = s; if (turns.lastOrNull() != s) turns += s }
        fun go(on: Boolean, ms: Long) { rule.runOnUiThread { loading = on; Snapshot.sendApplyNotifications() }; rule.mainClock.advanceTimeBy(ms) }
        go(false, 100); go(true, 200); go(false, 600); assertEquals("a blink of loading shows nothing", listOf(false), turns)
        go(true, 330); assertEquals("it lasts", true, shown)
        repeat(5) { go(false, 200); go(true, 150) }; assertEquals("handfuls with a moment between them: one line", listOf(false, true), turns)
        go(false, 500); assertEquals("all there", false, shown); assertEquals(listOf(false, true, false), turns)
    }
}
