package com.noor.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified

/**
 * (Journeys, 25 December 2026) How much smaller [text] must be written for its longest word to stand whole in [room]
 * pixels: 1 where it does as it is. Android breaks a word wider than its place wherever the line ends, without a hyphen:
 * the German title of the Adhan tab read "Gebetserinne / rungen" on an ordinary 360 dp phone. [asOneLine]: the whole text
 * on one line. (A word may break after its own hyphen.)
 */
internal fun TextMeasurer.scaleForWords(text: String, style: TextStyle, room: Int, asOneLine: Boolean = false): Float {
    val parts = if (asOneLine) listOf(text) else text.split(Regex("(?<=-)|\\s+")).filter { it.isNotEmpty() }
    var k = 1f
    // (Measured again at the size found: with the phone's text large, Android 14 lets small letters grow more than large ones,
    // so letters written at half the size are more than half as wide.)
    for (step in 1..6) {
        val widest = parts.maxOfOrNull { measure(it, style.scaled(k), softWrap = false, maxLines = 1).size.width } ?: 0
        if (widest <= room) break
        k *= 0.98f * room / widest
    }
    return k
}

internal fun TextStyle.scaled(k: Float): TextStyle =
    if (k == 1f) this else copy(fontSize = fontSize * k, lineHeight = if (lineHeight.isSpecified) lineHeight * k else lineHeight)

/** [text] with its words whole ([scaleForWords]), written no smaller than [least] of its size. Not where a parent asks for intrinsic sizes. */
@Composable
internal fun WholeWords(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, asOneLine: Boolean = false, least: Float = 0.7f) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val k = remember(text, style, constraints.maxWidth, LocalDensity.current) { measurer.scaleForWords(text, style, constraints.maxWidth, asOneLine).coerceAtLeast(least) }
        Text(text, style = style.scaled(k), color = color, maxLines = if (asOneLine) 1 else Int.MAX_VALUE, overflow = if (asOneLine) TextOverflow.Ellipsis else TextOverflow.Clip)
    }
}
