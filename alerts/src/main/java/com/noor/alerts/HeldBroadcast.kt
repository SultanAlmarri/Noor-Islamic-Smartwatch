package com.noor.alerts

import android.content.BroadcastReceiver
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * (24 December 2026, the coordinator) A broadcast of ours held open ([BroadcastReceiver.goAsync]) holds the app's next
 * broadcasts until it is finished, and an Adhan, a user's alarm and a snooze all come as broadcasts ([AlertReceiver]):
 * on emulator-5558 an Adhan rang 5.3 s late behind a picture being drawn. So no broadcast of ours may still be held when
 * a ring is due. [hold] finishes one when its work ends, or [MARGIN_MS] before the next ring armed, whichever is first;
 * at once when a ring is already that near. The work itself goes on after an early finish (Android only no longer
 * waits for it; what it does is done all the same, unless the system ends the app meanwhile, as it may at any time).
 *
 * Not for [AlertReceiver] and [SystemEventsReceiver]: they do the arming and the ringing, and stay held until done.
 */
object HeldBroadcast {
    /** How long before a ring a broadcast is let go: the ring's alarm may come a little early, and the finish takes a moment. */
    const val MARGIN_MS = 5_000L

    /**
     * When what is armed cannot be read (it always can, from device storage; this is the fault's case): a ring might be
     * due at any moment, so a broadcast is held no longer than this: short enough that an Adhan could be held back by
     * no more than this, long enough for the usual work (a widget update, a notification) to end within it as before.
     */
    const val UNKNOWN_HOLD_MS = 3_000L

    /** How often what is armed is read again while a broadcast is held (a ring armed meanwhile is seen within this). */
    const val RECHECK_MS = 2_000L

    /** A ring this far past is taken as delivered (or late and coming now: then the broadcast is let go at once). */
    private const val PAST_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The next ring as last read (ms; 0: not read yet in this process, or none): when it is that near, a broadcast is
     * let go in onReceive itself, without waiting for the read; a value since changed costs at most an early finish.
     */
    @Volatile private var lastNext = 0L

    /**
     * [pending] (from goAsync; null when onReceive was called outside a broadcast, as in tests) held until the function
     * returned is called (when the work ends: call it in a `finally`), or let go before the next ring. finish() is called
     * exactly once. Cheap in onReceive: what is armed is read on a thread of its own.
     */
    fun hold(context: Context, pending: BroadcastReceiver.PendingResult?): () -> Unit {
        val app = context.applicationContext
        val finish = { if (pending != null) runCatching { pending.finish() }; Unit }
        val now = System.currentTimeMillis()
        val near = lastNext.let { it > 0L && it - MARGIN_MS <= now && it > now - PAST_MS }
        val done = hold(scope, finish, { nextRingMs(app, System.currentTimeMillis()).also { lastNext = it ?: 0L } }, System::currentTimeMillis)
        if (near) done()
        return done
    }

    /** [hold], for tests: [finish] the broadcast's finish, [nextRing] the next ring armed (null: none; throws: unreadable). */
    internal fun hold(scope: CoroutineScope, finish: () -> Unit, nextRing: () -> Long?, nowMs: () -> Long,
                      margin: Long = MARGIN_MS, unknownHold: Long = UNKNOWN_HOLD_MS, recheck: Long = RECHECK_MS): () -> Unit {
        val once = AtomicBoolean(false)
        val done = { if (once.compareAndSet(false, true)) finish() }
        val start = nowMs()
        val watch = scope.launch {
            while (!once.get()) {
                val next = runCatching { nextRing() }
                val now = nowMs()
                val until = if (next.isFailure) start + unknownHold else next.getOrNull()?.let { it - margin } ?: Long.MAX_VALUE
                if (until <= now) { done(); break }
                delay(minOf(until - now, recheck))
            }
        }
        return { watch.cancel(); done() }
    }

    /**
     * The next ring armed (ms): a prayer's alert, one of the user's alarms, a snooze, a test; null: none. Read from what
     * the arming keeps (device storage, a few small values).
     */
    fun nextRingMs(context: Context, nowMs: Long): Long? {
        val at = AlertStore.armed(context).values.map { it.at.toEpochMilli() } +
            AlertStore.armedAlarms(context).values.map { it.at.toEpochMilli() } +
            AlertScheduler.snoozedAtMs(context) + listOfNotNull(AlertStore.testAt(context))
        return at.filter { it > nowMs - PAST_MS }.minOrNull()
    }
}
