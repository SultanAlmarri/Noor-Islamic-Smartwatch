package com.noor.app.adhan

import android.content.Context
import android.os.UserManager
import android.view.View
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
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
 * (Bug hunt, 11 December 2026) Before the first unlock after a restart, the ringing screen speaks the language chosen in
 * Minhad, not the phone's. Seen on an Android 14 emulator with a PIN, Minhad in Arabic on a phone in English: Android
 * reported no app language for Minhad until the unlock ("cmd locale get-app-locales": [] before, [ar] after), and the
 * Jumu'ah Adhan rang with "Jumu'ah", "Stop" and "Hide and keep playing" in English beside Arabic-Indic digits, while its
 * notification was Arabic; after the unlock the same screen was Arabic. Here: the phone in English, no app language,
 * locked, the alarms' copy in Arabic; the screen must be Arabic, right to left, with «إيقاف» for Stop.
 * One method (one DataStore per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xhdpi")
class RingBeforeUnlockLanguageTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    @Test fun beforeTheFirstUnlockTheScreenIsInMinhadsLanguage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val copy = WatchConfig(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", false, Profiles.UMM_AL_QURA.id, null,
            HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "ar", arabicDigits = true, use24h = false, updatedAtEpochMs = 0L)
        // (22 December 2026, on a loaded PC both of these tests failed) The app, started unlocked with no place chosen, re-arms its
        // alerts as it starts and keeps its own (empty) copy; slow, it did so after the copy below was written and took it away,
        // which no phone can do: one is never locked again while it runs. So: locked first, then any re-arming already begun is
        // let finish (they run one at a time, and one begun while locked keeps no copy), and only then is the copy written.
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        kotlinx.coroutines.runBlocking { com.noor.alerts.AlertScheduler.reschedule(app) }
        app.createDeviceProtectedStorageContext().getSharedPreferences("noor_alert_state", Context.MODE_PRIVATE).edit().putString("config", copy.encode()).commit()

        val started = NoorApplication::class.java.getDeclaredField("started").apply { isAccessible = true }
        val was = started.get(app)
        started.set(app, null)
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        sounding(Playing("حان وقت صلاة الجمعة", "١٢:١٥ م · دبي", System.currentTimeMillis(), prayer = Prayer.DHUHR))
        try {
            val screen = ActivityScenario.launch(AdhanAlertActivity::class.java)
            rule.mainClock.autoAdvance = false
            val stop = "إيقاف"
            val deadline = System.currentTimeMillis() + 10_000
            do {
                rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
                if (rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty() &&
                    rule.onAllNodesWithText(stop, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < deadline)
            screen.onActivity { a ->
                assertEquals("the screen's language before the unlock", "ar", a.resources.configuration.locales[0].language)
                assertEquals("right to left", View.LAYOUT_DIRECTION_RTL, a.resources.configuration.layoutDirection)
                assertEquals(stop, a.getString(R.string.adhan_screen_stop))
            }
            assertTrue("Stop reads «إيقاف» on the screen", rule.onAllNodesWithText(stop, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        } finally {
            sounding(null)
            shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(true)
            if (started.get(app) == null) started.set(app, was)
        }
    }
}
