package com.noor.app.ui.watch.studio

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import com.noor.app.ui.components.TonalColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Background
import com.noor.prayer.face.Edge
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceFont
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Marks
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * The four things one can change about a face (0.33), each a tab under the watch and each one screen: what is on it
 * and where (Layout: done on the watch itself), its colours, its dial, and how it looks while the watch sleeps. 0.32
 * had one long page of seven sections; a person could not tell where they were.
 */
internal enum class StudioTab(val label: Int, val icon: ImageVector) {
    LAYOUT(R.string.studio_tab_layout, Icons.Rounded.Widgets),
    COLOURS(R.string.studio_tab_colours, Icons.Rounded.Palette),
    DIAL(R.string.studio_tab_dial, Icons.Rounded.Schedule),
    AOD(R.string.studio_aod, Icons.Rounded.Bedtime),
}

/**
 * The tabs: the editors' one tab control ([com.noor.app.ui.components.EditorTabs]), the widget editor's too: the app's
 * segmented control with a sign over each word, the signs alone (named for TalkBack) where a word would not fit.
 * (0.33's review: the Studio's chosen tab was a grey pane of glass, the widget editor's a gold one; two editors side by
 * side must be one system. Gold won: it is every other chosen thing in Minhad, the place sheet's Size included, which
 * stood in gold under grey tabs on the same screen.)
 */
@Composable
internal fun StudioTabs(tab: StudioTab, onTab: (StudioTab) -> Unit, modifier: Modifier = Modifier) {
    val all = StudioTab.entries
    com.noor.app.ui.components.EditorTabs(all.map { stringResource(it.label) }, all.map { it.icon }, tab.ordinal, { onTab(all[it]) }, modifier)
}

// ---- pictures ----

/**
 * Where a place is, as a picture: a small watch with that place lit. It stands beside the place's name everywhere, so
 * "Upper" never has to be worked out from the word. (Not mirrored in Arabic: the watch's left is its left.)
 *
 * (0.33's review: at 30 dp, seven grey bars with one a little brighter read as the same sign on every row. Now the
 * watch is a quiet disc, the other places only hinted, and this place solid gold when it holds something, a gold
 * outline when it is free: each row's sign is its own at a glance.)
 */
@Composable
internal fun PlaceGlyph(slot: Slot, modifier: Modifier = Modifier, size: Dp = 36.dp, filled: Boolean = true) {
    val c = NoorTheme.colors
    val gold = c.gold
    val face = c.textMuted.copy(alpha = if (c.isDark) 0.14f else 0.12f)
    val rim = c.textMuted.copy(alpha = 0.5f)
    val other = c.textMuted.copy(alpha = if (c.isDark) 0.2f else 0.16f)
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(face, r)
        drawCircle(rim, r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx()))
        val k = 0.8f * r
        fun at(s: Slot, grow: Float = 1f): Pair<Offset, Size> {
            // (A little smaller than the true boxes, so seven of them read as seven at this size; this place a little
            // larger than the others, so the sign is this place's at a glance.)
            val b = FaceGeometry.box(s, null).let { if (s == Slot.CENTER) it.copy(hw = 0.26f) else it }
            val w = b.hw * 2f * k * 0.82f * grow; val h = (b.hh * 2f * k * 0.62f * grow).coerceAtLeast(2.dp.toPx() * grow)
            return Offset(r + b.cx * k - w / 2f, r + b.cy * k * 1.08f - h / 2f) to Size(w, h)
        }
        for (s in Slot.entries) if (s != slot) at(s).let { (o, z) -> drawRoundRect(other, o, z, CornerRadius(z.height / 2f)) }
        at(slot, 1.35f).let { (o, z) ->
            if (filled) drawRoundRect(gold, o, z, CornerRadius(z.height / 2f))
            else {
                val sw = 1.4.dp.toPx()
                drawRoundRect(gold, Offset(o.x - sw / 2f, o.y - sw / 2f), Size(z.width + sw, z.height + sw), CornerRadius(z.height / 2f + sw / 2f), style = Stroke(sw))
            }
        }
    }
}

