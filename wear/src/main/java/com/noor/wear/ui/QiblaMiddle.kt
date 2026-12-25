package com.noor.wear.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.wear.WearText
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * 0.37: what stands in the middle of the Qibla's dial. The dial's letters (N E S W) turn round it, so whatever stands there
 * is clear of them only if it is clear of the whole circle they travel on: a figure that had room beside a letter at one
 * heading had the letter on it at the next. The layout the screen has always had is worked out first; where it is clear of
 * the letters it stays as it is. Where it is not, it gives way only as far as they demand: the block's place first, then the
 * gaps, then the sizes. Where there is no room for all of it, the last line (the kilometres) goes, never the words.
 */

/** The dial's letters: how they are written and where they travel. */
internal object DialLetters {
    /** Their middle, from the screen's edge: just inside the Kaaba's track, so the two never meet (in Dubai the Qibla is almost due West). */
    val inset: Dp = 33.dp
    val style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    fun of(t: WearText): List<String> = t.other?.compass ?: if (t.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")
}

/** What stays free between the dial's letters and everything in the middle (3 dp, and what rounding each to whole pixels may take). */
private val AIR = 4.1.dp

/** The arrow beside the way to turn, and its distance from the words. */
internal val TurnArrow = 16.dp
internal val TurnArrowGap = 4.dp

/** The head of the middle: the degrees to turn (every [figures] that may stand there: nothing is to move as they count down), or a sign (level, figure of eight, the check); [box]: the height it takes, [below]: what is kept free under that. */
internal class Head(val figures: List<String>, val own: Dp, val least: Dp, val box: Dp, val below: Dp)

/** Where and how large everything stands, px; the places are baselines (the sign's: its middle), below the screen's middle. */
internal class Middle(
    val head: Float, val headAt: Float,
    val words: String, val wordsPx: Float, val wordsLine: Float, val wordsAt: Float, val wordsMiddle: Float, val wordsHalf: Float,
    val notesPx: Float, val notesAt: List<Float>,
)

/** One arrangement of the words: their lines, and how far apart the lines are for a size of 1: as ever, and at the least. */
private class Parted(val lines: List<Extent>, val text: String, val ever: Float, val changed: Float) {
    /** Half of what the lines count as: the arrow stands beside that. */
    val half = lines.maxOf { it.wide } / 2
    private val tight = minOf(ever, max(1.22f, lines.maxOf { it.up } + lines.maxOf { it.down } + 0.18f))
    fun line(gap: Float) = tight + (ever - tight) * ((gap - GAPS.last()) / (1f - GAPS.last()))
}

/** The circle the letters' middles travel on, less the air: how far from the middle a line may stand. */
private class LetterRing(private val ring: Float, private val letters: List<Letter>) {
    /** A letter, from its place on the circle: to each side, upwards, downwards. (Each for itself: ش is wide, ج goes deep, none is both.) */
    class Letter(val side: Float, val above: Float, val below: Float)
    private fun reach(half: Float): Float = half.let { if (it >= ring) Float.NEGATIVE_INFINITY else sqrt(ring * ring - it * it) }
    /** How far down [lines] (half width, top, bottom) are to be moved for each to be clear; null when no move does it. As little as possible. */
    fun place(lines: List<FloatArray>): Float? {
        var least = Float.NEGATIVE_INFINITY; var most = Float.POSITIVE_INFINITY
        for ((half, top, bottom) in lines) for (l in letters) {
            val r = reach(half + l.side)
            if (r == Float.NEGATIVE_INFINITY) return null
            least = max(least, -(r - l.below) - top); most = minOf(most, r - l.above - bottom)
        }
        return if (least <= most) 0f.coerceIn(least, most) else null
    }
}

/**
 * The middle as it always was ([words] in [style] on up to [lines] lines [width] wide; with [arrow], beside it; [notes]: the
 * lines under them), or as near to it as the turning letters allow; the words not under [least].
 */
@Composable
internal fun rememberMiddle(
    t: WearText, head: Head?, words: String, style: TextStyle, width: Dp, lines: Int, least: Dp, arrow: Boolean, notes: List<String>, notesStyle: TextStyle,
): Middle {
    val fonts = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val screen = LocalConfiguration.current.let { minOf(it.screenWidthDp, it.screenHeightDp) }
    val letters = DialLetters.of(t)
    return remember(letters, head?.figures, head?.own, words, style, width, lines, arrow, notes, density, screen, fonts) {
        with(density) { fit(Inks(fonts), measurer, letters, screen.dp.toPx() / 2, head, words, style, width, lines, least, arrow, notes, notesStyle) }
    }
}

private fun Density.fit(
    inks: Inks, measurer: TextMeasurer, letters: List<String>, radius: Float,
    head: Head?, words: String, style: TextStyle, width: Dp, lines: Int, least: Dp, arrow: Boolean, notes: List<String>, notesStyle: TextStyle,
): Middle {
    // The letters as they are drawn: each about the middle of its line.
    val drawn = letters.map { l ->
        val ink = inks.of(l, DialLetters.style); val px = DialLetters.style.fontSize.toPx()
        val line = measurer.measure(l, DialLetters.style)
        val base = line.firstBaseline - line.size.height / 2f
        LetterRing.Letter(ink.half * px, ink.up * px - base, ink.down * px + base)
    }
    val ring = LetterRing(radius - DialLetters.inset.toPx() - AIR.toPx(), drawn)

    // As it always was: a column about the screen's middle. Its baselines, from its top.
    val ownHead = head?.own?.toPx() ?: 0f; val ownWords = style.fontSize.toPx(); val ownNotes = notesStyle.fontSize.toPx()
    val figure = head?.figures?.takeIf { it.isNotEmpty() }?.map { inks.of(it, Type.numeral(it, 1.sp)) }?.let { all -> Extent(all.maxOf { it.half }, all.maxOf { it.up }, all.maxOf { it.down }, all.maxOf { it.wide }) }
    var y = 0f; var headAt = 0f
    if (head != null) {
        val box = head.box.toPx()
        headAt = box / 2
        if (figure != null) headAt += measurer.measure(head.figures[0], Type.numeral(head.figures[0], head.own.toSp())).let { it.firstBaseline - it.size.height / 2f }
        y = box + head.below.toPx()
    }
    val laid = measurer.measure(words, style, softWrap = lines > 1, constraints = Constraints(maxWidth = if (lines > 1) width.roundToPx() else Constraints.Infinity))
    val own = (0 until laid.lineCount).map { words.substring(laid.getLineStart(it), laid.getLineEnd(it)).trim() }
    val row = max(laid.size.height.toFloat(), if (arrow) TurnArrow.toPx() else 0f)
    val wordsAt = y + (row - laid.size.height) / 2 + laid.firstBaseline
    y += row
    val notesAt = ArrayList<Float>()
    notes.forEachIndexed { i, n -> if (i == 0) y += 3.dp.toPx(); val m = measurer.measure(n, notesStyle); notesAt += y + m.firstBaseline; y += m.size.height }
    val up = y / 2

    val ever = if (own.size > 1) (laid.lastBaseline - laid.firstBaseline) / (own.size - 1) / ownWords else style.lineHeight.toPx() / ownWords
    fun parted(ls: List<String>, changed: Float): Parted {
        val each = ls.map { inks.of(it, style) }
        // (Two Arabic lines stood in each other's room: "البوصلة…" under the marks of "جارٍ تشغيل".)
        val apart = each.zipWithNext { a, b -> a.down + b.up }.maxOrNull() ?: 0f
        return Parted(each, ls.joinToString("\n"), max(ever, apart + 0.12f), changed)
    }
    val ways = listOf(parted(own, 0f)) + part(words, lines).filter { it != own }.map { parted(it, 0.4f + 0.3f * max(0, it.size - own.size)) }
    val said = notes.map { inks.of(it, notesStyle) }
    val beside = if (arrow) (TurnArrow + TurnArrowGap).toPx() / 2 else 0f
    // The gaps between the letters themselves, as they always were.
    val first = ways[0]; val last = first.lines.last()
    val headFoot = if (figure != null) headAt + figure.down * ownHead else headAt + ownHead / 2
    val headGap = wordsAt - first.lines[0].up * ownWords - headFoot
    val wordsFoot = wordsAt + (own.size - 1) * ever * ownWords + last.down * ownWords
    val noteGap = if (notes.isEmpty()) 0f else notesAt[0] - said[0].up * ownNotes - wordsFoot
    val lineGap = if (notes.size < 2) 0f else notesAt[1] - said[1].up * ownNotes - notesAt[0] - said[0].down * ownNotes
    val calm = 10.dp.toPx()
    /** What the smaller [gap] costs: little down to 10 dp, much below. */
    fun lost(gap: Float, now: Float) = if (gap <= 0f) 0f else 0.5f * (1f - now / gap) + 0.09f * max(0f, minOf(calm, gap) - now) / 1.dp.toPx()

    var best: Middle? = null; var bestCost = Float.POSITIVE_INFINITY
    fun attempt(h: Float, p: Parted, w: Float, n: Float, count: Int, gap: Float, anyway: Boolean = false) {
        val headPx = ownHead * h; val wordsPx = ownWords * w; val notesPx = ownNotes * n
        // (A gap that was none, letters into each other's room, stays what it was.)
        fun less(own: Float) = if (own > 0f) own * gap else own
        val cost = 3f * (1f - h) + 4f * (1f - w) + 3f * (1f - n) + p.changed + (if (head != null) lost(headGap, less(headGap)) else 0f) + (if (count > 0) lost(noteGap, less(noteGap)) else 0f)
        if (cost >= bestCost) return
        val all = ArrayList<FloatArray>()
        // Built up from the head's place; then its middle on the old one's.
        var foot = 0f; var at = 0f
        if (head != null) {
            at = headAt
            val top = if (figure != null) headAt - figure.up * headPx else headAt - headPx / 2
            foot = if (figure != null) headAt + figure.down * headPx else headAt + headPx / 2
            all += floatArrayOf((figure?.half ?: 0.5f) * headPx, top, foot)
        }
        val line = p.line(gap)
        val base = if (head != null) foot + less(headGap) + p.lines[0].up * wordsPx else wordsAt
        val wordsTop = base - p.lines[0].up * wordsPx
        p.lines.forEachIndexed { i, l ->
            val b = base + i * line * wordsPx
            foot = b + l.down * wordsPx
            all += floatArrayOf(l.half * wordsPx + beside, b - l.up * wordsPx, foot)
        }
        val wordsMiddle = if (p.lines.size == 1) base + (y0(laid.size.height, laid.firstBaseline)) * w else (wordsTop + foot) / 2
        if (arrow) all += floatArrayOf(p.half * wordsPx + beside, wordsMiddle - TurnArrow.toPx() * 0.4f, wordsMiddle + TurnArrow.toPx() * 0.4f)
        val bases = ArrayList<Float>()
        for (i in 0 until count) {
            val b = foot + less(if (i == 0) noteGap else lineGap) + said[i].up * notesPx
            foot = b + said[i].down * notesPx
            all += floatArrayOf(said[i].half * notesPx, b - said[i].up * notesPx, foot); bases += b
        }
        // The old block's middle, from its first letters to its last.
        val oldTop = if (figure != null) headAt - figure.up * ownHead else if (head != null) headAt - ownHead / 2 else wordsAt - first.lines[0].up * ownWords
        val oldFoot = if (count == 0) wordsFoot else notesAt[count - 1] + said[count - 1].down * ownNotes
        val move = (oldTop + oldFoot) / 2 - up - (all[0][1] + foot) / 2
        for (l in all) { l[1] += move; l[2] += move }
        val aside = ring.place(all) ?: if (anyway) 0f else return
        val whole = cost + 0.02f * abs(aside) / 1.dp.toPx()
        if (whole < bestCost) {
            bestCost = whole
            val m = move + aside
            best = Middle(headPx, at + m, p.text, wordsPx, line, base + m, wordsMiddle + m, p.half * wordsPx, notesPx, bases.map { it + m })
        }
    }
    val heads = if (head == null) listOf(1f) else steps(ownHead, head.least.toPx(), 12)
    val wordSizes = steps(ownWords, least.toPx(), 7)
    val noteSizes = steps(ownNotes, 11.5.dp.toPx(), 3)
    for (count in notes.size downTo 0) {
        for (h in heads) for (p in ways) for (w in wordSizes) for (n in if (count == 0) noteSizes.take(1) else noteSizes) for (gap in GAPS) attempt(h, p, w, n, count, gap)
        best?.let { return it }
    }
    // (No room at all: as small as it goes, rather than nothing.)
    for (p in ways) attempt(heads.last(), p, wordSizes.last(), noteSizes.last(), 0, GAPS.last(), anyway = true)
    return best!!
}

/** From a line's baseline to its middle. */
private fun y0(height: Int, baseline: Float) = height / 2f - baseline

/** How much of the gaps is left where the letters leave little room. */
private val GAPS = floatArrayOf(1f, 0.95f, 0.9f, 0.85f, 0.8f, 0.75f, 0.7f, 0.6f, 0.5f, 0.42f, 0.35f)

/** From [own] down to [least] in [count] steps, as parts of [own]; only 1 when it is no larger. */
private fun steps(own: Float, least: Float, count: Int): List<Float> =
    if (own <= least) listOf(1f) else (0 until count).map { 1f + (least / own - 1f) * it / (count - 1) }

/** Something [size] px large (a sign) with its middle [y] px below the middle of the box and [x] px to the right of it. */
@Composable
internal fun BoxScope.PutSign(y: Float, x: Float = 0f, content: @Composable () -> Unit) {
    Box(Modifier.align(Alignment.Center).layout { m, _ ->
        val p = m.measure(Constraints())
        layout(p.width, p.height) { p.place(x.roundToInt(), y.roundToInt()) }
    }) { content() }
}
