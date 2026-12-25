package com.noor.app.widget.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Mosque
import com.noor.app.ui.components.Sign
import com.noor.app.ui.components.DigitSamples
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.BackButton
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.bleed
import com.noor.app.ui.components.fadeSides
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.components.withTick
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.AfterAdhan
import com.noor.app.widget.CountStyle
import com.noor.app.widget.DigitChoice
import com.noor.app.widget.HighlightStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.LanguageChoice
import com.noor.app.widget.LayoutBy
import com.noor.app.widget.MainNumber
import com.noor.app.widget.Offer
import com.noor.app.widget.PastStyle
import com.noor.app.widget.PlaceMode
import com.noor.app.widget.SWATCHES
import com.noor.app.widget.SkyLight
import com.noor.app.widget.TextColor
import com.noor.app.widget.TimeChoice
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetAlign
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetPalette
import com.noor.app.widget.WidgetTap
import java.time.Instant
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.withFeel

// ---------------------------------------------------------------------------------------------------------------------
// The tabs
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Style: the ready-made looks and the shapes, each a small picture of this very widget, then the text's size and place.
 * Most people are done after one touch here.
 */
@Composable
internal fun StyleTab(m: EditorModel, at: Instant? = null) {
    LooksRow(m, at)
    ShapesRow(m, at)
    ControlBlock(m, WidgetControl.TEXT_SIZE)
    ControlBlock(m, WidgetControl.ALIGN)
}

/** The small pictures' frames, in dp: a look's (three and a half in view on a common phone, so the row is seen to go on) and a shape's (five in view). */
private const val LOOK_W = 88f
private const val LOOK_H = 48f
private const val SHAPE_W = 56f
private const val SHAPE_H = 40f

/** The ready-made looks: this widget in its shape, as each look would make it; one touch puts it on. */
@Composable
internal fun LooksRow(m: EditorModel, at: Instant? = null) {
    val o = m.o
    val base = o.copy(layout = m.layout)
    val size = com.noor.app.widget.previewSize(m.kind, base, null)
    val lk = minOf(LOOK_W / size.first, LOOK_H / size.second)
    val looks = rememberMinis(m, WidgetStyles.all[0].applyTo(base), WidgetStyles.all.map { it.id to it.applyTo(base) }, LOOK_W, LOOK_H, at)
    Column {
        GroupLabel(stringResource(R.string.w033_ready))
        val rowScroll = rememberScrollState()
        Row(Modifier.bleed().fillMaxWidth().fadeSides(rowScroll).horizontalScroll(rowScroll).padding(horizontal = Page.Margin - 4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetStyles.all.forEach { style ->
                val on = style.matches(o)
                val w = (size.first * lk).dp; val h = (size.second * lk).dp
                PictureTile(stringResource(style.name), on, maxOf(w, 60.dp), LOOK_H.dp, { m.set(style.applyTo(o)) }) { MiniPicture(looks[style.id], w, h, on, (22 * lk).dp) }
            }
        }
    }
}

/** The shapes this kind of widget can take, each a small picture of this widget in it (a kind with one shape: nothing). */
@Composable
internal fun ShapesRow(m: EditorModel, at: Instant? = null) {
    if (m.kind.layouts.size <= 1) return
    val o = m.o
    val layouts = (if (m.own) emptyList() else listOf(WidgetLayout.AUTO)) + m.kind.layouts
    val shapes = rememberMinis(m, o.copy(layout = WidgetLayout.AUTO, layoutBy = LayoutBy.UNSAID), m.kind.layouts.map { it.name to o.copy(layout = it) }, SHAPE_W, SHAPE_H, at)
    val chosen = o.layout.takeIf { it in layouts } ?: if (m.own) m.layout else layouts.first()
    Column {
        GroupLabel(stringResource(R.string.w033_shape))
        val rowScroll = rememberScrollState()
        Row(Modifier.bleed().fillMaxWidth().fadeSides(rowScroll).horizontalScroll(rowScroll).padding(horizontal = Page.Margin - 4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            layouts.forEach { l ->
                val on = l == chosen
                if (l == WidgetLayout.AUTO) PictureTile(stringResource(l.nameRes), on, SHAPE_W.dp, SHAPE_H.dp, { m.set(o.copy(layout = l, layoutBy = LayoutBy.UNSAID)) }) {
                    // No shape chosen for new widgets: each takes the one for the size it is placed at.
                    Box(Modifier.size((SHAPE_W + 8).dp, (SHAPE_H + 8).dp).then(if (on) Modifier.border(2.dp, NoorTheme.colors.goldFill, RoundedCornerShape(14.dp)) else Modifier).padding(4.dp)
                        .clip(RoundedCornerShape(12.dp)).background(NoorTheme.colors.glassRaised), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = NoorTheme.colors.textSecondary, modifier = Modifier.size(22.dp))
                    }
                } else {
                    val k = minOf(SHAPE_W / l.baseW, SHAPE_H / l.baseH)
                    val w = (l.baseW * k).dp; val h = (l.baseH * k).dp
                    PictureTile(stringResource(l.nameRes), on, SHAPE_W.dp, SHAPE_H.dp, { m.set(o.copy(layout = l, layoutBy = LayoutBy.USER)) }) { MiniPicture(shapes[l.name], w, h, on, (22 * k).dp) }
                }
            }
        }
    }
}

/** Colours: the background (as pictures), what goes with the one chosen, the text's colour and the highlight's. */
@Composable
internal fun ColoursTab(m: EditorModel) {
    for (c in EditorMap.tabs.getValue(EditorTab.COLOURS)) ControlBlock(m, c)
}

/**
 * Show: the parts this shape has, each with its switch, in the order the widget reads. A part with more to choose
 * leads on to its panel (the same one a touch on the part opens).
 */
@Composable
internal fun ShowTab(m: EditorModel) {
    val o = m.o
    val rows = EditorMap.tabs.getValue(EditorTab.SHOW).filter { m.offer(it).shown }
    val plain = EditorMap.plainRows.filter { m.partShown(it) }
    if (rows.isNotEmpty() || plain.isNotEmpty()) GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 22.dp) {
        rows.forEachIndexed { i, c ->
            if (i > 0) RowDivider(52.dp)
            val t = EditorToggles.of(c)!!
            val f = m.offer(c)
            val part = EditorMap.partOfRow(c)?.takeIf { hasMore(m, it) }
            Tagged(c) { SwitchRow(stringResource(t.title), t.get(o), enabled = f.works, note = (f as? Offer.Needs)?.let { stringResource(it.why) } ?: part?.let { summary(m, it) }, icon = rowIcon(c),
                onOpen = part?.let { p -> { m.choose(p) } }, openTag = "part:" + (part?.name ?: ""), chevronRoom = true) { v -> m.set(t.put(o, v)) } }
        }
        plain.forEach { p ->
            if (rows.isNotEmpty()) RowDivider(52.dp)
            OpenRow(stringResource(p.title), Icons.Rounded.ViewAgenda, "part:" + p.name) { m.choose(p) }
        }
    }
    // The dates asked for, where the widget is made too small for both.
    if (m.drawn?.datesCut == true && (o.hijri || o.gregorian)) Notice(stringResource(R.string.w032_dates_cut))
    if (m.own && m.kind.layouts.size > 1) Reason(stringResource(R.string.w032_hidden_note), Modifier.padding(horizontal = 16.dp))
}

