package com.noor.app.ui.onboarding

import android.Manifest
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * (Journeys, 25 December 2026) "Turn on the Adhan", and notifications refused: the welcome went on to exact alarms with
 * "Without it, it may come late", while no alert could sound at all (seen on the emulator; the Adhan tab says so). It
 * now says that, one thing at a time, and follows what Android really allows when the user comes back from its settings.
 * One test method: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class WelcomeNotificationsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val notifications = Manifest.permission.POST_NOTIFICATIONS

    /** Android: the location always allowed, notifications as [allow] says, its own pages opened and noted in [page]. */
    private val android = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var allow = false; var asked = 0; var page: String? = null
        override val activityResultRegistry: ActivityResultRegistry get() = this
        @Suppress("UNCHECKED_CAST")
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            when (input) {
                is Array<*> -> dispatchResult(requestCode, (input as Array<String>).associateWith { true } as O)
                is String -> { asked++; if (allow) shadowOf(app).grantPermissions(notifications); dispatchResult(requestCode, allow as O) }
                is Intent -> page = input.action
            }
        }
    }

    private val off = "Notifications are off for Minhad: no alert can sound."
    private val late = "The Adhan, on the minute"
    private var fresh by mutableIntStateOf(0)
    private var finished = 0

    private fun settle(ms: Long = 1700) {
        for (i in 0 until 10) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
        rule.mainClock.advanceTimeBy(ms); rule.waitForIdle()
    }
    private fun until(what: String, ok: () -> Boolean) {
        for (i in 0 until 200) { if (ok()) return; settle(60) }
        throw AssertionError("never: $what")
    }
    private fun shown(text: String) = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String) { until("\"$text\"") { shown(text) }; rule.onAllNodes(hasText(text)).onFirst().performClick(); settle() }
    private fun alertsOn() = runBlocking { app.container.settings.current() }.alerts.enabled
    private fun says(notificationsOff: Boolean, exact: Boolean) {
        assertEquals("\"$off\"", notificationsOff, shown(off))
        assertEquals("\"$late\"", exact, shown(late))
    }
    /** From a new welcome to the Adhan turned on, with nothing allowed. */
    private fun adhanRefused(exactAllowed: Boolean) {
        shadowOf(app).denyPermissions(notifications)
        ShadowAlarmManager.setCanScheduleExactAlarms(exactAllowed)
        android.allow = false; finished = 0
        rule.runOnUiThread { fresh++ }; settle()
        click("Continue"); click("Use my location"); settle(3500)
        click("Turn on the Adhan")
    }

    @Test fun notificationsRefusedIsSaidAndFollowsAndroid() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android, LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) { key(fresh) { OnboardingScreen(PaddingValues(top = 28.dp, bottom = 16.dp), onChooseCity = {}, onFinished = { finished++ }) } }
            }
        }

        // Neither allowed: the one that silences everything is said, alone.
        adhanRefused(exactAllowed = false)
        says(notificationsOff = true, exact = false)
        assertEquals("the welcome waits for an answer", 0, finished)
        // Asked again and refused again: the same words, still true.
        val before = android.asked
        click("Turn on notifications")
        assertEquals("Android is asked again", before + 1, android.asked)
        says(notificationsOff = true, exact = false)
        // Allowed in Android's settings, and back: that line goes, and what is still missing is said.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        shadowOf(app).grantPermissions(notifications)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle()
        says(notificationsOff = false, exact = true)
        assertEquals(0, finished)
        click("Allow exact alarms")
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.page)

        // Notifications the only thing missing, allowed at the second asking: nothing is left to say.
        adhanRefused(exactAllowed = true)
        says(notificationsOff = true, exact = false)
        android.allow = true
        click("Turn on notifications")
        until("the welcome done") { finished == 1 }
        assertTrue("the Adhan is on", alertsOn())

        // "Not now" there: the welcome ends, and the Adhan stays on for the day notifications are allowed.
        adhanRefused(exactAllowed = false)
        says(notificationsOff = true, exact = false)
        click("Not now")
        until("the welcome done") { finished == 1 }
        assertTrue("the Adhan stays on", alertsOn())
    }
}
