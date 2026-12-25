package com.noor.app

import android.content.Intent
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.noor.app.data.ThemeMode
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * (Night hunt, 25 December 2026) The widget editor's clock, battery and buttons can be read whatever the phone's own theme:
 * their colour follows the page, which follows Minhad's theme, also when that is changed while the page is open. Until then
 * they followed the phone's: black on the dark page of a phone in light, white on the light page of a phone in dark, over a
 * plate of the phone's colour. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetsPageBarsTest {
    @Test fun theBarsFollowThePageNotThePhone() = barsFollowThePage(WidgetConfigActivity::class.java)
}

internal fun barsFollowThePage(page: Class<out AppCompatActivity>) {
    val app = RuntimeEnvironment.getApplication() as NoorApplication
    val repo = app.container.settings
    runBlocking { repo.setOnboardingDone(); repo.setManualCity("dxb") }
    for ((phone, theme, after) in listOf(
        Triple("notnight", ThemeMode.DARK, ThemeMode.LIGHT), Triple("night", ThemeMode.LIGHT, ThemeMode.DARK),
        Triple("notnight", ThemeMode.SYSTEM, ThemeMode.DARK), Triple("night", ThemeMode.SYSTEM, ThemeMode.LIGHT))) {
        RuntimeEnvironment.setQualifiers("+$phone")
        runBlocking { repo.setTheme(theme) }
        val controller = Robolectric.buildActivity(page, Intent(app, page).putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.NEXT.name)).setup()
        val window = controller.get().window
        fun check(shown: ThemeMode, whenShown: String) {
            val dark = if (shown == ThemeMode.SYSTEM) phone == "night" else shown == ThemeMode.DARK
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            fun now() = listOf(bars.isAppearanceLightStatusBars, bars.isAppearanceLightNavigationBars)
            val end = System.nanoTime() + 15_000_000_000L
            while (now() != listOf(!dark, !dark) && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); Thread.sleep(10) }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            val case = "phone $phone, Minhad's theme $shown $whenShown"
            assertEquals("$case: dark icons in the status bar, dark buttons at the foot", listOf(!dark, !dark), now())
            assertFalse("$case: Android's own plate under the buttons", window.isNavigationBarContrastEnforced)
        }
        check(theme, "from the start")
        runBlocking { repo.setTheme(after) }
        check(after, "chosen while the page is open")
        controller.pause().stop().destroy()
    }
}