/**
 * What a part's panel has chosen, under its row in Show ("As a clock · Seconds"), as a phone's own settings write a
 * choice under its name: the row says what is behind it before it is opened. Nothing while the part is hidden.
 */
@Composable
internal fun summary(m: EditorModel, p: EditorPart): String? {
    val o = m.o
    val master = p.master?.let { EditorToggles.of(it) }
    if (master != null && !master.get(o)) return null
    fun works(c: WidgetControl) = m.offer(c).works
    val bits = ArrayList<String>()
    when (p) {
        EditorPart.COUNT -> {
            if (works(WidgetControl.MAIN) && o.main == MainNumber.ADHAN) bits += stringResource(R.string.w_main_adhan)
            if (works(WidgetControl.COUNT_STYLE)) bits += stringResource(if (o.countStyle == CountStyle.WORDS) R.string.w_count_words else R.string.w033_left_clock)
            if (works(WidgetControl.SECONDS) && o.seconds) bits += stringResource(R.string.w033_seconds)
        }
        EditorPart.ICON -> if (works(WidgetControl.ICON_STYLE)) bits += stringResource(if (o.icons == IconStyle.MONO) R.string.w_icons_mono else R.string.w_icons_color)
        EditorPart.TIME -> if (works(WidgetControl.AMPM) && o.ampm) bits += stringResource(R.string.w_ampm)
        EditorPart.PLACE -> bits += stringResource(if (o.placeMode == PlaceMode.AREA) R.string.w_place_area else R.string.w_place_full)
        EditorPart.LATER -> if (works(WidgetControl.PRAYERS) && o.shuruqShown != com.noor.app.widget.ShuruqChoice.HIDE) bits += stringResource(R.string.w033_shuruq)
        else -> Unit
    }
    return bits.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Whether a part's panel holds more than its own switch. */
internal fun hasMore(m: EditorModel, p: EditorPart): Boolean =
    p == EditorPart.PLACE || EditorMap.parts.getValue(p).any { it != p.master && m.offer(it).shown }

private fun rowIcon(c: WidgetControl): ImageVector = when (c) {
    WidgetControl.SHOW_ICON -> Icons.Rounded.WbSunny
    WidgetControl.SHOW_NAME -> Icons.Rounded.TextFields
    WidgetControl.SHOW_TIME -> Icons.Rounded.Schedule
    WidgetControl.COUNTDOWN -> Icons.Rounded.HourglassBottom
    WidgetControl.BAR -> Icons.Rounded.LinearScale
    WidgetControl.PLACE -> Icons.Rounded.Place
    WidgetControl.HIJRI -> Icons.Rounded.CalendarMonth
    WidgetControl.GREGORIAN -> Icons.Rounded.Event
    WidgetControl.LATER -> Icons.AutoMirrored.Rounded.FormatListBulleted
    else -> Icons.Rounded.WbTwilight
}

/**
 * More: what is rarely changed (the widget's own language, numbers and clock, what a touch on it opens, what it shows
 * just after the Adhan), each one line that opens to its choices; then the page's few actions.
 */
@Composable
internal fun MoreTab(m: EditorModel, onApplyAll: ((com.noor.app.widget.WidgetOptions) -> Unit)?, onAdd: (() -> Unit)?) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var applied by rememberSaveable { mutableStateOf(false) }
    val rows = EditorMap.tabs.getValue(EditorTab.MORE).filter { m.offer(it).shown }
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 22.dp) {
        rows.forEachIndexed { i, c ->
            if (i > 0) RowDivider()
            if (EditorToggles.of(c) != null) ToggleBlock(m, c)
            else PickBlock(m, c, open == c.name) { open = if (open == c.name) null else c.name }
        }
    }
    if (m.kind.prayers) ExactAlarmsNote()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onAdd != null) NoorButton(stringResource(R.string.w_widgets_add), onAdd, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
        if (onApplyAll != null) {
            NoorButton(stringResource(R.string.w033_all_alike), { onApplyAll(m.o); applied = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
            if (applied) Reason(stringResource(R.string.w_applied), Modifier.padding(horizontal = 16.dp))
        }
        NoorButton(stringResource(R.string.w033_original), { m.reset() }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/**
 * (0.35 bug hunt C3) Without "Alarms & reminders" Android may deliver the widgets' minute late (it times the seconds
 * itself, the minutes come from Minhad): said plainly, with the way to allow it. Asked, never assumed; nothing while they
 * are allowed. On a widget's own page and (25 December 2026) at the top of Settings → Widgets, where it is seen.
 */
@Composable
internal fun ExactAlarmsNote() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var exact by remember { mutableStateOf(com.noor.alerts.AlertScheduler.canScheduleExact(context)) }
    // (Asked again on coming back from Android's page.)
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { exact = com.noor.alerts.AlertScheduler.canScheduleExact(context); onPauseOrDispose { } }
    if (!exact && android.os.Build.VERSION.SDK_INT >= 31) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Notice(stringResource(R.string.w035_exact_note))
        NoorButton(stringResource(R.string.adhan_action_exact), {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.parse("package:" + context.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// A part's panel
// ---------------------------------------------------------------------------------------------------------------------

/**
 * The part chosen: its name, its switch (shown or hidden), and its own few choices. Reached by a touch on the part on
 * the widget, or from its row in Show; the chevron (or the phone's Back) returns to Show.
 */
@Composable
internal fun PartPanel(m: EditorModel, part: EditorPart) {
    val c = NoorTheme.colors
    val o = m.o
    val master = part.master?.let { EditorToggles.of(it) }
    val f = part.master?.let { m.offer(it) }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            // (Hangs into the page's margin, as every page's chevron does.)
            BackButton({ m.choose(null) }, Modifier.startShift())
            val title = stringResource(part.title)
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                modifier = Modifier.weight(1f).semantics { heading() })
            if (master != null && f != null && f.shown) {
                val shown = stringResource(R.string.w033_shown); val hidden = stringResource(R.string.w033_hidden)
                val on = master.get(o)
                val flip = withTick<Boolean> { v -> m.set(master.put(o, v)) }
                Box(Modifier.testTag("wc:" + master.c.name).sizeIn(minWidth = 52.dp, minHeight = 48.dp).alpha(if (f.works) 1f else WAITING)
                    .toggleable(on, enabled = f.works, role = Role.Switch, onValueChange = flip)
                    .semantics { contentDescription = title; stateDescription = if (on) shown else hidden }, contentAlignment = Alignment.Center) {
                    com.noor.app.ui.settings.NoorSwitch(on, null)
                }
            }
        }
        (f as? Offer.Needs)?.let { Reason(stringResource(it.why), Modifier.padding(start = 36.dp, bottom = 4.dp)) }
    }
    if (part == EditorPart.PLACE && f?.shown == true) {
        val on = master!!.get(o)
        EditorChips(listOf(PlaceMode.FULL to stringResource(R.string.w_place_full), PlaceMode.AREA to stringResource(R.string.w_place_area)),
            if (o.placeMode == PlaceMode.AREA) PlaceMode.AREA else PlaceMode.FULL, enabled = on) { v -> m.set(o.copy(place = true, placeMode = v)) }
    }
    // Its own choices; switches that follow one another share a card.
    val rest = EditorMap.parts.getValue(part).filter { it != part.master && m.offer(it).shown }
    var i = 0
    while (i < rest.size) {
        if (EditorToggles.of(rest[i]) != null) {
            val run = rest.drop(i).takeWhile { EditorToggles.of(it) != null }
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 22.dp) {
                run.forEachIndexed { n, t -> if (n > 0) RowDivider(); ToggleBlock(m, t) }
            }
            i += run.size
        } else { ControlBlock(m, rest[i]); i++ }
    }
    if (part == EditorPart.DATES && m.drawn?.datesCut == true && (o.hijri || o.gregorian)) Notice(stringResource(R.string.w032_dates_cut))
}

/** A page's chevron stands 4 dp from the screen's edge: 12 dp into the margin. */
private fun Modifier.startShift(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val shift = 12.dp.roundToPx()
    layout(p.width - shift, p.height) { p.placeRelative(-shift, 0) }
}

// ---------------------------------------------------------------------------------------------------------------------
// Every choice
// ---------------------------------------------------------------------------------------------------------------------

/** A switch-like choice as a row. */
@Composable
internal fun ToggleBlock(m: EditorModel, c: WidgetControl) {
    val t = EditorToggles.of(c) ?: return
    val f = m.offer(c)
    if (!f.shown) return
    Tagged(c) { SwitchRow(stringResource(t.title), t.get(m.o), enabled = f.works, note = (f as? Offer.Needs)?.let { stringResource(it.why) }) { v -> m.set(t.put(m.o, v)) } }
}

/** Marks what is drawn for a choice with the choice's name, so a test can see which choices a page holds ("wc:COUNTDOWN"). */
@Composable
internal fun Tagged(c: WidgetControl, content: @Composable () -> Unit) {
    Box(Modifier.testTag("wc:" + c.name)) { content() }
}

/** A choice of the More tab: one line with what is chosen; opened, its capsules under it. */
@Composable
private fun PickBlock(m: EditorModel, c: WidgetControl, open: Boolean, onToggle: () -> Unit) {
    val o = m.o
    val f = m.offer(c)
    val nf = rememberAppFormatter()
    @Composable fun <T> row(title: Int, options: List<Pair<T, String>>, selected: T, note: String? = null, signs: List<Sign?>? = null, onSelect: (T) -> Unit) {
        val colors = NoorTheme.colors
        val waits = (f as? Offer.Needs)?.let { stringResource(it.why) }
        Column(Modifier.testTag("wc:" + c.name)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = withTick(onToggle)).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // (What is chosen under the name, as a phone's own settings write it: room for both at any text size.)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Text(waits ?: options.firstOrNull { it.first == selected }?.second.orEmpty(), style = com.noor.app.ui.settings.FootnoteStyle, color = colors.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                val turn = if (open) 180f else 0f
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = colors.textMuted, modifier = Modifier.padding(start = 2.dp).size(22.dp).rotate(turn))
            }
            AnimatedVisibility(open, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    if (note != null && waits == null) Reason(note, Modifier.padding(bottom = 2.dp))
                    EditorChips(options, selected, enabled = f.works, signs = signs, onSelect = onSelect)
                }
            }
        }
    }
    when (c) {
        // (25 December 2026) Each by its own name, as Settings lists them.
        WidgetControl.LANGUAGE -> row(R.string.w_language, LanguageChoice.entries.map { l -> l to when (l) {
            LanguageChoice.APP -> stringResource(R.string.w_as_app)
            LanguageChoice.ENGLISH -> stringResource(R.string.w_lang_en)
            LanguageChoice.ARABIC -> stringResource(R.string.w_lang_ar)
            else -> l.language?.lang?.autonym ?: l.name
        } }, o.language) { m.set(o.copy(language = it)) }
        // (0.35) The digits as samples of themselves, as Settings and Minhad Studio show them; their names for TalkBack.
        WidgetControl.DIGITS -> row(R.string.w033_numbers, listOf(DigitChoice.APP to stringResource(R.string.w_as_app), DigitChoice.WESTERN to stringResource(R.string.w_digits_western),
            DigitChoice.ARABIC_INDIC to stringResource(R.string.w_digits_indic)), o.digits, signs = listOf(null, Sign.Sample(DigitSamples.WESTERN), Sign.Sample(DigitSamples.ARABIC_INDIC))) { m.set(o.copy(digits = it)) }
        WidgetControl.TIME_FORMAT -> row(R.string.w033_clock, listOf(TimeChoice.APP to stringResource(R.string.w_as_app), TimeChoice.H12 to stringResource(R.string.w_12h, nf.number(12)),
            TimeChoice.H24 to stringResource(R.string.w_24h, nf.number(24))), o.timeFormat) { m.set(o.copy(timeFormat = it)) }
        WidgetControl.AFTER -> row(R.string.w033_after, listOf(AfterAdhan.SINCE to stringResource(R.string.w033_after_since), AfterAdhan.NEXT to stringResource(R.string.w033_after_next)), o.after,
            note = stringResource(R.string.w032_after_note)) { m.set(o.copy(after = it)) }
        // (0.35) Where a tap leads, by the tab bar's own signs, seen on every screen.
        WidgetControl.TAP -> row(R.string.w033_tap, listOf(WidgetTap.HOME to stringResource(R.string.widget_tap_home), WidgetTap.QIBLA to stringResource(R.string.widget_tap_qibla),
            WidgetTap.ADHAN to stringResource(R.string.widget_tap_adhan)), o.tap,
            signs = listOf(Sign.Drawing(R.drawable.ic_tab_today), Sign.Drawing(R.drawable.ic_kaaba), Sign.Symbols(Icons.Rounded.Mosque))) { m.set(o.copy(tap = it)) }
        else -> ControlBlock(m, c)
    }
}

