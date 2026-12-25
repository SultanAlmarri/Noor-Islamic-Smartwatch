package com.noor.wear.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.wear.compose.material3.Text
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * 0.37: words fitted into what is really free on a round screen (the Qibla's middle, the counter's long phrases): the letters
 * are measured, not the lines they stand in, and each line is put where it was measured to be.
 */

/** The letters themselves, not the line they stand in: to each side of the text's middle, above and below its baseline; and how [wide] the text counts as. */
internal class Extent(val half: Float, val up: Float, val down: Float, val wide: Float)

internal class Inks(private val fonts: FontFamily.Resolver) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = Rect()
    /** For a size of 1: everything here grows with the size. */
    fun of(text: String, style: TextStyle): Extent {
        paint.typeface = fonts.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal, FontStyle.Normal, FontSynthesis.All).value as? Typeface
        paint.textSize = BASE
        paint.letterSpacing = style.letterSpacing.let { if (it.isEm) it.value else 0f }
        paint.fontFeatureSettings = style.fontFeatureSettings
        paint.getTextBounds(text, 0, text.length, box)
        val middle = paint.measureText(text) / 2
        return Extent(max(middle - box.left, box.right - middle) / BASE, -box.top / BASE, box.bottom / BASE, middle * 2 / BASE)
    }
    private companion object { const val BASE = 200f }
}

/** [words] on one line, two, ... up to [most]: for each number of lines, every way to part them between words. */
internal fun part(words: String, most: Int): List<List<String>> {
    val w = words.split(' ').filter { it.isNotEmpty() }
    if (w.size <= 1) return listOf(listOf(words))
    fun of(from: Int, lines: Int): List<List<String>> =
        if (lines == 1) listOf(listOf(w.subList(from, w.size).joinToString(" ")))
        else (from + 1..w.size - lines + 1).flatMap { cut -> of(cut, lines - 1).map { listOf(w.subList(from, cut).joinToString(" ")) + it } }
    return (1..minOf(most, w.size)).flatMap { of(0, it) }
}

/**
 * [text] with its first baseline [y] px below the middle of the box, and its own middle [x] px to the right of it. (Its line
 * breaks are for the eye only: read aloud, it is the sentence it is.)
 */
@Composable
internal fun BoxScope.Put(text: String, style: TextStyle, px: Float, color: Color, y: Float, x: Float = 0f, line: Float? = null, modifier: Modifier = Modifier) {
    val size: TextUnit = with(LocalDensity.current) { px.toSp() }
    val lines = text.count { it == '\n' } + 1
    Text(
        text, modifier.align(Alignment.Center).wrapContentSize(unbounded = true).layout { m, _ ->
            val p = m.measure(Constraints())
            layout(p.width, p.height) { p.place(x.roundToInt(), (y + p.height / 2f - p[FirstBaseline]).roundToInt()) }
        }.then(if (lines > 1) Modifier.semantics { this.text = AnnotatedString(text.replace('\n', ' ')) } else Modifier),
        style = style.copy(fontSize = size, lineHeight = line?.em ?: style.lineHeight), color = color, textAlign = TextAlign.Center, maxLines = lines, softWrap = false,
    )
}
