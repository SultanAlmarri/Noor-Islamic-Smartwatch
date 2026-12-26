package com.noor.testing

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.TestCoroutineScheduler
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext

/**
 * Where a page's own work goes on in a test: on the main thread, always, as on a phone.
 *
 * Compose's test rule takes UnconfinedTestDispatcher where nothing else is given: a piece of work that waited for another
 * thread (a file, a search, anything on Dispatchers.IO) then goes on in THAT thread, moves a list or asks a view for a new
 * layout from there, and now and then the test fails with "Only the original thread that created a view hierarchy can
 * touch its views".
 *
 * On the main thread this one does what the unconfined one does: the work goes on at once, in place, so no test sees
 * another order of things. Work that comes back on any other thread waits for the main thread, which takes it up at the
 * first of two moments: when it is next idle, or when the test's clock makes its next step (`waitUntil` steps the clock
 * without letting the main thread idle, and would wait for ever: NavButtonsOverWeatherTest did).
 *
 * It says "dispatch me" every time, not only off the main thread: the rule asks once, when the work first waits, and not
 * again when it goes on.
 */
@OptIn(InternalCoroutinesApi::class)
internal class SteadyDispatcher(override val scheduler: TestCoroutineScheduler) : OpenTestDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        val main = Looper.getMainLooper()
        if (Looper.myLooper() == main) { block.run(); return }
        val taken = AtomicBoolean()
        val once = Runnable { if (taken.compareAndSet(false, true)) block.run() }
        Handler(main).post(once)
        // (An event of the test's clock for now: the main thread runs it with the clock's next step.)
        invokeOnTimeout(0, once, context)
    }
}