/**
 * One choice of the editor, drawn as [WidgetOffers] says: offered, offered but waiting for another (faint, with the
 * reason in place), or not there at all. Every [WidgetControl] has its branch here; `WidgetEditorTest` holds the
 * editor to it.
 */
@Composable
internal fun ControlBlock(m: EditorModel, c: WidgetControl) {
    if (!m.offer(c).shown) return
    // (The switches and the More tab's lines carry their own mark.)
    if (EditorToggles.of(c) != null || c in PICKS) ControlBody(m, c) else Column(Modifier.testTag("wc:" + c.name)) { ControlBody(m, c) }
}

private val PICKS = setOf(WidgetControl.LANGUAGE, WidgetControl.DIGITS, WidgetControl.TIME_FORMAT, WidgetControl.AFTER, WidgetControl.TAP)

@Composable
private fun ControlBody(m: EditorModel, c: WidgetControl) {
    val o = m.o
    val f = m.offer(c)
    val waits = (f as? Offer.Needs)?.let { stringResource(it.why) }
    val context = LocalContext.current
    val nf = rememberAppFormatter()
    when (c) {
        WidgetControl.BACKGROUND -> {
            val bgs = listOf(WidgetBackground.SKY to R.string.widget_bg_sky, WidgetBackground.DARK to R.string.w033_style_dark, WidgetBackground.LIGHT to R.string.w033_style_light,
                WidgetBackground.AUTO to R.string.w033_bg_phone, WidgetBackground.GLASS to R.string.widget_bg_glass, WidgetBackground.CLEAR to R.string.w033_bg_none,
                WidgetBackground.SOLID to R.string.w_bg_solid, WidgetBackground.GRADIENT to R.string.w033_bg_two, WidgetBackground.YOU to R.string.w033_bg_wallpaper)
                .filter { it.first != WidgetBackground.YOU || android.os.Build.VERSION.SDK_INT >= 31 }
            Column {
                GroupLabel(stringResource(R.string.widget_opt_background))
                val rowScroll = rememberScrollState()
        Row(Modifier.bleed().fillMaxWidth().fadeSides(rowScroll).horizontalScroll(rowScroll).padding(horizontal = Page.Margin - 4.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    bgs.forEach { (bg, name) ->
                        val on = o.background == bg
                        PictureTile(stringResource(name), on, 60.dp, 48.dp, { m.set(o.copy(background = bg)) }) { BackgroundSwatch(bg, m, on) }
                    }
                }
            }
        }
        WidgetControl.SKY_LIGHT -> Column {
            EditorChips(listOf(SkyLight.LIVE to R.string.w033_sky_live, SkyLight.DAWN to R.string.w_sky_dawn, SkyLight.DAY to R.string.w_sky_day,
                SkyLight.GOLDEN to R.string.w033_sky_sunset, SkyLight.NIGHT to R.string.w_sky_night).map { it.first to stringResource(it.second) }, o.skyLight) { m.set(o.copy(skyLight = it)) }
        }
        WidgetControl.COLOR1 -> Column {
            if (m.offer(WidgetControl.COLOR2).shown) GroupLabel(stringResource(R.string.w_gradient_top))
            ColourChoice(o.color1, "c1") { v, key -> m.set(o.copy(color1 = v), key) }
        }
        WidgetControl.COLOR2 -> Column {
            GroupLabel(stringResource(R.string.w_gradient_bottom))
            ColourChoice(o.color2, "c2") { v, key -> m.set(o.copy(color2 = v), key) }
        }
        WidgetControl.OPACITY -> {
            // From the least the widget honours: under it the text would not read, and it is made more solid.
            val least = m.facts.minOpacity.coerceIn(20, 100)
            val shown = o.opacity.coerceIn(least, 100)
            SliderGroup(stringResource(R.string.w033_transparency), nf.percent(100 - shown), (100 - shown).toFloat(), 0f..(100 - least).toFloat()) {
                m.set(o.copy(opacity = (100 - it.toInt()).coerceIn(least, 100)), "opacity")
            }
        }
        WidgetControl.TEXT_COLOR -> Column {
            GroupLabel(stringResource(R.string.w_text_color))
            EditorChips(listOf(TextColor.AUTO to R.string.w_auto, TextColor.WHITE to R.string.w_white, TextColor.BLACK to R.string.w_black, TextColor.CUSTOM to R.string.w_custom)
                .map { it.first to stringResource(it.second) }, o.textColor) { m.set(o.copy(textColor = it)) }
            if (o.textColor == TextColor.CUSTOM) Hsv(o.textCustom) { m.set(o.copy(textCustom = it), "tx") }
            // Beside the colour: it would not read here, and what the widget shows instead.
            m.looks?.takeIf { it.textFallback }?.let { l ->
                val shownAs = when (l.ink) { 0xFFFFFFFF.toInt() -> R.string.w_shown_white; 0xFF1C1C1E.toInt() -> R.string.w_shown_black; else -> R.string.w_shown_readable }
                Notice(stringResource(R.string.w_warn_text_shown, stringResource(shownAs)))
            }
        }
        WidgetControl.ACCENT -> Column {
            GroupLabel(stringResource(R.string.w033_highlight_colour), Modifier.then(if (f.works) Modifier else Modifier))
            if (waits != null) Reason(waits, Modifier.padding(bottom = 2.dp))
            val accents = WidgetAccent.entries.filter { it != WidgetAccent.YOU || android.os.Build.VERSION.SDK_INT >= 31 }
            SwatchRow(accents, o.accent, fill = { a -> accentFill(a, context) }, name = { stringResource(accentName(it)) }, enabled = f.works) { m.set(o.copy(accent = it)) }
            if (f.works && o.accent == WidgetAccent.CUSTOM) Hsv(o.accentCustom) { m.set(o.copy(accentCustom = it), "ax") }
            if (f.works && (m.looks?.accentFallback == true || m.drawn?.accentShown == false)) Notice(stringResource(R.string.w_warn_accent))
        }
        WidgetControl.ICON_STYLE -> ChoiceGroup(stringResource(R.string.w033_icon_colours), listOf(IconStyle.COLOR to stringResource(R.string.w_icons_color), IconStyle.MONO to stringResource(R.string.w_icons_mono)),
            if (o.icons == IconStyle.MONO) IconStyle.MONO else IconStyle.COLOR, enabled = f.works, note = waits) { m.set(o.copy(icons = it)) }
        WidgetControl.TEXT_SIZE -> {
            // Only the sizes this widget can show: under facts.textMin its text would go under 11 dp, over facts.textMax
            // it has no room to grow.
            val lo = m.facts.textMin / 100f; val hi = m.facts.textMax / 100f
            val shown = o.textScaleFactor.coerceIn(lo, hi)
            val colors = NoorTheme.colors
            // (100 %, the widget's own size, is marked on the track and named under it: 0.33's review, "100 % sits about a
            // quarter along" with nothing to say so.)
            SliderGroup(stringResource(R.string.widget_opt_text), nf.percent((shown * 100 + 0.5f).toInt()), shown, lo..hi, steps = ((m.facts.textMax - m.facts.textMin) / 5 - 1).coerceAtLeast(0),
                low = { Icon(Icons.Rounded.TextFields, null, tint = colors.textSecondary, modifier = Modifier.size(15.dp)) },
                high = { Icon(Icons.Rounded.TextFields, null, tint = colors.textSecondary, modifier = Modifier.size(24.dp)) },
                mark = (1f to (nf.percent(100))).takeIf { 1f in lo..hi }) {
                m.set(o.copy(textScale = ((it * 100 / 5 + 0.5f).toInt() * 5).coerceIn(m.facts.textMin, m.facts.textMax)), "text")
            }
        }
        // (0.35) The standard alignment signs; the side's turns to the right in Arabic.
        WidgetControl.ALIGN -> ChoiceGroup(stringResource(R.string.w033_position), listOf(WidgetAlign.START to stringResource(R.string.w033_position_side), WidgetAlign.CENTER to stringResource(R.string.w033_position_middle)),
            o.align, signs = listOf(Sign.Symbols(Icons.AutoMirrored.Rounded.FormatAlignLeft), Sign.Symbols(Icons.Rounded.FormatAlignCenter))) { m.set(o.copy(align = it)) }
        WidgetControl.MAIN -> ChoiceGroup(stringResource(R.string.w033_big), listOf(MainNumber.COUNTDOWN to stringResource(R.string.w033_big_left), MainNumber.ADHAN to stringResource(R.string.w_main_adhan)),
            o.main, enabled = f.works, note = waits) { m.set(o.copy(main = it)) }
        // (0.35) Samples of the two: "1:05" and "1 h 5 min".
        WidgetControl.COUNT_STYLE -> ChoiceGroup(stringResource(R.string.w033_left_as), listOf(CountStyle.TIMER to stringResource(R.string.w033_left_clock), CountStyle.WORDS to stringResource(R.string.w_count_words)),
            o.countStyle, enabled = f.works, note = waits,
            signs = listOf(Sign.Sample(nf.digits("1:05")), Sign.Sample(stringResource(R.string.hours_minutes, nf.number(1), nf.number(5))))) { m.set(o.copy(countStyle = it)) }
        WidgetControl.PAST -> ChoiceGroup(stringResource(R.string.w033_past), listOf(PastStyle.DIM to stringResource(R.string.w_past_dim), PastStyle.NORMAL to stringResource(R.string.w_past_normal),
            PastStyle.HIDE to stringResource(R.string.w_past_hide)), o.past, enabled = f.works, note = waits) { m.set(o.copy(past = it)) }
        // (0.35) Small pictures of the three marks on the next prayer's line: in a capsule, in an outline, in colour alone.
        WidgetControl.HIGHLIGHT -> ChoiceGroup(stringResource(R.string.w033_mark), listOf(HighlightStyle.FILLED to stringResource(R.string.w_hl_filled), HighlightStyle.OUTLINE to stringResource(R.string.w_hl_outline),
            HighlightStyle.COLOR to stringResource(R.string.w_hl_color)), o.highlight, enabled = f.works, note = waits,
            signs = HighlightStyle.entries.map { h -> Sign.Drawn { ink -> HighlightSample(h, ink, o.highlight == h) } }) { m.set(o.copy(highlight = it)) }
        WidgetControl.LANGUAGE, WidgetControl.DIGITS, WidgetControl.TIME_FORMAT, WidgetControl.AFTER, WidgetControl.TAP -> {
            var open by rememberSaveable(c.name) { mutableStateOf(true) }
            PickBlock(m, c, open) { open = !open }
        }
        // The switches.
        WidgetControl.SHOW_ICON, WidgetControl.SHOW_NAME, WidgetControl.SHOW_TIME, WidgetControl.COUNTDOWN, WidgetControl.SECONDS, WidgetControl.BAR, WidgetControl.HIJRI,
        WidgetControl.GREGORIAN, WidgetControl.LATER, WidgetControl.AMPM, WidgetControl.PRAYERS, WidgetControl.PLACE -> ToggleBlock(m, c)
        // (No else: a choice added to WidgetControl must be given its place here, or this does not compile.)
    }
}

/** A background as a small picture of itself. */
@Composable
private fun BackgroundSwatch(bg: WidgetBackground, m: EditorModel, selected: Boolean) {
    val c = NoorTheme.colors
    val o = m.o
    val context = LocalContext.current
    val shape = RoundedCornerShape(13.dp)
    val fill: Brush = when (bg) {
        WidgetBackground.SKY -> Brush.verticalGradient(listOf(Color(0xFF2F7FD8), Color(0xFF4B97E6), Color(0xFF6FB0EF)))
        WidgetBackground.DARK -> SolidColor(Color(0xFF1C1C1E))
        WidgetBackground.LIGHT -> SolidColor(Color(0xFFFFFFFF))
        WidgetBackground.AUTO -> Brush.linearGradient(0f to Color(0xFF1C1C1E), 0.5f to Color(0xFF1C1C1E), 0.5f to Color(0xFFFFFFFF), 1f to Color(0xFFFFFFFF))
        WidgetBackground.GLASS -> Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x26FFFFFF)))
        WidgetBackground.CLEAR -> SolidColor(Color.Transparent)
        WidgetBackground.SOLID -> SolidColor(Color(o.color1))
        WidgetBackground.GRADIENT -> Brush.verticalGradient(listOf(Color(o.color1), Color(o.color2)))
        WidgetBackground.YOU -> Brush.linearGradient(listOf(Color(WidgetPalette.accentOn(WidgetAccent.YOU, false, context)), Color(WidgetPalette.accentOn(WidgetAccent.YOU, true, context))))
    }
    Box(Modifier.size(56.dp, 56.dp).then(if (selected) Modifier.border(2.dp, c.goldFill, RoundedCornerShape(17.dp)) else Modifier), contentAlignment = Alignment.Center) {
        Box(Modifier.size(48.dp).clip(shape)
            // Glass and no background are seen against a home screen: the stage's dusk in small.
            .then(if (bg == WidgetBackground.GLASS || bg == WidgetBackground.CLEAR) Modifier.background(Brush.linearGradient(NeutralWall)) else Modifier)
            .background(fill).border(if (bg == WidgetBackground.CLEAR) 1.5.dp else 0.5.dp, if (bg == WidgetBackground.CLEAR) Color.White.copy(alpha = 0.7f) else c.outline, shape))
    }
}

