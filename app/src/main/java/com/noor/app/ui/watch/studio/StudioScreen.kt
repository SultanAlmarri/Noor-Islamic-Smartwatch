package com.noor.app.ui.watch.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.ChoiceChips
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.Hairline
import com.noor.app.ui.components.NavBar
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.bleed
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTile
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Background
import com.noor.prayer.face.ColorRole
import com.noor.prayer.face.Edge
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceClock
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceFont
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Marks
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import com.noor.prayer.face.TapAction
import kotlinx.coroutines.launch
import java.time.ZoneId

/** What the editor can do; the screen itself holds no state, so every state renders in tests. */
class StudioActions(
    val edit: ((FaceDesign) -> FaceDesign) -> Unit = {},
    val undo: () -> Unit = {},
    val redo: () -> Unit = {},
    val select: (Slot?) -> Unit = {},
    val ambient: (Boolean) -> Unit = {},
    val use: (FaceDesign) -> Unit = {},
    val save: (String) -> Unit = {},
    val delete: (String) -> Unit = {},
    val send: () -> Unit = {},
)

@Composable
fun StudioScreen(contentPadding: PaddingValues, onBack: () -> Unit, vm: StudioViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val watches by vm.watches.collectAsStateWithLifecycle()
    StudioContent(
        contentPadding, s, config, studioStatus(s, watches),
        StudioActions(vm::edit, vm::undo, vm::redo, vm::select, vm::ambient, vm::use, vm::save, vm::delete, { vm.send() }),
        onBack,
    )
}

/**
 * Minhad Studio (0.18), the watch-face editor; redrawn in 0.32 (the owner: "the editor should be fairly improved ...
 * just make it more intuitive").
 *
 * The face stays in view while it is edited: at the top, under the page's bar, a live preview drawn by the watch's own
 * renderer, with Undo, Redo and Reset beside it and Active | Always-on; every change shows there at once. Under it, one
 * page of plainly named sections in the order they are used (until 0.31 five hidden panels behind chips, one named
 * "Options"): Designs, a gallery of large cards to swipe through, Sport among them, and one's own; On the face, each
 * place and what it holds as a list (a tap opens it, as a tap on the face does: what goes there, its size, colour and
 * touch, at the top of the list, just under the face); Colours and font; Hands and dial; Always-on; Language and
 * numbers. At the bottom, held, one button that puts it on the watch, and over it what the watch itself last said.
 *
 * Why places rather than free dragging (the owner left the choice open): on a 1.2-inch round screen, free positions
 * make it easy to build a face that is crowded, clipped at the edge or unreadable, and hard to tap. Seven places,
 * tuned to the round screen, keep every design balanced and every element legible and touchable on the wrist, while
 * still letting anything go anywhere; dragging remains, as "move this there", with a tick at each place.
 */
@Composable
fun StudioContent(
    contentPadding: PaddingValues, s: StudioState, config: WatchConfig?, status: StudioStatus, a: StudioActions, onBack: () -> Unit,
) {
    val c = NoorTheme.colors
    val arabic = isArabicUi()
    var picking by remember { mutableStateOf<ColourTarget?>(null) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // A place chosen (on the face or in the list): what it holds opens at the top of the list, under the face.
    LaunchedEffect(s.selected) { if (s.selected != null) scroll.animateScrollTo(0) }
    val top = contentPadding.calculateTopPadding()
    val sky = com.noor.app.ui.theme.LocalBackdrop.current.top
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // (0.32 review) The preview beside its tools, not over them: the header takes about a third of the screen with
        // the bar (it took nearly half), and the face stays in view while everything under it is edited.
        val face = (maxHeight * 0.2f).coerceAtMost(maxWidth * 0.44f).coerceIn(130.dp, 210.dp)
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(top + Page.BarHeight))
            Column(Modifier.fillMaxWidth().background(sky), horizontalAlignment = Alignment.CenterHorizontally) {
                Header(s, config, a, face, arabic)
                Hairline()
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(horizontal = Page.Margin).padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(Page.GroupGap),
                ) {
                    s.selected?.let { slot -> Inspector(slot, s.design, a) { picking = it } }
                    DesignsSection(s, config, a)
                    FaceSection(s.design, s.selected) { slot -> a.select(slot); scope.launch { scroll.animateScrollTo(0) } }
                    LookSection(s.design, a) { picking = it }
                    DialSection(s.design, a)
                    AmbientSection(s.design, a)
                    LanguageSection(s.design, a)
                    Spacer(Modifier.height(140.dp)) // room for the button held at the bottom
                }
            }
        }
        // The page's bar: back and the name, on the sky of the page's top.
        Box(Modifier.fillMaxWidth().background(sky).padding(top = top), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(horizontal = Page.Margin)) {
                NavBar(stringResource(R.string.studio_title), onBack)
            }
        }
        SendBar(s, status, a)
    }
    picking?.let { target ->
        ColourSheet(initial = target.current, onDismiss = { picking = null }) { argb -> a.edit { target.apply(it, argb) }; picking = null }
    }
}

