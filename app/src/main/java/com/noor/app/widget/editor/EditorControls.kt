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
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberTooltipState
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.launch
import com.noor.app.ui.components.NameTip
import com.noor.app.ui.components.Sign
import com.noor.app.ui.components.SignView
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
import com.noor.app.ui.components.fadeSides
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.withFeel

/** What stands faint while it waits for another choice. */
internal const val WAITING = 0.42f

/** The name of a group of choices: quiet small capitals, as the sections of Settings and of Minhad Studio. */
@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, letterSpacing = 0.9.sp), color = pageInk(NoorTheme.colors.textMuted),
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

/** The tabs: the editors' one tab control ([com.noor.app.ui.components.EditorTabs]), the same in Minhad Studio. */
@Composable
internal fun EditorTabs(tabs: List<EditorTab>, selected: EditorTab, onSelect: (EditorTab) -> Unit, modifier: Modifier = Modifier) {
    EditorSegments(tabs.map { stringResource(it.title) }, tabs.indexOf(selected), { onSelect(tabs[it]) }, modifier, tabs.map { it.icon })
}

@Composable
internal fun EditorSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, icons: List<ImageVector>? = null) {
    com.noor.app.ui.components.EditorTabs(labels, icons, selected, onSelect, modifier)
}

/**
 * A single choice as capsules, wrapping onto a second line when they do not fit on one (0.33's review: a row that ran
 * past the screen's edge cut "Night" to "Nigh…": every choice is in sight). Waiting for another choice ([enabled]
 * false): faint, and nothing to touch.
 *
 * (0.35) With [signs], a choice that has one shows it in place of its word (the text's position, a sample of the digits):
 * TalkBack still reads the word, and the word comes up in a small tooltip as the choice is made, or on a long press.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun <T> EditorChips(options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, signs: List<Sign?>? = null, onSelect: (T) -> Unit) {
    val c = NoorTheme.colors
    val scope = rememberCoroutineScope()
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().selectableGroup()
        .then(if (enabled) Modifier else Modifier.alpha(WAITING)),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, (value, label) ->
            val on = value == selected
            val sign = signs?.getOrNull(i)
            val tip = rememberTooltipState()
            val style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp)
            val ink = if (on) c.onGold else c.textSecondary
            val capsule = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.goldFill else c.glassRaised).heightIn(min = 36.dp)
            @Composable fun chip() = Box(Modifier.heightIn(min = 48.dp)
                .selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = withFeel(Feel.TICK) {
                    onSelect(value)
                    if (sign != null) scope.launch { tip.show() }
                })
                .then(if (sign != null) Modifier.semantics { contentDescription = label } else Modifier),
                contentAlignment = Alignment.Center) {
                if (sign == null) Text(label, style = style, maxLines = 1, color = ink, modifier = capsule.padding(horizontal = 16.dp, vertical = 8.dp))
                // (A sign's capsule: at least as wide as it is tall, the sign in its middle.)
                else Box(capsule.widthIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 7.dp), contentAlignment = Alignment.Center) { SignView(sign, ink, 22.dp, style) }
            }
            if (sign == null) chip() else NameTip(label, state = tip) { chip() }
        }
    }
}

/** A labelled choice: its name, a line of why it waits (or of help), its capsules. */
@Composable
internal fun <T> ChoiceGroup(label: String, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, note: String? = null, signs: List<Sign?>? = null, onSelect: (T) -> Unit) {
    Column {
        GroupLabel(label, Modifier.then(if (enabled) Modifier else Modifier.alpha(0.7f)))
        if (note != null) Reason(note, Modifier.padding(bottom = 2.dp))
        EditorChips(options, selected, enabled, signs, onSelect)
    }
}

/**
 * A row with a switch. Without [onOpen] the whole row is the switch. With [onOpen] (a part with more to choose) the
 * row itself leads on, the switch alone turns the part on and off, and a chevron at the very end says the row opens
 * (0.33's review: a chevron right after the name and a switch at the end were two targets that looked alike).
 * [chevronRoom]: rows without a chevron keep its room, so the switches of a list stand in one column.
 * Waiting for another choice: faint and still, with [note] saying what it waits for.
 */