/** A small face, still (it does not tick): the choices of a tab are pictures of the face with each choice. */
@Composable
internal fun FaceThumb(design: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, modifier: Modifier = Modifier, ambient: Boolean = false, arabic: Boolean = false) {
    FaceCanvas(design, config, ambient, modifier.border(1.dp, NoorTheme.colors.glassEdge, CircleShape), clock = clock, deviceArabic = arabic)
}

/**
 * What [e] looks like on this face (its colours, font, language and digits), drawn by the watch's renderer, whole.
 *
 * (Round 1 of 0.33's critique: a fixed window onto the face cut the wider elements at both sides, "un 29 No",
 * "6,480 step". Now the element is drawn once on its own, on black, the picture is cropped to what was drawn, and that
 * is fitted into the tile: every element is seen whole, as large as the tile allows. Drawn once per element and look,
 * not per frame.)
 */
@Composable
internal fun ElementPicture(e: Element, d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, modifier: Modifier = Modifier, arabic: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val minute = clock.toEpochSecond() / 60
    val picture = remember(e, d.theme, d.language, d.digits, d.clock, config, minute, arabic) { elementPicture(context, e, d, config, clock, arabic) }
    Canvas(modifier) {
        val (image, crop) = picture ?: return@Canvas
        val pad = 4.dp.toPx()
        // (Fitted, but never larger than a face 2.4 tiles wide would draw it: round 2, a short word such as "Minhad"
        // filled its tile and shouted over the rest.)
        val k = minOf((size.width - 2 * pad) / crop.width(), (size.height - 2 * pad) / crop.height(), 2.4f * size.width / PICTURE_PX).coerceAtLeast(0.01f)
        val w = crop.width() * k; val h = crop.height() * k
        drawImage(
            image, srcOffset = androidx.compose.ui.unit.IntOffset(crop.left, crop.top), srcSize = androidx.compose.ui.unit.IntSize(crop.width(), crop.height()),
            dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()),
            dstSize = androidx.compose.ui.unit.IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        )
    }
}

/** The size, in pixels, of the face an element's picture is drawn on. */
private const val PICTURE_PX = 360

/** [e] alone on a black face, drawn by the watch's renderer, and the part of the picture it covers (null: nothing drawn). */
private fun elementPicture(
    context: android.content.Context, e: Element, d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean,
): Pair<androidx.compose.ui.graphics.ImageBitmap, android.graphics.Rect>? {
    val slot = pictureSlot(e)
    val pd = FaceDesign(slots = mapOf(slot to Placement(e, ElementSize.L)), theme = d.theme.copy(background = Background.BLACK), language = d.language, digits = d.digits, clock = d.clock)
    val px = PICTURE_PX
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val data = com.noor.prayer.face.FaceData.build(pd, config, clock.toInstant(), java.time.ZoneId.systemDefault(), PREVIEW_BATTERY, deviceArabic = arabic, health = com.noor.prayer.face.FaceHealth.SAMPLE)
    val frame = com.noor.face.FaceFrame().apply { set(clock.hour, clock.minute, clock.second, false) }
    com.noor.face.FaceRenderer(context, StudioRepository.fonts(context)).draw(android.graphics.Canvas(bmp), android.graphics.Rect(0, 0, px, px), pd, data, frame)
    val pixels = IntArray(px * px).also { bmp.getPixels(it, 0, px, 0, 0, px, px) }
    var l = px; var t = px; var r = -1; var b = -1
    for (y in 0 until px) for (x in 0 until px) {
        val c = pixels[y * px + x]
        // (Anything drawn: a little brighter than the black ground.)
        if ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF) > 36) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
    }
    if (r < l || b < t) return null
    val m = 3
    return bmp.asImageBitmap() to android.graphics.Rect((l - m).coerceAtLeast(0), (t - m).coerceAtLeast(0), (r + 1 + m).coerceAtMost(px), (b + 1 + m).coerceAtMost(px))
}

/** The place an element is pictured in: the small round ones where they are drawn as a dial, the rest in the middle. */
private fun pictureSlot(e: Element): Slot = when (e) {
    Element.PRAYER_GAUGE, Element.QIBLA, Element.BATTERY, Element.MOON -> Slot.LEFT
    Element.SUN_ARC -> Slot.UPPER
    else -> Slot.CENTER
}