/**
 * The preview and, beside it, the design's name, Active | Always-on, and Undo, Redo and Reset with their names (0.32
 * review: bare signs, and Reset's looked like "refresh"); Reset asks first. Under them, once, the hint; and, while the
 * design shows heart rate or steps, that the phone's numbers are samples.
 */
@Composable
private fun Header(s: StudioState, config: WatchConfig?, a: StudioActions, face: androidx.compose.ui.unit.Dp, arabic: Boolean) {
    val c = NoorTheme.colors
    // Reset: back to the preset (or the saved design) this one started from, as one more step that Undo takes back.
    val origin = FaceTemplates.byId(s.design.id) ?: s.saved.firstOrNull { it.id == s.design.id }
    val canReset = origin != null && origin != s.design
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(horizontal = Page.Margin).padding(top = 6.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StudioPreview(
                s.design, config, s.ambient, s.selected, c.gold, onTap = a.select, onMove = { from, to -> a.edit { it.move(from, to) }; a.select(to) },
                modifier = Modifier.size(face), deviceArabic = arabic,
                description = stringResource(R.string.studio_preview_desc),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(designName(s.design), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                ModeSwitch(s.ambient, a.ambient, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    ToolLabel(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.studio_undo), null, s.undo.isNotEmpty(), Modifier.weight(1f), a.undo)
                    ToolLabel(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.studio_redo), null, s.redo.isNotEmpty(), Modifier.weight(1f), a.redo)
                    ToolLabel(Icons.Rounded.SettingsBackupRestore, stringResource(R.string.studio_reset), stringResource(R.string.studio_reset_desc), canReset, Modifier.weight(1f)) { confirmReset = true }
                }
            }
        }
        if (s.hint) Text(stringResource(R.string.studio_hint), style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
        // (0.32) The phone has no heart to read: its heart rate and steps are samples, and it says so.
        if (s.design.usesHealth) Text(stringResource(R.string.studio_health_sample), style = FootnoteStyle, color = c.goldText, modifier = Modifier.padding(top = 4.dp))
    }
    if (confirmReset && origin != null) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.studio_reset_title)) },
        text = { Text(stringResource(R.string.studio_reset_body)) },
        confirmButton = { TextButton({ a.use(origin); confirmReset = false }) { Text(stringResource(R.string.studio_reset_confirm)) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text(stringResource(R.string.studio_cancel)) } },
        containerColor = c.glassRaised.copy(alpha = 1f),
    )
}

/** A tool with its name under its sign (Undo, Redo, Reset): 48 dp to touch at least. */
@Composable
private fun ToolLabel(icon: ImageVector, label: String, description: String?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClickLabel = description ?: label, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }.heightIn(min = 52.dp).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = c.goldText, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** What a colour picked in the sheet goes to. */
class ColourTarget(val current: Int, val apply: (FaceDesign, Int) -> FaceDesign)

