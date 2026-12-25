package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) The player's bar drawn as the sound's shape: tall where it is loud, a dot where it is silent, gold as
 * far as it has been heard, from the right in Arabic; and it is still the slider it was, for a finger and for TalkBack.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h200dp-xhdpi")
class WaveLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var at by mutableFloatStateOf(0f)
    private var arabic by mutableStateOf(false)
    private var wave by mutableStateOf<FloatArray?>(null)
    private var grown by mutableFloatStateOf(1f)
    private var set = -1f

    private fun picture(): Bitmap {
        rule.waitForIdle()
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
        return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }
    /** How tall what is drawn is between two places across the bar (0..1 of its width), and how much of it is gold. */
    private fun part(b: Bitmap, from: Double, to: Double): Pair<Int, Double> {
        var tall = 0; var gold = 0; var all = 0
        for (x in (from * 480).toInt() until (to * 480).toInt()) {
            val ys = (0 until minOf(b.height, 120)).filter { android.graphics.Color.alpha(b.getPixel(x, it)) > 40 }
            if (ys.isNotEmpty()) tall = maxOf(tall, ys.last() - ys.first() + 1)
            for (y in ys) { all++; val p = b.getPixel(x, y); if (android.graphics.Color.red(p) - android.graphics.Color.blue(p) > 60) gold++ }
        }
        return tall to if (all == 0) 0.0 else gold.toDouble() / all
    }

    @Test fun theBarIsTheSoundAndStillTheSlider() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { Box(Modifier.padding(top = 20.dp).width(240.dp)) {
                    NoorSlider(at, { set = it }, 0f..100f, "Position in the recording", small = true, wave = wave, grown = { grown })
                } }
            }
        }
        // Silent, loud, half, loud: a quarter each. (Measured away from the thumb, which is white.)
        wave = FloatArray(SoundShape.PARTS) { listOf(0f, 1f, 0.5f, 1f)[it / 32] }; at = 72f
        for (ar in listOf(false, true)) {
            arabic = ar
            val b = picture()
            fun q(from: Double, to: Double) = if (ar) part(b, 1 - to, 1 - from) else part(b, from, to)
            val silent = q(0.08, 0.20); val loud = q(0.30, 0.45); val half = q(0.55, 0.63); val rest = q(0.83, 0.93)
            val said = "Arabic $ar: silent $silent, loud $loud, half $half, still to come $rest"
            assertTrue(said, silent.first in 3..6 && loud.first in 48..53 && half.first in 23..29 && rest.first in 48..53)
            assertTrue(said, silent.second > 0.9 && loud.second > 0.9 && half.second > 0.9 && rest.second == 0.0)
        }
        arabic = false
        // From the line it grew out of.
        grown = 0f
        assertEquals("as the plain line", 6, part(picture(), 0.30, 0.45).first)
        val line = picture(); wave = null
        assertEquals("the plain line", 6, part(picture(), 0.30, 0.45).first)
        val plain = picture()
        fun room() = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode().size
        val before = room()
        assertEquals("the same line", part(plain, 0.1, 0.6), part(line, 0.1, 0.6))
        // The slider: its name, where it stands, and TalkBack's way to move it.
        wave = FloatArray(SoundShape.PARTS) { 1f }; grown = 1f; rule.waitForIdle()
        assertEquals("it takes the room the line took: the row does not move", before, room())
        val n = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode()
        assertEquals(72f, n.config[SemanticsProperties.ProgressBarRangeInfo].current, 0.01f)
        assertEquals(listOf("Position in the recording"), n.config[SemanticsProperties.ContentDescription])
        rule.runOnUiThread { n.config[SemanticsActions.SetProgress].action!!(25f) }
        assertEquals(25f, set, 0.5f)
    }
}
