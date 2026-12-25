package com.noor.app.ui.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.NoorApplication
import com.noor.app.data.FoundPlace
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.WorldPlaces
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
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

/** The phone's geocoder, answering every search with Mecca, Ohio twice at one point (as it did on 25 December 2026). */
@Implements(Geocoder::class)
class TwiceGeocoder {
    @Suppress("TestFunctionName") @Implementation fun __constructor__(context: Context, locale: Locale) {}
    @Implementation fun getFromLocationName(name: String, max: Int, listener: Geocoder.GeocodeListener) {
        fun ohio() = Address(Locale.ENGLISH).apply {
            featureName = "Mecca"; locality = "Mecca"; adminArea = "Ohio"; countryCode = "US"; countryName = "United States"
            latitude = 41.3895971; longitude = -80.7368851
        }
        listener.onGeocode(mutableListOf(ohio(), ohio()))
    }
    companion object { @JvmStatic @Implementation fun isPresent(): Boolean = true }
}

private typealias Rule_ = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

private fun Rule_.open(): LocationViewModel {
    TileCache.networkAllowed = false
    val app = RuntimeEnvironment.getApplication() as NoorApplication
    runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
    val vm = LocationViewModel(app)
    setContent {
        CompositionLocalProvider(LocalConfiguration provides LocalConfiguration.current) {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) { LocationScreen(PaddingValues(), onDone = {}, vm = vm) }
        }
    }
    return vm
}

/** Waits on the app's own clock too (the search waits for the typing to pause). */
private fun Rule_.waitFor(what: String, ok: () -> Boolean) {
    for (i in 0 until 800) {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); waitForIdle()
        if (ok()) return
        Thread.sleep(10)
    }
    throw AssertionError("never came: $what")
}

private fun Rule_.shown(text: String): Int = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

private val ohio = FoundPlace(GeoPoint(41.3895971, -80.7368851), "Mecca", "Ohio, United States", "US", online = true)
private val dubai = WorldPlaces.Place(1, "Dubai", "دبي", GeoPoint(25.0772, 55.3093), "AE", "03", "Dubai", "دبي", 3_000_000, "Asia/Dubai", neighbourhood = false)

/**
 * (25 December 2026, found on the emulator) Typing "mecca" in the place search closed the app: the online search
 * answered Mecca, Ohio twice at one point, and the list named its rows by point and title ("Key … was already used").
 * The same place at the same point is now one row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [TwiceGeocoder::class])
class SearchTwiceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aPlaceAnsweredTwiceIsOneRow() {
        val vm = rule.open()
        rule.waitFor("the search box") { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("mecca")
        rule.waitFor("the online answer") { vm.search.value.online.isNotEmpty() }
        rule.waitFor("its row") { rule.shown("Ohio") > 0 }
        assertEquals(1, vm.search.value.online.size)
        assertEquals(1, rule.shown("Ohio, United States"))
    }
}

/** Whatever a search answers, the search's list draws it: the rows' keys cannot meet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [TwiceGeocoder::class])
class SearchRowKeysTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSearchListTakesAnyAnswer() {
        val vm = rule.open()
        rule.waitFor("the search box") { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        vm.search.value = SearchState("mecca", offline = listOf(dubai), online = listOf(ohio, ohio, ohio.copy(subtitle = "Elsewhere")))
        rule.waitFor("the rows") { rule.shown("Elsewhere") > 0 }
        assertEquals(2, rule.shown("Ohio, United States"))
    }
}

/** The same for the search over the map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [TwiceGeocoder::class])
class MapSearchRowKeysTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theMapsSearchTakesAnyAnswer() {
        val vm = rule.open()
        rule.waitFor("the ways to choose") { rule.shown("Choose on the map") > 0 }
        rule.onAllNodesWithText("Choose on the map").onFirst().performClick()
        rule.waitFor("the map") { rule.shown("Search the map") > 0 }
        rule.waitFor("one search box") { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("me")
        rule.waitFor("the offline answer") { vm.search.value.offline.isNotEmpty() }
        vm.search.value = SearchState("me", offline = listOf(dubai), online = listOf(ohio, ohio, ohio.copy(subtitle = "Elsewhere")))
        rule.waitFor("the rows") { rule.shown("Elsewhere") > 0 }
        assertEquals(2, rule.shown("Ohio, United States"))
    }
}