/**
 * The size of a small face in a [PictureTile]: as wide as the tile allows (round 1 of the critique: at 48 dp the hour
 * marks and the rings could not be told apart), up to 76 dp.
 */
private val PictureSize = Modifier.fillMaxWidth(0.86f).widthIn(max = 76.dp).aspectRatio(1f)

/**
 * A row of [PictureTile]s, all as tall as the tallest: a name may take a second line where the tile is narrow (a small
 * phone, large type, Arabic), and its neighbours keep the same height (round 2: "Night dunes" was cut at 360 dp).
 */
private val TileRow = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max)

/**
 * (0.35) Choices as rows of [across] pictures, every row as tall as its tallest; a short last row keeps the others'
 * widths (empty room at its end), so a picture is the same size everywhere in the tab.
 */
@Composable
internal fun <T> TileGrid(items: List<T>, across: Int, tile: @Composable RowScope.(T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in items.chunked(across)) Row(TileRow, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (it in row) tile(it)
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** One choice as a picture with its name under it; the chosen one in gold. */
@Composable
internal fun RowScope.PictureTile(label: String, selected: Boolean, onClick: () -> Unit, lines: Int = 1, enabled: Boolean = true, picture: @Composable () -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (selected) c.gold.copy(alpha = 0.16f) else c.glass)
            .border(1.5.dp, if (selected) c.gold else Color.Transparent, shape)
            // (Not offered on this face: faint, and nothing to touch; a note above the row says why.)
            .then(if (enabled) Modifier else Modifier.graphicsLayer { alpha = TonalColors.DISABLED })
            .selectable(selected, enabled = enabled, role = Role.RadioButton) { if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture()
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp * limitedGrowth(1.2f), lineHeight = 16.sp),
            color = if (selected) c.textPrimary else c.textSecondary, textAlign = TextAlign.Center, maxLines = maxOf(lines, 2), minLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/** A tab's heading: the app's small capitals, with what is chosen named at its end where the choices are pictures only. */
@Composable
internal fun PanelHeader(title: String, value: String? = null) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, letterSpacing = 0.9.sp), color = onSky(c.textMuted),
            modifier = Modifier.weight(1f).semantics { heading() })
        if (value != null) Text(value, style = FootnoteStyle, color = onSky(c.textSecondary), maxLines = 1)
    }
}

// ---- Layout ----

/**
 * Layout: every place of the face, top to bottom, with what it holds. The watch above is where one edits by hand; this
 * list is the same thing in words: for a screen reader, for someone who would rather read, and for the two places a
 * wide time covers (left and right of the middle). A row opens the place; its actions for TalkBack move what it holds.
 */
@Composable
internal fun LayoutPanel(d: FaceDesign, selected: Slot?, open: (Slot) -> Unit, move: (Slot, Slot) -> Unit) {
    val c = NoorTheme.colors
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        FACE_ORDER.forEachIndexed { i, slot ->
            if (i > 0) SettingsDivider()
            val p = d.at(slot)
            val place = slotName(slot)
            val what = p?.let { elementName(it.element) }
            val said = if (what != null) stringResource(R.string.studio_place_holds, place, what) else stringResource(R.string.studio_place_empty, place)
            val moves = if (p == null) emptyList() else Slot.entries.filter { it != slot }.map { to ->
                CustomAccessibilityAction(stringResource(R.string.studio_move_named, slotName(to))) { move(slot, to); true }
            }
            // (0.33's review: a row titled "Add" read as an action, not a place. Each row is a place, named as one, with
            // what it holds under it, or "Empty" and a plus.)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { open(slot) }
                    .semantics(mergeDescendants = true) { contentDescription = said; this.selected = slot == selected; if (moves.isNotEmpty()) customActions = moves }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlaceGlyph(slot, filled = p != null)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(place, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    Text(what ?: stringResource(R.string.studio_empty), style = FootnoteStyle, color = c.textSecondary)
                }
                if (p == null) Box(Modifier.padding(start = 4.dp).size(28.dp).clip(CircleShape).background(c.goldFill.copy(alpha = if (c.isDark) 0.18f else 0.24f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, null, tint = c.goldText, modifier = Modifier.size(20.dp))
                }
                else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp).size(22.dp))
            }
        }
    }
}

