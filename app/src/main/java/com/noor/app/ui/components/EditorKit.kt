package com.noor.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.adhan.SegmentedColors
import com.noor.app.ui.theme.LocalBackdrop
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky

/*
 * The editors' one system (0.33's review round: "the tabs, undo/redo and the confirm button differ ... pick one system
 * for all three"). Minhad Studio (the watch face) and the widget editor are siblings: both put the thing edited at the
 * top and four tabs under it, and both are built from these parts, so they cannot drift apart again:
 *
 * - [EditorBar]: Undo and Redo at the start, the name of what is edited in the middle, **Done** at the end. Both editors
 *   keep every change the moment it is made; "Done" says the editing is over (Studio: back to the gallery, the widget:
 *   back to the home screen). Nothing is lost by it and nothing else is needed, so neither says "Save".
 * - [EditorTabs]: the app's segmented control (the gold thumb of every other choice in Minhad), a sign over each word,
 *   and the signs alone when a word would not fit (large text, a narrow phone), still named for TalkBack.
 * - [EditorSlider]: a round thumb, no stop dot at the end of the track (it read as a second handle), a mark where the
 *   usual value is, and tracks that show the colour being chosen.
 * - [fadeSides]: a row that scrolls sideways fades at the side where more is hidden, instead of cutting a tile in two.
 */

/** Words on the page's own sky (no glass under them): [ink] where it reads at 4.5:1 on the whole page, else the nearest colour towards the main text that does. */
@Composable
fun editorSkyInk(ink: Color): Color {
    val b = LocalBackdrop.current
    val primary = NoorTheme.colors.textPrimary
    return remember(ink, primary, b) {
        val grounds = (0..10).map { b.at(it / 10f) }
        fun reads(c: Color) = grounds.all { Sky.contrast(c, it) >= 4.5 }
        if (reads(ink)) ink else (1..20).map { Sky.mix(ink, primary, it / 20f) }.firstOrNull(::reads) ?: primary
    }
}

/**
 * The bar of an editor: [start] (Undo and Redo, or a page's Back), the [title] centred on the screen, [end] (Done).
 * The title has the room between the wider of the two ends and never ends in "…": it grows with the phone's text to
 * 130 %, then, where it still does not fit, it is set smaller (to 13 sp at the least), and only then takes a second line.
 */
@Composable
fun EditorBar(title: String, modifier: Modifier = Modifier, start: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) {
    val c = NoorTheme.colors
    Layout(
        content = {
            Box { start() }
            FitTitle(title, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp * limitedGrowth(1.3f)), c.textPrimary)
            Box { end() }
        },
        modifier = modifier.fillMaxWidth().heightIn(min = Page.BarHeight),
    ) { m, cs ->
        val w = cs.maxWidth
        val s = m[0].measure(Constraints(maxWidth = w / 2, maxHeight = cs.maxHeight))
        val e = m[2].measure(Constraints(maxWidth = w / 2, maxHeight = cs.maxHeight))
        val side = maxOf(s.width, e.width) + 4.dp.roundToPx()
        val t = m[1].measure(Constraints(minWidth = 0, maxWidth = (w - 2 * side).coerceAtLeast(0)))
        val h = maxOf(Page.BarHeight.roundToPx(), t.height + 8.dp.roundToPx(), s.height, e.height)
        layout(w, h) {
            s.placeRelative(0, (h - s.height) / 2)
            e.placeRelative(w - e.width, (h - e.height) / 2)
            t.placeRelative((w - t.width) / 2, (h - t.height) / 2)
        }
    }
}

/** A title that fits its width without an ellipsis: smaller first (to [min] at the least), then on two lines. */
@Composable
fun FitTitle(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, min: Float = 13f) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val density = LocalDensity.current
        val fitted = remember(text, style, room, density) {
            var size = style.fontSize.value
            val floor = minOf(min, size)
            while (size > floor && measurer.measure(text, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width > room) size -= 0.5f
            style.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp)
        }
        Text(text, style = fitted, color = color, textAlign = TextAlign.Center, maxLines = 2, softWrap = true,
            modifier = Modifier.semantics { heading() })
    }
}

