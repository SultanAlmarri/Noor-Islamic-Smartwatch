package com.noor.app.ui.watch.studio

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Brightness3
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Background
import com.noor.prayer.face.Edge
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceFont
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Marks
import com.noor.prayer.face.Slot
import com.noor.prayer.face.TapAction

// The Studio's words (0.33: plain ones. The lead's list of the engineer's words 0.32 still had: "Below the centre",
// "What goes here", "Round the edge", "The day's dial", "On touch", "Pixel shift".)

/**
 * A place on the face, in the order the eye reads a watch: Top, Upper, Middle, Lower, Bottom, and Left and Right of the
 * middle. One word each; a small picture of the watch with the place lit ([PlaceGlyph]) stands beside it everywhere, so
 * nobody has to work out which is which from the word.
 */
@Composable fun slotName(s: Slot) = stringResource(when (s) {
    Slot.UPPER -> R.string.studio_place_upper; Slot.TOP -> R.string.studio_place_top; Slot.CENTER -> R.string.studio_place_center
    Slot.BOTTOM -> R.string.studio_place_bottom; Slot.LOWER -> R.string.studio_place_lower; Slot.LEFT -> R.string.studio_place_left; Slot.RIGHT -> R.string.studio_place_right
})

/** The places from the top of the face to its foot. */
internal val FACE_ORDER = listOf(Slot.UPPER, Slot.TOP, Slot.LEFT, Slot.CENTER, Slot.RIGHT, Slot.BOTTOM, Slot.LOWER)

@Composable fun elementName(e: Element) = stringResource(when (e) {
    Element.NONE, Element.LABEL -> R.string.studio_el_label
    Element.TIME -> R.string.studio_el_time; Element.DATE -> R.string.studio_el_date; Element.WEEKDAY -> R.string.studio_el_weekday
    Element.HIJRI -> R.string.studio_el_hijri; Element.NEXT_PRAYER -> R.string.studio_el_next; Element.COUNTDOWN -> R.string.studio_el_countdown
    Element.PRAYER_TIMES -> R.string.studio_el_times; Element.PRAYER_GAUGE -> R.string.studio_el_gauge; Element.SUN_ARC -> R.string.studio_el_sun
    Element.QIBLA -> R.string.studio_el_qibla; Element.BATTERY -> R.string.studio_el_battery
    Element.HEART_RATE -> R.string.studio_el_heart; Element.STEPS -> R.string.studio_el_steps
    Element.MOON -> R.string.studio_el_moon
})

fun elementIcon(e: Element): ImageVector = when (e) {
    Element.NONE, Element.LABEL -> Icons.Rounded.TextFields
    Element.TIME -> Icons.Rounded.Schedule; Element.DATE -> Icons.Rounded.CalendarToday; Element.WEEKDAY -> Icons.Rounded.Today
    Element.HIJRI -> Icons.Rounded.NightsStay; Element.NEXT_PRAYER -> Icons.Rounded.Mosque; Element.COUNTDOWN -> Icons.Rounded.HourglassBottom
    Element.PRAYER_TIMES -> Icons.AutoMirrored.Rounded.FormatListBulleted; Element.PRAYER_GAUGE -> Icons.Rounded.DonutLarge
    Element.SUN_ARC -> Icons.Rounded.WbTwilight; Element.QIBLA -> Icons.Rounded.Explore; Element.BATTERY -> Icons.Rounded.BatteryFull
    Element.HEART_RATE -> Icons.Rounded.Favorite; Element.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    Element.MOON -> Icons.Rounded.Brightness3
}

/** Every preset's name, those the gallery offers and those it no longer does (a design made from one keeps its name). */
internal fun templateNameRes(id: String): Int? = when (id) {
    FaceTemplates.HORIZON.id -> R.string.studio_tpl_horizon; FaceTemplates.DIAL.id -> R.string.studio_tpl_dial
    FaceTemplates.MINIMAL.id -> R.string.studio_tpl_minimal; FaceTemplates.DAY.id -> R.string.studio_tpl_day
    FaceTemplates.TIMETABLE.id -> R.string.studio_tpl_timetable; FaceTemplates.KUFI.id -> R.string.studio_tpl_kufi
    FaceTemplates.SUN.id -> R.string.studio_tpl_sun
    FaceTemplates.SPORT.id -> R.string.studio_tpl_sport; FaceTemplates.CLASSIC.id -> R.string.studio_tpl_classic
    FaceTemplates.NIGHT.id -> R.string.studio_tpl_night; FaceTemplates.MOSAIC.id -> R.string.studio_tpl_mosaic
    FaceTemplates.DAYLIGHT.id -> R.string.studio_tpl_daylight; FaceTemplates.PILOT.id -> R.string.studio_tpl_pilot
    else -> null
}

