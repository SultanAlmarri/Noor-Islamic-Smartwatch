package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.adhan.AdhanViewModel
import com.noor.app.ui.adhan.Readiness
import com.noor.prayer.Prayer
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) With the alerts off the Adhan page's six rows went grey, pictures and words, and looked like a list that cannot be
 * used; each prayer's switch works there, and each row opens its prayer. A row's picture and name are as clear off as on: its
 * switch and its word say that it is off. Pictures in build/design, adhan_rows_*.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AdhanRowsClearTest(private val size: String, private val large: Float) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun aRowIsAsClearOffAsOn() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        val h = RenderHarness(rule); h.fontScale = large; h.tabRoute = com.noor.app.Routes.ADHAN; h.tabFade = true
        h.screen = { pad -> com.noor.app.ui.adhan.AdhanScreen(pad, {}, {}, {}, only = 0) }; h.start()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[AdhanViewModel::class.java]
        val readiness = AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(vm) as MutableStateFlow<*>
        fun settle() {
            for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun page(on: Set<Prayer>, all: Boolean, name: String): Map<String, Double> {
            runBlocking { repo.updateAlerts { a -> a.copy(enabled = all).withEach { q, x -> x.copy(enabled = q in on) } } }
            repeat(2) {
                Thread.sleep(250); settle()
                @Suppress("UNCHECKED_CAST") (readiness as MutableStateFlow<Readiness>).value =
                    Readiness(notificationsAllowed = true, canRequestNotifications = false, exactAlarms = true, alarmVolume = 0.7f, fullScreenAllowed = true)
                settle()
            }
            h.shot("adhan_rows_${size}_$name")
            val root = rule.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888); root.draw(android.graphics.Canvas(bmp))
            // How far the strongest letters of each name stand from the ground they are on.
            return RenderHarness.PRAYERS_EN.mapNotNull { n ->
                val b = rule.onAllNodes(hasText(n), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return@mapNotNull null
                if (b.isEmpty || b.top < 0f || b.bottom > root.height * 0.86f) return@mapNotNull null
                val px = (b.top.toInt() until b.bottom.toInt()).flatMap { y -> (b.left.toInt() until b.right.toInt()).map { x -> androidx.core.graphics.ColorUtils.calculateLuminance(bmp.getPixel(x, y)) } }
                n to (px.max() + 0.05) / (px.min() + 0.05)
            }.toMap()
        }
        val five = Prayer.entries.toSet() - Prayer.SHURUQ
        val on = page(five, true, "on"); val off = page(five, false, "off"); val fajr = page(setOf(Prayer.FAJR), true, "fajr")
        h.theme = ThemeMode.LIGHT; val light = page(five, true, "on_light"); val lightOff = page(five, false, "off_light")
        h.arabic = true; h.theme = ThemeMode.DARK; page(five, false, "off_ar")
        assertTrue("rows are on the page: $on", on.size >= 3)
        val dim = (on.keys - "Shuruq").flatMap { n -> listOf(Triple(n, on, off), Triple(n, light, lightOff)) }.filter { (n, a, b) -> (b[n] ?: 0.0) < (a[n] ?: 0.0) * 0.97 }
            .map { (n, a, b) -> "$n: ${a[n]} on, ${b[n]} off" }
        assertTrue("names fainter while all is off: $dim; one prayer alone on: $fajr", dim.isEmpty())
    }
}

@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi") class AdhanRowsClear360Test : AdhanRowsClearTest("360", 1f)
@Config(sdk = [34], qualifiers = "w320dp-h693dp-xhdpi") class AdhanRowsClear320Test : AdhanRowsClearTest("320", 1.3f)
