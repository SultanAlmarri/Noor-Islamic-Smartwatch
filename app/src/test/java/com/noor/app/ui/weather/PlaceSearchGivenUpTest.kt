package com.noor.app.ui.weather

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.Numerals
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.data.WorldStore
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.weather.PlaceForecasts
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

/**
 * (25 December 2026) The weather's places, "Add a city or town": a letter typed gives up the search before it, and that
 * one then wrote "nothing found": the places already listed went while the next search was still at work (and for good
 * where it ended after it). A slow phone is made here by holding the turn of the store the places are read from.
 * One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1800dp-xhdpi")
class PlaceSearchGivenUpTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle() {
        for (i in 0 until 12) { shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(40); rule.waitForIdle(); Thread.sleep(8) }
    }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 200) { if (ok()) return; settle() }
        throw AssertionError("never: $what")
    }
    private fun listed() = rule.onAllNodesWithText("Abu Dhabi").fetchSemanticsNodes().isNotEmpty()
    private fun type(text: String) { rule.onNode(hasSetTextAction()).performTextInput(text); settle() }

    @Test fun whatIsListedStaysWhileTheNextSearchIsAtWork() {
        PlaceForecasts.network = false
        val now = Instant.ofEpochSecond(1796785632L)
        val dubai = ResolvedPlace(GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai"), "Dubai", "دبي", false, "AE", "AE-DU", null)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        var places: WxPlaces? = null
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                val w = rememberWxPlaces(on = true, open = true, place = dubai, settings = AppSettings(), now = now)
                places = w
                Column(Modifier.fillMaxSize()) { PlacesPager(w, units, now, now) { Text("cards") } }
            }
        }
        until("the page") { places != null }
        rule.runOnUiThread { places!!.managing = true }
        until("the search") { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        type("abu dh"); until("Abu Dhabi listed") { listed() }

        // From here the list has to be read again, and somebody else has the turn.
        val world = (RuntimeEnvironment.getApplication() as NoorApplication).container.world
        fun field(name: String) = WorldStore::class.java.getDeclaredField(name).apply { isAccessible = true }
        val turn = field("lock").get(world) as Mutex
        until("the turn free") { turn.tryLock() }
        val stays = try {
            field("world").set(world, null)
            type("a"); type("b")
            listed()
        } finally { turn.unlock() }
        until("the search after it") { listed() }
        PlaceForecasts.network = true
        assertTrue("Abu Dhabi stays listed while \"abu dhab\" is looked for", stays)
    }
}
