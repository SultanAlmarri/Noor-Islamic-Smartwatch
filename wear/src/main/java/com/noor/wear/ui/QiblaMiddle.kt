package com.noor.wear.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.noor.wear.WearText
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * 0.37: what stands in the middle of the Qibla's dial. The dial's letters (N E S W) turn round it, so whatever stands there
 * is clear of them only if it is clear of the whole circle they travel on: a figure that had room beside a letter at one
 * heading had the letter on it at the next. The middle is therefore fitted into that circle: the largest figure, words and
 * lines under them that leave [AIR] to the letters, whichever way the watch is turned. Where there is no room for all of
 * it, the last line (the kilometres) goes, never the words.
 */

/** The dial's letters: how they are written and where they travel. */
internal object DialLetters {
    /** Their middle, from the screen's edge: just inside the Kaaba's track, so the two never meet (in Dubai the Qibla is almost due West). */
    val inset: Dp = 33.dp
    val style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    fun of(t: WearText): List<String> = t.other?.compass ?: if (t.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")
}

/** What stays free between the dial's letters and everything in the middle. */
private val AIR = 3.5.dp

/** The arrow beside the way to turn, and its distance from the words. */
internal val TurnArrow = 16.dp
internal val TurnArrowGap = 4.dp

/** The letters themselves, not the line they stand in: to each side of the text's middle, above and below its baseline. */
internal class Extent(val half: Float, val up: Float, val down: Float)

private class Inks(private val fonts: FontFamily.Resolver) {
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
        return Extent(max(middle - box.left, box.right - middle) / BASE, -box.top / BASE, box.bottom / BASE)
    }
    private companion object { const val BASE = 200f }
}

/** The head of the middle: the degrees to turn (a figure), or a sign (level, figure of eight, the check). */
internal class Head(val figure: String?, val own: Dp, val least: Dp)

/** Where and how large everything stands, px; the places are baselines (the sign's: its middle), below the screen's middle. */
internal class Middle(
    val head: Float, val headAt: Float,
    val words: String, val wordsPx: Float, val wordsLine: Float, val wordsAt: Float, val wordsMiddle: Float, val wordsHalf: Float,
    val notesPx: Float, val notesAt: List<Float>,
)

/** One arrangement of the words: their lines, and how far apart the lines are for a size of 1. */
private class Parted(val lines: List<Extent>, val text: String, val line: Float, val pitch: Float) { val half = lines.maxOf { it.half } }

/** The circle the letters travel on: how far from the middle a line may stand. */
private class LetterRing(private val ring: Float, private val side: Float, private val above: Float, private val below: Float) {
    private fun reach(half: Float): Float = ring.let { r -> val x = half + side; if (x >= r) Float.NEGATIVE_INFINITY else sqrt(r * r - x * x) }
    /** How far down [lines] (half width, top, bottom) are to be moved for each to be clear; null when no move does it. As little as possible. */
    fun place(lines: List<FloatArray>): Float? {
        var least = Float.NEGATIVE_INFINITY; var most = Float.POSITIVE_INFINITY
        for ((half, top, bottom) in lines) {
            val r = reach(half)
            if (r == Float.NEGATIVE_INFINITY) return null
            least = max(least, -(r - below) - top); most = minOf(most, r - above - bottom)
        }
        return if (least <= most) 0f.coerceIn(least, most) else null
    }
}

/**
 * The largest arrangement that is clear of the turning letters. [words]: on up to [lines] lines, not under [wordsLeast];
 * with [arrow], room for it beside them. [notes]: the lines under them, the last of them left out first.
 */
@Composable
internal fun rememberMiddle(
    t: WearText, head: Head?, words: String, wordsStyle: TextStyle, wordsLeast: Dp, lines: Int, arrow: Boolean, notes: List<String>, notesStyle: TextStyle,
): Middle {
    val fonts = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val screen = LocalConfiguration.current.let { minOf(it.screenWidthDp, it.screenHeightDp) }
    val letters = DialLetters.of(t)
    return remember(letters, head?.figure, head?.own, words, wordsStyle, lines, arrow, notes, density, screen, fonts) {
        with(density) { fit(Inks(fonts), measurer, letters, screen.dp.toPx() / 2, head, words, wordsStyle, wordsLeast, lines, arrow, notes, notesStyle) }
    }
}