/** Twelve colours to choose from, and one's own (hue, saturation, brightness). */
@Composable
private fun ColourChoice(value: Int, key: String, onChange: (Int, String?) -> Unit) {
    val c = NoorTheme.colors
    var custom by remember { mutableStateOf(value !in SWATCHES) }
    // (Bug hunt, 10 December 2026) Undo or "Back to the original look" set a swatch again: the row follows, instead of
    // staying on "Custom" with no swatch ringed.
    androidx.compose.runtime.LaunchedEffect(value) { if (value in SWATCHES) custom = false }
    val own = stringResource(R.string.w_custom)
    SwatchRow(SWATCHES, value.takeIf { !custom }, fill = { solid(it) }, name = { stringResource(SWATCH_NAMES[SWATCHES.indexOf(it).coerceAtLeast(0)]) }, trailing = {
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = withFeel(Feel.TICK) { custom = true }), contentAlignment = Alignment.Center) {
            Text(own, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), color = if (custom) c.onGold else c.textSecondary,
                modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(50)).background(if (custom) c.goldFill else c.glassRaised).heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }) { custom = false; onChange(it, null) }
    if (custom) Hsv(value) { onChange(it, key) }
}

/** A colour by hue, saturation and brightness, with its swatch. */
@Composable
private fun Hsv(value: Int, onChange: (Int) -> Unit) {
    // (25 December 2026) The sliders stay where they were put, and are read from the colour only when it is another one
    // than they make (a swatch, Undo). Read back from it at every step, a slide of the brightness to black, or of the
    // saturation to grey, and back lost the colour (black has no hue, grey neither), and the hue's far end was its near one.
    var put by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f)) }
    val hsv = if (android.graphics.Color.HSVToColor(put) == value) put else FloatArray(3).also { android.graphics.Color.colorToHSV(value, it) }
    fun emit(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) {
        val to = floatArrayOf(h, s, v)
        put = to; onChange(android.graphics.Color.HSVToColor(to))
    }
    val c = NoorTheme.colors
    // (Each track shows the colours it runs through, and the thumb is the colour chosen: 0.33's review, plain gold tracks
    // did not show what was being chosen.)
    val now = Color(value)
    @Composable fun line(label: String, value: Float, range: ClosedFloatingPointRange<Float>, track: List<Color>, set: (Float) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.width(92.dp), maxLines = 2)
            GoldSlider(value, range, label, modifier = Modifier.weight(1f), track = com.noor.app.ui.components.SliderTrack.Colours(track), thumb = now, onChange = set)
        }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(value)).border(0.5.dp, c.outline, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.w033_own_colour), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        line(stringResource(R.string.w_hue), hsv[0], 0f..360f, com.noor.app.ui.components.hueTrack()) { emit(h = it) }
        line(stringResource(R.string.w_saturation), hsv[1], 0f..1f, listOf(Color.hsv(hsv[0], 0f, hsv[2]), Color.hsv(hsv[0], 1f, hsv[2]))) { emit(s = it) }
        line(stringResource(R.string.w_brightness), hsv[2], 0f..1f, listOf(Color.Black, Color.hsv(hsv[0], hsv[1], 1f))) { emit(v = it) }
    }
}

