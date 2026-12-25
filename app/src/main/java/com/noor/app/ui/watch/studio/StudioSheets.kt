package com.noor.app.ui.watch.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.adhan.Segmented
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.ChoiceChips
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.bleed
import com.noor.app.ui.components.EditorSlider
import com.noor.app.ui.components.SliderTrack
import com.noor.app.ui.components.hueTrack
import com.noor.app.ui.components.fadeSides
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.theme.LocalBackdrop
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Background
import com.noor.prayer.face.ColorRole
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceClock
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import com.noor.prayer.face.TapAction
import java.time.ZonedDateTime
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/** What a colour picked in the colour sheet goes to. */
class ColourTarget(val current: Int, val apply: (FaceDesign, Int) -> FaceDesign)

/**
 * A place, opened (0.33): what can go there, as pictures; then its size and colour; then the rest. It rises from the
 * foot of the screen to just under the watch and never over it (0.32's card covered the watch one was choosing for):
 * the watch stays whole and lit, the place ringed in gold, and every touch here shows there at once.
 *
 * What it holds, in the order one needs it: **Show here** (every element as the watch itself draws it in this face's
 * colours, and "Nothing" to clear the place); for words, the words; **Size**; for the time, **Show seconds**;
 * **Colour**; what **a tap on the watch opens**; and **Move to**, each other place by name (the plain way to move
 * something, without a drag). Done, the system's Back, or a tap on the same place closes it.
 */
@Composable
internal fun PlaceSheet(
    slot: Slot, d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, a: StudioActions, pick: (ColourTarget) -> Unit, modifier: Modifier = Modifier,
) {
    val c = NoorTheme.colors
    val p = d.at(slot)
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val title = slotName(slot)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.glassRaised.compositeOver(LocalBackdrop.current.at(0.5f))).glassEdge(shape, c.glassEdge, Color.Transparent)
            // (A touch on the sheet's own ground is the sheet's, not the page's under it.)
            .clickable(interactionSource = null, indication = null) {}.semantics { paneTitle = title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PlaceGlyph(slot, size = 28.dp)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
            NoorButton(stringResource(R.string.studio_done), { a.select(null) }, kind = ButtonKind.Plain)
        }
        Column(
            // (Journeys, 25 December 2026: what scrolls ends at the keyboard, as on every page; one's own words were written under it.)
            Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = Page.Margin).padding(top = 4.dp, bottom = 20.dp),
        ) {
            PanelHeader(stringResource(R.string.studio_show_here))
            if (d.hands != com.noor.prayer.face.Hands.NONE && p?.element != Element.TIME) SteerNote(stringResource(R.string.studio_time_over_hands))
            if (d.marks.numbers && (slot == Slot.UPPER || slot == Slot.LOWER)) SteerNote(stringResource(R.string.studio_edge_over_numbers))
            ElementGrid(slot, d, config, clock, arabic, a)
            if (p != null) {
                // (In the order one needs them: the words of a line of words, how large, the time's seconds, which colour.)
                if (p.element == Element.LABEL) {
                    Spacer(Modifier.height(16.dp))
                    PanelHeader(stringResource(R.string.studio_label_text))
                    LabelField(p.text) { txt -> a.edit { it.with(slot, p.copy(text = txt.take(FaceDesign.MAX_TEXT))) } }
                }
                Spacer(Modifier.height(16.dp))
                PanelHeader(stringResource(R.string.studio_size))
                Segmented(ElementSize.offered(p.element, slot).map { it to sizeName(it) }, p.size, { z -> a.edit { it.with(slot, p.copy(size = z)) } })
                if (p.element == Element.TIME) {
                    Spacer(Modifier.height(12.dp))
                    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                        SettingsSwitch(Icons.Rounded.Timer, stringResource(R.string.studio_seconds_show), stringResource(R.string.studio_seconds_desc), d.seconds) { on -> a.edit { it.copy(seconds = on) } }
                    }
                }
                Spacer(Modifier.height(16.dp))
                PanelHeader(stringResource(R.string.studio_colour))
                ColourRow(d, p, { role, argb -> a.edit { it.with(slot, p.copy(color = role, custom = argb)) } }) {
                    pick(ColourTarget(p.custom ?: d.theme.accent) { dd, argb -> dd.with(slot, (dd.at(slot) ?: p).copy(color = ColorRole.CUSTOM, custom = argb)) })
                }
                Spacer(Modifier.height(16.dp))
                PanelHeader(stringResource(R.string.studio_tap_title))
                ChoiceChips(TapAction.entries.map { it to tapName(it) }, p.tapAction, { t -> a.edit { it.with(slot, p.copy(tap = t)) } })
                Spacer(Modifier.height(12.dp))
                PanelHeader(stringResource(R.string.studio_move_to))
                MoveRow(slot) { to -> a.edit { it.move(slot, to) }; a.select(to) }
            }
        }
    }
}

