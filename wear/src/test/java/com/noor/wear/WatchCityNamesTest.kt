package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.noor.prayer.LocalSetup
import com.noor.prayer.Places
import com.noor.prayer.SetupPlace
import com.noor.prayer.text.Langs
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.LocationScreen
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * (21 December 2026) The watch's own city list, used without the phone, named every city in English or Arabic only
 * ("Dubai" on an Urdu or a Russian watch). It names them as the phone does, from the same names ([Places]: Urdu
 * Wikipedia's titles, Wikidata's labels), in all 11 languages, with no Latin letter in Arabic or Urdu; and the city
 * chosen keeps its names through the watch's own setup, so the watch's screens name it in its language too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WatchCityNamesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val latin = Regex("[A-Za-z]")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theCitiesAreNamedInTheWatchsLanguage() {
        // Every city, in Arabic and Urdu: no Latin letter.
        for (c in Places.ALL) for (l in listOf(Langs.AR, Langs.UR))
            assertFalse("${c.id} in ${l.tag}: ${c.nameIn(l)}", latin.containsMatchIn(c.nameIn(l)))

        val expected = mapOf(
            "en" to ("Dubai" to "Cairo"), "ar" to ("دبي" to "القاهرة"), "ur" to ("دبئی" to "قاہرہ"),
            "de" to ("Dubai" to "Kairo"), "es" to ("Dubái" to "El Cairo"), "fr" to ("Dubaï" to "Le Caire"),
            "in" to ("Dubai" to "Kairo"), "ms" to ("Dubai" to "Kaherah"), "ru" to ("Дубай" to "Каир"),
            "tr" to ("Dubai" to "Kahire"), "bn" to ("দুবাই" to "কায়রো"),
        )
        var language by androidx.compose.runtime.mutableStateOf("en")
        var picked: SetupPlace? = null
        rule.setContent { NoorWearTheme(TestConfigs.dubai(language)) { t -> LocationScreen(t, LocateStatus.Idle, null, false, {}, {}, { picked = it }) } }
        for ((tag, names) in expected) {
            language = tag
            rule.waitForIdle()
            val list = rule.onNode(hasScrollToIndexAction())
            for (name in listOf(names.first, names.second)) {
                list.performScrollToNode(hasText(name, substring = true))
                assertTrue("$tag: «$name» in the list", has(name))
            }
            if (tag == "ar" || tag == "ur") assertFalse("$tag: «Cairo» in Latin", has("Cairo"))
        }

        // Chosen on an Urdu watch: the place keeps its names through the watch's own setup (saved, read back).
        language = "ur"
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("دبئی", substring = true))
        rule.onAllNodesWithText("دبئی", substring = true, useUnmergedTree = false)[0].performClick()
        rule.waitForIdle()
        val p = picked!!
        assertEquals("Dubai", p.nameEn)
        val saved = LocalSetup.decode(LocalSetup(place = p, language = "ur").encode())!!
        val config = saved.toConfig(0L, ZoneId.of("Asia/Dubai"), false) { null }!!
        assertEquals("دبئی", config.place(Langs.UR))
        assertEquals("Дубай", config.place(Langs.RU))
        assertEquals("دبي", config.place(Langs.AR))
        assertEquals("Dubai", config.place(Langs.EN))
    }
}
