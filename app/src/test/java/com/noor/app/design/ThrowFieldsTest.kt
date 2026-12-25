package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.ui.location.LocationScreen
import com.noor.app.ui.location.TileCache
import com.noor.app.ui.settings.SettingsScreen
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Throwaway: Settings and the location page in every language, to compare before and after byte for byte. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h700dp-xhdpi")
class ThrowFieldsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun draw() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule); var page by mutableStateOf("settings")
        h.screen = { pad -> key(page, h.language, h.fontScale) { if (page == "settings") SettingsScreen(pad, {}) else LocationScreen(pad, {}) } }
        h.start()
        val dir = File("build/screenshots").apply { mkdirs() }
        for (p in listOf("settings", "location")) for (scale in listOf(1f, 1.5f)) for (l in Langs.all.filter { it.offered }) {
            page = p; h.language = l.tag; h.fontScale = scale
            h.shot("throw_field_${p}_${scale}_${l.tag}")
            File("build/design/throw_field_${p}_${scale}_${l.tag}.png").copyTo(File(dir, "throw_field_${p}_${scale}_${l.tag}.png"), overwrite = true)
        }
    }
}
