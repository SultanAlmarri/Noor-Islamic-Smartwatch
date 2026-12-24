package com.noor.alerts


import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * (24 December 2026, the coordinator) A broadcast of ours is let go when its work ends or [HeldBroadcast.MARGIN_MS]
 * before the next ring, whichever is first; at once when a ring is that near already; held no longer than the short
 * limit when what is armed cannot be read; finished exactly once. (Times here are the real clock's, scaled down: a margin
 * of 100 ms, a limit of 150 ms, read again each 50 ms.)
 */
@RunWith(RobolectricTestRunner::class)
class HeldBroadcastTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun end() { scope.cancel() }

    private class Broadcast {
        val finished = AtomicInteger(0)
        val at = AtomicLong(0L)
        val start = System.currentTimeMillis()
        fun finish() { finished.incrementAndGet(); at.compareAndSet(0L, System.currentTimeMillis()) }
        fun after() = at.get() - start
    }

    private fun hold(b: Broadcast, next: () -> Long?) =
        HeldBroadcast.hold(scope, b::finish, next, System::currentTimeMillis, margin = 100L, unknownHold = 150L, recheck = 50L)

    @Test
    fun workShorterThanTheWaitFinishesWhenItEnds() {
        val b = Broadcast()
        val ring = b.start + 2_000L
        val done = hold(b) { ring }
        Thread.sleep(100); assertEquals(0, b.finished.get())
        done()
        assertEquals(1, b.finished.get())
        Thread.sleep(400); assertEquals(1, b.finished.get())
        assertTrue("finished after ${b.after()} ms", b.after() in 90L..400L)
    }

    @Test
    fun workLongerThanTheWaitIsLetGoBeforeTheRing() {
        val b = Broadcast()
        val ring = b.start + 400L
        val done = hold(b) { ring }
        Thread.sleep(700)
        assertEquals(1, b.finished.get())
        assertTrue("let go after ${b.after()} ms (the ring at 400, the margin 100)", b.after() in 250L..390L)
        done(); done()
        assertEquals(1, b.finished.get())
    }

    @Test
    fun aRingAlreadyNearLetsItGoAtOnce() {
        val b = Broadcast()
        val ring = b.start + 50L
        hold(b) { ring }
        Thread.sleep(200)
        assertEquals(1, b.finished.get())
        assertTrue("let go after ${b.after()} ms", b.after() < 100L)
    }

    @Test
    fun noRingHoldsUntilTheWorkEnds() {
        val b = Broadcast()
        val done = hold(b) { null }
        Thread.sleep(500)
        assertEquals(0, b.finished.get())
        done()
        assertEquals(1, b.finished.get())
    }

    @Test
    fun unreadableHoldsOnlyTheShortLimit() {
        val b = Broadcast()
        val done = hold(b) { throw IllegalStateException("cannot be read") }
        Thread.sleep(500)
        assertEquals(1, b.finished.get())
        assertTrue("let go after ${b.after()} ms (the limit 150)", b.after() in 140L..400L)
        done()
        assertEquals(1, b.finished.get())
    }

    @Test
    fun aRingArmedWhileHeldIsSeen() {
        val b = Broadcast()
        val armed = AtomicLong(0L)
        hold(b) { armed.get().takeIf { it > 0L } }
        Thread.sleep(200); assertEquals(0, b.finished.get())
        armed.set(System.currentTimeMillis() + 300L)
        Thread.sleep(500)
        assertEquals(1, b.finished.get())
        assertTrue("let go after ${b.after()} ms (armed at 200 for 500)", b.after() in 200L..500L)
    }

    @Test
    fun finishedExactlyOnce() {
        repeat(50) {
            val b = Broadcast()
            val ring = b.start + 100L
            val done = hold(b) { ring }
            Thread.sleep(it % 3L)
            done(); done(); done()
            Thread.sleep(30)
            assertEquals(1, b.finished.get())
        }
    }

    /** onReceive called outside a broadcast (goAsync gives null, as under Robolectric): nothing to finish, nothing thrown. */
    @Test
    fun noPendingResultIsFine() {
        val app: Context = org.robolectric.RuntimeEnvironment.getApplication()
        val done = HeldBroadcast.hold(app, null)
        Thread.sleep(50)
        done(); done()
    }

    @Test
    fun theNextRingIsReadFromWhatIsArmed() {
        val app: Context = org.robolectric.RuntimeEnvironment.getApplication()
        AlertStore.clearForTests(app)
        val now = System.currentTimeMillis()
        assertNull(HeldBroadcast.nextRingMs(app, now))
        AlertStore.setTestAt(app, now + 90_000L)
        assertEquals(now + 90_000L, HeldBroadcast.nextRingMs(app, now))
        // (A ring long past is not one to come.)
        AlertStore.setTestAt(app, now - 120_000L)
        assertNull(HeldBroadcast.nextRingMs(app, now))
    }
}
