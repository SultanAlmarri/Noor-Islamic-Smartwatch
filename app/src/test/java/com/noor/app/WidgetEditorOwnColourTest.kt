package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.TextColor
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.editor.ControlBlock
import com.noor.app.widget.editor.EditorModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026) A colour of one's own in the widget editor, by hue, saturation and brightness. The
 * three sliders were read back from the colour itself at every step, and black has no hue and grey neither: a finger
 * that slid the brightness (or the saturation) to its end and back had lost the colour, and the hue's far end jumped to
 * the near one. The sliders stay where they are put; a colour chosen elsewhere (Undo) moves them. One test method.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetEditorOwnColourTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aSliderAtItsEndDoesNotLoseTheColour() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb") }
        val blue = android.graphics.Color.HSVToColor(floatArrayOf(210f, 0.75f, 0.8f))
        val m = EditorModel(WidgetKind.NEXT, true, 360 to 176, WidgetKind.NEXT.defaults.copy(textColor = TextColor.CUSTOM, textCustom = blue))
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) { NoorBackground { Column { ControlBlock(m, WidgetControl.TEXT_COLOR) } } }
            }
        }
        fun slider(name: Int) = rule.onNode(hasContentDescription(app.getString(name)))
        fun put(name: Int, v: Float) { slider(name).performSemanticsAction(SemanticsActions.SetProgress) { it(v) }; rule.waitForIdle() }
        fun at(name: Int): Float { val r: ProgressBarRangeInfo = slider(name).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]; return r.current }
        fun hsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(m.o.textCustom, it) }

        put(R.string.w_brightness, 0f); put(R.string.w_brightness, 0.8f)
        assertEquals("the brightness to black and back: still blue", 210f, hsv()[0], 2f)
        assertEquals("and as strong", 0.75f, hsv()[1], 0.02f)
        put(R.string.w_saturation, 0f); put(R.string.w_saturation, 0.75f)
        assertEquals("the saturation to grey and back: still blue", 210f, hsv()[0], 2f)
        put(R.string.w_hue, 360f)
        assertEquals("the hue's slider stays at its far end", 360f, at(R.string.w_hue), 0.5f)
        // A colour from elsewhere (Undo, a look): the sliders follow it.
        val green = android.graphics.Color.HSVToColor(floatArrayOf(120f, 0.5f, 0.6f))
        rule.runOnIdle { m.set(m.o.copy(textCustom = green)) }
        rule.waitForIdle()
        assertEquals(120f, at(R.string.w_hue), 2f); assertEquals(0.5f, at(R.string.w_saturation), 0.02f); assertEquals(0.6f, at(R.string.w_brightness), 0.02f)
    }
}