// ---- Colours ----

/**
 * Colours: eleven ready sets as swatches (a touch shows it on the watch at once), one's own colours behind the last
 * swatch, the background and the font as pictures, and the face's language and numbers.
 */
@Composable
internal fun ColoursPanel(d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, a: StudioActions, ownColours: () -> Unit, language: () -> Unit) {
    val t = d.theme
    val chosen = FaceTemplates.Palette.of(t)
    PanelHeader(stringResource(R.string.studio_colours), chosen?.let { paletteName(it) } ?: stringResource(R.string.studio_own_colours))
    val all = FaceTemplates.Palette.entries
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in (all.map<FaceTemplates.Palette, FaceTemplates.Palette?> { it } + null).chunked(6)) Row(Modifier.fillMaxWidth()) {
            for (p in row) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (p != null) Swatch(Color(p.accent), paletteName(p), chosen == p) { a.edit { it.copy(theme = p.apply(it.theme)) } }
                else RainbowSwatch(stringResource(R.string.studio_own_colours), chosen == null, ownColours)
            }
            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Spacer(Modifier.height(16.dp))
    PanelHeader(stringResource(R.string.studio_background))
    // (0.35: six grounds, the stars and the geometric pattern added: two rows of three, each picture still large enough
    // to tell them apart.)
    TileGrid(Background.entries, 3) { b ->
        PictureTile(backgroundName(b), t.background == b, { a.edit { it.copy(theme = it.theme.copy(background = b)) } }) {
            FaceThumb(remember(t, b) { FaceDesign(theme = t.copy(background = b)) }, config, clock, PictureSize, arabic = arabic)
        }
    }
    Spacer(Modifier.height(16.dp))
    PanelHeader(stringResource(R.string.studio_font))
    Row(TileRow, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in FaceFont.entries) PictureTile(fontName(f), t.font == f, { a.edit { it.copy(theme = it.theme.copy(font = f)) } }) {
            ElementPicture(Element.TIME, remember(d, f) { d.copy(theme = t.copy(font = f)) }, config, clock, Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black), arabic)
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        SettingsItem(Icons.Rounded.Language, stringResource(R.string.studio_sec_lang), null, language,
            detail = when (d.language) { FaceLanguage.FOLLOW -> stringResource(R.string.studio_follow_app); FaceLanguage.EN -> stringResource(R.string.studio_lang_en); FaceLanguage.AR -> stringResource(R.string.studio_lang_ar) })
    }
}

/** A colour to choose: a disc of it, ringed and ticked when chosen; 48 dp to touch. */
@Composable
internal fun Swatch(color: Color, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.widthIn(max = 48.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape)
            .border(if (selected) 2.5.dp else 0.dp, if (selected) c.textPrimary else Color.Transparent, CircleShape)
            .selectable(selected, role = Role.RadioButton) { if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .semantics { contentDescription = label }.padding(5.dp).clip(CircleShape).background(color).border(1.dp, c.glassEdge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = tickInk(color), modifier = Modifier.fillMaxWidth(0.55f).aspectRatio(1f))
    }
}

/** The last swatch: every colour, for one's own. */
@Composable
internal fun RainbowSwatch(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    Box(
        modifier.widthIn(max = 48.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape)
            .border(if (selected) 2.5.dp else 0.dp, if (selected) c.textPrimary else Color.Transparent, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }.padding(5.dp).clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFFD166), Color(0xFF6BD68A), Color(0xFF5CC8E8), Color(0xFF7C8CFF), Color(0xFFE07CE0), Color(0xFFFF6B6B)))),
    )
}

// ---- Dial ----

// ---- hands and a time in numbers ----
//
// (0.33's review, `94_studio_dial_en`: Classic hands chosen on Horizon covered "3:03" and cut "Fajr", and the numbers
// 10, 11, 1, 2 ran into the dates. The face's drawing is the watch's and is not changed: what the user chooses is drawn.
// The editor steers instead: hands and a time in numbers are two ways of telling the time, so choosing one takes the
// other off, saying so before the choice is made, and Undo puts it back.)

