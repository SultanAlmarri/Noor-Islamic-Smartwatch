package com.noor.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified

/**
 * (Journeys, 25 December 2026) How much smaller [text] must be written for its longest word to stand whole in [room]
 * pixels: 1 where it does as it is. Android breaks a word wider than its place wherever the line ends, without a hyphen:
 * the German title of the Adhan tab read "Gebetserinne / rungen" on an ordinary 360 dp phone. [asOneLine]: the whole text
 * on one line. (Android does not end a line after a word's own hyphen either: [breakable].)
 */
internal fun TextMeasurer.scaleForWords(text: String, style: TextStyle, room: Int, asOneLine: Boolean = false): Float {
    val parts = if (asOneLine) listOf(text) else text.split(LineEnds).filter { it.isNotEmpty() }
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

/**
 * Where a line may end: at an ordinary space, and after the mark [breakable] puts. The spaces are named one by one and not
 * by the pattern's "s" class: on Android that class has the no-break space in it too, on a PC's Java (where the tests run)
 * it has not. (25 December 2026: "Isha 6:59 PM", one piece by its no-break spaces, passed for three short words on every
 * phone; two pixels too wide for its place at 320 dp and text 1.3, it read "Isha 6:59 P / M".)
 */
internal val LineEnds = Regex("(?<=\u200B)|[ \\t\\n\\r]+")

/**
 * Where a compound word has a hyphen a line may end after it: "Countdown- / Benachrichtigung", not "Countdown-Benachricht /
 * igung". (A mark of no width; [saying] keeps it from TalkBack.)
 */
internal fun String.breakable(): String = replace(Regex("(?<=\\p{L})-(?=\\p{L})"), "-\u200B")

/** What a text drawn [breakable] says: the words as they are written. */
internal fun Modifier.saying(words: String): Modifier = if (words.breakable() == words) this else semantics { text = AnnotatedString(words) }

internal fun TextStyle.scaled(k: Float): TextStyle =
    if (k == 1f) this else copy(fontSize = fontSize * k, lineHeight = if (lineHeight.isSpecified) lineHeight * k else lineHeight)

/** [text] with its words whole ([scaleForWords]), written no smaller than [least] of its size. Not where a parent asks for intrinsic sizes. */
@Composable
internal fun WholeWords(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, asOneLine: Boolean = false, least: Float = 0.7f) {
    val drawn = remember(text, asOneLine) { if (asOneLine) text else text.breakable() }
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val k = remember(drawn, style, constraints.maxWidth, LocalDensity.current) { measurer.scaleForWords(drawn, style, constraints.maxWidth, asOneLine).coerceAtLeast(least) }
        Text(drawn, Modifier.saying(text), style = style.scaled(k), color = color, maxLines = if (asOneLine) 1 else Int.MAX_VALUE, overflow = if (asOneLine) TextOverflow.Ellipsis else TextOverflow.Clip)
    }
}