/** Undo and Redo, at the start of an editor's bar: 48 dp each, faint (and said so to TalkBack) when there is nothing to undo or redo. */
@Composable
fun EditorUndoRedo(canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 4.dp)) {
        BarIcon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.studio_undo), canUndo, onUndo)
        BarIcon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.studio_redo), canRedo, onRedo)
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = editorSkyInk(NoorTheme.colors.textPrimary)
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = withTick(onClick)).semantics { contentDescription = label; if (!enabled) disabled() },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(24.dp).alpha(if (enabled) 1f else 0.34f))
    }
}

/** "Done", at the end of an editor's bar: the editing is over (every change is already kept). */
@Composable
fun EditorDone(onDone: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.padding(end = 4.dp).sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = withTick(onDone)).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.studio_done), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp * limitedGrowth(1.3f)),
            color = editorSkyInk(NoorTheme.colors.goldText), maxLines = 1, softWrap = false)
    }
}

/**
 * The tabs of an editor: the app's segmented control (its track, its gold thumb sliding on a spring, its inks:
 * `SegmentedContrastTest`), with a sign over each word. Where any word would not fit its tab on one line (a narrow phone,
 * large text, Arabic), every tab shows its sign alone, larger, and is still named by its word for TalkBack: a tab is
 * never "Always-…".
 */
@Composable
fun EditorTabs(labels: List<String>, icons: List<ImageVector>?, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val motion = LocalAmbientMotion.current
    val haptics = LocalHapticFeedback.current
    val thumb = RoundedCornerShape(13.dp)
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = (if (icons != null) 12.5.sp else 15.sp) * limitedGrowth(1.15f))
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SegmentedColors.track(c)).padding(3.dp)) {
        val cell = maxWidth / labels.size
        val room = with(LocalDensity.current) { (cell - 8.dp).roundToPx() }
        val signsOnly = icons != null && remember(labels, style, room) {
            labels.any { measurer.measure(it, style.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false).size.width > room }
        }
        val x by animateDpAsState(cell * selected.coerceAtLeast(0), if (motion) spring(dampingRatio = 0.82f, stiffness = 520f) else snap(), label = "tab")
        if (selected >= 0) Box(Modifier.matchParentSize()) { Box(Modifier.offset(x = x).width(cell).fillMaxHeight().clip(thumb).background(SegmentedColors.thumb(c))) }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                val ink = if (on) SegmentedColors.selectedLabel(c) else SegmentedColors.label(c)
                Column(Modifier.weight(1f).heightIn(min = 52.dp).clip(thumb)
                    .selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        if (!on) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(i)
                    }
                    .then(if (signsOnly) Modifier.semantics { contentDescription = label } else Modifier)
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val icon = icons?.getOrNull(i)
                    if (signsOnly && icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(26.dp))
                    else {
                        if (icon != null) { Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.height(2.dp)) }
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            style = style.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), color = ink)
                    }
                }
            }
        }
    }
}

/** What an [EditorSlider]'s track shows. */
sealed interface SliderTrack {
    /** A quiet track, gold up to the thumb (an amount: transparency, text size). */
    data object Amount : SliderTrack
    /** The colours the slider runs through, under the whole track (hue: the rainbow; strength: grey to the colour). */
    data class Colours(val colours: List<Color>) : SliderTrack
}

/** The size of an [EditorSlider]'s thumb; the track runs from the thumb's centre at one end to its centre at the other. */
private val ThumbSize = 26.dp

