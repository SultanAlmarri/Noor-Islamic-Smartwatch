package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.notify.LivePromotion
import com.noor.app.ui.settings.LiveSetup
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.settings.StatusBarPicture
import com.noor.app.ui.settings.StatusBarPictureClock
import com.noor.app.ui.settings.StatusBarSetupPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.27, the owner) Settings → the notification bar: the countdown-in-the-status-bar switch with its picture (the top of
 * a phone's screen with the countdown beside the clock), and the page of steps it opens, as a Samsung on Android 16
 * shows it before anything is done, half done and done, and as another phone shows it with Android's switch off. In
 * English and Arabic, light and dark, Western and Arabic-Indic digits: build/design/status027_*.png. Software renders
 * (Android 14 in Robolectric: the page is given what Android 16 would report, [LiveSetup]), not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-xxhdpi")
class StatusBarSetupDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun statusBarPictureAndSteps() {
        val h = RenderHarness(rule)
        StatusBarPictureClock.now = { RenderHarness.at(15, 58).plusSeconds(37) }
        h.start()
        // What Minhad reads, and how many steps it counts as left.
        val fresh = LiveSetup(36, allowed = true, samsung = true, developer = false, seen = LivePromotion.State.PROMOTED)
        assertEquals(1, fresh.todo)
        assertEquals(0, fresh.copy(developer = true).todo)
        assertEquals(1, LiveSetup(36, allowed = false, samsung = false, developer = false, seen = null).todo)
        assertEquals(0, LiveSetup(34, allowed = false, samsung = true, developer = false, seen = null).todo)
        val cases = listOf(
            "samsung_start" to fresh.copy(allowed = false, seen = null),
            "samsung_dev_off" to fresh,
            "samsung_done" to fresh.copy(developer = true),
            "pixel_blocked" to LiveSetup(36, allowed = false, samsung = false, developer = false, seen = null),
            "pixel_done" to LiveSetup(36, allowed = true, samsung = false, developer = false, seen = LivePromotion.State.PROMOTED),
            "refused" to LiveSetup(36, allowed = true, samsung = false, developer = true, seen = LivePromotion.State.REFUSED),
        )
        for ((lang, ar) in listOf("en" to false, "ar" to true)) for (theme in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            h.arabic = ar; h.theme = theme
            h.settings = RenderHarness.DUBAI.copy(numerals = if (ar) Numerals.ARABIC_INDIC else Numerals.WESTERN)
            val t = if (theme == ThemeMode.DARK) "dark" else "light"
            // The switch's row with its picture, as on the notification bar's page (Android 16 shows it there).
            h.screen = { pad ->
                Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SettingsSection(stringResource(R.string.status_chip_group)) {
                        SettingsSwitch(Icons.Rounded.Timer, stringResource(R.string.status_chip_setting), stringResource(R.string.status_chip_desc), true) {}
                        StatusBarPicture(h.settings, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
                    }
                }
            }
            h.shot("status027_row_${lang}_$t")
            for ((name, setup) in cases) {
                if (theme == ThemeMode.LIGHT && name !in listOf("samsung_start", "samsung_done")) continue
                h.screen = { pad -> StatusBarSetupPage(h.settings, pad, {}, forced = setup) }
                h.shot("status027_steps_${name}_${lang}_$t")
            }
        }
    }
}
