package com.noor.app.ui.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Looper
import com.noor.app.NoorApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.time.Duration
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The geocoder of a phone before Android 13, which answers when it is done and cannot be called off: [hold] keeps an answer back. */
@Implements(Geocoder::class)
class LateGeocoder {
    @Suppress("TestFunctionName") @Implementation fun __constructor__(context: Context, locale: Locale) {}
    @Implementation fun getFromLocationName(name: String, max: Int): List<Address> {
        asked += name
        held[name]?.await(7, TimeUnit.SECONDS)
        answered += name
        return listOf(Address(Locale.ENGLISH).apply {
            featureName = name; locality = name; adminArea = "Ohio"; countryCode = "US"; countryName = "United States"
            latitude = 41.0 + name.length / 100.0; longitude = -80.0
        })
    }
    companion object {
        val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val answered: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val held = ConcurrentHashMap<String, CountDownLatch>()
        fun hold(name: String) { held[name] = CountDownLatch(1) }
        fun release(name: String) { held.getValue(name).countDown() }
        @JvmStatic @Implementation fun isPresent(): Boolean = true
    }
}

/**
 * (Journeys, 25 December 2026) The place search's online half: a letter typed gives up the search before it. Given up
 * while the phone's geocoder was still at work, that search took the giving up for "nothing found" and wrote it when the
 * geocoder came back: over the newer search's answer (the list was empty for a place that had been found), or over its
 * "still searching". One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], shadows = [LateGeocoder::class])
class SearchGivenUpTest {
    private fun waitFor(what: String, ok: () -> Boolean) {
        for (i in 0 until 800) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            if (ok()) return
            Thread.sleep(10)
        }
        throw AssertionError("never came: $what")
    }
    /** Lets what has come back from another thread be taken in, and the clock go on by two seconds. */
    private fun drain() = repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); Thread.sleep(10) }

    @Test fun aSearchGivenUpWritesNothing() {
        val vm = LocationViewModel(RuntimeEnvironment.getApplication() as NoorApplication)
        fun online() = vm.search.value.online.map { it.title }

        // The newer search has its answer; then the geocoder comes back with the older one's.
        LateGeocoder.hold("Zanbaqo Hil")
        vm.setQuery("Zanbaqo Hil", false); waitFor("the first is asked") { "Zanbaqo Hil" in LateGeocoder.asked }
        vm.setQuery("Zanbaqo Hills", false); waitFor("the second's answer") { online().isNotEmpty() }
        assertEquals(listOf("Zanbaqo Hills"), online())
        LateGeocoder.release("Zanbaqo Hil"); waitFor("the first is answered") { "Zanbaqo Hil" in LateGeocoder.answered }; drain()
        val after = online() to vm.search.value.searchingOnline

        // The newer search is still at work when the older one comes back: it goes on, and says so.
        LateGeocoder.hold("Zanbaqo Riv"); LateGeocoder.hold("Zanbaqo River")
        vm.setQuery("Zanbaqo Riv", false); waitFor("the third is asked") { "Zanbaqo Riv" in LateGeocoder.asked }
        vm.setQuery("Zanbaqo River", false); waitFor("the fourth is asked") { "Zanbaqo River" in LateGeocoder.asked }
        assertTrue("it says that it searches", vm.search.value.searchingOnline)
        LateGeocoder.release("Zanbaqo Riv"); waitFor("the third is answered") { "Zanbaqo Riv" in LateGeocoder.answered }; drain()
        val still = vm.search.value.searchingOnline && "Zanbaqo River" !in LateGeocoder.answered
        LateGeocoder.release("Zanbaqo River"); waitFor("the fourth's answer") { online() == listOf("Zanbaqo River") }

        assertEquals("the newer answer stays, and the newer search goes on", (listOf("Zanbaqo Hills") to false) to true, after to still)
    }
}
