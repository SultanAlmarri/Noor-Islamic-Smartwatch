package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchWeather
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchState
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Progress
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsScreen
import com.noor.wear.ui.SettingsUi
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import com.noor.wear.weather.WeatherWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (Bug hunt, 22 December 2026) The watch in the languages other than English and Arabic: three places chose between the
 * Arabic and the English text only, so an Urdu watch showed Latin letters and a German one English words.
 * - Settings: the authority's name in English ("Dubai — IACAD (Dulook DXB)") on an Urdu watch. Now as on the phone: its
 *   Arabic name, with its place in Urdu.
 * - Tasbih: the phrase in Latin letters ("SubhanAllah") on an Urdu watch, and the English meaning under it ("Glory be
 *   to Allah") in German, Russian... Now the Arabic in Urdu; the meaning, English only, only in English.
 * - Weather: the place in English ("Dubai") on an Urdu watch. Now the place's own name in the watch's language.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WatchOtherLanguagesTextTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val latin = Regex("[A-Za-z]")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } }

    private fun config(lang: String): WatchConfig = TestConfigs.dubai(lang).copy(placeNames = mapOf("ur" to "دبئی", "de" to "Dubai"))

    @Test fun theWatchSpeaksItsLanguageOnEveryPage() {
        var screen by mutableStateOf<(@androidx.compose.runtime.Composable () -> Unit)?>(null)
        rule.setContent { screen?.invoke() }

        // Settings, Urdu: the authority's own (Arabic) name with Dubai in Urdu; no Latin letter but the version's.
        val ur = config("ur")
        val ui = SettingsUi(WatchState(ur, ConfigSource.PHONE, null, true, System.currentTimeMillis() - 60_000L), PhoneLink.Phone.CONNECTED, Progress.IDLE, "0.18.0")
        screen = { NoorWearTheme(ur) { t -> SettingsScreen(ui, t, SettingsActions()) } }
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("0.18.0", substring = true))
        val footnote = texts().first { it.contains("0.18.0") }
        assertFalse("Urdu settings: the authority in Latin letters: $footnote", latin.containsMatchIn(footnote))
        assertTrue("Urdu settings: the authority with Dubai in Urdu: $footnote", footnote.contains("دبئی"))

        // Tasbih, Urdu: the Arabic words, not their Latin spelling.
        val today = LocalDate.of(2026, 11, 5)
        val state = TasbihState(preset = TasbihPreset.AFTER_PRAYER, stepIndex = 0, count = 20, day = today, today = 120, lifetime = 500)
        screen = { NoorWearTheme(ur) { t -> NoorScaffold { TasbihScreen(state, t, TasbihControls(today = { today })) } } }
        rule.waitForIdle()
        assertTrue("Urdu tasbih: the Arabic words", has("سبحان الله"))
        assertFalse("Urdu tasbih: Latin letters: ${texts()}", texts().any { latin.containsMatchIn(it) })

        // Tasbih, German: no English meaning under the words.
        val de = config("de")
        screen = { NoorWearTheme(de) { t -> NoorScaffold { TasbihScreen(state, t, TasbihControls(today = { today })) } } }
        rule.waitForIdle()
        assertFalse("German tasbih: the English meaning", has("Glory be to Allah"))
        // English keeps both.
        val en = config("en")
        screen = { NoorWearTheme(en) { t -> NoorScaffold { TasbihScreen(state, t, TasbihControls(today = { today })) } } }
        rule.waitForIdle()
        assertTrue("English tasbih", has("SubhanAllah") && has("Glory be to Allah"))

        // Weather, Urdu: the place in Urdu.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val w = WatchWeather(true, fetchedAt = 1L, sentAt = 1L, placeEn = "Dubai", placeAr = "دبي")
        assertEquals("دبئی", WeatherWords(context, ur, w).place)
        assertEquals("دبي", WeatherWords(context, config("ar"), w).place)
        assertEquals("Dubai", WeatherWords(context, en, w).place)
    }

    /**
     * (25 December 2026) One spelling on the watch too: the phone and the watch's own list send a place in the letters of a
     * map maker ("Al Buraymī"); it is shown in plain ones, over the prayers and over the weather.
     */
    @Test fun aPlaceIsSpeltTheSameOverThePrayersAndTheWeather() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        for (tag in listOf("en", "de")) for (names in listOf(emptyMap(), mapOf("en" to "Al Buraymī"))) {
            val c = config(tag).copy(placeEn = "Al Buraymī", placeAr = "البريمي", countryCode = "OM", placeNames = names)
            val w = WatchWeather(true, fetchedAt = 1L, sentAt = 1L, placeEn = "Al Buraymī", placeAr = c.placeAr)
            assertEquals("Al Buraymi", c.place(if (tag == "de") com.noor.prayer.text.Langs.DE else com.noor.prayer.text.Langs.EN))
            assertEquals("Al Buraymi", WeatherWords(context, c, w).place)
        }
        // A French watch keeps French accents, over both.
        val c = config("fr").copy(placeEn = "Azemmoûr", placeAr = "أزمور", countryCode = "MA", placeNames = mapOf("en" to "Azemmour"))
        assertEquals("Azemmoûr", c.place(com.noor.prayer.text.Langs.FR)); assertEquals("Azemmour", c.place(com.noor.prayer.text.Langs.DE))
        assertEquals("Azemmoûr", WeatherWords(context, c, WatchWeather(true, fetchedAt = 1L, sentAt = 1L, placeEn = "Azemmoûr", placeAr = c.placeAr)).place)
    }
}