/** The line under each preset of the gallery. */
internal fun templateDescriptionRes(id: String): Int? = when (id) {
    FaceTemplates.HORIZON.id -> R.string.studio_tpl_horizon_desc; FaceTemplates.MINIMAL.id -> R.string.studio_tpl_minimal_desc
    FaceTemplates.CLASSIC.id -> R.string.studio_tpl_classic_desc; FaceTemplates.SPORT.id -> R.string.studio_tpl_sport_desc
    FaceTemplates.TIMETABLE.id -> R.string.studio_tpl_timetable_desc
    FaceTemplates.NIGHT.id -> R.string.studio_tpl_night_desc; FaceTemplates.MOSAIC.id -> R.string.studio_tpl_mosaic_desc
    FaceTemplates.DAYLIGHT.id -> R.string.studio_tpl_daylight_desc; FaceTemplates.PILOT.id -> R.string.studio_tpl_pilot_desc
    else -> null
}

@Composable fun templateName(id: String) = stringResource(templateNameRes(id) ?: R.string.studio_title)

/** A design's name: the user's, or its template's. */
@Composable fun designName(d: FaceDesign) = d.name.ifBlank { templateName(d.id) }

@Composable internal fun sizeName(z: ElementSize) = stringResource(when (z) {
    ElementSize.S -> R.string.studio_size_s; ElementSize.M -> R.string.studio_size_m; ElementSize.L -> R.string.studio_size_l; ElementSize.XL -> R.string.studio_size_xl
})
@Composable internal fun tapName(t: TapAction) = stringResource(when (t) {
    TapAction.NONE -> R.string.studio_tap_none; TapAction.APP -> R.string.studio_tap_minhad; TapAction.QIBLA -> R.string.studio_tap_qibla
    TapAction.TASBIH -> R.string.studio_tap_tasbih; TapAction.CALENDAR -> R.string.studio_tap_calendar
})
@Composable internal fun paletteName(p: FaceTemplates.Palette) = stringResource(when (p) {
    FaceTemplates.Palette.GOLD -> R.string.studio_pal_gold; FaceTemplates.Palette.EMERALD -> R.string.studio_pal_emerald
    FaceTemplates.Palette.TURQUOISE -> R.string.studio_pal_turquoise; FaceTemplates.Palette.ROSE -> R.string.studio_pal_rose
    FaceTemplates.Palette.SILVER -> R.string.studio_pal_silver; FaceTemplates.Palette.SAND -> R.string.studio_pal_sand; FaceTemplates.Palette.DUSK -> R.string.studio_pal_dusk
    FaceTemplates.Palette.VOLT -> R.string.studio_pal_volt; FaceTemplates.Palette.EMBER -> R.string.studio_pal_ember
    FaceTemplates.Palette.OCEAN -> R.string.studio_pal_ocean; FaceTemplates.Palette.MONO -> R.string.studio_pal_mono
    FaceTemplates.Palette.RUBY -> R.string.studio_pal_ruby; FaceTemplates.Palette.SAGE -> R.string.studio_pal_sage
    FaceTemplates.Palette.COPPER -> R.string.studio_pal_copper; FaceTemplates.Palette.IVORY -> R.string.studio_pal_ivory
})
@Composable internal fun backgroundName(b: Background) = stringResource(when (b) {
    Background.BLACK -> R.string.studio_bg_black; Background.SOLID -> R.string.studio_bg_solid; Background.GRADIENT -> R.string.studio_bg_gradient; Background.DUNES -> R.string.studio_bg_dunes
    Background.STARS -> R.string.studio_bg_stars; Background.PATTERN -> R.string.studio_bg_pattern
})
@Composable internal fun fontName(f: FaceFont) = stringResource(when (f) {
    FaceFont.LIGHT -> R.string.studio_font_light; FaceFont.REGULAR -> R.string.studio_font_regular; FaceFont.MEDIUM -> R.string.studio_font_medium; FaceFont.KUFI -> R.string.studio_font_kufi
})
@Composable internal fun handsName(h: Hands) = stringResource(when (h) {
    Hands.NONE -> R.string.studio_hands_none; Hands.CLASSIC -> R.string.studio_hands_classic; Hands.SLIM -> R.string.studio_hands_slim; Hands.BOLD -> R.string.studio_hands_bold
})
@Composable internal fun marksName(m: Marks) = stringResource(when (m) {
    Marks.NONE -> R.string.studio_marks_none; Marks.DOTS -> R.string.studio_marks_dots; Marks.MINUTES -> R.string.studio_marks_lines; Marks.NUMERALS -> R.string.studio_marks_numbers
    Marks.BARS -> R.string.studio_marks_bars; Marks.QUARTERS -> R.string.studio_marks_quarters
})
@Composable internal fun ringName(e: Edge) = stringResource(when (e) { Edge.NONE -> R.string.studio_ring_none; Edge.PRAYER_RING -> R.string.studio_ring_prayer; Edge.DAY_DIAL -> R.string.studio_ring_day })
@Composable internal fun ambientName(m: Ambient) = stringResource(when (m) {
    Ambient.DIMMED -> R.string.studio_aod_all; Ambient.MINIMAL -> R.string.studio_aod_minimal; Ambient.TIME_ONLY -> R.string.studio_aod_time; Ambient.CUSTOM -> R.string.studio_aod_custom
})
