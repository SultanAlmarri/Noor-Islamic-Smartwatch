package com.noor.app.ui.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import com.noor.app.NoorApplication
import com.noor.app.data.FoundPlace
import kotlinx.coroutines.runBlocking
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

/** A geocoder that answers with places the offline list has too, some kilometres from where the list has them. */
@Implements(Geocoder::class)
class ListedRowGeocoder {
    @Suppress("TestFunctionName") @Implementation fun __constructor__(context: Context, locale: Locale) {}
    @Implementation fun getFromLocationName(name: String, max: Int, listener: Geocoder.GeocodeListener) = listener.onGeocode(answers.getValue(name).toMutableList())
    companion object {
        @JvmStatic @Implementation fun isPresent(): Boolean = true

        private fun a(title: String, state: String?, lat: Double, lon: Double, district: String? = null) = Address(Locale.ENGLISH).apply {
            featureName = title; locality = title; subAdminArea = district; adminArea = state; countryName = "United Arab Emirates"; countryCode = "AE"; latitude = lat; longitude = lon
        }

        val answers = mapOf(
            "abu dhabi" to listOf(a("Abu Dhabi", null, 24.48, 54.42), a("Abu Dhabi", null, 24.30, 54.70)),
            // Near and the same words; near, in another emirate by its words; the same words far away; near, in a district it names.
            "al ain" to listOf(a("Al Ain", "Abu Dhabi", 24.22, 55.79), a("Al Ain", "Dubai", 24.25, 55.80), a("Al Ain", "Abu Dhabi", 23.10, 53.60),
                a("Al Ain", "Abu Dhabi", 24.10, 55.60, district = "Al Khaznah")),
        )
    }
}

/**
 * (25 December 2026) "Abu Dhabi, United Arab Emirates" stood under the places and again under the online results, a few
 * kilometres apart: only within 1 km was it taken for the same. The offline list's row is the one that stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ListedRowGeocoder::class])
class SearchListedRowTest {
    private fun search(vm: LocationViewModel, query: String): SearchState {
        vm.setQuery(query, false)
        var asked = false
        for (i in 0 until 1_200) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            val s = vm.search.value
            if (s.query == query && s.searchingOnline) asked = true
            if (asked && !s.searchingOnline) return s
            Thread.sleep(5)
        }
        throw AssertionError("the search for $query did not end: ${vm.search.value}")
    }

    @Test fun aListedPlaceIsNotRepeatedOnline() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val vm = LocationViewModel(app)
        val dhabi = search(vm, "abu dhabi")
        assertTrue("the list has it", dhabi.offline.any { it.name == "Abu Dhabi" && !it.neighbourhood })
        assertEquals("listed already", emptyList<FoundPlace>(), dhabi.online)
        val ain = search(vm, "al ain")
        assertTrue("the list has it", ain.offline.any { it.name == "Al Ain City" && !it.neighbourhood })
        assertEquals("another emirate's, one far away and one in a district it names are rows of their own",
            setOf(24.25 to "Dubai, United Arab Emirates", 23.10 to "Abu Dhabi, United Arab Emirates", 24.10 to "Al Khaznah, Abu Dhabi, United Arab Emirates"),
            ain.online.map { it.point.latitude to it.subtitle }.toSet())
    }
}
