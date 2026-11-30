package com.noor.app.widget.editor

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.bleed
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.adhan.SegmentedColors
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.theme.NoorTheme

/** What stands faint while it waits for another choice. */
internal const val WAITING = 0.42f

/** The name of a group of choices: quiet small capitals, as the sections of Settings and of Minhad Studio. */
@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, letterSpacing = 0.9.sp), color = pageInk(NoorTheme.colors.textMuted),
            modifier = Modifier.weight(1f).semantics { heading() })
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = pageInk(NoorTheme.colors.textSecondary))
    }
}

/** Why a choice waits for another, or a line of help, under it. */
@Composable
internal fun Reason(text: String, modifier: Modifier = Modifier) {
    Text(text, style = FootnoteStyle, color = pageInk(NoorTheme.colors.textSecondary), modifier = modifier)
}

/** The page says a colour gave way to one that reads. */
@Composable
internal fun Notice(text: String) {
    val c = NoorTheme.colors
    Text(text, style = FootnoteStyle, color = c.textPrimary,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.warning.copy(alpha = if (c.isDark) 0.16f else 0.14f)).padding(horizontal = 12.dp, vertical = 8.dp))
}

/**
 * The tabs: the app's segmented control ([com.noor.app.ui.adhan.Segmented]: the same track, the same gold thumb sliding
 * to its place on a spring), with a sign over each word, as Minhad Studio's tabs are: four of them stay readable at
 * 320 dp, at large type and in Arabic, and can be told apart without reading.
 */
@Composable
internal fun EditorTabs(tabs: List<EditorTab>, selected: EditorTab, onSelect: (EditorTab) -> Unit, modifier: Modifier = Modifier) {
    EditorSegments(tabs.map { stringResource(it.title) }, tabs.indexOf(selected), { onSelect(tabs[it]) }, modifier, tabs.map { it.icon })
}

@Composable
internal fun EditorSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, icons: List<ImageVector>? = null) {
    val c = NoorTheme.colors
    val motion = LocalAmbientMotion.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val thumb = RoundedCornerShape(13.dp)
    val grow = limitedGrowth(1.15f)
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SegmentedColors.track(c)).padding(3.dp)) {
        val cell = maxWidth / labels.size
        val x by animateDpAsState(cell * selected.coerceAtLeast(0), if (motion) spring(dampingRatio = 0.82f, stiffness = 520f) else snap(), label = "tab")
        if (selected >= 0) Box(Modifier.matchParentSize()) { Box(Modifier.offset(x = x).width(cell).fillMaxHeight().clip(thumb).background(SegmentedColors.thumb(c))) }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                val ink = if (on) SegmentedColors.selectedLabel(c) else SegmentedColors.label(c)
                Column(Modifier.weight(1f).heightIn(min = 52.dp).clip(thumb)
                    .selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        if (!on) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onSelect(i)
                    }.padding(horizontal = 2.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    icons?.getOrNull(i)?.let { Icon(it, null, tint = ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.height(2.dp)) }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = (if (icons != null) 12.5.sp else 15.sp) * grow, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                        color = ink)
                }
            }
        }
    }
}

/**
 * A single choice as capsules on one line, scrolling sideways past the page's edges when they are many. Waiting for
 * another choice ([enabled] false): faint, and nothing to touch.
 */
@Composable
internal fun <T> EditorChips(options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, onSelect: (T) -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Page.Margin).selectableGroup()
        .then(if (enabled) Modifier else Modifier.alpha(WAITING)),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(Modifier.heightIn(min = 48.dp)
                .selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = withTick { onSelect(value) }),
                contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp), maxLines = 1,
                    color = if (on) c.onGold else c.textSecondary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.goldFill else c.glassRaised).heightIn(min = 36.dp).padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

/** A labelled choice: its name, a line of why it waits (or of help), its capsules. */
@Composable
internal fun <T> ChoiceGroup(label: String, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, note: String? = null, onSelect: (T) -> Unit) {
    Column {
        GroupLabel(label, Modifier.then(if (enabled) Modifier else Modifier.alpha(0.7f)))
        if (note != null) Reason(note, Modifier.padding(bottom = 2.dp))
        EditorChips(options, selected, enabled, onSelect)
    }
}

/**
 * A row with a switch. With [onOpen], the row's name leads on to more choices (a chevron after it says so) and the
 * switch alone turns it; without, the whole row is the switch. Waiting for another choice: faint and still, with [note]
 * saying what it waits for.
 */
