package com.noor.app

import android.content.res.Configuration
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.settings.WidgetsScreen
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
 * (Night hunt, 25 December 2026) Settings → Widgets says when Android refuses exact alarms (the widgets may then change
 * their minute late), with the way to allow them. Until then only a widget's own page said it, on its last tab. In every
 * language; gone on coming back from Android's page with them allowed; never there while they are allowed.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetsExactAlarmsTest {
    // (25 December 2026) The page's work comes back to the main thread, as on a phone and as in [WidgetsPageWordsTest].
    // Once on GitHub's machines (51774062784) the note was there but "not displayed"; that it was work on a background
    // thread that changed the page at that moment is a guess, not proven.
    private val effects = kotlinx.coroutines.test.StandardTestDispatcher()
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(effects)
    private fun settle() {
        for (i in 0 until 8) { shadowOf(android.os.Looper.getMainLooper()).idle(); effects.scheduler.runCurrent(); rule.waitForIdle(); Thread.sleep(4) }
        rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
    }

    @After fun restore() { ShadowAlarmManager.setCanScheduleExactAlarms(true) }

    @Test fun thePageSaysWhenExactAlarmsAreRefused() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb") }
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        fun config(tag: String) = Configuration(app.resources.configuration).apply { setLocale(Locale(tag)) }
        val lang = mutableStateOf("en")
        rule.setContent {
            val conf = config(lang.value)
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalConfiguration provides conf,
                LocalContext provides rule.activity.createConfigurationContext(conf),
                LocalLayoutDirection provides if (conf.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(ThemeMode.DARK) { key(lang.value) { WidgetsScreen(PaddingValues()) {} } }
            }
        }
        for (l in Langs.shipped) {
            lang.value = l.tag
            settle()
            val words = app.createConfigurationContext(config(l.tag))
            // At the top, in sight without a scroll.
            rule.onNodeWithText(words.getString(R.string.w035_exact_note)).assertIsDisplayed()
            rule.onNodeWithText(words.getString(R.string.adhan_action_exact)).assertIsDisplayed()
        }
        lang.value = "en"
        settle()
        val note = app.getString(R.string.w035_exact_note)
        val allow = app.getString(R.string.adhan_action_exact)
        // The way: Android's own page, for Minhad.
        while (shadowOf(app).nextStartedActivity != null) Unit
        rule.onNodeWithText(allow).performClick()
        settle()
        val asked = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, asked?.action)
        assertEquals("package:" + app.packageName, asked?.dataString)
        // Back with them still refused: still said. Back with them allowed: gone.
        for ((granted, seen) in listOf(false to 1, true to 0)) {
            rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ShadowAlarmManager.setCanScheduleExactAlarms(granted)
            rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            settle()
            assertEquals("allowed: $granted", seen, rule.onAllNodesWithText(note).fetchSemanticsNodes().size)
            assertEquals("allowed: $granted", seen, rule.onAllNodesWithText(allow).fetchSemanticsNodes().size)
        }
    }
}
