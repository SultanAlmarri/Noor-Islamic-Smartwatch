package com.noor.wear

import android.content.ComponentName
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.complication.TasbihComplicationService
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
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
import org.robolectric.annotation.GraphicsMode

/**
 * (0.37) The tasbih counted, then the watch's Home button or the screen going off: the watch face's tasbih complication
 * and the tile are told of the new count, as when the counter is swiped away. Until 0.36 only the swipe told them: the
 * face went on showing the count from before (the counter is left with the Home button more often than not).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class TasbihLeftTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp

    /** How many times the tasbih complication was asked to show new data. */
    @Suppress("DEPRECATION")
    private fun asked(): Int = shadowOf(app).broadcastIntents.count {
        it.action == "android.support.wearable.complications.ACTION_REQUEST_UPDATE_ALL" &&
            it.getParcelableExtra<ComponentName>("android.support.wearable.complications.EXTRA_PROVIDER_COMPONENT")?.className == TasbihComplicationService::class.java.name
    }

    @Test fun theHomeButtonTellsTheFaceTheNewCount() {
        val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(dubai, language = "en")) }
        androidx.test.core.app.ActivityScenario.launch<MainActivity>(MainActivity.intent(app, Dest.TASBIH)).use { scenario ->
            rule.waitUntil(15_000) { rule.onAllNodesWithText("SubhanAllah", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            repeat(3) { rule.onRoot().performClick(); rule.mainClock.advanceTimeBy(200) }
            rule.waitForIdle()
            val before = asked()
            // The Home button: the app is stopped, the counter still its page.
            scenario.moveToState(Lifecycle.State.CREATED)
            val until = System.currentTimeMillis() + 10_000
            while (asked() == before && System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20) }
            assertTrue("the complication was not told", asked() > before)
            // Told once the count is stored, so the new data is the new count.
            assertEquals(3, runBlocking { app.tasbih.current().count })
        }
    }
}
