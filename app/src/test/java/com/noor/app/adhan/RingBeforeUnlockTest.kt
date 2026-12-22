package com.noor.app.adhan

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.app.NoorApplication
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.36 alerts review, finding 5) The ringing screen before the first unlock after a restart (Direct Boot). Until 0.35
 * it was not `directBootAware`, so Android could not open it then: Fajr after a Samsung's nightly restart had only the
 * notification's Stop. It may be opened now because it no longer touches the app's settings (in storage Android keeps
 * locked until the first unlock) before the unlock: it reads the alarms' own copy in device-protected storage.
 *
 * Held here: the manifest says so; with the phone locked and the app's parts not started (as on a phone before its
 * first unlock: [NoorApplication.container] then refuses, and any use of it would end the screen), the screen comes up,
 * with Stop, and its clock in the digits of the copy (Arabic-Indic here). What Robolectric cannot show: that Android
 * itself then opens it over the lock screen, and that no library underneath reads locked storage; that needs a phone.
 * One method (one DataStore per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingBeforeUnlockTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    @Test fun theRingingScreenOpensBeforeTheFirstUnlock() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val info = app.packageManager.getActivityInfo(ComponentName(app, AdhanAlertActivity::class.java), PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE)
        assertTrue("the ringing screen is directBootAware", info.directBootAware)

        // What the alarms keep for Direct Boot (AlertStore's copy, in device-protected storage): Makkah, Arabic-Indic digits.
        val copy = WatchConfig(GeoPoint(21.4225, 39.8262, 277.0), "Asia/Riyadh", "Makkah", "مكة", false, Profiles.UMM_AL_QURA.id, null,
            HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "ar", arabicDigits = true, use24h = true, updatedAtEpochMs = 0L)
        // (22 December 2026, on a loaded PC both of these tests failed) The app, started unlocked with no place chosen, re-arms its
        // alerts as it starts and keeps its own (empty) copy; slow, it did so after the copy below was written and took it away,
        // which no phone can do: one is never locked again while it runs. So: locked first, then any re-arming already begun is
        // let finish (they run one at a time, and one begun while locked keeps no copy), and only then is the copy written.
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        kotlinx.coroutines.runBlocking { com.noor.alerts.AlertScheduler.reschedule(app) }
        app.createDeviceProtectedStorageContext().getSharedPreferences("noor_alert_state", Context.MODE_PRIVATE).edit().putString("config", copy.encode()).commit()

        // The phone before its first unlock: locked, and the app's parts not started.
        val started = NoorApplication::class.java.getDeclaredField("started").apply { isAccessible = true }
        val was = started.get(app)
        started.set(app, null)
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        // (Its words in Western digits: only the screen's own clock can show the copy's.)
        sounding(Playing("Time for Fajr", "4:50 · Makkah", System.currentTimeMillis(), prayer = Prayer.FAJR))
        try {
            val screen = ActivityScenario.launch(AdhanAlertActivity::class.java)
            rule.mainClock.autoAdvance = false
            // (The copy is read, and the sky worked out, on other threads: under a loaded build they can take a while, so
            // the screen is given up to ten seconds of real time to come, its clock driven a tenth of a second at a time.)
            val arabicDigits = SemanticsMatcher("text in Arabic-Indic digits") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text.any { it in '٠'..'٩' } } == true
            }
            val deadline = System.currentTimeMillis() + 10_000
            do {
                rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
                if (rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty() &&
                    rule.onAllNodes(arabicDigits, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < deadline)
            var state = ""
            screen.onActivity { a -> state = "finishing=${a.isFinishing} destroyed=${a.isDestroyed} started=${started.get(app)}" }
            val tree = runCatching { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().joinToString { it.config.toString() + " children=" + it.children.size } }.getOrElse { it.toString() }
            assertTrue("Stop is there before the unlock ($state; ${screen.state}; roots: $tree; playing=${AdhanService.nowPlaying.value})", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty())
            assertTrue("the clock in the copy's digits", rule.onAllNodes(arabicDigits, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            screen.onActivity { a -> assertFalse(a.isFinishing) }
            assertNull("the app's parts were never started (its settings never read)", started.get(app))
        } finally {
            sounding(null)
            shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(true)
            if (started.get(app) == null) started.set(app, was)
        }
    }
}
