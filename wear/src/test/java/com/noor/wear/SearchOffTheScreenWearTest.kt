package com.noor.wear

import android.os.Looper
import com.noor.prayer.geo.GazPlace
import com.noor.prayer.geo.Gazetteer
import com.noor.shared.geo.GazetteerStore
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap

/**
 * (26 December 2026) The watch's place search goes through its 44,000 places beside the screen, not in its place. It ran
 * on the main thread: the first search writes out every name as it is compared, in English and in Arabic, and until it had
 * done so the circle that says "searching" stood still and no touch was taken.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class SearchOffTheScreenWearTest {
    @Test fun theListIsNotReadOnTheMainThread() {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val real = runBlocking { app.gazetteer.get() }.places.filter { it.countryCode == "AE" }
        val readBy = ConcurrentHashMap.newKeySet<Thread>()
        val watched = object : AbstractList<GazPlace>() {
            override val size get() = real.size
            override fun get(index: Int): GazPlace { readBy += Thread.currentThread(); return real[index] }
        }
        GazetteerStore::class.java.getDeclaredField("loaded").apply { isAccessible = true }.set(app.gazetteer, Gazetteer(watched))
        val vm = WearViewModel(app)
        vm.search("dubai")
        for (i in 0 until 1000) { shadowOf(Looper.getMainLooper()).idle(); if (vm.results.value != null && !vm.searching.value) break; Thread.sleep(10) }
        assertEquals("Dubai", vm.results.value.orEmpty().firstOrNull()?.name)
        assertTrue("read by ${readBy.map { it.name }}", readBy.isNotEmpty() && Looper.getMainLooper().thread !in readBy)
    }
}
