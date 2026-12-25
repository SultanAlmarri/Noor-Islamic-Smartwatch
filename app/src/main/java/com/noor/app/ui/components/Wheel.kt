package com.noor.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A scroll wheel (0.17.1), as the Clock app sets the time with: five rows in sight, the one in the middle chosen, a
 * soft band behind it, a tick as each row passes the middle. [loop]: it goes round (the minutes, 0 after 59). A touch
 * on a row brings it to the middle. [label] names the wheel for TalkBack ("Minutes").
 *
 * (0.25) [unit]: what the wheel's numbers count ("h", "min"), written once, small, in the band beside the chosen
 * number, as Apple's pickers do; the numbers turn past it. The band then reads as a sentence: "0 h  25 min  before  Fajr".
 *
 * (0.26) For the alarm editor in Samsung's manner: [visible] rows in sight (3 there), the others' size ([awaySize]) and
 * the chosen row's [weight] set apart, and the numbers' share of a wheel with a unit ([numberShare]). The defaults keep
 * the wheel as it was.
 */
@Composable
fun Wheel(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    loop: Boolean = false,
    rowHeight: Dp = 44.dp,
    /** False when the wheels of a row share one band, drawn behind them all (0.18: one clean line across). */
    band: Boolean = true,
    /** The chosen row's type size; the others are a size smaller. */
    size: Float = 24f,
    unit: String? = null,
    /** 0.26: how many rows are in sight (odd): 5 as on iOS, 3 as Samsung's Clock sets an alarm's time. */
    visible: Int = 5,
    /** 0.26: the type size of the rows away from the middle (a size smaller by default). */
    awaySize: Float = size - 4f,
    /** 0.26: the chosen row's weight (Samsung's Clock writes its large chosen numbers in a regular weight). */
    weight: FontWeight = FontWeight.SemiBold,
    /** 0.26: the unit's type size. */
    unitSize: Float = 13f,
    /** 0.26: with a [unit], the share of the wheel's width the numbers take (the rest is the unit's). */
    numberShare: Float = 0.5f,
) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    val n = items.size
    // (Going round: the list is long and starts in its middle, at the chosen row.)
    val count = if (loop) n * 400 else n
    val first = if (loop) n * 200 + selected.coerceIn(0, n - 1) else selected.coerceIn(0, n - 1)
    val state = rememberLazyListState(first)
    val fling = rememberSnapFlingBehavior(remember(state) { SnapLayoutInfoProvider(state, SnapPosition.Center) })
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onSelect)
    // The row nearest the middle.
    val centre by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: first
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { centre }.distinctUntilChanged().collect { i ->
            if (state.isScrollInProgress) haptics.feel(Feel.TICK)
            pick(i % n)
        }
    }
    // (The words keep to their narrow wheel: they follow the phone's text size up to a tenth larger, no further.)
    val grow = limitedGrowth(1.1f)
    val rows = visible.coerceAtLeast(1) or 1
    val half = rows / 2
    Box(modifier.height(rowHeight * rows).semantics { contentDescription = label; stateDescription = items[centre % n] + (unit?.let { " $it" } ?: "") }, contentAlignment = Alignment.Center) {
        if (band) Box(Modifier.fillMaxWidth().height(rowHeight).clip(RoundedCornerShape(12.dp)).background(c.textMuted.copy(alpha = if (c.isDark) 0.16f else 0.11f)))
        LazyColumn(Modifier.fillMaxWidth().height(rowHeight * rows), state = state, flingBehavior = fling,
            contentPadding = PaddingValues(vertical = rowHeight * half), horizontalAlignment = Alignment.CenterHorizontally) {
            items(count) { i ->
                val on = i == centre
                val away = abs(i - centre)
                Box(
                    Modifier.fillMaxWidth().height(rowHeight)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { scope.launch { state.animateScrollToItem(i) } }
                        // (25 December 2026) TalkBack goes from row to row: each says whether it is the chosen one.
                        .semantics { this.selected = on }
                        .graphicsLayer { alpha = when { away == 0 -> 1f; rows <= 3 -> 0.42f; away == 1 -> 0.55f; else -> 0.25f } },
                    contentAlignment = Alignment.Center,
                ) {
                    val style = MaterialTheme.typography.titleLarge.copy(fontSize = (if (on) size else awaySize).sp * grow, fontWeight = if (on) weight else FontWeight.Normal)
                        // (0.26: numbers larger than the title style's line hold to a line of their own size.)
                        .let { if (size > 26f) it.copy(lineHeight = (size * 1.15f).sp * grow) else it }
                    if (unit == null) Text(items[i % n], maxLines = 1, softWrap = false, style = style, color = if (on) c.textPrimary else c.textSecondary)
                    // (With a unit: the numbers end at the wheel's middle, and the unit begins there.)
                    else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(items[i % n], maxLines = 1, softWrap = false, style = style.merge(com.noor.app.ui.theme.Tabular), color = if (on) c.textPrimary else c.textSecondary,
                            textAlign = TextAlign.End, modifier = Modifier.weight(numberShare))
                        Spacer(Modifier.weight(1f - numberShare))
                    }
                }
            }
        }
        if (unit != null) Row(Modifier.fillMaxWidth().height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(numberShare))
            // (Set down a little, onto the line the larger number stands on.)
            val drop = with(LocalDensity.current) { ((size - unitSize) * 0.36f * grow).sp.toDp() }
            Text(unit, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge.copy(fontSize = unitSize.sp * grow, letterSpacing = 0.sp),
                color = c.textSecondary, modifier = Modifier.weight(1f - numberShare).padding(start = 3.dp, top = drop))
        }
    }
}