/** The names of [SWATCHES], for a screen reader. */
private val SWATCH_NAMES = listOf(R.string.w033_colour_1, R.string.w033_colour_2, R.string.w033_colour_3, R.string.w033_colour_4, R.string.w033_colour_5, R.string.w033_colour_6,
    R.string.w033_colour_7, R.string.w033_colour_8, R.string.w033_colour_9, R.string.w033_colour_10, R.string.w033_colour_11, R.string.w033_colour_12)

private fun accentFill(a: WidgetAccent, context: android.content.Context): Brush = when (a) {
    WidgetAccent.YOU -> Brush.sweepGradient(listOf(Color(WidgetPalette.accentOn(a, false, context)), Color(0xFF7FA7E0), Color(0xFFE0A0B8), Color(WidgetPalette.accentOn(a, false, context))))
    WidgetAccent.CUSTOM -> Brush.sweepGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFFD36B), Color(0xFF6BFFB0), Color(0xFF6BB0FF), Color(0xFFD06BFF), Color(0xFFFF6B6B)))
    WidgetAccent.GOLD -> SolidColor(Color(0xFFFFD36B))
    else -> SolidColor(Color(WidgetPalette.accentOn(a, false, null)))
}

private fun accentName(a: WidgetAccent) = when (a) {
    WidgetAccent.GOLD -> R.string.widget_ac_gold; WidgetAccent.TEAL -> R.string.widget_ac_teal; WidgetAccent.ROSE -> R.string.widget_ac_rose
    WidgetAccent.BLUE -> R.string.widget_ac_blue; WidgetAccent.WHITE -> R.string.widget_ac_white; WidgetAccent.YOU -> R.string.widget_ac_you
    WidgetAccent.CUSTOM -> R.string.w_custom
}

