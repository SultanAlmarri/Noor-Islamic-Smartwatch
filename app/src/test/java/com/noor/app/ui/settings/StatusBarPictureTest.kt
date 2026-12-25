package com.noor.app.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) The small drawing of a status bar in Settings has a fixed height; with the phone's text
 * large its clock and countdown grew past the bar and the chip, which cut the digits' feet off. Nothing is cut at any
 * text size.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class StatusBarPictureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun itsDigitsAreWholeAtEveryTextSize() {
        var scale by mutableStateOf(1f)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                NoorTheme(ThemeMode.DARK) { StatusBarPicture("−1:41:23", "3:58", Modifier.width(296.dp)) }
            }
        }
        val cut = mutableListOf<String>()
        for (s in listOf(0.85f, 1f, 1.3f, 1.5f, 2f)) {
            scale = s; rule.waitForIdle()
            for (words in listOf("−1:41:23", "3:58")) {
                val node = rule.onNode(hasText(words), useUnmergedTree = true).fetchSemanticsNode()
                val laid = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { node.config[SemanticsActions.GetTextLayoutResult].action!!(laid) }
                if (laid.first().didOverflowHeight) cut += "$words at $s"
            }
        }
        assertEquals("digits cut", emptyList<String>(), cut)
    }
}