/** One wheel of a row of them, for [wheelsThatFit]: the words it can show, as [Wheel] is asked to write them, and its [share] of the row where all have room. */
internal data class WheelWords(
    val items: List<String>, val size: Float, val weight: FontWeight, val share: Float,
    val unit: String? = null, val unitSize: Float = 13f, val numberShare: Float = 0.5f,
)

/** How a row of wheels is set: each one's share of the row, its numbers' share of itself, and the scale of everything written on them. */
internal class WheelRow(val shares: List<Float>, val numberShares: List<Float>, val scale: Float)

/**
 * (Journeys, 25 December 2026) The shares a row of wheels was given, where every word fits its wheel in them. Where one
 * does not (the alarm editor on a 320 dp screen, Android's largest display size: "min" and "before" lost their last
 * letters), each wheel is as wide as its longest word, measured, with the room left over shared between them; and where
 * even that is wider than the row, all of them are written smaller, together. [room]: the row less the gaps in it.
 */
@Composable
internal fun wheelsThatFit(room: Dp, wheels: List<WheelWords>): WheelRow {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val row = MaterialTheme.typography.titleLarge
    val small = MaterialTheme.typography.labelLarge
    val grow = limitedGrowth(1.1f)
    return remember(room, wheels, density, row, small, grow) {
        // (As Wheel writes the chosen row and the unit.)
        fun width(text: String, style: TextStyle): Float = with(density) { measurer.measure(text, style, softWrap = false, maxLines = 1).size.width.toDp().value }
        fun words(k: Float) = wheels.map { w ->
            val style = row.copy(fontSize = (w.size * k).sp * grow, fontWeight = w.weight).let { if (w.unit == null) it else it.merge(Tabular) }
            w.items.maxOf { width(it, style) }
        }
        fun units(k: Float) = wheels.map { w -> w.unit?.let { width(it, small.copy(fontSize = (w.unitSize * k).sp * grow, letterSpacing = 0.sp)) } ?: 0f }
        var words = words(1f); var units = units(1f)
        val all = wheels.sumOf { it.share.toDouble() }.toFloat()
        val fits = wheels.indices.all { i ->
            val w = wheels[i]; val wide = room.value * w.share / all
            if (w.unit == null) words[i] <= wide else words[i] <= wide * w.numberShare && units[i] + 3f <= wide * (1f - w.numberShare)
        }
        if (fits) WheelRow(wheels.map { it.share }, wheels.map { it.numberShare }, 1f)
        else {
            // (Three dp stand between a number and its unit; two more on each side of a word, for the rounding to pixels.)
            val still = wheels.map { if (it.unit == null) 4f else 9f }
            val left = room.value - still.sum()
            var scale = 1f
            // (Measured again at the size found: large text does not shrink evenly, see scaleForWords.)
            for (step in 1..6) {
                val need = words.sum() + units.sum()
                if (need <= left) break
                scale *= 0.99f * left / need; words = words(scale); units = units(scale)
            }
            val spare = (left - words.sum() - units.sum()).coerceAtLeast(0f) / wheels.size
            val wide = wheels.indices.map { words[it] + units[it] + still[it] + spare }
            WheelRow(wide, wheels.indices.map { i -> if (wheels[i].unit == null) wheels[i].numberShare else (words[i] + 3f + spare / 2f) / wide[i] }, scale)
        }
    }
}
