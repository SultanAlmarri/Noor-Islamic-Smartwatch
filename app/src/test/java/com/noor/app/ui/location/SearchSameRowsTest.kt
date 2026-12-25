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

/** A geocoder that answers a search with several rows that read the same. */
@Implements(Geocoder::class)
class SameRowsGeocoder {
    @Suppress("TestFunctionName") @Implementation fun __constructor__(context: Context, locale: Locale) {}
    @Implementation fun getFromLocationName(name: String, max: Int, listener: Geocoder.GeocodeListener) = listener.onGeocode(answers.getValue(name).toMutableList())
    companion object {
        @JvmStatic @Implementation fun isPresent(): Boolean = true

        private fun a(title: String, country: String, cc: String, lat: Double, lon: Double, county: String? = null, state: String? = null) = Address(Locale.ENGLISH).apply {
            featureName = title; locality = title; subAdminArea = county; adminArea = state; countryName = country; countryCode = cc; latitude = lat; longitude = lon
        }

        val answers = mapOf(
            // A listed city, by words its row does not have: three points of it that read the same.
            "al ain" to listOf(a("Al Ain", "United Arab Emirates", "AE", 24.40, 55.60, state = "Eastern Region"), a("Al Ain", "United Arab Emirates", "AE", 24.20, 55.74, state = "Eastern Region"), a("Al Ain", "United Arab Emirates", "AE", 24.05, 55.95, state = "Eastern Region")),
            // Not in the offline list, a few kilometres apart: the first.
            "zzyzx one" to listOf(a("Zzyzx One", "United States", "US", 35.14, -116.10), a("Zzyzx One", "United States", "US", 35.20, -116.12)),
            // The same words for two places far apart: both, told apart by what the answer has.
            "zzyzx two" to listOf(a("Zzyzx Two", "United States", "US", 35.14, -116.10, county = "Kern County"), a("Zzyzx Two", "United States", "US", 40.20, -75.10, county = "Bucks County")),
            // Far apart, and the answer has nothing more: both all the same.
            "zzyzx three" to listOf(a("Zzyzx Three", "United States", "US", 35.14, -116.10), a("Zzyzx Three", "United States", "US", 40.20, -75.10)),
            // Rows that read differently are left alone, however near.
            "zzyzx four" to listOf(a("Zzyzx Four", "United States", "US", 35.14, -116.10, state = "California"), a("Zzyzx Four", "United States", "US", 35.15, -116.11, state = "Nevada", county = "Clark County")),
        )
    }
}

/**
 * (25 December 2026, found on the emulator) "abu dhabi" listed "Abu Dhabi, United Arab Emirates" three times online, and
 * nothing told the three apart. Rows that read the same are one now, unless they are far apart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [SameRowsGeocoder::class])
class SearchSameRowsTest {
    private fun online(vm: LocationViewModel, query: String): List<FoundPlace> {
        vm.setQuery(query, false)
        for (i in 0 until 800) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            val s = vm.search.value
            if (s.query == query && s.online.any { it.title.equals(query, true) }) return s.online
            Thread.sleep(10)
        }
        throw AssertionError("nothing came for $query: ${vm.search.value}")
    }

    @Test fun rowsThatReadTheSame() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val vm = LocationViewModel(app)
        // (Abu Dhabi, whose three rows read as the offline list's own does, is in [SearchListedRowTest]: none of them stays.)
        val ain = online(vm, "al ain")
        assertEquals("one Al Ain: $ain", 1, ain.size)
        assertEquals("the one nearest the city", 24.20, ain.single().point.latitude, 1e-9)
        assertEquals("the first", listOf(35.14), online(vm, "zzyzx one").map { it.point.latitude })
        val two = online(vm, "zzyzx two")
        assertEquals(2, two.size)
        assertTrue("told apart: $two", two[0].subtitle == "Kern County, United States" && two[1].subtitle == "Bucks County, United States")
        assertEquals(2, online(vm, "zzyzx three").size)
        assertEquals(listOf("California, United States", "Nevada, United States"), online(vm, "zzyzx four").map { it.subtitle })
    }
}