/**
 * A slider of the editors: a round thumb (filled with the colour chosen, on a colour track), no stop dot at the track's
 * end (round 1 of the review: "looks like a second handle"), and, where there is a usual value ([mark]: 100 % of the
 * text size), a short line across the track there and its name under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSlider(
    value: Float, range: ClosedFloatingPointRange<Float>, label: String, onChange: (Float) -> Unit, modifier: Modifier = Modifier,
    steps: Int = 0, track: SliderTrack = SliderTrack.Amount, thumbColour: Color? = null, mark: Pair<Float, String>? = null, enabled: Boolean = true,
) {
    val c = NoorTheme.colors
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val v = value.coerceIn(range.start, range.endInclusive)
    val frac = (v - range.start) / span
    val clear = SliderDefaults.colors(thumbColor = Color.Transparent, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent, disabledThumbColor = Color.Transparent,
        disabledActiveTrackColor = Color.Transparent, disabledInactiveTrackColor = Color.Transparent)
    Column(modifier) {
        Slider(
            v, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label }, enabled = enabled, steps = steps, colors = clear, valueRange = range,
            thumb = {
                val fill = thumbColour ?: Color.White
                Box(Modifier.size(ThumbSize).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White).padding(if (thumbColour != null) 3.dp else 0.dp)
                    .clip(CircleShape).background(fill).border(0.5.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
            },
            track = {
                Canvas(Modifier.fillMaxWidth().height(if (track is SliderTrack.Colours) 10.dp else 6.dp)) {
                    val h = size.height; val r = CornerRadius(h / 2f)
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    when (track) {
                        is SliderTrack.Colours -> {
                            val cols = if (rtl) track.colours.reversed() else track.colours
                            drawRoundRect(Brush.horizontalGradient(cols), cornerRadius = r)
                            drawRoundRect(Color.Black.copy(alpha = 0.14f), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(0.5.dp.toPx()))
                        }
                        SliderTrack.Amount -> {
                            drawRoundRect(c.textMuted.copy(alpha = if (c.isDark) 0.28f else 0.22f), cornerRadius = r)
                            val w = size.width * frac
                            drawRoundRect(c.goldFill, topLeft = Offset(if (rtl) size.width - w else 0f, 0f), size = Size(w, h), cornerRadius = r)
                        }
                    }
                    mark?.let { (at, _) ->
                        val f = ((at - range.start) / span).coerceIn(0f, 1f)
                        val x = if (rtl) size.width * (1f - f) else size.width * f
                        drawLine(c.textPrimary.copy(alpha = 0.7f), Offset(x, -5.dp.toPx()), Offset(x, h + 5.dp.toPx()), strokeWidth = 2.dp.toPx())
                    }
                }
            },
        )
        if (mark != null) BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 16.dp)) {
            val f = ((mark.first - range.start) / span).coerceIn(0f, 1f)
            val x = ThumbSize / 2 + (maxWidth - ThumbSize) * f
            val words = mark.second
            Text(words, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp * limitedGrowth(1.2f)), color = editorSkyInk(c.textSecondary), maxLines = 1, softWrap = false,
                modifier = Modifier.layoutCentredAt(x))
        }
    }
}

/** Places a thing with its centre at [x] from the start (kept inside its parent). */
private fun Modifier.layoutCentredAt(x: Dp): Modifier = this.layout { m, cs ->
    val p = m.measure(cs.copy(minWidth = 0))
    layout(cs.maxWidth, p.height) { p.placeRelative((x.roundToPx() - p.width / 2).coerceIn(0, (cs.maxWidth - p.width).coerceAtLeast(0)), 0) }
}

/** The colours of a hue track: the whole circle, at full strength. */
fun hueTrack(): List<Color> = (0..12).map { Color.hsv(it * 30f % 360f, 0.85f, 1f) }

/**
 * A row that scrolls sideways ([scroll]) fades out over its last [width] at each side where more of it is hidden, so a
 * tile at the edge reads as "more this way", not as cut (round 1 of the review: "Nigh…" and "Custom" cut at the edge).
 */
fun Modifier.fadeSides(scroll: ScrollState, width: Dp = 28.dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val f = width.toPx().coerceAtMost(size.width / 3f)
    if (f <= 0f) return@drawWithContent
    val rtl = layoutDirection == LayoutDirection.Rtl
    // (In a right-to-left row the start, where scrolling begins, is on the right.)
    val hiddenLeft = if (rtl) scroll.value < scroll.maxValue else scroll.value > 0
    val hiddenRight = if (rtl) scroll.value > 0 else scroll.value < scroll.maxValue
    if (hiddenLeft) drawRect(Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = 0f, endX = f), size = Size(f, size.height), blendMode = BlendMode.DstOut)
    if (hiddenRight) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = size.width - f, endX = size.width), topLeft = Offset(size.width - f, 0f),
        size = Size(f, size.height), blendMode = BlendMode.DstOut)
}