/** Everything a place can hold, as the watch draws it, and "Nothing": a grid, all in sight (0.32: a row that ran off the screen). */
@Composable
private fun ElementGrid(slot: Slot, d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, a: StudioActions) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    val p = d.at(slot)
    val grow = limitedGrowth(1.2f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        // (74 dp at least, so that no name breaks inside a word: round 3, "Countdow-n" on a 320 dp phone and on the
        // owner's at five across. Four across on a phone: the pictures larger too.)
        val wider = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
        val columns = ((maxWidth + gap) / (74.dp * wider + gap)).toInt().coerceIn(3, 8)
        val cells: List<Element?> = listOf<Element?>(null) + Element.offered
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in cells.chunked(columns)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (e in row) {
                    val sel = p?.element == e
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(if (sel) c.gold.copy(alpha = 0.16f) else c.glass).border(1.5.dp, if (sel) c.gold else Color.Transparent, shape)
                            .selectable(sel, role = Role.RadioButton) {
                                if (!sel) haptics.feel(Feel.TICK)
                                a.edit { dd ->
                                    if (e == null) dd.with(slot, null)
                                    else (if (e == Element.TIME) dd.makingRoomForDigitalTime() else dd).makingRoomAtEdge(slot)
                                        .with(slot, Placement(e, size = (dd.at(slot)?.size ?: ElementSize.M).let { z -> if (z in ElementSize.offered(e, slot)) z else ElementSize.L }))
                                }
                            }.padding(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val picture = Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(9.dp)).background(Color.Black)
                        if (e == null) Box(picture, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Block, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp)) }
                        else if (e == Element.NEXT_PRAYER || e == Element.PRAYER_TIMES) ElementGlyph(e, d, config, clock, picture, arabic)
                        else ElementPicture(e, d, config, clock, picture, arabic)
                        Spacer(Modifier.height(4.dp))
                        Text(if (e == null) stringResource(R.string.studio_nothing) else elementName(e),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp * grow, lineHeight = 14.sp), color = c.textPrimary,
                            textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The two elements whose own drawing is too fine to read in a tile (0.33's review, `92_studio_place_en`: "Today's
 * times" and "Next prayer" were specks), drawn simply in this face's colours: the next prayer as its name and time,
 * as large as the tile allows; today's times as a list of rows, the next one lit. (The watch draws them in full.)
 */
@Composable
private fun ElementGlyph(e: Element, d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, modifier: Modifier, arabic: Boolean) {
    val accent = Color(d.theme.accent); val text = Color(d.theme.text); val soft = Color(d.theme.soft)
    if (e == Element.NEXT_PRAYER) {
        val minute = clock.toEpochSecond() / 60
        val next = remember(d.language, d.digits, d.clock, config, minute, arabic) {
            com.noor.prayer.face.FaceData.build(d, config, clock.toInstant(), java.time.ZoneId.systemDefault(), PREVIEW_BATTERY, deviceArabic = arabic, health = com.noor.prayer.face.FaceHealth.SAMPLE).next
        }
        if (next == null) { ElementPicture(e, d, config, clock, modifier, arabic); return }
        val words = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)); append(next.name); pop()
            append(" "); pushStyle(androidx.compose.ui.text.SpanStyle(color = text)); append(next.time); pop()
        }
        // (A picture of the watch, not words to read at the phone's text size: sized in the tile's own measure, so it
        // fits the tile at 200 % too. 0.33: at 200 % "Fajr" was cut off.)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val (lo, hi) = with(density) { 7.dp.toSp() to 14.dp.toSp() }
        Box(modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.text.BasicText(words, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center),
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = lo, maxFontSize = hi, stepSize = with(density) { 0.5.dp.toSp() }))
        }
    } else Canvas(modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
        // Three rows: a prayer's name and its time, the middle one (the next) in the face's highlight.
        val rows = 3; val h = size.height / rows; val bar = (h * 0.42f).coerceAtMost(4.dp.toPx())
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        for (i in 0 until rows) {
            val y = h * i + (h - bar) / 2f
            val lit = i == 1
            val nameW = size.width * (if (i == 2) 0.34f else 0.42f); val timeW = size.width * 0.26f
            val nameX = if (rtl) size.width - nameW else 0f; val timeX = if (rtl) 0f else size.width - timeW
            drawRoundRect(if (lit) accent else soft.copy(alpha = 0.85f), Offset(nameX, y), Size(nameW, bar), CornerRadius(bar / 2f))
            drawRoundRect(if (lit) accent else text.copy(alpha = 0.9f), Offset(timeX, y), Size(timeW, bar), CornerRadius(bar / 2f))
        }
    }
}

