package com.noor.wear

import android.os.Looper
import com.noor.shared.geo.GazetteerStore
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (25 December 2026) The watch's place search: a new search gives up the one before it. No search was ever given up, so
 * one still at work when the next began wrote its places over the newer answer. A slow watch is made here by holding the
 * turn of the store the places are read from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class SearchGivenUpWearTest {
    private fun drain() = repeat(60) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 1000) { shadowOf(Looper.getMainLooper()).idle(); if (ok()) return; Thread.sleep(10) }
        throw AssertionError("never: $what")
    }

    @Test fun theNewerSearchIsTheOneShown() {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val vm = WearViewModel(app)
        val turn = GazetteerStore::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(app.gazetteer) as Mutex
        GazetteerStore::class.java.getDeclaredField("loaded").apply { isAccessible = true }.set(app.gazetteer, null)
        until("the turn free") { turn.tryLock() }
        try {
            vm.search("dubai"); drain()
            assertEquals("it says that it searches", true, vm.searching.value)
            vm.search("d"); drain()   // (too short to search for: nothing is listed)
        } finally { turn.unlock() }
        // (The list is read, half a second or so, and with it the first search would end.)
        until("the list read") { GazetteerStore::class.java.getDeclaredField("loaded").apply { isAccessible = true }.get(app.gazetteer) != null || !vm.searching.value }
        drain()
        assertEquals("nothing is listed for \"d\", and nothing is searched for", emptyList<Any>() to false, vm.results.value to vm.searching.value)
        // And a search after it is answered.
        vm.search("dubai"); until("Dubai") { vm.results.value.orEmpty().any { it.name == "Dubai" } }
        until("done") { !vm.searching.value }
    }
}
