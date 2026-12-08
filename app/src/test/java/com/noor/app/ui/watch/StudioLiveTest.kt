package com.noor.app.ui.watch

import com.noor.app.data.WatchNode
import com.noor.app.data.WatchSetupState
import com.noor.app.ui.watch.studio.LiveSender
import com.noor.app.ui.watch.studio.SendState
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.app.ui.watch.studio.liveOn
import com.noor.app.ui.watch.studio.sendState
import com.noor.app.ui.watch.studio.studioStatus
import com.noor.prayer.WatchReport
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceTemplates
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.35, the owner: "anytime I change the watch face in the editor ... it would update on my watch in real time": the
 * live sending's rules. The waits are held in the test's hand (no clock), so the order of events is exact. Unit tests
 * only: nothing here has run with a watch.
 */
class StudioLiveTest {
    /** A sender whose waits the test ends itself, and whose sends it records (and can hold). */
    private class Bench {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val waits = mutableListOf<CompletableDeferred<Unit>>()
        val sends = mutableListOf<FaceDesign>()
        val done = mutableListOf<Pair<FaceDesign, Long?>>()
        var hold: CompletableDeferred<Unit>? = null
        var stamp = 100L
        val sender = LiveSender(scope, send = { d -> sends += d; hold?.await(); stamp++ }, sent = { d, at -> done += d to at },
            pause = { ms -> assertEquals(LiveSender.QUIET_MS, ms); CompletableDeferred<Unit>().also { waits += it }.await() })
        fun quiet() = waits.last().complete(Unit)
    }

    private val a = FaceTemplates.HORIZON
    private val b = FaceTemplates.HORIZON.copy(seconds = !FaceTemplates.HORIZON.seconds)
    private val c = FaceTemplates.NIGHT

    @Test fun aRunOfChangesIsOneSendOfTheLast() {
        val t = Bench()
        t.sender.offer(a); t.sender.offer(b); t.sender.offer(c)
        assertTrue("nothing goes while the touches go on", t.sends.isEmpty())
        assertTrue(t.sender.busy.value)
        // The earlier waits were cut short: ending them sends nothing.
        t.waits[0].complete(Unit); t.waits[1].complete(Unit)
        assertTrue(t.sends.isEmpty())
        t.quiet()
        assertEquals(listOf(c), t.sends)
        assertEquals(listOf(c to 100L), t.done)
        assertFalse(t.sender.busy.value)
        t.scope.cancel()
    }

    @Test fun aSendUnderWayIsNotCutOffAndTheNextFollowsIt() {
        val t = Bench()
        t.hold = CompletableDeferred()
        t.sender.offer(a); t.quiet()
        assertEquals(listOf(a), t.sends)
        // While a goes, two more changes: the one that goes after it is the last.
        t.sender.offer(b); t.sender.offer(c); t.quiet()
        assertEquals("one send at a time", listOf(a), t.sends)
        assertTrue(t.sender.busy.value)
        t.hold!!.complete(Unit)
        assertEquals(listOf(a, c), t.sends)
        assertEquals(listOf(a to 100L, c to 101L), t.done)
        assertFalse(t.sender.busy.value)
        t.scope.cancel()
    }

    @Test fun closingTheEditorDropsWhatWaits() {
        val t = Bench()
        t.sender.offer(a); t.sender.stop()
        t.waits.forEach { it.complete(Unit) }
        assertTrue(t.sends.isEmpty()); assertFalse(t.sender.busy.value)
        t.scope.cancel()
    }

    private fun report(active: Boolean?, supported: Boolean? = true, level: Int? = FaceDesign.LEVEL, stamp: Long? = null) =
        WatchReport(41, "0.35.0", 34, false, 0, null, false, null, 1L, studioSupported = supported, studioActive = active, studioLevel = level, studioStamp = stamp)
    private fun watch(r: WatchReport, connected: Boolean = true) =
        WatchSetupState(false, if (connected) listOf(WatchNode("n1", "Pixel Watch 3")) else emptyList(), setOf("n1"), mapOf("n1" to r))

    /** Live only with a watch in reach that shows the Studio face and reads the design's format. */
    @Test fun liveOnlyWhenTheWatchShowsTheStudioFace() {
        assertTrue(liveOn(watch(report(active = true)), FaceTemplates.NIGHT))
        assertFalse("not showing the Studio face: Show on my watch does that", liveOn(watch(report(active = false)), FaceTemplates.NIGHT))
        assertFalse("not in reach", liveOn(watch(report(active = true), connected = false), FaceTemplates.NIGHT))
        assertFalse("an older watch that cannot draw it", liveOn(watch(report(active = true, level = 2)), FaceTemplates.NIGHT))
        assertTrue(liveOn(watch(report(active = true, level = 2)), FaceTemplates.HORIZON))
        assertFalse(liveOn(null, FaceTemplates.HORIZON))
    }

    /** What the page says: "Live on your watch", its dot green only once the watch has the latest; nothing alarming between. */
    @Test fun theLiveLine() {
        val link = WatchLink(true, "Pixel Watch 3")
        val d = FaceTemplates.NIGHT
        fun state(s: StudioState, r: WatchReport) = sendState(s, s.design, studioStatus(s, watch(r)), link)
        val sent = StudioState(d, sentAt = 7L, sentDesign = d, live = true)
        assertEquals(SendState.LIVE, state(sent, report(active = true, stamp = 7L)))
        assertEquals("the watch has not said yet", SendState.LIVE_SYNCING, state(sent, report(active = true, stamp = 6L)))
        val changed = d.copy(seconds = !d.seconds)
        assertEquals("a change on its way", SendState.LIVE_SYNCING, state(sent.copy(design = changed, liveSending = true), report(active = true, stamp = 7L)))
        // Not live: as before 0.35.
        assertEquals(SendState.CHANGED, state(sent.copy(design = changed, live = false), report(active = true, stamp = 7L)))
        assertEquals(SendState.SHOWING, state(sent.copy(live = false), report(active = true, stamp = 7L)))
        // What needs the user is still said.
        assertEquals(SendState.FAILED, state(sent.copy(sendFailed = true), report(active = true, stamp = 7L)))
        assertEquals(StudioStatus.SHOWING, studioStatus(sent, watch(report(active = true, stamp = 7L))))
    }
}
