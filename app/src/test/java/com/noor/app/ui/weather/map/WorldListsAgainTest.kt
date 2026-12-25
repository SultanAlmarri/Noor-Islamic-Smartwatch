package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.weather.WorldTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Night hunt, 25 December 2026) The map opened without a connection and with no list of hours kept: the lists were asked for once, and the
 * map stayed on the coarse grid, or "busy", for as long as it was open, the connection long back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorldListsAgainTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theListsComeWithTheConnection() {
        rule.mainClock.autoAdvance = false; WorldTiles.clear()
        var online by mutableStateOf(false); var net = false; var asked = 0; var openedAt by mutableStateOf(1_000L)
        lateinit var lists: WorldLists
        fun hours() = WorldTiles.Frames(longArrayOf(0L, 3600L), listOf("a", "b"), 6f, 0L)
        rule.setContent {
            lists = rememberWorldLists(online, openedAt) { asked++; if (net) WorldTiles.Result(hours(), null) else WorldTiles.Result(null, MapTileLooks.Failure.OFFLINE) }
        }
        fun pass(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms) }
        pass(60_000); assertEquals("asked once each without a connection", 3, asked)
        assertTrue(lists.tried); assertEquals(MapTileLooks.Failure.OFFLINE, lists.failure); assertTrue(lists.sets.isEmpty())
        online = true; net = true; pass(3_000)
        assertEquals("the lists, the connection back", WorldTiles.Set.entries.toSet(), lists.sets.keys.toSet())
        assertEquals("each asked for once more", 6, asked)
        pass(600_000); assertEquals("had: no more", 6, asked)
        openedAt = 9_000L; pass(1_000); assertEquals("now moved on: again", 9, asked)
    }
}
