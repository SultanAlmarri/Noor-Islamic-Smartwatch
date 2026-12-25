package com.noor.app.ui.location

import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.R
import com.noor.app.design.RenderHarness
import com.noor.prayer.text.Langs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) What can be typed into the place search is written in its field, whole in every language on a small
 * phone (360 dp) at the usual text size: German, Spanish, French and Malay ended in "…" ("Stadt, Gebiet, Adresse oder Koord…").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class SearchHintWholeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theHintIsWhole() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication()
        val h = RenderHarness(rule)
        h.screen = { pad -> key(h.language) { LocationScreen(pad, {}) } }
        h.start()
        val cut = Langs.all.filter { it.offered }.mapNotNull { lang ->
            h.language = lang.tag
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            val config = android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(lang.tag)) }
            val hint = app.createConfigurationContext(config).getString(R.string.loc_search_hint)
            val node = rule.onAllNodes(hasText(hint), useUnmergedTree = true).fetchSemanticsNodes().single { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null && it.config.getOrNull(SemanticsActions.SetText) == null }
            val laid = ArrayList<TextLayoutResult>().also { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(it) }.single()
            val room = laid.layoutInput.constraints.maxWidth; val needs = laid.multiParagraph.intrinsics.maxIntrinsicWidth
            println("search hint ${lang.tag}: needs ${needs.toInt()} of $room px: $hint")
            "${lang.tag}: $hint".takeIf { needs > room }
        }
        assertEquals("cut", emptyList<String>(), cut)
    }
}
