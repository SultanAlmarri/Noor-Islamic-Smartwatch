package com.noor.app.ui.settings

import android.content.res.Configuration
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.app.ui.dua.DuaScreen
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TimetableScreen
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
 * (Journeys, 25 December 2026) No word is cut, nor broken without a hyphen, on Settings and its pages, the timetable's
 * switch and the times of du'a, on a 360 dp phone in the 11 languages. Android breaks a word that is wider than its place
 * wherever the line ends: "Countdown-Benachrichtig / ung" (Settings, German), "Григорианск / ий" (the timetable's switch),
 * "Дуа постящего / ся" (the times of the year, large text).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class WholeWordsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun noWordIsBroken() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        val turn = mutableIntStateOf(0)
        var page: @Composable (PaddingValues) -> Unit = {}
        h.screen = { pad -> key(turn.intValue) { page(pad) } }
        h.start()
        fun settle() {
            repeat(4) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
            rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        }
        fun open(p: @Composable (PaddingValues) -> Unit) { page = p; turn.intValue++; settle() }
        fun settings(row: Int?) {
            open { SettingsScreen(it, {}) }
            if (row == null) return
            val word = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(h.language ?: "en")) }).getString(row)
            rule.onAllNodes(hasText(word) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            settle()
        }
        val pages = mapOf<String, () -> Unit>(
            "settings" to { settings(null) },
            "settings, times" to { settings(R.string.settings_calculation) },
            "settings, countdown" to { settings(R.string.status_setting) },
            "settings, language" to { settings(R.string.settings_language) },
            "home screen" to { open { SceneryScreen(it, {}) } },
            "timetable" to { open { TimetableScreen(it, TableMonth.parse("2026-12"), onBack = {}) } },
            "du'a" to { open { DuaScreen(it, onBack = {}) } },
        )
        val wrong = mutableListOf<String>()
        var seen = 0
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f, 2f)) {
            h.language = l; h.fontScale = scale
            for ((name, go) in pages) {
                // (At 2.0 the times of du'a alone: the others are measured at the sizes most people use.)
                if (scale == 2f && name != "du'a") continue
                go()
                val n = look("$l ${(scale * 100).toInt()} $name", wrong)
                assertTrue("$l $name: nothing on the page", n > 5)
                seen += n
            }
        }
        println("words looked at: $seen texts")
        assertEquals("cut or broken inside a word (${wrong.size}):\n" + wrong.take(60).joinToString("\n"), 0, wrong.size)
    }

    private fun look(name: String, wrong: MutableList<String>): Int {
        val texts = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
        rule.runOnUiThread {
            for (n in texts) {
                val laid = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                val l = laid.firstOrNull() ?: continue
                val s = l.layoutInput.text.text
                if ((0 until l.lineCount).any { l.isLineEllipsized(it) } || l.multiParagraph.didExceedMaxLines) wrong += "$name: cut: \"$s\""
                else if ((0 until l.lineCount - 1).any { i -> l.getLineEnd(i).let { e -> e in 1 until s.length && s[e - 1].isLetter() && s[e].isLetter() } }) wrong += "$name: broken: \"$s\""
            }
        }
        return texts.size
    }
}