private fun Density.fit(
    inks: Inks, measurer: TextMeasurer, letters: List<String>, radius: Float,
    head: Head?, words: String, wordsStyle: TextStyle, wordsLeast: Dp, lines: Int, arrow: Boolean, notes: List<String>, notesStyle: TextStyle,
): Middle {
    // The letters as they are drawn: each about the middle of its line.
    var side = 0f; var above = 0f; var below = 0f
    for (l in letters) {
        val ink = inks.of(l, DialLetters.style); val px = DialLetters.style.fontSize.toPx()
        val line = measurer.measure(l, DialLetters.style)
        val base = line.firstBaseline - line.size.height / 2f
        side = max(side, ink.half * px); above = max(above, ink.up * px - base); below = max(below, ink.down * px + base)
    }
    val air = AIR.toPx()
    val ring = LetterRing(radius - DialLetters.inset.toPx(), side + air, above + air, below + air)

    val figure = head?.figure?.let { inks.of(it, Type.numeral(1.sp)) }
    // (Of the ways to part the words the narrowest few for each number of lines.)
    val seen = HashMap<String, Extent>()
    fun ink(line: String) = seen.getOrPut(line) { inks.of(line, wordsStyle) }
    val parted = part(words, lines).groupBy { it.size }.values.flatMap { ways -> ways.sortedBy { ls -> ls.maxOf { ink(it).half } }.take(4) }.map { ls ->
        val each = ls.map { ink(it) }
        val line = max(1.22f, each.maxOf { it.up } + each.maxOf { it.down } + 0.1f)
        val text = ls.joinToString("\n")
        val laid = measurer.measure(text, wordsStyle.copy(lineHeight = line.em, textAlign = TextAlign.Center))
        Parted(each, text, line, if (ls.size == 1) line else (laid.lastBaseline - laid.firstBaseline) / (ls.size - 1) / wordsStyle.fontSize.toPx())
    }
    val said = notes.map { inks.of(it, notesStyle) }
    val beside = if (arrow) (TurnArrow + TurnArrowGap).toPx() / 2 else 0f

    var best: Middle? = null; var bestScore = 0f
    fun attempt(headPx: Float, p: Parted, wordsPx: Float, notesPx: Float, count: Int, gap: Float, anyway: Boolean = false) {
        val all = ArrayList<FloatArray>()
        var y = 0f; var headAt = 0f
        if (head != null) {
            if (figure != null) { headAt = figure.up * headPx; y = headAt + figure.down * headPx; all += floatArrayOf(figure.half * headPx, 0f, y) }
            else { headAt = headPx / 2; y = headPx; all += floatArrayOf(headPx / 2, 0f, y) }
            y += 7.dp.toPx() * gap
        }
        val wordsTop = y; val wordsAt = y + p.lines.first().up * wordsPx
        p.lines.forEachIndexed { i, l ->
            val b = wordsAt + i * p.pitch * wordsPx
            y = b + l.down * wordsPx
            all += floatArrayOf(l.half * wordsPx + beside, b - l.up * wordsPx, y)
        }
        val wordsMiddle = (wordsTop + y) / 2
        if (arrow) all += floatArrayOf(p.half * wordsPx + beside, wordsMiddle - TurnArrow.toPx() * 0.4f, wordsMiddle + TurnArrow.toPx() * 0.4f)
        val notesAt = ArrayList<Float>()
        for (i in 0 until count) {
            y += (if (i == 0) 6.dp.toPx() else 5.dp.toPx()) * gap
            val b = y + said[i].up * notesPx
            y = b + said[i].down * notesPx
            all += floatArrayOf(said[i].half * notesPx, b - said[i].up * notesPx, y); notesAt += b
        }
        // About the middle of the screen, or as near to it as the letters allow.
        for (l in all) { l[1] -= y / 2; l[2] -= y / 2 }
        val move = (ring.place(all) ?: if (anyway) 0f else return) - y / 2
        val score = (if (head == null) 0f else headPx / head.own.toPx()) + 1.2f * wordsPx / wordsStyle.fontSize.toPx() - 0.12f * p.lines.size + 0.15f * gap +
            0.4f * notesPx / notesStyle.fontSize.toPx()
        if (best == null || score > bestScore) {
            bestScore = score
            best = Middle(headPx, headAt + move, p.text, wordsPx, p.line, wordsAt + move, wordsMiddle + move, p.half * wordsPx, notesPx, notesAt.map { it + move })
        }
    }
    val heads = if (head == null) listOf(0f) else steps(head.own.toPx(), head.least.toPx(), 9)
    val wordSizes = steps(wordsStyle.fontSize.toPx(), wordsLeast.toPx(), 7)
    val noteSizes = steps(notesStyle.fontSize.toPx(), 11.5.dp.toPx(), 3)
    for (count in notes.size downTo 0) {
        for (h in heads) for (p in parted) for (w in wordSizes) for (n in if (count == 0) noteSizes.take(1) else noteSizes) for (gap in floatArrayOf(1f, 0.8f, 0.65f)) attempt(h, p, w, n, count, gap)
        best?.let { return it }
    }
    // (No room at all: as small as it goes, rather than nothing.)
    for (p in parted) attempt(heads.last(), p, wordSizes.last(), noteSizes.last(), 0, 0.65f, anyway = true)
    return best!!
}

