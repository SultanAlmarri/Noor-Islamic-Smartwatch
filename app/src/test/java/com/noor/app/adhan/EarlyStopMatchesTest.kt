package com.noor.app.adhan

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.WindowInsets as ViewInsets
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * (25 December 2026) [EarlyStop], drawn by hand for the window's first frame, is the ringing screen's own Stop: at the same
 * place to the pixel, with the same letters and the same picture, in each of the eleven languages, at the usual text size
 * and at twice it, on a usual phone and (lower) on a short one, over a navigation bar: so nothing is seen to change as one
 * gives way to the other, with the phone's animations off or on (then in the middle of the entrance). Pictures of both, one over the other: build/design/ring/early_*.png. One method.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class EarlyStopMatchesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val foot = 48 * 2   // (px: a navigation bar of 48 dp)

    @Test fun oneStop() {
        var lang by mutableStateOf("en")
        var text by mutableFloatStateOf(1f)
        var alarm by mutableStateOf(false)
        var motion by mutableStateOf(false)
        var stopIn = 0
        rule.mainClock.autoAdvance = false
        fun contextFor(base: android.content.Context) = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(lang)); setLayoutDirection(Locale.forLanguageTag(lang)); fontScale = text })
        rule.setContent {
            val ctx = contextFor(LocalContext.current)
            key(lang, text, alarm, motion) {
                CompositionLocalProvider(LocalAmbientMotion provides motion, LocalContext provides ctx, LocalConfiguration provides ctx.resources.configuration,
                    LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr, LocalDensity provides Density(ctx)) {
                    NoorTheme(ThemeMode.DARK) {
                        val zone = ZoneId.of("Asia/Dubai")
                        val ui = if (alarm) ringUi(Playing("Wake", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), lang == "ar", zone, RingSky.of(-23.5, false))
                            else ringUi(Playing("Fajr", "5:39 AM · Dubai", 0L, prayer = Prayer.FAJR), lang == "ar", zone, RingSky.of(-18.0, false), "Makkah", adhan = true)
                        RingScreen(ui, RingPhase.RINGING, { "5:39" to "AM" }, {}, {}, {}, {}, insets = WindowInsets(0, 48, 0, foot), stopThere = motion, onStopIn = { stopIn++ })
                    }
                }
            }
        }
        val out = File("build/design/ring").apply { mkdirs() }
        val wrong = mutableListOf<String>()
        fun check(l: String, scale: Float, ringsAlarm: Boolean, moving: Boolean = false) {
            stopIn = 0
            lang = l; text = scale; alarm = ringsAlarm; motion = moving
            rule.waitForIdle()
            val what = "$l, text $scale${if (ringsAlarm) ", an alarm" else ""}${if (moving) ", moving" else ""}"
            // (With the phone's animations on: the very frame in which the first Stop is told to go, in the middle of the entrance.)
            if (moving) {
                var waited = 0
                while (stopIn == 0 && waited < 4000) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); waited += 16 }
                if (stopIn == 0) { wrong += "$what: the first Stop is never told to go"; return }
            } else { rule.mainClock.advanceTimeBy(TAP_GUARD_MS + 200); rule.waitForIdle() }
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val real = rule.onNodeWithTag("ring_stop").fetchSemanticsNode().boundsInRoot
            // The same window, with the first frame's Stop alone.
            val early = EarlyStop(contextFor(rule.activity)) {}
            early.dispatchApplyWindowInsets(ViewInsets.Builder().setInsets(ViewInsets.Type.systemBars(), android.graphics.Insets.of(0, 48, 0, foot)).build())
            early.measure(View.MeasureSpec.makeMeasureSpec(root.width.toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(root.height.toInt(), View.MeasureSpec.EXACTLY))
            early.layout(0, 0, root.width.toInt(), root.height.toInt())
            val b = early.getChildAt(0)
            val at = listOf(b.left, b.top, b.right, b.bottom); val want = listOf(real.left, real.top, real.right, real.bottom).map { it.toInt() }
            if (at != want) { wrong += "$what: at $at, the real one at $want"; return }
            val mine = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { b.draw(Canvas(it)) }
            // (The window drawn as it stands: [captureToImage] waits for a frame, and the clock is held here.)
            val whole = rule.activity.window.decorView.let { w -> Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888).also { w.draw(Canvas(it)) } }
            val its = rule.onNodeWithTag("ring_stop").fetchSemanticsNode().boundsInWindow.let { Bitmap.createBitmap(whole, it.left.toInt(), it.top.toInt(), b.width, b.height) }
            // (Its rounded ends stand on the screen's sky: compared within them.)
            var other = 0
            for (y in 2 until b.height - 2) for (x in b.height / 2 until b.width - b.height / 2) {
                val p = mine.getPixel(x, y); val q = its.getPixel(x, y)
                val e = maxOf(abs((p shr 16 and 255) - (q shr 16 and 255)), abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255)))
                if (e > 1) other++
            }
            val sheet = Bitmap.createBitmap(b.width, b.height * 2 + 6, Bitmap.Config.ARGB_8888)
            Canvas(sheet).apply { drawBitmap(its, 0f, 0f, null); drawBitmap(mine, 0f, b.height + 6f, null) }
            FileOutputStream(File(out, "early_${l}_${(scale * 100).toInt()}${if (ringsAlarm) "_alarm" else ""}.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // (The gold is drawn by two ways, one shade in 255 apart, and the sign's corners; a word moved by a pixel shows as hundreds.)
            if (other > 40) wrong += "$what: $other pixels differ"
        }
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) { check(l, 1f, false); check(l, 2f, false) }
        check("en", 1f, true); check("ar", 1.3f, true)
        check("en", 1f, false, moving = true); check("ar", 2f, false, moving = true)
        assertEquals("", wrong.joinToString("\n"))
    }
}
