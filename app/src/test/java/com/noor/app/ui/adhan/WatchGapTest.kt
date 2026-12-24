package com.noor.app.ui.adhan

import com.noor.app.data.WatchNode
import com.noor.app.data.WatchSetup
import com.noor.app.data.WatchSetupState
import com.noor.prayer.WatchReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** (Night hunt, 25 December 2026) When "Watch" alone leaves the prayers without a sound, and when it does not. */
class WatchGapTest {
    private fun report(armed: Int?, own: Boolean? = false, notifications: Boolean? = true) =
        WatchReport(1, "1", 34, false, 0, null, false, null, 0, notificationsAllowed = notifications, alertsArmed = armed, usingWatchSettings = own)
    private fun state(inReach: Boolean, vararg watches: Pair<String, WatchReport?>, withoutMinhad: Boolean = false) = WatchSetupState(false,
        (if (inReach) watches.map { WatchNode(it.first, it.first) } else emptyList()) + (if (withoutMinhad) listOf(WatchNode("other", "other")) else emptyList()),
        watches.map { it.first }.toSet(), watches.mapNotNull { (id, r) -> r?.let { id to it } }.toMap())

    @Test fun noWatchHasMinhad() {
        assertEquals(WatchGap.NO_WATCH, watchGapOf(WatchSetup.UNAVAILABLE))
        assertEquals(WatchGap.NO_WATCH, watchGapOf(state(false)))
        assertEquals("a watch without Minhad", WatchGap.NO_WATCH, watchGapOf(state(false, withoutMinhad = true)))
    }

    @Test fun aWatchOutOfReachRingsByWhatItHasSet() {
        assertNull("it has its alerts: it rings on its own", watchGapOf(state(false, "w" to report(5))))
        assertEquals("the choice has not come to it", WatchGap.NOT_SET, watchGapOf(state(false, "w" to report(0))))
        assertEquals("it has no settings at all yet", WatchGap.NOT_SET, watchGapOf(state(false, "w" to report(null))))
        assertNull("one of two rings", watchGapOf(state(false, "w" to report(0), "v" to report(5))))
        assertNull("it never said", watchGapOf(state(false, "w" to null)))
        assertNull("an old watch app does not say", watchGapOf(state(false, "w" to report(null, own = null, notifications = null))))
        assertEquals("another watch in reach, without Minhad", WatchGap.NOT_SET, watchGapOf(state(false, "w" to report(0), withoutMinhad = true)))
    }

    @Test fun aWatchInReachSaysItself() {
        assertNull(watchGapOf(state(true, "w" to report(0))))
        assertNull(watchGapOf(state(true, "w" to null)))
    }

    @Test fun onlyItsOwnSettingsKeepAWatchInReachSilent() {
        assertEquals(true, report(0, own = true).silentByItsOwnSettings())
        assertEquals(false, report(5, own = true).silentByItsOwnSettings())
        assertEquals("following the phone: a moment behind it", false, report(0, own = false).silentByItsOwnSettings())
        assertEquals("not reported", false, report(null, own = null, notifications = null).silentByItsOwnSettings())
    }
}
