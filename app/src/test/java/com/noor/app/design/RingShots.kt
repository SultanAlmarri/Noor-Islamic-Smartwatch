package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import java.io.File
import java.util.Locale

/**
 * (0.33) Renders the ringing screen (a full-screen activity of its own, outside the app's frame) at a chosen size,
 * language, text size and moment, and saves it under build/design/ring. A screen stands in a box of its size at the
 * window's corner and the picture is cut to it, so one test can show a small phone, a tall one, a phone lying down and
 * a foldable. The clock is the test's: time passes only when [advance] says so, so frames of motion can be taken.
 * A status bar and a gesture bar are drawn over the pictures (the test's own, to judge the room they leave; under
 * Robolectric a window has no bars). Software renders, not photos of a phone.
 */
class RingShots(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    var arabic by mutableStateOf(false)
    var fontScale by mutableStateOf(1f)
    var motion by mutableStateOf(false)
    var widthDp by mutableIntStateOf(360)
    var heightDp by mutableIntStateOf(800)
    /** Changing it composes the screen anew (so its entrance plays again). */
    var generation by mutableIntStateOf(0)
    var bars by mutableStateOf(true)
    var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    val saved = mutableListOf<String>()

    fun start() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@RingShots.fontScale; setLayoutDirection(locale) }
            val ctx = base.createConfigurationContext(config)
            CompositionLocalProvider(
                LocalAmbientMotion provides motion,
                LocalContext provides ctx,
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                NoorTheme(ThemeMode.DARK) {
                    // (At the window's left corner whatever the language: the picture is cut from there.)
                    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft) {
                        Box(Modifier.size(widthDp.dp, heightDp.dp)) {
                            key(generation) { screen?.invoke() }
                            if (bars) Bars()
                        }
                    }
                }
            }
        }
        advance(100)
    }

    /** Lets [ms] of the test's time pass. */
    fun advance(ms: Long) {
        // (What the test has just changed is told to the screen first; then time passes, a frame at the least.)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms.coerceAtLeast(16))
        rule.waitForIdle()
    }

    fun size(w: Int, h: Int) { widthDp = w; heightDp = h }

    /** The screen as it is now, cut to its box. */
    fun grab(): Bitmap {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val d = root.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        return Bitmap.createBitmap(bmp, 0, 0, (widthDp * d).toInt().coerceAtMost(bmp.width), (heightDp * d).toInt().coerceAtMost(bmp.height))
    }

    fun save(name: String, bmp: Bitmap = grab()): Bitmap {
        val dir = File("build/design/ring").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        saved += name
        return bmp
    }

    /** Lets the screen settle (its entrance, with motion off, is none) and saves it. */
    fun shot(name: String): Bitmap { advance(700); return save(name) }

    /** Several pictures side by side in one, to compare. */
    fun sheet(name: String, pictures: List<Bitmap>, gap: Int = 24) {
        val w = pictures.sumOf { it.width } + gap * (pictures.size + 1)
        val h = pictures.maxOf { it.height } + gap * 2
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF1B1D22.toInt())
        var x = gap
        for (p in pictures) { c.drawBitmap(p, x.toFloat(), gap.toFloat(), null); x += p.width + gap }
        save(name, out)
    }

    /** A status bar's clock and a gesture bar, as a phone draws them over a full-screen page. */
    @Composable
    private fun Bars() {
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            Text("9:41", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 9.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(end = 22.dp, top = 12.dp).width(22.dp).height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.75f)))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).width(108.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
        }
    }
}
