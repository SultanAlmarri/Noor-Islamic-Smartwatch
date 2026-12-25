package com.noor.app.ui.location

import com.noor.app.NoorApplication
import com.noor.app.data.Language
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (25 December 2026) A city typed with its country found nothing in the offline list: the whole text was looked for in
 * the names. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [SilentGeocoder::class])
class SearchCityAndCountryTest {
    private lateinit var vm: LocationViewModel

    private fun first(query: String): String {
        vm.setQuery(query, false)
        var asked = false
        for (i in 0 until 1_200) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            val s = vm.search.value
            if (s.query == query && s.searchingOnline) asked = true
            if (asked && !s.searchingOnline) return s.offline.firstOrNull()?.let { "${it.name} ${it.countryCode}" } ?: "nothing"
            Thread.sleep(5)
        }
        throw AssertionError("the search for $query did not end")
    }

    @Test fun aCityWithItsCountry() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        vm = LocationViewModel(app)
        val wanted = linkedMapOf(
            "Birmingham UK" to "Birmingham GB", "uk birmingham" to "Birmingham GB", "Birmingham, U.K." to "Birmingham GB", "Birmingham, United Kingdom" to "Birmingham GB",
            "Birmingham USA" to "Birmingham US", "Tripoli Lebanon" to "Tripoli LB", "Tripoli, Libya" to "Tripoli LY",
            "طرابلس ليبيا" to "Tripoli LY", "طرابلس، لبنان" to "Tripoli LB", "ليبيا طرابلس" to "Tripoli LY", "دبي الإمارات" to "Dubai AE",
            "Dubai UAE" to "Dubai AE", "Jeddah KSA" to "Jeddah SA", "mecca saudi arabia" to "Makkah SA",
            // Names with a country's in them, by their name first.
            "Mexico City" to "Mexico City MX", "Kuwait City" to "Kuwait City KW", "Panama City" to "Panama City PA", "Mexico City Mexico" to "Mexico City MX",
            // A country that has no such place, and no country: nothing is made up.
            "Cairo Norway" to "nothing", "Birmingham Zzyzx" to "nothing",
        )
        assertEquals(wanted.toMap(), wanted.keys.associateWith { first(it) })
        val lebanon = runBlocking { app.container.world.places() }.search("Lebanon", 60)
        assertEquals("Lebanon in Ohio, by its name", true, lebanon.any { it.name == "Lebanon" && it.countryCode == "US" && it.regionName == "Ohio" })
        // The country in the app's own language.
        for ((language, query, city) in listOf(Triple(Language.TURKISH, "Berlin Almanya", "Berlin DE"), Triple(Language.GERMAN, "Barcelona Spanien", "Barcelona ES"),
            Triple(Language.FRENCH, "Birmingham Royaume-Uni", "Birmingham GB"))) {
            runBlocking { app.container.settings.setLanguage(language) }
            vm = LocationViewModel(app)
            for (i in 0 until 600) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); if (vm.settings.value?.language == language) break; Thread.sleep(10) }
            assertEquals(language, vm.settings.value?.language)
            assertEquals("$language", city, first(query))
        }
    }
}
