package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.noor.prayer.GeoPoint
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.text.Langs
import com.noor.prayer.geo.GazPlace
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.LocationScreen
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.TasbihOptionsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 0.37 (bug hunt, 25 December 2026): two of the watch's lists still knew English and Arabic only. The counter itself was put
 * right on 22 December (WatchOtherLanguagesTextTest), its options page was not: on an Urdu watch it named the phrases
 * "SubhanAllah" and explained them "Glory be to Allah · ×33", and in every other language but Arabic the explanation was
 * English. And a town found by search had its Arabic name on an Urdu watch, over its region in Latin letters.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class OtherLanguagesListsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val latin = Regex("[A-Za-z]")
    private fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }

    @Test fun theTasbihsOptionsSpeakTheWatchsLanguage() {
        var language by mutableStateOf("en")
        val day = LocalDate.of(2026, 11, 5)
        rule.setContent { key(language) { NoorWearTheme(TestConfigs.dubai(language)) { t -> TasbihOptionsScreen(TasbihState(day = day, today = 120, lifetime = 500), t, true, day, {}, {}, {}) } } }
        val wrong = mutableListOf<String>()
        for (l in Langs.shipped) {
            language = l.tag
            rule.waitForIdle()
            val all = linkedSetOf<String>()
            for (i in 0..TasbihPreset.entries.size + 1) { rule.onNode(hasScrollToIndexAction()).performScrollToIndex(i); rule.waitForIdle(); all += texts() }
            val meanings = TasbihPreset.entries.mapNotNull { it.steps.first().dhikr }.filter { d -> all.any { d.en in it } }
            if (l == Langs.EN) assertTrue("English keeps the meanings: $all", meanings.size == TasbihPreset.entries.size - 1 || meanings.size == 7)
            else if (meanings.isNotEmpty()) wrong += "${l.tag}: English meanings: ${meanings.map { it.en }}"
            if (l == Langs.AR || l == Langs.UR) all.filter { latin.containsMatchIn(it) }.let { if (it.isNotEmpty()) wrong += "${l.tag}: Latin letters: $it" }
            // How many times is still said, in every language.
            for (n in listOf("33", "100")) if (all.none { n in it }) wrong += "${l.tag}: nothing says $n: $all"
        }
        assertEquals(wrong.joinToString("\n") + "\n", 0, wrong.size)
    }

    @Test fun aFoundTownsRegionIsInArabicLettersOnAnUrduWatchToo() {
        val results = listOf(GazPlace(1, "Al Barsha", "البرشاء", GeoPoint(25.11, 55.20), "AE", "03", "Dubai", 50_000, "Asia/Dubai", admin1NameAr = "دبي"))
        rule.setContent { NoorWearTheme(TestConfigs.dubai("ur")) { t -> LocationScreen(t, LocateStatus.Idle, results, false, {}, {}, {}) } }
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("البرشاء", substring = true))
        rule.waitForIdle()
        val said = texts()
        assertTrue("the town by its Arabic name: $said", said.any { "البرشاء" in it })
        assertTrue("its region in Latin letters: $said", said.none { it == "Dubai" })
    }
}
