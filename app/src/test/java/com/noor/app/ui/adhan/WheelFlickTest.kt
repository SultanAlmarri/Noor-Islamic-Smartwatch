package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.Wheel
import com.noor.app.ui.theme.NoorTheme
import com.noor.testing.steadyComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** PROBE: how many rows one flick turns the wheel, by its speed, alone and in the alarm's editor. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WheelFlickTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun aFlickRollsOn() {
        var chosen by mutableIntStateOf(20); var editor by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) {
                    if (editor) AlarmScreen(PaddingValues(top = 28.dp, bottom = 112.dp), 0, {})
                    else Wheel((0..59).map { "$it" }, 20, { chosen = it }, "Minutes", Modifier.width(120.dp), loop = true, visible = 3, rowHeight = 52.dp)
                }
            }
        }
        fun settle() { for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }; rule.mainClock.advanceTimeBy(3000); rule.waitForIdle() }
        val said = ArrayList<String>()
        for (e in listOf(false, true)) {
            editor = e; settle()
            val w = rule.onNode(hasContentDescription("Minutes"))
            fun now() = w.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)!!.takeWhile { it.isDigit() }.toInt()
            for ((dp, ms) in listOf(120 to 300L, 120 to 150L, 120 to 80L, 120 to 50L, 60 to 60L)) {
                val was = now()
                w.performTouchInput { val d = dp * density; swipe(Offset(centerX, centerY + d / 2), Offset(centerX, centerY - d / 2), ms) }
                settle(); val n = now()
                said += "${if (e) "editor" else "alone"}: $dp dp in $ms ms (${dp * 1000 / ms} dp/s): $was -> $n: ${(n - was + 60) % 60} rows; the finger itself ${"%.1f".format(java.util.Locale.ROOT, dp / 52f)}"
            }
        }
        println("PROBE\n" + said.joinToString("\n"))
    }
}
