package com.noor.app.ui.weather

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.noor.app.data.AppSettings
import com.noor.app.data.Numerals
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.weather.PlaceForecasts
import com.noor.app.weather.SavedPlace
import com.noor.app.weather.SavedPlacesRules
import com.noor.app.weather.WeatherPlace
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * (0.36, plan 036 places) The weather's places as the page draws them, in Robolectric (a software render, not a phone):
 * the prayer place first with its tag, an added place (Abu Dhabi) a swipe away with its own weather, prayer times and
 * time, the page dots, and the places' sheet. Only what is kept on the phone is used (PlaceForecasts.network off): the
 * forecast is the saved Dubai answer of ForecastTest, the ensemble EnsembleTest's Dubai answer. Pictures in
 * app/build/design/places_1_prayer_place.png and places_2_added_place.png. One @Test (DataStore and the app's singletons: one per class).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1800dp-xhdpi")
class PlacesPagerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val dir = File("build/design").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun thePrayerPlaceFirstThenTheAddedPlace() {
        val app = rule.activity.applicationContext
        PlaceForecasts.network = false
        val now = Instant.ofEpochSecond(1796785632L)   // the saved forecast's own moment (9 December 2026, 07:07 in Dubai)
        val abuDhabi = SavedPlace(SavedPlace.idOf(24.4539, 54.3773), 24.4539, 54.3773, "Asia/Dubai", "Abu Dhabi", "أبوظبي", "AE", "AE-OTHER", "Abu Dhabi, United Arab Emirates", null)
        // What the phone keeps: the list, the added place's forecast (in WeatherRepository's own file format) and the ensembles.
        val files = app.filesDir
        File(files, "weather_places.json").writeText(SavedPlacesRules.encode(listOf(abuDhabi)))
        File(files, "weather/places").mkdirs(); File(files, "weather/ensemble").mkdirs()
        File(files, "weather/places/${abuDhabi.id}.json").writeText(JSONObject().put("fetchedAt", 1796785632L)
            .put("lat", WeatherRepository.round(abuDhabi.latitude)).put("lon", WeatherRepository.round(abuDhabi.longitude))
            .put("forecast", text("forecast.json")).put("air", text("air.json")).put("sea", text("sea.json")).toString())
        fun ensemble(key: String, lat: Double, lon: Double) = File(files, "weather/ensemble/$key.json").writeText(JSONObject().put("fetchedAt", 1796818377L)
            .put("lat", WeatherRepository.round(lat)).put("lon", WeatherRepository.round(lon)).put("ensemble", text("ensemble_dubai.json")).toString())
        ensemble(abuDhabi.id, abuDhabi.latitude, abuDhabi.longitude)
        ensemble(PlaceForecasts.PRAYER, 25.2048, 55.2708)

        val dubai = ResolvedPlace(GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai"), "Dubai", "دبي", false, "AE", "AE-DU", null)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        var places: WxPlaces? = null
        var scope: CoroutineScope? = null
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                scope = rememberCoroutineScope()
                val w = rememberWxPlaces(on = true, open = true, place = dubai, settings = AppSettings(), now = now)
                places = w
                Column(Modifier.fillMaxSize().background(Color(0xFF223F63)).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    // (10 December 2026) The place's name and the dots that say which page is on show stand at the top
                    // start, as Samsung's (PinnedPlace); the strip with its "Prayer place" tag above the cards is gone
                    // at the owner's word. Rendered here as on the home screen, so the same things are checked.
                    PinnedPlace(w, "Dubai", null, units, {})
                    PlacesPager(w, units, now, now) { Text("The prayer place's cards, as before", color = Color.White) }
                }
            }
        }
        rule.waitUntil(10_000) { places?.pages?.size == 2 }
        val w = places!!
        assertEquals(WeatherPlace.Prayer, w.pages[0])
        assertEquals(abuDhabi, (w.pages[1] as WeatherPlace.Extra).place)
        // the prayer place's page: its name, its own cards, the dots
        rule.waitUntil(10_000) { rule.onAllNodesWithText("The prayer place's cards, as before").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodesWithContentDescription("Dubai, place 1 of 2").fetchSemanticsNodes().isNotEmpty())
        rule.waitUntil(10_000) { w.confidence(0) != null }
        shot("places_1_prayer_place")

        // a swipe away: Abu Dhabi's own weather, its time, its own prayer times among the hours
        rule.runOnUiThread { scope!!.launch { w.pager.scrollToPage(1) } }
        rule.waitUntil(10_000) { w.reading(1) != null && rule.onAllNodesWithText("Local time", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val r = w.reading(1)!!
        assertEquals(ZoneId.of("Asia/Dubai"), r.zone)
        assertTrue("its own prayer times", r.prayers.size >= 10)
        assertTrue(rule.onAllNodesWithContentDescription("Abu Dhabi, place 2 of 2").fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText("those of Abu Dhabi", substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.waitUntil(10_000) { w.confidence(1) != null }
        shot("places_2_added_place")

        // the places: the prayer place first, the added one after it, the search to add more
        rule.runOnUiThread { w.managing = true }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Add a city or town").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodesWithContentDescription("Remove Abu Dhabi").fetchSemanticsNodes().isNotEmpty())
        // (The sheet is a window of its own, which the picture of the activity's window does not hold: its words are checked above.)
        PlaceForecasts.network = true
    }
}
