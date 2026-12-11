package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.GazPlace
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.LocationScreen
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Bug hunt, 11 December 2026) The watch's place search in Arabic: each result's region was written in English under
 * the Arabic name ("البرشاء" over "Dubai", "الدوحة" over "Baladiyat ad Dawhah"), though the offline list holds the
 * region's Arabic name for about three places in four (GazPlace.admin1NameAr, since 0.35), and the phone's search
 * writes it. In Arabic the region is written in Arabic where it is known, in English where it is not; in English, as before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class LocationResultsArabicTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theRegionIsWrittenInTheWatchsLanguage() {
        val results = listOf(
            GazPlace(1, "Al Barsha", "البرشاء", GeoPoint(25.11, 55.20), "AE", "03", "Dubai", 50_000, "Asia/Dubai", admin1NameAr = "دبي"),
            GazPlace(2, "Doha", "الدوحة", GeoPoint(25.29, 51.53), "QA", "01", "Baladiyat ad Dawhah", 344_939, "Asia/Qatar", admin1NameAr = "بلدية الدوحة"),
            // No Arabic name for the region: its Latin one, as the phone does.
            GazPlace(3, "Smallville", null, GeoPoint(40.0, -90.0), "US", "IL", "Illinois", 16_000, "America/Chicago"),
        )
        var language by androidx.compose.runtime.mutableStateOf("ar")
        rule.setContent { NoorWearTheme(TestConfigs.dubai(language)) { t -> LocationScreen(t, LocateStatus.Idle, results, false, {}, {}, {}) } }
        rule.waitForIdle()
        fun show(name: String) = rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name, substring = true))
        show("البرشاء")
        assertTrue("the region in English under an Arabic name: Dubai", !has("Dubai"))
        show("الدوحة")
        assertTrue("the region in Arabic", has("بلدية الدوحة") && !has("Baladiyat ad Dawhah"))
        show("Smallville")
        assertTrue("a region with no Arabic name keeps its Latin one", has("Illinois"))
        language = "en"
        rule.waitForIdle()
        show("Doha")
        assertTrue("English: the region in English", has("Baladiyat ad Dawhah") && !has("بلدية الدوحة"))
    }
}
