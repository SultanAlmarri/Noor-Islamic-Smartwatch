package com.noor.wear

import android.os.Looper
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (26 December 2026) A city typed with its country is found on the watch as on the phone: "Birmingham UK" found nothing, for the
 * watch's search knew the names of places and of regions, and of no country. The names are the ones the app shows on the phone
 * ([com.noor.prayer.geo.CountryNames] since then), in the watch's language, in English and in Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class SearchWithCountryWearTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp

    @Before fun fresh() {
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
    }

    private fun first(vm: WearViewModel, query: String): String {
        vm.search(query)
        for (i in 0 until 1_500) { shadowOf(Looper.getMainLooper()).idle(); if (vm.results.value != null && !vm.searching.value) break; Thread.sleep(10) }
        val found = vm.results.value ?: throw AssertionError("the search for $query did not end")
        return found.firstOrNull()?.let { "${it.name} ${it.countryCode}" } ?: "nothing"
    }

    private fun inLanguage(language: String, wanted: Map<String, String>) {
        val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(dubai, language = language)) }
        val vm = WearViewModel(app)
        for (i in 0 until 1_000) { shadowOf(Looper.getMainLooper()).idle(); if (vm.state.value?.config?.language == language) break; Thread.sleep(10) }
        assertEquals(language, vm.state.value?.config?.language)
        assertEquals(wanted.toMap(), wanted.keys.associateWith { first(vm, it) })
    }

    @Test fun aCityWithItsCountry() = inLanguage("en", linkedMapOf(
        "Birmingham UK" to "Birmingham GB", "uk birmingham" to "Birmingham GB", "Birmingham, U.K." to "Birmingham GB", "Birmingham, United Kingdom" to "Birmingham GB",
        "Birmingham USA" to "Birmingham US", "Tripoli Lebanon" to "Tripoli LB", "Tripoli, Libya" to "Tripoli LY",
        "طرابلس ليبيا" to "Tripoli LY", "طرابلس، لبنان" to "Tripoli LB", "ليبيا طرابلس" to "Tripoli LY",
        "Dubai UAE" to "Dubai AE", "دبي الإمارات" to "Dubai AE", "Jeddah KSA" to "Jeddah SA",
        // Names with a country's in them go by their name, and a region is still a region.
        "Mexico City" to "Mexico City MX", "Kuwait City" to "Kuwait City KW", "Portland Maine" to "Portland US",
        // A country that has no such place, and no country: nothing is made up.
        "Cairo Norway" to "nothing", "Birmingham Zzyzx" to "nothing",
    ))

    @Test fun theCountryInTheWatchsLanguage() = inLanguage("tr", linkedMapOf("Berlin Almanya" to "Berlin DE", "Birmingham United Kingdom" to "Birmingham GB"))
}