/** Whether a time in numbers is on the face. */
internal val FaceDesign.hasDigitalTime: Boolean get() = Slot.entries.any { at(it)?.element == Element.TIME }

/** The face without its time in numbers (its place left free). */
internal fun FaceDesign.withoutDigitalTime(): FaceDesign = Slot.entries.fold(this) { d, s -> if (d.at(s)?.element == Element.TIME) d.with(s, null) else d }

/** Hands [h]: they tell the time, so a time in numbers comes off. */
internal fun FaceDesign.withHands(h: Hands): FaceDesign = if (h == Hands.NONE) copy(hands = h) else copy(hands = h).withoutDigitalTime()

/**
 * Whether hour numbers have their room: they stand round the edge, where whatever is at the face's Top and Bottom (the
 * places nearest the edge, [Slot.UPPER] and [Slot.LOWER]) would run into 11, 12 and 1, and 5, 6 and 7. (0.33's review:
 * "the numerals 10, 11, 1, 2 collide with the dates".) Where they have not, Numbers is not offered, and the Dial tab says
 * what would make room.
 */
internal val FaceDesign.roomForNumbers: Boolean get() = at(Slot.UPPER) == null && at(Slot.LOWER) == null

/**
 * Hour marks [m]. Numbers go round hands, so on a face with the time in digits they bring hands and the digits come off;
 * and what stands just above and below the middle is set small, as on Classic, so that 10 and 2, 4 and 8 stay clear.
 * Not offered without [roomForNumbers] (the face is returned as it is).
 */
internal fun FaceDesign.withMarks(m: Marks): FaceDesign {
    // (0.35: the quarters' numerals are numerals too: the same room, the same hands.)
    if (!m.numbers) return copy(marks = m)
    if (!roomForNumbers) return this
    var d = if (!hasDigitalTime) copy(marks = m) else copy(marks = m, hands = if (hands == Hands.NONE) Hands.CLASSIC else hands).withoutDigitalTime()
    for (s in listOf(Slot.TOP, Slot.BOTTOM)) d.at(s)?.let { p ->
        if (p.size > ElementSize.S && ElementSize.S in ElementSize.offered(p.element, s)) d = d.with(s, p.copy(size = ElementSize.S))
    }
    return d
}

/** Something put at the face's Top or Bottom while hour numbers stand round the edge: the numbers become lines. */
internal fun FaceDesign.makingRoomAtEdge(slot: Slot): FaceDesign =
    if (marks.numbers && (slot == Slot.UPPER || slot == Slot.LOWER)) copy(marks = Marks.MINUTES) else this

/** The time in numbers put in a place: the hands give way, and hour numbers (which would ring it) become lines. */
internal fun FaceDesign.makingRoomForDigitalTime(): FaceDesign =
    if (hands == Hands.NONE && !marks.numbers) this else copy(hands = Hands.NONE, marks = if (marks.numbers) Marks.MINUTES else marks)

/** A line that says what a choice will do to the rest of the face, before it is made. */
@Composable
internal fun SteerNote(text: String) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Info, null, tint = onSky(c.goldText), modifier = Modifier.padding(top = 1.dp, end = 8.dp).size(16.dp))
        Text(text, style = FootnoteStyle, color = onSky(c.textSecondary), modifier = Modifier.weight(1f))
    }
}

