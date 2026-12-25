package com.noor.app

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.TextFindings
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.settings.WidgetsScreen
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetKind
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) Settings → Widgets breaks no word and cuts none, in the eleven languages, on a 360 dp and a
 * 320 dp phone, with the text at 1.0 and 1.3: German's "Countdown-Ring", "Minhad-Himmel" and "Hidschri-Datum" broke inside a
 * word beside their pictures. With exact alarms refused, so that the note about them is looked at too. TalkBack still hears each
 * name as it is written. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1600dp-xhdpi")
class WidgetsPageWordsTest {
    // (25 December 2026) The widgets' pictures are made beside the main thread and come back to it, as on a phone
    // (WidgetEditorDesignTest and WelcomeDesignTest do the same). By default the page's own work could carry on on that
    // background thread, and so change the page just while the main thread measured it: once in six runs on GitHub's
    // machines "performMeasureAndLayout called during measure layout" (51758471276). [settle] runs it on the main thread.
    private val effects = kotlinx.coroutines.test.StandardTestDispatcher()
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(effects)

    @After fun restore() { ShadowAlarmManager.setCanScheduleExactAlarms(true) }

    private fun settle() {
        for (i in 0 until 8) { shadowOf(android.os.Looper.getMainLooper()).idle(); effects.scheduler.runCurrent(); rule.waitForIdle(); Thread.sleep(4) }
        rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
    }

    @Test fun noWordOfThePageIsBrokenOrCut() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb") }
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        fun config(tag: String, scale: Float) = Configuration(app.resources.configuration).apply { setLocale(Locale(tag)); fontScale = scale }
        var look by mutableStateOf(Triple("en", 360, 1f))
        rule.setContent {
            val conf = config(look.first, look.third)
            val ctx = rule.activity.createConfigurationContext(conf)
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalConfiguration provides conf, LocalContext provides ctx,
                LocalLayoutDirection provides if (conf.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(ctx)) {
                NoorTheme(ThemeMode.DARK) { key(look) { Box(Modifier.width(look.second.dp)) { WidgetsScreen(PaddingValues()) {} } } }
            }
        }
        val wrong = ArrayList<String>()
        for (l in Langs.shipped) for (w in listOf(360, 320)) for (scale in listOf(1f, 1.3f)) {
            look = Triple(l.tag, w, scale)
            settle()
            val name = "${l.tag} $w ${(scale * 100).toInt()}"
            wrong += TextFindings.of(rule, name, w * 2f).filter { "cut short" in it || "broken inside a word" in it || "past the screen" in it }
            val words = app.createConfigurationContext(config(l.tag, scale))
            for (kind in WidgetKind.entries) if (kind != WidgetKind.WEATHER) {
                val said = words.getString(kind.nameRes)
                if (rule.onAllNodesWithText(said).fetchSemanticsNodes().isEmpty()) wrong += "$name: \"$said\" is not said as it is written"
            }
            if (l.tag == "de" || l.tag == "ur" && scale > 1f) TextFindings.save(rule.activity.window.decorView, "build/design/widgets_page_words", name.replace(' ', '_'))
        }
        assertTrue("${wrong.size} on the widgets page:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
