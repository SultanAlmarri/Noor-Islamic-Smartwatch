package com.noor.app.ui.settings

import android.content.res.Configuration
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.LinkAnnotation
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.design.RenderHarness
import com.noor.app.design.drawnLayout
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.calendar.evidence
import com.noor.prayer.dua.DuaItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (25 December 2026) HadeethEnc's terms (https://hadeethenc.com/en/api-docs) ask to "clearly credit HadeethEnc.com as the source"
 * of its translations, which the ringing screen shows: the Acknowledgements name it in all 11 languages, with every translator
 * whose English stands under a hadith on that language's screens. Nothing there opens a page outside the app (the owner's rule).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1900dp-xhdpi")
class HadithCreditTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSourceOfTheTranslationsIsNamed() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule)
        val turn = mutableIntStateOf(0)
        h.screen = { pad -> key(turn.intValue) { SettingsScreen(pad, {}) } }
        h.start()
        fun settle() {
            repeat(4) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
            rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        }
        val shown = (DuaItem.entries.flatMap { it.evidence } + IslamicEvent.entries.flatMap { it.evidence }).filter { it.english != null }
        val wrong = mutableListOf<String>()
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            h.language = l; turn.intValue++; settle()
            val words = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) })
            for (row in listOf(R.string.about_title, R.string.credits_title)) {
                val node = rule.onAllNodes(hasText(words.getString(row)) and hasClickAction()).onFirst()
                node.performScrollTo(); node.performSemanticsAction(SemanticsActions.OnClick); settle()
            }
            val nodes = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
            val texts = nodes.flatMap { it.config[SemanticsProperties.Text] }
            assertTrue("$l: the page is open", texts.any { "SIL Open Font License" in it.text })
            if (texts.none { "HadeethEnc.com" in it.text }) wrong += "$l: HadeethEnc.com is not named"
            // (Arabic screens show the hadith itself, no translation: no translator to name.)
            if (l != "ar") for (name in shown.mapNotNull { it.translator?.name(l) }.distinct()) if (texts.none { name in it.text }) wrong += "$l: $name is not named"
            for (t in texts) if (t.getLinkAnnotations(0, t.length).any { it.item is LinkAnnotation.Url }) wrong += "$l: a link in \"${t.text}\""
            // (On the Arabic and Urdu page too a © stands before the name it belongs to, as its owner writes it: "The Android Open
            // Source Project ©" was drawn there.)
            for (n in nodes) {
                val laid = n.drawnLayout() ?: continue
                val t = laid.layoutInput.text.text
                for (i in t.indices) if (t[i] == '©') {
                    val next = (i + 1 until t.length).first { t[it].isLetter() }
                    // (Before a name in Latin letters it is on the left; before one in Arabic letters, on the right.)
                    val leftOfIt = laid.getBoundingBox(i).center.x < laid.getBoundingBox(next).center.x
                    val latin = Character.getDirectionality(t[next]) == Character.DIRECTIONALITY_LEFT_TO_RIGHT
                    if (laid.getLineForOffset(i) == laid.getLineForOffset(next) && leftOfIt != latin)
                        wrong += "$l: © after its name: \"${t.substring(i, minOf(t.length, i + 34))}\""
                }
            }
            h.shot("credits_hadith_$l")
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