@Composable
internal fun SwitchRow(title: String, checked: Boolean, enabled: Boolean = true, note: String? = null, icon: ImageVector? = null,
                       onOpen: (() -> Unit)? = null, openTag: String = "", chevronRoom: Boolean = false, onChange: (Boolean) -> Unit) {
    val c = NoorTheme.colors
    val tick = withTick(onChange)
    val shown = stringResource(R.string.w033_shown); val hidden = stringResource(R.string.w033_hidden)
    val more = stringResource(R.string.w033_more_choices, title)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (onOpen == null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = tick).semantics { stateDescription = if (checked) shown else hidden; if (!enabled) disabled() }
              else Modifier.testTag(openTag).clickable(role = Role.Button, onClick = withTick(onOpen)).semantics { contentDescription = more })
        .padding(start = 16.dp, end = if (onOpen != null || chevronRoom) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 52.dp).then(if (enabled) Modifier else Modifier.alpha(WAITING)).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                if (note != null) Text(note, style = FootnoteStyle, color = c.textSecondary)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (onOpen == null) Box(if (enabled) Modifier else Modifier.alpha(WAITING)) { NoorSwitch(checked, null) }
        else Box(Modifier.sizeIn(minWidth = 52.dp, minHeight = 48.dp).then(if (enabled) Modifier else Modifier.alpha(WAITING)).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = tick)
            .semantics { contentDescription = title; stateDescription = if (checked) shown else hidden; if (!enabled) disabled() }, contentAlignment = Alignment.Center) { NoorSwitch(checked, null) }
        if (onOpen != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.padding(start = 2.dp).size(22.dp))
        else if (chevronRoom) Spacer(Modifier.width(24.dp))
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
internal fun GoldSlider(value: Float, range: ClosedFloatingPointRange<Float>, label: String, steps: Int = 0, modifier: Modifier = Modifier,
                        track: com.noor.app.ui.components.SliderTrack = com.noor.app.ui.components.SliderTrack.Amount, thumb: Color? = null,
                        mark: Pair<Float, String>? = null, onChange: (Float) -> Unit) {
    com.noor.app.ui.components.EditorSlider(value, range, label, onChange, modifier, steps = steps, track = track, thumbColour = thumb, mark = mark)
}

/**
 * A slider with its name, its value at the end of the name's line, and a sign at each end of the track saying which way
 * is which; [mark]: the usual value, marked on the track and named under it (the text size's 100 %).
 */
@Composable
internal fun SliderGroup(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0,
                         low: (@Composable RowScope.() -> Unit)? = null, high: (@Composable RowScope.() -> Unit)? = null,
                         mark: Pair<Float, String>? = null, onChange: (Float) -> Unit) {
    Column {
        GroupLabel(label, trailing = valueText)
        Row(verticalAlignment = Alignment.Top) {
            // (The signs stand level with the track, not with the mark's name under it.)
            if (low != null) Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) { low() }
            GoldSlider(value, range, label, steps, Modifier.weight(1f).padding(horizontal = if (low != null) 8.dp else 0.dp), mark = mark, onChange = onChange)
            if (high != null) Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) { high() }
        }
    }
}

/** Colours to choose from as round swatches on one line, the chosen one ringed and ticked; each named for a screen reader. */
@Composable
internal fun <T> SwatchRow(items: List<T>, selected: T?, fill: (T) -> Brush, name: @Composable (T) -> String, enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null, onSelect: (T) -> Unit) {
    val c = NoorTheme.colors
    val scroll = rememberScrollState()
    Row(Modifier.bleed().fillMaxWidth().fadeSides(scroll).horizontalScroll(scroll).padding(horizontal = Page.Margin).selectableGroup()
        .then(if (enabled) Modifier else Modifier.alpha(WAITING)),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { item ->
            val on = item == selected
            val label = name(item)
            Box(Modifier.size(48.dp).selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = withFeel(Feel.TICK) { onSelect(item) })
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
    // (25 December 2026) As wide as its longest word where that is wider than the picture: "Automatisch" was broken under the
    // first shape ("Automatis / ch"). The row scrolls sideways, so there is room.
    Column(modifier.width(IntrinsicSize.Min).bringIntoViewRequester(bring).clip(RoundedCornerShape(16.dp))
        .selectable(selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = withFeel(Feel.TICK, onClick)),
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