@Composable
internal fun SwitchRow(title: String, checked: Boolean, enabled: Boolean = true, note: String? = null, icon: ImageVector? = null,
                       onOpen: (() -> Unit)? = null, openTag: String = "", onChange: (Boolean) -> Unit) {
    val c = NoorTheme.colors
    val tick = withTick(onChange)
    val shown = stringResource(R.string.w033_shown); val hidden = stringResource(R.string.w033_hidden)
    val more = stringResource(R.string.w033_more_choices, title)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (onOpen == null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = tick).semantics { stateDescription = if (checked) shown else hidden; if (!enabled) disabled() } else Modifier)
        .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 52.dp)
            .then(if (onOpen != null) Modifier.testTag(openTag).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = withTick(onOpen)).semantics { contentDescription = more } else Modifier)
            .then(if (enabled) Modifier else Modifier.alpha(WAITING)).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f, fill = false)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                if (note != null) Text(note, style = FootnoteStyle, color = c.textSecondary)
            }
            if (onOpen != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.padding(start = 2.dp).size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        if (onOpen == null) Box(if (enabled) Modifier else Modifier.alpha(WAITING)) { NoorSwitch(checked, null) }
        else Box(Modifier.sizeIn(minWidth = 52.dp, minHeight = 48.dp).then(if (enabled) Modifier else Modifier.alpha(WAITING)).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = tick)
            .semantics { contentDescription = title; stateDescription = if (checked) shown else hidden; if (!enabled) disabled() }, contentAlignment = Alignment.Center) { NoorSwitch(checked, null) }
    }
}

/** A row that only leads on (no switch). */
@Composable
internal fun OpenRow(title: String, icon: ImageVector? = null, tag: String = "", onOpen: () -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.testTag(tag).fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = withTick(onOpen)).padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
        Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun RowDivider(start: Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(0.5.dp).background(NoorTheme.colors.separator))
}

@Composable
internal fun GoldSlider(value: Float, range: ClosedFloatingPointRange<Float>, label: String, steps: Int = 0, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, steps = steps,
        colors = SliderDefaults.colors(thumbColor = NoorTheme.colors.gold, activeTrackColor = NoorTheme.colors.gold,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        modifier = modifier.semantics { contentDescription = label })
}

/** A slider with its name, its value at the end of the name's line, and a sign at each end of the track saying which way is which. */
@Composable
internal fun SliderGroup(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0,
                         low: (@Composable RowScope.() -> Unit)? = null, high: (@Composable RowScope.() -> Unit)? = null, onChange: (Float) -> Unit) {
    Column {
        GroupLabel(label, trailing = valueText)
        Row(verticalAlignment = Alignment.CenterVertically) {
            low?.invoke(this)
            GoldSlider(value, range, label, steps, Modifier.weight(1f).padding(horizontal = if (low != null) 8.dp else 0.dp), onChange)
            high?.invoke(this)
        }
    }
}

/** Colours to choose from as round swatches on one line, the chosen one ringed and ticked; each named for a screen reader. */
@Composable
internal fun <T> SwatchRow(items: List<T>, selected: T?, fill: (T) -> Brush, name: @Composable (T) -> String, enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null, onSelect: (T) -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Page.Margin).selectableGroup()
        .then(if (enabled) Modifier else Modifier.alpha(WAITING)),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { item ->
            val on = item == selected
            val label = name(item)
            Box(Modifier.size(48.dp).selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = withTick { onSelect(item) })
                .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).clip(CircleShape).then(if (on) Modifier.border(2.dp, c.textPrimary, CircleShape) else Modifier)
                    .padding(if (on) 5.dp else 2.dp).clip(CircleShape).background(fill(item)).border(0.5.dp, c.outline, CircleShape))
            }
        }
        trailing?.invoke()
    }
}

/**
 * A small picture to choose by (a ready-made look, a shape, a background): the picture in a frame of [boxW]×[boxH],
 * its name under it, the chosen one ringed in gold with a tick.
 */
@Composable
internal fun PictureTile(name: String, selected: Boolean, boxW: Dp, boxH: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, picture: @Composable () -> Unit) {
    val c = NoorTheme.colors
    val grow = limitedGrowth(1.15f)
    // The one worn is brought into view (its row scrolls sideways): a page that opened on "Two colours" showed five
    // backgrounds none of which was ticked.
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (selected) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { bring.bringIntoView() } }
    Column(modifier.width(boxW + 8.dp).bringIntoViewRequester(bring).clip(RoundedCornerShape(16.dp))
        .selectable(selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = withTick(onClick)),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(boxW + 8.dp, boxH + 8.dp), contentAlignment = Alignment.Center) {
            picture()
            if (selected) Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(c.goldFill), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = c.onGold, modifier = Modifier.size(14.dp))
            }
        }
        // (Two lines where a name needs them: "Like the phone" under a 60 dp picture was "Like the p…".)
        Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp * grow, lineHeight = 15.sp * grow, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = if (selected) c.textPrimary else pageInk(c.textSecondary), modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
    }
}

/** A widget's small picture inside a [PictureTile], in the launcher's corner; a quiet pane until it is drawn; ringed in gold when chosen. */
@Composable
internal fun MiniPicture(bitmap: android.graphics.Bitmap?, w: Dp, h: Dp, selected: Boolean, corner: Dp) {
    val c = NoorTheme.colors
    Box(Modifier.size(w + 8.dp, h + 8.dp).then(if (selected) Modifier.border(2.dp, c.goldFill, RoundedCornerShape(corner + 4.dp)) else Modifier), contentAlignment = Alignment.Center) {
        Box(Modifier.size(w, h).clip(RoundedCornerShape(corner)).background(c.glass)) {
            if (bitmap != null) androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().fillMaxHeight(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
        }
    }
}

internal fun solid(color: Int): Brush = SolidColor(Color(color))
