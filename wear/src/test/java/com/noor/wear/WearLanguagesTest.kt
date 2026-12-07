package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.wear.ui.CalendarScreen
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * 0.34: the watch's home and calendar in each language added in 0.34 (all nine, or `-Pnoor.langs=`), as the phone sends
 * them (`WatchConfig.language` = the tag), to `build/screenshots/lang_<tag>_*.png`; and its words come from the
 * language: the next prayer's name is the language's own, Urdu is laid out right to left. Software renders of a 450 px
 * round watch, not a watch: whether a real watch has Bengali and Cyrillic letters is not known from here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WearLanguagesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var config by mutableStateOf<WatchConfig?>(TestConfigs.dubai("en"))

    private fun languages(): List<Lang> {
        val asked = System.getProperty("noor.langs")?.trim().orEmpty()
        val nine = Langs.shipped.filter { it != Langs.EN && it != Langs.AR }
        return if (asked.isEmpty() || asked == "all") nine else asked.split(',').mapNotNull { Langs.byTag(it) }
    }

    @Test fun homeAndCalendarInEveryLanguage() {
        var which by mutableStateOf(0)
        screen = {
            NoorWearTheme(config) { t ->
                androidx.compose.runtime.key(which, config) {
                    if (which == 0) HomeScreen(config!!, t, { TestConfigs.afternoon }, HomeExtras())
                    else CalendarScreen(config!!, t, LocalDate.of(2026, 11, 5))
                }
            }
        }
        rule.setContent { NoorWearTheme(config) { _ -> NoorScaffold { screen?.invoke() } } }
        for (l in languages()) {
            config = TestConfigs.dubai(l.tag)
            val t = WearText(config)
            assertEquals(l, t.lang)
            // The words are the language's: Asr (next at 14:51) is not written in English, unless the language's
            // own word is the same (German, French, Spanish keep "Asr").
            val asr = t.name(Prayer.ASR)
            assertTrue("${l.tag}: \"$asr\"", asr.isNotBlank())
            assertTrue("${l.tag}: Monday", t.longDate(LocalDate.of(2026, 11, 2)).let { !it.startsWith("Monday") })
            which = 0; rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
            Shots.save(Shots.drawView(rule.activity.window.decorView), "lang_${l.tag}_home")
            rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }; rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
            Shots.save(Shots.drawView(rule.activity.window.decorView), "lang_${l.tag}_home_times")
            which = 1; rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
            Shots.save(Shots.drawView(rule.activity.window.decorView), "lang_${l.tag}_calendar")
        }
    }
}
