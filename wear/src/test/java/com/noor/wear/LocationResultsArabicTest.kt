package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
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

    /** (25 December 2026) A result is spelt as the watch will write it once it is chosen: "Al Buraymi", not the map maker's "Al Buraymī"; so is its region. */
    @Test fun aResultIsSpeltAsItWillBeShown() {
        val results = listOf(
            GazPlace(1, "Al Buraymī", "البريمي", GeoPoint(24.25, 55.79), "OM", "10", "Al Buraymī", 73_670, "Asia/Muscat", admin1NameAr = "البريمي"),
            GazPlace(2, "Azemmoûr", "أزمور", GeoPoint(33.29, -8.34), "MA", "06", "Casablanca-Settat", 36_722, "Africa/Casablanca"),
            GazPlace(3, "Köln", null, GeoPoint(50.93, 6.95), "DE", "07", "Nordrhein-Westfalen", 963_395, "Europe/Berlin"),
        )
        var language by androidx.compose.runtime.mutableStateOf("en")
        val picked = mutableListOf<com.noor.prayer.SetupPlace>()
        rule.setContent { NoorWearTheme(TestConfigs.dubai(language)) { t -> LocationScreen(t, LocateStatus.Idle, results, false, {}, {}, { picked += it }) } }
        for (tag in listOf("en", "de", "fr")) {
            language = tag; rule.waitForIdle()
            val lang = com.noor.prayer.text.Langs.byTag(tag)!!
            for (g in results) {
                val shown = TestConfigs.dubai(tag).copy(placeEn = g.name, placeAr = g.nameAr, countryCode = g.countryCode, placeNames = com.noor.prayer.Places.namesFor(g.name, g.countryCode)).place(lang)
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(shown, substring = true))
                assertTrue("$tag: $shown", has(shown))
                if (shown != g.name) assertTrue("$tag: ${g.name}", !has(g.name))
            }
        }
        // What is chosen and saved keeps the list's own name.
        language = "en"; rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Buraym", substring = true))
        rule.onAllNodesWithText("Buraym", substring = true)[0].performClick()
        org.junit.Assert.assertEquals("Al Buraymī", picked.single().nameEn)
    }
}
