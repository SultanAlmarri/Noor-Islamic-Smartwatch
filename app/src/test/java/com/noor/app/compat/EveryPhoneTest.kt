package com.noor.app.compat

import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AlertScheduler
import com.noor.app.MainActivity
import com.noor.app.scrollClearOfTabBar
import com.noor.app.NoorApplication
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.opening.Opening
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (0.33, the owner: "I want it to work for all types of phones") The app itself, started as a phone starts it and
 * walked through (every tab, the Watch page, the alerts armed, the countdown notification, the widgets), on each
 * Android version from 8.0 to 15 and on kinds of screen that are not the owner's phone. Robolectric runs the app's
 * real code against each version's real Android classes: a call to something that version does not have fails here
 * (NoSuchMethodError, NoClassDefFoundError) as it would close the app there. Each kind writes its pages to
 * `app/build/compat/<kind>-<page>.png`.
 *
 * These are software runs, not phones: no maker's changes to Android, no real GPU (the real sky is off), no real
 * alarm. One class for each kind (DataStore allows one instance per process, and each Android version loads its own
 * Android).
 */
abstract class EveryPhone(private val kind: String, private val fontScale: Float = 1f) {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theAppStartsAndEveryTabOpens() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking {
            val s = app.container.settings
            s.setManualCity("dxb"); s.setOnboardingDone(); s.setStatusNotification(true)
            s.updateAlerts { it.copy(enabled = true) }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun texts() = rule.onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes()
                .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }.filter { it.isNotBlank() }
            fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            fun waitFor(text: String) {
                runCatching { rule.waitUntil(40_000) { seen(text) } }
                    .onFailure { throw AssertionError("$kind: \"$text\" never shown; on screen: " + texts().joinToString(" | "), it) }
                rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            }
            val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            fun tab(name: String) {
                rule.onAllNodes(hasText(name) and isTab).onFirst().performClick()
                rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            }
            fun shot(page: String) {
                rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
                scenario.onActivity { a ->
                    val root = a.window.decorView
                    val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bmp))
                    val dir = File("build/compat").apply { mkdirs() }
                    File(dir, "$kind-$page.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }

            runCatching { rule.waitUntil(60_000) { rule.onAllNodes(hasText("Settings") and isTab).fetchSemanticsNodes().isNotEmpty() } }
                .onFailure { throw AssertionError("$kind: the tab bar never came; on screen: " + texts().joinToString(" | "), it) }
            // Home: today's prayers.
            waitFor("Maghrib"); shot("today")
            // The Qibla: Robolectric's Android has no sensors, so this is also a phone with no compass, and it says so.
            tab("Qibla"); waitFor("no compass sensor"); shot("qibla")
            tab("Adhan"); waitFor("Fajr"); shot("adhan")
            tab("Settings"); waitFor("Search settings"); shot("settings")
            // The Watch page on a phone without Google Play services (Robolectric has none): its calm state.
            rule.onAllNodes(hasText("Watch")).onFirst().scrollClearOfTabBar(rule).performClick()
            waitFor("Set up your watch first"); shot("watch")
            tab("Today"); waitFor("Maghrib")
        }

        // Behind the screens: the alerts armed, the countdown notification, the widgets, as each Android does them.
        runBlocking {
            val status = AlertScheduler.reschedule(app)
            assertNotNull("$kind: no alert armed", status.next)
            assertTrue("$kind: alarms armed", shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.isNotEmpty())
            StatusNotification.refresh(app)
            Widgets.refresh(app)
        }
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue("$kind: the countdown notification is not shown", shown.any { it.channelId == StatusNotification.CHANNEL })
    }
}

private const val PHONE = "w412dp-h915dp-xxhdpi"

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [26], qualifiers = PHONE)
class Android8Test : EveryPhone("android8")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [29], qualifiers = PHONE)
class Android10Test : EveryPhone("android10")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [31], qualifiers = PHONE)
class Android12Test : EveryPhone("android12")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [33], qualifiers = PHONE)
class Android13Test : EveryPhone("android13")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE)
class Android15Test : EveryPhone("android15")

/** A small, low-density phone (320 dp wide) with the largest text Android offers (200%). */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w320dp-h569dp-mdpi")
class SmallPhoneLargestTextTest : EveryPhone("small-200", fontScale = 2f)

/** A tablet held sideways (Android 16 ignores orientation locks on large screens; Minhad has none). */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-mdpi")
class TabletLandscapeTest : EveryPhone("tablet-land")

/** A phone held sideways. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PhoneLandscapeTest : EveryPhone("phone-land")

/** A phone whose language is Persian: Minhad has no Persian, so it is in English, and Android lays it out right to left. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "fa-rIR-" + PHONE)
class PersianSystemTest : EveryPhone("persian")