@Composable
private fun ToolButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }.graphicsLayer { alpha = if (enabled) 1f else 0.35f },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = c.goldText, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun ModeSwitch(ambient: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    Row(modifier.clip(RoundedCornerShape(50)).background(c.glassRaised).padding(3.dp)) {
        for ((on, label) in listOf(false to stringResource(R.string.studio_active), true to stringResource(R.string.studio_aod))) {
            val sel = on == ambient
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) c.gold else Color.Transparent)
                    .clickable(role = Role.RadioButton) { if (!sel) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(on) }
                    .semantics { selected = sel }.heightIn(min = 40.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                // (0.21: on one line, up to 15% larger with the phone's text size: larger, "Always-on" broke in two.)
                val grow = com.noor.app.ui.components.limitedGrowth()
                Text(label, style = MaterialTheme.typography.labelLarge.let { it.copy(fontSize = it.fontSize * grow) }, color = if (sel) c.onGold else c.textSecondary, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ---- the selected place ----

@Composable
private fun Inspector(slot: Slot, d: FaceDesign, a: StudioActions, pick: (ColourTarget) -> Unit) {
    val c = NoorTheme.colors
    val p = d.at(slot)
    val haptics = LocalHapticFeedback.current
    GlassCard(Modifier.fillMaxWidth(), padding = 16.dp, highlighted = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(slotName(slot), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.weight(1f))
            if (p != null) TextButton(onClick = { a.edit { it.with(slot, null) } }) { Text(stringResource(R.string.studio_remove), color = c.danger) }
            ToolButton(Icons.Rounded.Close, stringResource(R.string.studio_close), true) { a.select(null) }
        }
        Label(stringResource(R.string.studio_what_here))
        Row(Modifier.bleed(16.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (e in Element.offered) {
                val sel = p?.element == e
                Column(
                    Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).background(if (sel) c.gold.copy(alpha = 0.22f) else c.glass)
                        .border(if (sel) 1.5.dp else 0.dp, if (sel) c.gold else Color.Transparent, RoundedCornerShape(16.dp))
                        .clickable(role = Role.RadioButton) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            a.edit { it.with(slot, Placement(e, size = p?.size ?: ElementSize.M)) }
                        }
                        .semantics { selected = sel }.padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(elementIcon(e), null, tint = if (sel) c.goldText else c.textSecondary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(elementName(e), style = MaterialTheme.typography.labelSmall, color = c.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (p != null) {
            Label(stringResource(R.string.studio_size))
            ChoiceChips(ElementSize.offered(p.element, slot).map { it to sizeName(it) }, p.size, { z -> a.edit { it.with(slot, p.copy(size = z)) } })
            Label(stringResource(R.string.studio_colour))
            ColourRow(d, p, { role, argb -> a.edit { it.with(slot, p.copy(color = role, custom = argb)) } }) {
                pick(ColourTarget(p.custom ?: d.theme.accent) { dd, argb -> dd.with(slot, p.copy(color = ColorRole.CUSTOM, custom = argb)) })
            }
            Label(stringResource(R.string.studio_touch))
            ChoiceChips(TapAction.entries.map { it to tapName(it) }, p.tapAction, { t -> a.edit { it.with(slot, p.copy(tap = t)) } })
            if (p.element == Element.LABEL) {
                Label(stringResource(R.string.studio_label_text))
                LabelField(p.text) { txt -> a.edit { it.with(slot, p.copy(text = txt.take(FaceDesign.MAX_TEXT))) } }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    // (0.32 review: one style and one indent for every heading of the page, the app's own section header.)
    SectionHeader(text, Modifier.padding(top = 14.dp))
}

@Composable
private fun LabelField(value: String, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    BasicTextField(
        value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary), cursorBrush = SolidColor(c.gold),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.glass).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (value.isEmpty()) Text(stringResource(R.string.studio_label_hint), color = c.textMuted)
                inner()
            }
        },
    )
}

/** The theme's three colours, a few more, and one of one's own. */
@Composable
private fun ColourRow(d: FaceDesign, p: Placement, onPick: (ColorRole, Int?) -> Unit, onCustom: () -> Unit) {
    Row(Modifier.bleed(16.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Swatch(Color(d.theme.accent), stringResource(R.string.studio_colour_accent), p.color == ColorRole.ACCENT) { onPick(ColorRole.ACCENT, null) }
        Swatch(Color(d.theme.text), stringResource(R.string.studio_colour_text), p.color == ColorRole.TEXT) { onPick(ColorRole.TEXT, null) }
        Swatch(Color(d.theme.soft), stringResource(R.string.studio_colour_soft), p.color == ColorRole.SOFT) { onPick(ColorRole.SOFT, null) }
        val other = stringResource(R.string.studio_colour)
        val f = rememberAppFormatter()
        FaceTemplates.swatches.filter { it != d.theme.accent && it != d.theme.text && it != d.theme.soft }.forEachIndexed { i, argb ->
            Swatch(Color(argb), "$other ${f.number(i + 1)}", p.color == ColorRole.CUSTOM && p.custom == argb) { onPick(ColorRole.CUSTOM, argb) }
        }
        RainbowSwatch(stringResource(R.string.studio_colour_custom), onCustom)
    }
}

@Composable
private fun Swatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).border(if (selected) 2.5.dp else 1.dp, if (selected) c.textPrimary else c.glassEdge, CircleShape)
            .padding(4.dp).clip(CircleShape).background(color)
            .clickable(role = Role.RadioButton) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .semantics { contentDescription = label; this.selected = selected },
    )
}

@Composable
private fun RainbowSwatch(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    )
}

// ---- sections ----

/** A section's title, and what it holds under it. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title)
        content()
    }
}

/**
 * Designs: the presets as large cards, swiped one by one (the one in use marked), a touch puts it on the preview; then
 * one's own designs, and saving this one.
 */
@Composable
private fun DesignsSection(s: StudioState, config: WatchConfig?, a: StudioActions) {
    val c = NoorTheme.colors
    var naming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<FaceDesign?>(null) }
    val arabic = isArabicUi()
    val f = rememberAppFormatter()
    val zone = config?.zone ?: ZoneId.systemDefault()
    val moment = remember(zone) { fixedMoment(zone) }
    val list = FaceTemplates.all
    val start = list.indexOfFirst { it.id == s.design.id }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { list.size }
    // The gallery follows the design in use (a preset chosen, Undo, Reset): its card comes to the middle.
    LaunchedEffect(s.design.id) {
        val i = list.indexOfFirst { it.id == s.design.id }
        if (i >= 0 && i != pager.currentPage) pager.animateScrollToPage(i)
    }
    Section(stringResource(R.string.studio_sec_designs)) {
        BoxWithConstraints(Modifier.bleed().fillMaxWidth()) {
            val card = minOf(maxWidth * 0.62f, 260.dp)
            HorizontalPager(
                pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = (maxWidth - card) / 2), pageSpacing = 12.dp,
            ) { i ->
                val d = list[i]
                val name = templateName(d.id)
                val chosen = d.id == s.design.id
                val use = stringResource(R.string.studio_use_named, name)
                GlassCard(
                    Modifier.fillMaxWidth().border(if (chosen) 2.dp else 0.dp, if (chosen) c.gold else Color.Transparent, RoundedCornerShape(28.dp))
                        .clickable(role = Role.Button, onClickLabel = use) { a.use(d) }.semantics { selected = chosen },
                    corner = 28.dp, padding = 14.dp, highlighted = chosen,
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // (The cards tell the same time and date as the preview over them.)
                        FaceCanvas(d, config, false, Modifier.fillMaxWidth(0.86f), deviceArabic = arabic, description = name)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (chosen) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.CheckCircle, stringResource(R.string.studio_chosen), tint = c.success, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(templateDescription(d.id), style = FootnoteStyle, color = c.textSecondary, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Where one is in the gallery, as a row of dots (the page's place for TalkBack in words).
        val where = stringResource(R.string.studio_page_of, f.number(pager.currentPage + 1), f.number(list.size))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).semantics { contentDescription = where }, horizontalArrangement = Arrangement.Center) {
            for (i in list.indices) Box(Modifier.padding(horizontal = 3.dp).size(6.dp).clip(CircleShape)
                .background(if (i == pager.currentPage) c.textPrimary else c.textMuted.copy(alpha = 0.35f)))
        }
    }

    Section(stringResource(R.string.studio_mine)) {
        if (s.saved.isEmpty()) Text(stringResource(R.string.studio_mine_empty), style = FootnoteStyle, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
        else DesignRow(s.saved, config, s.design.id, { it.name }, a.use) { confirmDelete = it }
        NoorButton(stringResource(R.string.studio_save), { naming = true }, Modifier.fillMaxWidth().padding(top = 12.dp), kind = ButtonKind.Tonal)
    }

    if (naming) {
        val default = stringResource(R.string.studio_saved_default, s.saved.size + 1)
        var name by remember { mutableStateOf(s.design.name.ifBlank { default }) }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.studio_save_title)) },
            text = { LabelField(name) { name = it.take(40) } },
            confirmButton = { TextButton({ a.save(name.ifBlank { default }); naming = false }) { Text(stringResource(R.string.studio_save)) } },
            dismissButton = { TextButton({ naming = false }) { Text(stringResource(R.string.studio_cancel)) } },
            containerColor = c.glassRaised.copy(alpha = 1f),
        )
    }
    confirmDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.studio_delete_named, d.name)) },
            confirmButton = { TextButton({ a.delete(d.id); confirmDelete = null }) { Text(stringResource(R.string.studio_delete), color = c.danger) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text(stringResource(R.string.studio_cancel)) } },
        )
    }
}

