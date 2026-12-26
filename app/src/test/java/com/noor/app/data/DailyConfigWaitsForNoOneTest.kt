package com.noor.app.data

import android.app.Application
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/**
 * (26 December 2026) The times are worked out by one at a time. Asked for by a page, the turn was given back only when the main
 * thread came round to it: with that thread busy (the app's start, a page being built) whoever came after waited for it with the times
 * long worked out, the alarms being set anew among them. Here the first to ask never comes round.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DailyConfigWaitsForNoOneTest {
    /** A main thread that begins the work and then has no time for it again. */
    private class Busy : CoroutineDispatcher() {
        val asked = AtomicInteger()
        override fun dispatch(context: CoroutineContext, block: Runnable) { if (asked.getAndIncrement() == 0) block.run() }
    }
    private fun at(lat: Double) = AppSettings(locationMode = LocationMode.MANUAL, manualPlace = KnownLocation(GeoPoint(lat, 55.27), "Asia/Dubai", "Dubai", "AE", null, 0L))

    @Test fun aBusyPageHoldsNoOneUp() {
        val page = Busy()
        CoroutineScope(page).launch { DailyConfig.get(at(25.2), null) }
        var waited = 0
        while (page.asked.get() < 2 && waited < 600) { Thread.sleep(50); waited++ }
        assertTrue("the page's times were worked out", page.asked.get() >= 2)
        val next = runBlocking(Dispatchers.Default) { withTimeoutOrNull(20_000) { DailyConfig.get(at(24.4), null) } }
        assertNotNull("the next to ask waits for the page", next)
    }
}