/** From [own] down to [least] in [count] sizes; only [own] when it is no larger. */
private fun steps(own: Float, least: Float, count: Int): List<Float> =
    if (own <= least) listOf(own) else (0 until count).map { own + (least - own) * it / (count - 1) }

/** [words] on one line, two, ... up to [most]: for each number of lines, every way to part them between words. */
internal fun part(words: String, most: Int): List<List<String>> {
    val w = words.split(' ').filter { it.isNotEmpty() }
    if (w.size <= 1) return listOf(listOf(words))
    fun of(from: Int, lines: Int): List<List<String>> =
        if (lines == 1) listOf(listOf(w.subList(from, w.size).joinToString(" ")))
        else (from + 1..w.size - lines + 1).flatMap { cut -> of(cut, lines - 1).map { listOf(w.subList(from, cut).joinToString(" ")) + it } }
    return (1..minOf(most, w.size)).flatMap { of(0, it) }
}

/** [text] with its first baseline [y] px below the middle of the box, and its own middle [x] px to the right of it. */
@Composable
internal fun BoxScope.Put(text: String, style: TextStyle, px: Float, color: Color, y: Float, x: Float = 0f, line: Float? = null, modifier: Modifier = Modifier) {
    val size: TextUnit = with(LocalDensity.current) { px.toSp() }
    val lines = text.count { it == '\n' } + 1
    Text(
        text, modifier.align(Alignment.Center).wrapContentSize(unbounded = true).layout { m, _ ->
            val p = m.measure(Constraints())
            layout(p.width, p.height) { p.place(x.roundToInt(), (y + p.height / 2f - p[FirstBaseline]).roundToInt()) }
        },
        style = style.copy(fontSize = size, lineHeight = line?.em ?: style.lineHeight), color = color, textAlign = TextAlign.Center, maxLines = lines, softWrap = false,
    )
}

/** Something [size] px large (a sign) with its middle [y] px below the middle of the box and [x] px to the right of it. */
@Composable
internal fun BoxScope.PutSign(y: Float, x: Float = 0f, content: @Composable () -> Unit) {
    Box(Modifier.align(Alignment.Center).layout { m, _ ->
        val p = m.measure(Constraints())
        layout(p.width, p.height) { p.place(x.roundToInt(), y.roundToInt()) }
    }) { content() }
}
