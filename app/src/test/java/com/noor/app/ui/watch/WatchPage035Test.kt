package com.noor.app.ui.watch

import com.noor.app.data.Steady
import com.noor.app.data.WatchNode
import com.noor.app.data.WatchSetupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Watch page 0.35: its messages (bug hunt C11) and the companion app it sends a phone without one to (the owner, 7
 * December 2026: "It shouldn't only be made for the Galaxy Watch ... it should work on every single watch type").
 */
class WatchPage035Test {
    private val good = WatchSetupState(false, listOf(WatchNode("n1", "Pixel Watch 3")), setOf("n1"), emptyMap())
    private val none = WatchSetupState(true, emptyList(), emptySet(), emptyMap())

    /** "No Wear OS" no longer flickers in when one look among good ones fails; a lasting failure, and a phone without it, still say so. */
    @Test fun noWearOsDoesNotFlicker() {
        val s = Steady(tolerated = 2)
        assertSame(good, s.next(good))
        assertNull("one failed look after a good one is not shown", s.next(none))
        assertNull("nor a second", s.next(none))
        assertSame("the third in a row is", none, s.next(none))
        assertSame(none, s.next(none))
        assertSame("a good look shows at once", good, s.next(good))
        assertNull(s.next(none))
        assertSame("and resets the count", good, s.next(good))
        assertNull(s.next(none)); assertNull(s.next(none)); assertSame(none, s.next(none))
        // A phone where the first look already fails (no Wear OS at all) says so at once.
        assertSame(none, Steady().next(none))
    }

    /** "Sync failed" stays only until the watch says it has the settings, received after the failure. */
    @Test fun syncFailedDoesNotStick() {
        assertFalse(syncFailedShows(null, null))
        assertFalse(syncFailedShows(null, 5_000L))
        assertTrue("failed, nothing received", syncFailedShows(10_000L, null))
        assertTrue("failed after the last receipt", syncFailedShows(10_000L, 9_000L))
        assertFalse("received after the failure", syncFailedShows(10_000L, 11_000L))
    }

    /** The store button opens the companion app of the phone's maker: Galaxy Wearable, Pixel Watch, or Wear OS. */
    @Test fun theRightCompanionApp() {
        assertEquals(WatchCompanion.GALAXY, WatchCompanion.of("samsung", "samsung"))
        assertEquals(WatchCompanion.GALAXY, WatchCompanion.of("SAMSUNG", null))
        assertEquals(WatchCompanion.PIXEL, WatchCompanion.of("Google", "google"))
        assertEquals(WatchCompanion.WEAR_OS, WatchCompanion.of("Xiaomi", "Redmi"))
        assertEquals(WatchCompanion.WEAR_OS, WatchCompanion.of("OnePlus", "OnePlus"))
        assertEquals(WatchCompanion.WEAR_OS, WatchCompanion.of(null, null))
        assertEquals("com.samsung.android.app.watchmanager", WatchCompanion.GALAXY.pkg)
        assertEquals("com.google.android.apps.wear.companion", WatchCompanion.PIXEL.pkg)
        assertEquals("com.google.android.wearable.app", WatchCompanion.WEAR_OS.pkg)
    }
}
