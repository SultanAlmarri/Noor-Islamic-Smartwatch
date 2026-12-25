package com.noor.app.ui.location

import android.content.Context
import android.location.Geocoder
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.util.Locale

/** A geocoder that knows nothing (and keeps the test off the network). */
@Implements(Geocoder::class)
class SilentGeocoder {
    @Suppress("TestFunctionName") @Implementation fun __constructor__(context: Context, locale: Locale) {}
    @Implementation fun getFromLocationName(name: String, max: Int, listener: Geocoder.GeocodeListener) = listener.onGeocode(mutableListOf())
    companion object { @JvmStatic @Implementation fun isPresent(): Boolean = true }
}

/**
 * (Night hunt, 25 December 2026; seen on the emulator by "journeys") "Riyadh" typed in the place search, the app ended in
 * the background and opened again: the location page came back, the word and its results did not (they were the view
 * model's alone, which ends with the app).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [SilentGeocoder::class])
class LocationSearchKeptTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWordAndItsResultsComeBack() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        // (Read when the page is composed anew: after the app was ended, the page has a new view model.)
        var vm = LocationViewModel(app)
        val tester = StateRestorationTester(rule)
        tester.setContent {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}, vm = vm) } }
        }
        val field = hasSetTextAction() and hasText("Riyadh")
        val result = hasText("Riyadh") and !hasSetTextAction()
        fun seen(m: androidx.compose.ui.test.SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
        fun wait(m: androidx.compose.ui.test.SemanticsMatcher) = runCatching { rule.waitUntil(30_000) { seen(m) } }.isSuccess
        rule.waitUntil(30_000) { seen(hasSetTextAction()) }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Riyadh")
        assertTrue("Riyadh is found", wait(result))

        vm = LocationViewModel(app)
        tester.emulateSavedInstanceStateRestore()
        assertTrue("the word typed is gone", wait(field))
        assertTrue("its results are gone", wait(result))
    }
}