/** The face's three colours, a few more, and one of one's own. */
@Composable
private fun ColourRow(d: FaceDesign, p: Placement, onPick: (ColorRole, Int?) -> Unit, onCustom: () -> Unit) {
    val f = rememberAppFormatter()
    val other = stringResource(R.string.studio_colour)
    val scroll = rememberScrollState()
    Row(Modifier.bleed().fillMaxWidth().fadeSides(scroll).horizontalScroll(scroll).padding(horizontal = Page.Margin - 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val m = Modifier.size(48.dp)
        Swatch(Color(d.theme.accent), stringResource(R.string.studio_col_accent), p.color == ColorRole.ACCENT, m) { onPick(ColorRole.ACCENT, null) }
        Swatch(Color(d.theme.text), stringResource(R.string.studio_col_text), p.color == ColorRole.TEXT, m) { onPick(ColorRole.TEXT, null) }
        Swatch(Color(d.theme.soft), stringResource(R.string.studio_col_soft), p.color == ColorRole.SOFT, m) { onPick(ColorRole.SOFT, null) }
        val own = p.color == ColorRole.CUSTOM
        FaceTemplates.swatches.filter { it != d.theme.accent && it != d.theme.text && it != d.theme.soft }.forEachIndexed { i, argb ->
            Swatch(Color(argb), "$other ${f.number(i + 1)}", own && p.custom == argb, m) { onPick(ColorRole.CUSTOM, argb) }
        }
        RainbowSwatch(stringResource(R.string.studio_colour_custom), own && FaceTemplates.swatches.none { it == p.custom }, onCustom, m)
    }
}

/** "Move to": each other place, its picture and its name. */
@Composable
private fun MoveRow(from: Slot, onMove: (Slot) -> Unit) {
    val c = NoorTheme.colors
    val scroll = rememberScrollState()
    Row(Modifier.bleed().fillMaxWidth().fadeSides(scroll).horizontalScroll(scroll).padding(horizontal = Page.Margin), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (to in FACE_ORDER) if (to != from) {
            val name = slotName(to)
            val said = stringResource(R.string.studio_move_named, name)
            Row(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = said) { onMove(to) }
                    .semantics(mergeDescendants = true) { contentDescription = said }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(c.glassRaised).heightIn(min = 36.dp).padding(start = 8.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaceGlyph(to, size = 22.dp, filled = false)
                    Spacer(Modifier.width(8.dp))
                    Text(name, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), color = c.textSecondary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun LabelField(value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    BasicTextField(
        value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary), cursorBrush = SolidColor(c.gold),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.glass).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (value.isEmpty()) Text(stringResource(R.string.studio_label_hint), color = c.textMuted)
                inner()
            }
        },
    )
}

// ---- sheets that rise over the whole page ----

/** One's own colours: the face's three and, where the background has one, its colour; each opens the colour sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OwnColoursSheet(d: FaceDesign, onDismiss: () -> Unit, pick: (ColourTarget) -> Unit) {
    val t = d.theme
    NoorSheet(onDismiss, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Page.Margin).padding(bottom = 24.dp)) {
            SheetTitle(stringResource(R.string.studio_own_colours))
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                ColourItem(stringResource(R.string.studio_col_accent), t.accent) { pick(ColourTarget(t.accent) { dd, v -> dd.copy(theme = dd.theme.copy(accent = v)) }) }
                SettingsDivider()
                ColourItem(stringResource(R.string.studio_col_text), t.text) { pick(ColourTarget(t.text) { dd, v -> dd.copy(theme = dd.theme.copy(text = v)) }) }
                SettingsDivider()
                ColourItem(stringResource(R.string.studio_col_soft), t.soft) { pick(ColourTarget(t.soft) { dd, v -> dd.copy(theme = dd.theme.copy(soft = v)) }) }
                if (t.background == Background.SOLID || t.background == Background.GRADIENT) {
                    SettingsDivider()
                    ColourItem(stringResource(R.string.studio_bg_colour), t.bg1) { pick(ColourTarget(t.bg1) { dd, v -> dd.copy(theme = dd.theme.copy(bg1 = v)) }) }
                }
            }
            NoorButton(stringResource(R.string.studio_done), onDismiss, Modifier.fillMaxWidth().padding(top = 16.dp), kind = ButtonKind.Tonal)
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = NoorTheme.colors.textPrimary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp).semantics { heading() })
}

@Composable
private fun ColourItem(title: String, argb: Int, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(argb)).border(1.dp, c.glassEdge, CircleShape))
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
    }
}

/** The face's language, numbers and clock, when they should differ from the app's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguageSheet(d: FaceDesign, a: StudioActions, onDismiss: () -> Unit) {
    val follow = stringResource(R.string.studio_follow_app)
    val f = rememberAppFormatter()
    NoorSheet(onDismiss, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Page.Margin).padding(bottom = 24.dp)) {
            SheetTitle(stringResource(R.string.studio_sec_lang))
            PanelHeader(stringResource(R.string.studio_language))
            Segmented(listOf(FaceLanguage.FOLLOW to follow, FaceLanguage.EN to stringResource(R.string.studio_lang_en), FaceLanguage.AR to stringResource(R.string.studio_lang_ar)),
                d.language, { l -> a.edit { it.copy(language = l) } })
            Spacer(Modifier.height(16.dp))
            PanelHeader(stringResource(R.string.studio_digits))
            // (0.35) The digits as samples of themselves, as Settings shows them; their names for TalkBack.
            Segmented(listOf(FaceDigits.FOLLOW to follow, FaceDigits.WESTERN to stringResource(R.string.studio_digits_western), FaceDigits.ARABIC to stringResource(R.string.studio_digits_arabic)),
                d.digits, { v -> a.edit { it.copy(digits = v) } },
                signs = listOf(null, com.noor.app.ui.components.Sign.Sample(com.noor.app.ui.components.DigitSamples.WESTERN),
                    com.noor.app.ui.components.Sign.Sample(com.noor.app.ui.components.DigitSamples.ARABIC_INDIC)))
            Spacer(Modifier.height(16.dp))
            PanelHeader(stringResource(R.string.studio_clock))
            Segmented(listOf(FaceClock.FOLLOW to follow, FaceClock.H12 to stringResource(R.string.studio_clock_12, f.number(12)), FaceClock.H24 to stringResource(R.string.studio_clock_24, f.number(24))),
                d.clock, { v -> a.edit { it.copy(clock = v) } })
            NoorButton(stringResource(R.string.studio_done), onDismiss, Modifier.fillMaxWidth().padding(top = 20.dp), kind = ButtonKind.Tonal)
        }
    }
}

/** A colour of one's own: hue, strength and brightness. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColourSheet(initial: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val c = NoorTheme.colors
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(hsv[2].coerceIn(0.2f, 1f)) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    NoorSheet(onDismiss, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.studio_pick_colour), style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(argb)).border(1.dp, c.glassEdge, CircleShape))
            }
            Spacer(Modifier.height(14.dp))
            // (The editors' slider, the widget editor's too: each track shows the colours it runs through, the thumb is
            // the colour chosen.)
            val now = Color(argb)
            PanelHeader(stringResource(R.string.studio_hue))
            EditorSlider(hue, 0f..359f, stringResource(R.string.studio_hue), { hue = it }, track = SliderTrack.Colours(hueTrack()), thumbColour = now)
            PanelHeader(stringResource(R.string.studio_colour))
            EditorSlider(sat, 0f..1f, stringResource(R.string.studio_colour), { sat = it }, track = SliderTrack.Colours(listOf(Color.hsv(hue, 0f, value), Color.hsv(hue, 1f, value))), thumbColour = now)
            PanelHeader(stringResource(R.string.studio_lightness))
            EditorSlider(value, 0.2f..1f, stringResource(R.string.studio_lightness), { value = it }, track = SliderTrack.Colours(listOf(Color.hsv(hue, sat, 0.2f), Color.hsv(hue, sat, 1f))), thumbColour = now)
            NoorButton(stringResource(R.string.studio_done), { onDone(argb or 0xFF000000.toInt()) }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}