/** A row of designs as small faces (still, at 10:09, so a row of them costs nothing to draw). */
@Composable
private fun DesignRow(list: List<FaceDesign>, config: WatchConfig?, current: String, name: @Composable (FaceDesign) -> String, onUse: (FaceDesign) -> Unit, onDelete: ((FaceDesign) -> Unit)?) {
    val c = NoorTheme.colors
    val arabic = isArabicUi()
    val zone = config?.zone ?: ZoneId.systemDefault()
    val moment = remember(zone) { fixedMoment(zone) }
    Row(Modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Page.Margin), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (d in list) {
            val sel = d.id == current
            val label = name(d)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                Box {
                    FaceCanvas(d, config, false, Modifier.size(88.dp).border(if (sel) 2.5.dp else 0.dp, if (sel) c.gold else Color.Transparent, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = label) { onUse(d) }, deviceArabic = arabic, description = label)
                    if (onDelete != null) {
                        val del = stringResource(R.string.studio_delete_named, label)
                        Box(Modifier.align(Alignment.TopEnd).size(26.dp).clip(CircleShape).background(c.glassRaised)
                            .clickable(role = Role.Button, onClickLabel = del) { onDelete(d) }.semantics { contentDescription = del }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, null, tint = c.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (sel) c.goldText else c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The places in the order they stand on the face, top to bottom, each with what it holds; a touch opens it. */
private val FACE_ORDER = listOf(Slot.UPPER, Slot.TOP, Slot.LEFT, Slot.CENTER, Slot.RIGHT, Slot.BOTTOM, Slot.LOWER)

@Composable
private fun FaceSection(d: FaceDesign, selected: Slot?, open: (Slot) -> Unit) {
    SettingsSection(stringResource(R.string.studio_sec_face), footer = stringResource(R.string.studio_face_footer)) {
        FACE_ORDER.forEachIndexed { i, slot ->
            if (i > 0) SettingsDivider()
            val p = d.at(slot)
            SettingsItem(
                if (p != null) elementIcon(p.element) else Icons.Rounded.Add,
                if (p != null) elementName(p.element) else stringResource(R.string.studio_add),
                slotName(slot), { open(slot) },
                tint = if (p == null) NoorTheme.colors.textMuted else Color.Unspecified,
                trailing = if (slot == selected) ({ Icon(Icons.Rounded.Check, null, tint = NoorTheme.colors.goldText, modifier = Modifier.size(22.dp)) }) else null,
            )
        }
    }
}

@Composable
private fun LookSection(d: FaceDesign, a: StudioActions, pick: (ColourTarget) -> Unit) {
    val c = NoorTheme.colors
    val t = d.theme
    Section(stringResource(R.string.studio_sec_look)) {
        Row(Modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Page.Margin), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (p in FaceTemplates.Palette.entries) {
                val sel = FaceTemplates.Palette.of(t) == p
                val label = paletteName(p)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).border(if (sel) 2.5.dp else 1.dp, if (sel) c.textPrimary else c.glassEdge, CircleShape)
                            .background(Brush.linearGradient(listOf(Color(p.bg1), Color(p.bg2))))
                            .clickable(role = Role.RadioButton) { a.edit { it.copy(theme = p.apply(it.theme)) } }.semantics { contentDescription = label; selected = sel },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(Color(p.accent))) }
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) c.textPrimary else c.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        SettingsSection("") {
            ColourItem(stringResource(R.string.studio_colour_accent), t.accent) { pick(ColourTarget(t.accent) { dd, v -> dd.copy(theme = dd.theme.copy(accent = v)) }) }
            SettingsDivider()
            ColourItem(stringResource(R.string.studio_colour_text), t.text) { pick(ColourTarget(t.text) { dd, v -> dd.copy(theme = dd.theme.copy(text = v)) }) }
            SettingsDivider()
            ColourItem(stringResource(R.string.studio_colour_soft), t.soft) { pick(ColourTarget(t.soft) { dd, v -> dd.copy(theme = dd.theme.copy(soft = v)) }) }
            if (t.background == Background.SOLID || t.background == Background.GRADIENT) {
                SettingsDivider()
                ColourItem(stringResource(R.string.studio_bg_colour), t.bg1) { pick(ColourTarget(t.bg1) { dd, v -> dd.copy(theme = dd.theme.copy(bg1 = v)) }) }
            }
        }
        Label(stringResource(R.string.studio_background))
        ChoiceChips(Background.entries.map { it to backgroundName(it) }, t.background, { b -> a.edit { it.copy(theme = it.theme.copy(background = b)) } })
        Label(stringResource(R.string.studio_font))
        ChoiceChips(FaceFont.entries.map { it to fontName(it) }, t.font, { f -> a.edit { it.copy(theme = it.theme.copy(font = f)) } })
    }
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

@Composable
private fun DialSection(d: FaceDesign, a: StudioActions) {
    val c = NoorTheme.colors
    Section(stringResource(R.string.studio_sec_dial)) {
        Label(stringResource(R.string.studio_hands))
        ChoiceChips(Hands.entries.map { it to handsName(it) }, d.hands, { h -> a.edit { it.copy(hands = h) } })
        Label(stringResource(R.string.studio_marks))
        ChoiceChips(Marks.entries.map { it to marksName(it) }, d.marks, { m -> a.edit { it.copy(marks = m) } })
        Label(stringResource(R.string.studio_edge))
        ChoiceChips(Edge.entries.map { it to edgeName(it) }, d.edge, { e -> a.edit { it.copy(edge = e) } })
        Text(stringResource(R.string.studio_edge_desc), style = FootnoteStyle, color = c.textMuted, modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp))
        Spacer(Modifier.height(12.dp))
        SettingsSection("") {
            SettingsSwitch(Icons.Rounded.Timer, stringResource(R.string.studio_seconds), stringResource(R.string.studio_seconds_desc), d.seconds) { on -> a.edit { it.copy(seconds = on) } }
        }
    }
}

@Composable
private fun AmbientSection(d: FaceDesign, a: StudioActions) {
    Section(stringResource(R.string.studio_aod)) {
        Label(stringResource(R.string.studio_aod_style))
        ChoiceChips(Ambient.entries.map { it to ambientName(it) }, d.ambient, { m -> a.edit { it.copy(ambient = m) } })
        if (d.ambient == Ambient.CUSTOM) {
            Spacer(Modifier.height(12.dp))
            SettingsSection(stringResource(R.string.studio_aod_keep), footer = stringResource(R.string.studio_aod_keep_desc)) {
                val used = Slot.entries.filter { d.at(it) != null && d.at(it)?.element != Element.TIME }
                used.forEachIndexed { i, slot ->
                    if (i > 0) SettingsDivider()
                    SettingsSwitch(elementIcon(d.at(slot)!!.element), elementName(d.at(slot)!!.element), slotName(slot), slot in d.ambientSlots) { on ->
                        a.edit { it.copy(ambientSlots = if (on) it.ambientSlots + slot else it.ambientSlots - slot) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsSection("") {
            SettingsSwitch(Icons.Rounded.Contrast, stringResource(R.string.studio_shift), stringResource(R.string.studio_shift_desc), d.pixelShift) { on -> a.edit { it.copy(pixelShift = on) } }
            SettingsDivider()
            SettingsSwitch(Icons.Rounded.TextFields, stringResource(R.string.studio_outline), stringResource(R.string.studio_outline_desc), d.ambientOutline) { on -> a.edit { it.copy(ambientOutline = on) } }
        }
    }
}

@Composable
private fun LanguageSection(d: FaceDesign, a: StudioActions) {
    val follow = stringResource(R.string.studio_follow_app)
    val f = rememberAppFormatter()
    Section(stringResource(R.string.studio_sec_lang)) {
        Label(stringResource(R.string.studio_language))
        ChoiceChips(listOf(FaceLanguage.FOLLOW to follow, FaceLanguage.EN to stringResource(R.string.studio_lang_en), FaceLanguage.AR to stringResource(R.string.studio_lang_ar)),
            d.language, { l -> a.edit { it.copy(language = l) } })
        Label(stringResource(R.string.studio_digits))
        ChoiceChips(listOf(FaceDigits.FOLLOW to follow, FaceDigits.WESTERN to stringResource(R.string.studio_digits_western), FaceDigits.ARABIC to stringResource(R.string.studio_digits_arabic)),
            d.digits, { v -> a.edit { it.copy(digits = v) } })
        Label(stringResource(R.string.studio_clock))
        ChoiceChips(listOf(FaceClock.FOLLOW to follow, FaceClock.H12 to stringResource(R.string.studio_clock_12, f.number(12)), FaceClock.H24 to stringResource(R.string.studio_clock_24, f.number(24))),
            d.clock, { v -> a.edit { it.copy(clock = v) } })
    }
}

// ---- sending ----

/**
 * The one button that puts the design on the watch, held at the bottom, and over it what the watch last said, with a
 * dot: green when the watch shows this very design, gold when it is changed and not sent yet. (0.32: once the watch
 * shows it and nothing has changed, the button says so, "On your watch", in the quieter kind; touched, it sends again.)
 */
@Composable
private fun BoxScope.SendBar(s: StudioState, status: StudioStatus, a: StudioActions) {
    val c = NoorTheme.colors
    val sky = com.noor.app.ui.theme.LocalBackdrop.current.at(1f)
    val changed = s.sentDesign != null && s.sentDesign != s.design
    val showing = status == StudioStatus.SHOWING && !changed && !s.sending
    // (0.32 review: solid, with a hairline over it: its line was drawn over the controls scrolling under it.)
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(sky)) {
    Hairline()
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = Page.Margin, end = Page.Margin, top = 12.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val line = when {
            s.sending -> null
            changed -> stringResource(R.string.studio_status_changed2)
            else -> when (status) {
                StudioStatus.NONE -> if (s.sentAt != null) stringResource(R.string.studio_status_none) else null
                StudioStatus.SENT -> stringResource(R.string.studio_status_sent)
                StudioStatus.SHOWING -> stringResource(R.string.studio_status_showing)
                StudioStatus.PICK -> stringResource(R.string.studio_status_pick)
                StudioStatus.UNSUPPORTED -> stringResource(R.string.studio_status_unsupported)
                StudioStatus.UPDATE -> stringResource(R.string.studio_status_update)
                StudioStatus.UPDATE_LEVEL -> stringResource(R.string.studio_status_update_health)
                StudioStatus.ALLOW_HEALTH -> stringResource(R.string.studio_status_allow_health)
                StudioStatus.FAILED -> stringResource(R.string.studio_status_failed)
            }
        }
        if (line != null) Row(Modifier.padding(bottom = 8.dp).widthIn(max = Page.MaxWidth), verticalAlignment = Alignment.CenterVertically) {
            // Green: the watch shows this very design. Red: it failed, or cannot. Gold: something is waiting (sent,
            // to choose on the watch, changed, to update or allow).
            val dot = when {
                showing -> c.success
                status == StudioStatus.FAILED || status == StudioStatus.UNSUPPORTED -> c.danger
                else -> c.gold
            }
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(8.dp))
            Text(line, style = FootnoteStyle, color = c.textSecondary, textAlign = TextAlign.Start)
        }
        NoorButton(stringResource(when { s.sending -> R.string.studio_sending; showing -> R.string.studio_on_watch; else -> R.string.studio_send }), a.send,
            Modifier.fillMaxWidth().widthIn(max = Page.MaxWidth), enabled = !s.sending && status != StudioStatus.UNSUPPORTED,
            kind = if (showing) ButtonKind.Tonal else ButtonKind.Filled, icon = if (showing) Icons.Rounded.Check else null)
    }
    }
}

// ---- colour sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColourSheet(initial: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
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
            Label(stringResource(R.string.studio_hue))
            Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))) {
                drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.8f, 1f) }))
            }
            Slider(hue, { hue = it }, valueRange = 0f..359f, colors = SliderDefaults.colors(thumbColor = Color(argb), activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
            Label(stringResource(R.string.studio_colour))
            Slider(sat, { sat = it }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = Color(argb), activeTrackColor = c.gold))
            Label(stringResource(R.string.studio_lightness))
            Slider(value, { value = it }, valueRange = 0.2f..1f, colors = SliderDefaults.colors(thumbColor = Color(argb), activeTrackColor = c.gold))
            NoorButton(stringResource(R.string.studio_done), { onDone(argb or 0xFF000000.toInt()) }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

// ---- names ----

@Composable fun slotName(s: Slot) = stringResource(when (s) {
    Slot.UPPER -> R.string.studio_slot_upper; Slot.TOP -> R.string.studio_slot_top; Slot.CENTER -> R.string.studio_slot_center
    Slot.BOTTOM -> R.string.studio_slot_bottom; Slot.LOWER -> R.string.studio_slot_lower; Slot.LEFT -> R.string.studio_slot_left; Slot.RIGHT -> R.string.studio_slot_right
})

@Composable fun elementName(e: Element) = stringResource(when (e) {
    Element.NONE, Element.LABEL -> R.string.studio_el_label
    Element.TIME -> R.string.studio_el_time; Element.DATE -> R.string.studio_el_date; Element.WEEKDAY -> R.string.studio_el_weekday
    Element.HIJRI -> R.string.studio_el_hijri; Element.NEXT_PRAYER -> R.string.studio_el_next; Element.COUNTDOWN -> R.string.studio_el_countdown
    Element.PRAYER_TIMES -> R.string.studio_el_times; Element.PRAYER_GAUGE -> R.string.studio_el_gauge; Element.SUN_ARC -> R.string.studio_el_sun
    Element.QIBLA -> R.string.studio_el_qibla; Element.BATTERY -> R.string.studio_el_battery
    Element.HEART_RATE -> R.string.studio_el_heart; Element.STEPS -> R.string.studio_el_steps
})

fun elementIcon(e: Element): ImageVector = when (e) {
    Element.NONE, Element.LABEL -> Icons.Rounded.TextFields
    Element.TIME -> Icons.Rounded.Schedule; Element.DATE -> Icons.Rounded.CalendarToday; Element.WEEKDAY -> Icons.Rounded.Today
    Element.HIJRI -> Icons.Rounded.NightsStay; Element.NEXT_PRAYER -> Icons.Rounded.Mosque; Element.COUNTDOWN -> Icons.Rounded.HourglassBottom
    Element.PRAYER_TIMES -> Icons.AutoMirrored.Rounded.FormatListBulleted; Element.PRAYER_GAUGE -> Icons.Rounded.DonutLarge
    Element.SUN_ARC -> Icons.Rounded.WbTwilight; Element.QIBLA -> Icons.Rounded.Explore; Element.BATTERY -> Icons.Rounded.BatteryFull
    Element.HEART_RATE -> Icons.Rounded.Favorite; Element.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
}

/** Every preset's name, those the gallery offers and those it no longer does (a design made from one keeps its name). */
internal fun templateNameRes(id: String): Int? = when (id) {
    FaceTemplates.HORIZON.id -> R.string.studio_tpl_horizon; FaceTemplates.DIAL.id -> R.string.studio_tpl_dial
    FaceTemplates.MINIMAL.id -> R.string.studio_tpl_minimal; FaceTemplates.DAY.id -> R.string.studio_tpl_day
    FaceTemplates.TIMETABLE.id -> R.string.studio_tpl_timetable; FaceTemplates.KUFI.id -> R.string.studio_tpl_kufi
    FaceTemplates.SUN.id -> R.string.studio_tpl_sun
    FaceTemplates.SPORT.id -> R.string.studio_tpl_sport; FaceTemplates.CLASSIC.id -> R.string.studio_tpl_classic
    else -> null
}

/** The line under each of the five presets' cards. */
internal fun templateDescriptionRes(id: String): Int? = when (id) {
    FaceTemplates.HORIZON.id -> R.string.studio_tpl_horizon_desc; FaceTemplates.MINIMAL.id -> R.string.studio_tpl_minimal_desc
    FaceTemplates.CLASSIC.id -> R.string.studio_tpl_classic_desc; FaceTemplates.SPORT.id -> R.string.studio_tpl_sport_desc
    FaceTemplates.TIMETABLE.id -> R.string.studio_tpl_timetable_desc
    else -> null
}

@Composable fun templateName(id: String) = stringResource(templateNameRes(id) ?: R.string.studio_title)

@Composable private fun templateDescription(id: String) = stringResource(templateDescriptionRes(id) ?: R.string.studio_mine_desc)

/** A design's name: the user's, or its template's. */
@Composable fun designName(d: FaceDesign) = d.name.ifBlank { templateName(d.id) }

@Composable private fun sizeName(z: ElementSize) = stringResource(when (z) {
    ElementSize.S -> R.string.studio_size_s; ElementSize.M -> R.string.studio_size_m; ElementSize.L -> R.string.studio_size_l; ElementSize.XL -> R.string.studio_size_xl
})
@Composable private fun tapName(t: TapAction) = stringResource(when (t) {
    TapAction.NONE -> R.string.studio_tap_none; TapAction.APP -> R.string.studio_tap_app; TapAction.QIBLA -> R.string.studio_tap_qibla
    TapAction.TASBIH -> R.string.studio_tap_tasbih; TapAction.CALENDAR -> R.string.studio_tap_calendar
})
@Composable private fun paletteName(p: FaceTemplates.Palette) = stringResource(when (p) {
    FaceTemplates.Palette.GOLD -> R.string.studio_pal_gold; FaceTemplates.Palette.EMERALD -> R.string.studio_pal_emerald
    FaceTemplates.Palette.TURQUOISE -> R.string.studio_pal_turquoise; FaceTemplates.Palette.ROSE -> R.string.studio_pal_rose
    FaceTemplates.Palette.SILVER -> R.string.studio_pal_silver; FaceTemplates.Palette.SAND -> R.string.studio_pal_sand; FaceTemplates.Palette.DUSK -> R.string.studio_pal_dusk
    FaceTemplates.Palette.VOLT -> R.string.studio_pal_volt; FaceTemplates.Palette.EMBER -> R.string.studio_pal_ember
    FaceTemplates.Palette.OCEAN -> R.string.studio_pal_ocean; FaceTemplates.Palette.MONO -> R.string.studio_pal_mono
})
@Composable private fun backgroundName(b: Background) = stringResource(when (b) {
    Background.BLACK -> R.string.studio_bg_black; Background.SOLID -> R.string.studio_bg_solid; Background.GRADIENT -> R.string.studio_bg_gradient; Background.DUNES -> R.string.studio_bg_dunes
})
@Composable private fun fontName(f: FaceFont) = stringResource(when (f) {
    FaceFont.LIGHT -> R.string.studio_font_light; FaceFont.REGULAR -> R.string.studio_font_regular; FaceFont.MEDIUM -> R.string.studio_font_medium; FaceFont.KUFI -> R.string.studio_font_kufi
})
@Composable private fun handsName(h: Hands) = stringResource(when (h) {
    Hands.NONE -> R.string.studio_hands_none; Hands.CLASSIC -> R.string.studio_hands_classic; Hands.SLIM -> R.string.studio_hands_slim; Hands.BOLD -> R.string.studio_hands_bold
})
@Composable private fun marksName(m: Marks) = stringResource(when (m) {
    Marks.NONE -> R.string.studio_marks_none; Marks.DOTS -> R.string.studio_marks_dots; Marks.MINUTES -> R.string.studio_marks_minutes; Marks.NUMERALS -> R.string.studio_marks_numerals
})
@Composable private fun edgeName(e: Edge) = stringResource(when (e) { Edge.NONE -> R.string.studio_edge_none; Edge.PRAYER_RING -> R.string.studio_edge_ring; Edge.DAY_DIAL -> R.string.studio_edge_day })
@Composable private fun ambientName(m: Ambient) = stringResource(when (m) {
    Ambient.DIMMED -> R.string.studio_aod_dimmed; Ambient.MINIMAL -> R.string.studio_aod_minimal; Ambient.TIME_ONLY -> R.string.studio_aod_time; Ambient.CUSTOM -> R.string.studio_aod_custom
})