/** Dial: the hands, the hour marks and the ring round the edge, each choice a picture of it; and the seconds. */
@Composable
internal fun DialPanel(d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, a: StudioActions) {
    val c = NoorTheme.colors
    // (Ten past ten, as watches are shown: both hands clear of each other.)
    val shown = remember(clock) { clock.withHour(10).withMinute(9).withSecond(30) }
    val bare = remember(d.theme, d.language, d.digits) { FaceDesign(theme = d.theme, language = d.language, digits = d.digits) }
    PanelHeader(stringResource(R.string.studio_hands))
    if (d.hasDigitalTime) SteerNote(stringResource(R.string.studio_dial_digital))
    Row(TileRow, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (h in Hands.entries) PictureTile(handsName(h), d.hands == h, { a.edit { it.withHands(h) } }) {
            FaceThumb(remember(bare, h) { bare.copy(hands = h) }, config, shown, PictureSize, arabic = arabic)
        }
    }
    Spacer(Modifier.height(14.dp))
    PanelHeader(stringResource(R.string.studio_marks2))
    if (!d.roomForNumbers && !d.marks.numbers) SteerNote(stringResource(R.string.studio_numbers_room))
    TileGrid(Marks.entries, 3) { m ->
        PictureTile(marksName(m), d.marks == m, { a.edit { it.withMarks(m) } }, enabled = !m.numbers || d.roomForNumbers) {
            FaceThumb(remember(bare, m) { bare.copy(marks = m) }, config, shown, PictureSize, arabic = arabic)
        }
    }
    Spacer(Modifier.height(14.dp))
    PanelHeader(stringResource(R.string.studio_ring))
    Row(TileRow, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (e in Edge.entries) PictureTile(ringName(e), d.edge == e, { a.edit { it.copy(edge = e) } }) {
            FaceThumb(remember(bare, e) { bare.copy(edge = e) }, config, shown, PictureSize, arabic = arabic)
        }
    }
    Text(stringResource(R.string.studio_ring_desc), style = FootnoteStyle, color = onSky(c.textMuted), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        SettingsSwitch(Icons.Rounded.Timer, stringResource(R.string.studio_seconds_hand), stringResource(R.string.studio_seconds_desc), d.seconds) { on -> a.edit { it.copy(seconds = on) } }
    }
}

// ---- Always-on ----

/**
 * Always-on: what stays while the watch sleeps. The watch above shows that look while this tab is open; the four
 * choices are pictures of this very face asleep each way. "You choose" lists what is on the face, each with a switch.
 */
@Composable
internal fun AodPanel(d: FaceDesign, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, a: StudioActions) {
    val c = NoorTheme.colors
    PanelHeader(stringResource(R.string.studio_aod_when))
    // (Four in a row where each has room for its two lines of name, else two rows of two: round 2, "Time and next
    // prayer" was cut on a small phone.)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val grow = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
        val across = if (maxWidth >= 84.dp * 4 * grow + 24.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in Ambient.entries.chunked(across)) Row(TileRow, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in row) PictureTile(ambientName(m), d.ambient == m, { a.edit { it.copy(ambient = m) } }, lines = 2) {
                    FaceThumb(remember(d, m) { d.copy(ambient = m, pixelShift = false) }, config, clock, PictureSize, ambient = true, arabic = arabic)
                }
            }
        }
    }
    if (d.ambient == Ambient.CUSTOM) {
        val used = FACE_ORDER.filter { d.at(it) != null && d.at(it)?.element != Element.TIME }
        if (used.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            PanelHeader(stringResource(R.string.studio_aod_keep2), stringResource(R.string.studio_aod_keep_desc))
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                used.forEachIndexed { i, slot ->
                    if (i > 0) SettingsDivider()
                    val on = slot in d.ambientSlots
                    val haptics = LocalHapticFeedback.current
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .toggleable(on, role = Role.Switch) { v -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); a.edit { it.copy(ambientSlots = if (v) it.ambientSlots + slot else it.ambientSlots - slot) } }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaceGlyph(slot)
                        Spacer(Modifier.width(14.dp))
                        Text(elementName(d.at(slot)!!.element), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        NoorSwitch(on, null)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        SettingsSwitch(Icons.Rounded.Shield, stringResource(R.string.studio_protect), stringResource(R.string.studio_protect_desc), d.pixelShift) { on -> a.edit { it.copy(pixelShift = on) } }
        SettingsDivider()
        SettingsSwitch(Icons.Rounded.Contrast, stringResource(R.string.studio_outline2), stringResource(R.string.studio_outline2_desc), d.ambientOutline) { on -> a.edit { it.copy(ambientOutline = on) } }
    }
}

/** The numbers 1.. in the app's digits, for naming the plain swatches to a screen reader. */
@Composable internal fun swatchName(i: Int): String = stringResource(R.string.studio_swatch_n, rememberAppFormatter().number(i))
