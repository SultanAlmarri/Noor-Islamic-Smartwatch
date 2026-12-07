package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.noor.prayer.WatchConfig
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.update.UpdateScreen
import com.noor.wear.update.UpdateView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 0.35: the watch's update screen in each of its states, in English and Arabic, to `build/screenshots/update_*.png`
 * (software renders of a round 450 px watch, not a watch), with its one button where there is something to do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class UpdateScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyStateInEnglishAndArabic() {
        var config by mutableStateOf<WatchConfig?>(TestConfigs.dubai("en"))
        var view by mutableStateOf(UpdateView.CONSENT)
        rule.setContent { NoorWearTheme(config) { t -> NoorScaffold { androidx.compose.runtime.key(view, config) { UpdateScreen(view, "0.35.0", t) {} } } } }
        val buttons = mapOf(
            UpdateView.CONSENT to ("Allow" to "سماح"), UpdateView.READY to ("Install" to "تثبيت"), UpdateView.FAILED to ("Try again" to "أعد المحاولة"),
        )
        for (lang in listOf("en", "ar")) {
            config = TestConfigs.dubai(lang)
            for (v in UpdateView.entries) {
                view = v
                rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
                buttons[v]?.let { (en, ar) -> rule.onNodeWithText(if (lang == "ar") ar else en).assertExists() }
                Shots.save(Shots.drawView(rule.activity.window.decorView), "update_${lang}_${v.name.lowercase()}")
            }
        }
    }
}