/**
 * (0.35) A small picture of how the next prayer's line is marked ([HighlightStyle]): a sign and a line of text, in a
 * filled capsule (the line cut out of it), in an outlined one, or alone in the highlight's colour (gold; in the ink of
 * the chosen capsule when chosen, which is gold itself). It runs from the right in Arabic, as the widget's lines do.
 */
@Composable
private fun HighlightSample(h: HighlightStyle, ink: Color, on: Boolean) {
    val gold = NoorTheme.colors.goldText
    androidx.compose.foundation.Canvas(Modifier.size(width = 36.dp, height = 20.dp)
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val w = size.width; val ht = size.height
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        fun x(v: Float) = if (rtl) w - v else v
        val r = CornerRadius(ht / 2f)
        val lineInk = when (h) { HighlightStyle.FILLED -> Color.Black; HighlightStyle.OUTLINE -> ink; HighlightStyle.COLOR -> if (on) ink else gold }
        val blend = if (h == HighlightStyle.FILLED) androidx.compose.ui.graphics.BlendMode.Clear else androidx.compose.ui.graphics.BlendMode.SrcOver
        when (h) {
            HighlightStyle.FILLED -> drawRoundRect(ink, cornerRadius = r)
            HighlightStyle.OUTLINE -> { val sw = 1.5.dp.toPx(); drawRoundRect(ink, Offset(sw / 2, sw / 2), Size(w - sw, ht - sw), r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw)) }
            HighlightStyle.COLOR -> Unit
        }
        // The prayer's sign and its line of text.
        val cy = ht / 2f; val bar = 3.5.dp.toPx()
        drawCircle(lineInk, 2.6.dp.toPx(), Offset(x(9.dp.toPx()), cy), blendMode = blend)
        val from = 14.dp.toPx(); val to = w - 8.dp.toPx()
        drawRoundRect(lineInk, Offset(minOf(x(from), x(to)), cy - bar / 2), Size(to - from, bar), CornerRadius(bar / 2), blendMode = blend)
    }
}
