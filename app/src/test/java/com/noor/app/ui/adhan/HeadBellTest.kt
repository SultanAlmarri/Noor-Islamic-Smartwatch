package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Medallion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.Bell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (25 December 2026) The bell in the Adhan tab's head card says the same as the line beside it. It was a ringing bell in
 * every state: over "Off", over "Will not sound", and with nothing but silent notices set. It has the home screen's signs
 * now ([bellSign]): the next alert's own; struck through where Android stops it; hollow and struck through with none on.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-hdpi")
class HeadBellTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)

    @Test fun theBellSaysWhatTheLineSays() {
        val repo = (RuntimeEnvironment.getApplication() as NoorApplication).container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) { NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { key(page) { page?.invoke() } } } }
        }
        fun settle() {
            for (i in 0 until 30) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun open(p: @Composable () -> Unit) { page = p; settle() }
        fun window(): Bitmap = rule.activity.window.decorView.let { v -> Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
        val dp = rule.activity.resources.displayMetrics.density
        /** The middle 32 dp of a seal whose own middle is ([x], [y]): the sign and the gold round it. */
        fun seal(b: Bitmap, x: Float, y: Float): IntArray {
            val n = (32 * dp).toInt(); val out = IntArray(n * n)
            b.getPixels(out, 0, n, (x - n / 2f).toInt(), (y - n / 2f).toInt(), n, n); return out
        }
        fun apart(a: IntArray, b: IntArray): Double =
            a.indices.sumOf { i -> listOf(16, 8, 0).sumOf { abs((a[i] shr it and 255) - (b[i] shr it and 255)) } } / (a.size * 3.0)

        // The four signs, each on its own seal.
        open { Row { Bell.entries.forEach { Medallion(rememberVectorPainter(bellSign(it))) } } }
        val origin = IntArray(2).also { rule.activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }
        val signs = window().let { w -> Bell.entries.associateWith { b -> seal(w, origin[0] + (28 + 56 * b.ordinal) * dp, origin[1] + 28 * dp) } }

        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[AdhanViewModel::class.java]
        @Suppress("UNCHECKED_CAST")
        fun <T> state(name: String) = AdhanViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(vm) as MutableStateFlow<T>
        val all: (AlertSettings, AlertMode) -> AlertSettings = { a, m -> Prayer.entries.fold(a) { x, p -> x.with(p, x.alert(p).copy(enabled = true, mode = m)) } }
        val wrong = mutableListOf<String>()
        fun check(what: String, line: String, bell: Bell, device: AlertDevice = AlertDevice.PHONE, ready: Readiness = Readiness(), gap: WatchGap? = null, change: (AlertSettings) -> AlertSettings) {
            runBlocking { repo.updateAlerts { change(all(it.copy(enabled = true, device = device), AlertMode.ADHAN)) } }
            open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0) }
            // (Twice: the page asks Android and the watch again as it opens, off the main thread.)
            repeat(2) { Thread.sleep(200); settle(); state<Readiness>("_readiness").value = ready; state<WatchGap?>("_watchGap").value = gap; settle() }
            val card: SemanticsNode = rule.onAllNodes(isToggleable()).fetchSemanticsNodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Prayer alerts" } }
            val said = card.config[SemanticsProperties.Text].joinToString(" ") { it.text }.replace(NBSP, ' ')
            val b = card.boundsInWindow
            val seen = seal(window(), b.left + 48 * dp, b.center.y)
            val nearest = signs.minByOrNull { apart(seen, it.value) }!!
            println("head bell: $what: \"$said\", ${nearest.key} (${"%.1f".format(apart(seen, nearest.value))} of 255 apart)")
            // ("M": the next alert's time, AM or PM.)
            if (line !in said) wrong += "$what: the line is \"$said\", not \"$line\""
            if (nearest.key != bell || apart(seen, nearest.value) > 3) wrong += "$what, \"$line\": the bell is ${nearest.key}, not $bell"
        }

        check("on", "M", Bell.SOUND) { it }
        check("only late, without exact alarms", "M", Bell.SOUND, ready = Readiness(exactAlarms = false)) { it }
        check("notifications only", "M", Bell.NOTIFICATION) { all(it, AlertMode.NOTIFICATION) }
        check("silent notices only", "M", Bell.SILENT) { all(it, AlertMode.SILENT) }
        check("notifications only, the alarm volume at zero", "M", Bell.NOTIFICATION, ready = Readiness(alarmVolume = 0f, ownVolume = false)) { all(it, AlertMode.NOTIFICATION) }
        check("off", "Off", Bell.OFF) { it.copy(enabled = false) }
        check("on, and every prayer off", "No prayer is on.", Bell.OFF) { a -> Prayer.entries.fold(a) { x, p -> x.with(p, x.alert(p).copy(enabled = false)) } }
        check("notifications refused", "Will not sound", Bell.SILENT, ready = Readiness(notificationsAllowed = false)) { it }
        check("the Adhan's category off", "Will not sound", Bell.SILENT, ready = Readiness(adhanChannelBlocked = true)) { it }
        check("the alarm volume at zero", "Will not sound", Bell.SILENT, ready = Readiness(alarmVolume = 0f, ownVolume = false)) { it }
        check("the watch alone", "On your watch", Bell.SOUND, AlertDevice.WATCH) { it }
        check("the watch alone, notifications only", "On your watch", Bell.NOTIFICATION, AlertDevice.WATCH) { all(it, AlertMode.NOTIFICATION) }
        check("the watch alone, and no watch", "Will not sound", Bell.SILENT, AlertDevice.WATCH, gap = WatchGap.NO_WATCH) { it }
        check("the watch alone, the phone's notifications refused", "On your watch", Bell.SOUND, AlertDevice.WATCH, Readiness(notificationsAllowed = false)) { it }
        check("off, and notifications refused", "Off", Bell.OFF, ready = Readiness(notificationsAllowed = false)) { it.copy(enabled = false) }
        assertEquals("", wrong.joinToString("\n"))
    }
}
