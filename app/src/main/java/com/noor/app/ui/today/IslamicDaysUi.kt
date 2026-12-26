package com.noor.app.ui.today

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.Hairline
import com.noor.app.ui.components.TonalColors
import com.noor.app.ui.components.scaleForWords
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.calendar.UpcomingEvent
import com.noor.prayer.calendar.evidence
import java.time.LocalDate

/**
 * (0.30) How the Islamic days look, wherever they are shown: each kind has its own sign on a small disc of sky (made as
 * the app's icon tiles are, IconTileLook) and its own colour, the colour of its mark in the calendar's days. The signs:
 * the dawn's sun for the days of fasting (as the times of du'a show the fast), the crescent and stars for Ramadan,
 * sparkles for its last ten nights, the mosque for the two Eids (their prayer), the mountain for Arafah, the sun for the
 * first ten days and the days of Tashreeq, the full Moon for the White Days.
 */
object EventLook {
    fun icon(e: IslamicEvent): ImageVector = when (e) {
        IslamicEvent.TASUA, IslamicEvent.ASHURA -> Icons.Rounded.WbTwilight
        IslamicEvent.RAMADAN -> Icons.Rounded.NightsStay
        IslamicEvent.LAST_TEN_NIGHTS -> Icons.Rounded.AutoAwesome
        IslamicEvent.EID_AL_FITR, IslamicEvent.EID_AL_ADHA -> Icons.Rounded.Mosque
        IslamicEvent.FIRST_TEN_DHUL_HIJJAH -> Icons.Rounded.WbSunny
        IslamicEvent.DAY_OF_ARAFAH -> Icons.Rounded.Terrain
        // (Drawn: EventGlyphs; these stand for them where an ImageVector is asked for.)
        IslamicEvent.DAYS_OF_TASHREEQ -> Icons.Rounded.NightsStay
        IslamicEvent.WHITE_DAYS -> Icons.Rounded.NightsStay
    }

    fun tint(e: IslamicEvent): Color = when (e) {
        IslamicEvent.TASUA, IslamicEvent.ASHURA -> Tints.Red
        IslamicEvent.RAMADAN -> Tints.Indigo
        IslamicEvent.LAST_TEN_NIGHTS -> Tints.Purple
        IslamicEvent.EID_AL_FITR, IslamicEvent.EID_AL_ADHA -> Tints.Gold
        IslamicEvent.FIRST_TEN_DHUL_HIJJAH -> Tints.Brown
        IslamicEvent.DAY_OF_ARAFAH -> Tints.Orange
        IslamicEvent.DAYS_OF_TASHREEQ -> Tints.Teal
        IslamicEvent.WHITE_DAYS -> Tints.Blue
    }

    /** The mark's colour on the page: the kind's colour, lighter by night so that it reads on the dark page. */
    @Composable
    fun mark(e: IslamicEvent): Color = tint(e).let { if (NoorTheme.colors.isDark) lerp(it, Color.White, 0.38f) else it }

    /** What the hadith says to do on the day, in a line (the texts in the sheet are its evidence). */
    @StringRes
    fun deed(e: IslamicEvent): Int = when (e) {
        IslamicEvent.TASUA -> R.string.day030_do_tasua
        IslamicEvent.ASHURA -> R.string.day030_do_ashura
        IslamicEvent.RAMADAN -> R.string.day030_do_ramadan
        IslamicEvent.LAST_TEN_NIGHTS -> R.string.day030_do_last_ten
        IslamicEvent.EID_AL_FITR -> R.string.day030_do_fitr
        IslamicEvent.FIRST_TEN_DHUL_HIJJAH -> R.string.day030_do_first_ten
        IslamicEvent.DAY_OF_ARAFAH -> R.string.day030_do_arafah
        IslamicEvent.EID_AL_ADHA -> R.string.day030_do_adha
        IslamicEvent.DAYS_OF_TASHREEQ -> R.string.day030_do_tashreeq
        IslamicEvent.WHITE_DAYS -> R.string.day030_do_white
    }

    fun name(e: IslamicEvent, f: Formatter): String = f.event(e)
}

/** The day's line of what to do; the White Days' three days in the user's numerals. */
@Composable
fun eventDeed(e: IslamicEvent, f: Formatter): String =
    if (e == IslamicEvent.WHITE_DAYS) stringResource(R.string.day030_do_white, f.number(13), f.number(14), f.number(15))
    else stringResource(EventLook.deed(e))

/** The kind's sign on its disc of sky, [size] across. */
@Composable
fun EventDisc(e: IslamicEvent, size: Dp, modifier: Modifier = Modifier) {
    val look = remember(e) { IconTileLook.of(EventLook.tint(e)) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f
            drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
            drawCircle(Color.White.copy(alpha = 0.16f), r, center, style = Stroke(0.8.dp.toPx()))
        }
        val drawn = EventGlyphs.of(e)
        if (drawn != null) Icon(drawn, null, tint = look.glyph, modifier = Modifier.size(size * 0.62f))
        else Icon(EventLook.icon(e), null, tint = look.glyph, modifier = Modifier.size(size * 0.58f))
    }
}

/**
 * (0.30 review) The signs drawn here, where no icon reads as the day: the full Moon for the White Days (a disc with its
 * seas, not a radio button's dot), and for the days of Tashreeq the crescent with three dots, its three days (the gear
 * of Brightness7 read as Settings). In a 24-unit box, white, tinted by [Icon].
 */
object EventGlyphs {
    private fun circle(cx: Float, cy: Float, r: Float) = androidx.compose.ui.graphics.Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
    }

    // The full Moon: a whole disc, its seas (the maria, roughly where they lie on the Moon's face) a paler tone of it.
    private val seas: androidx.compose.ui.graphics.Path by lazy {
        androidx.compose.ui.graphics.Path().apply {
            addPath(circle(8.6f, 9.4f, 2.9f)); addPath(circle(11.4f, 7.6f, 1.9f)); addPath(circle(14.8f, 10.6f, 2.2f))
            addPath(circle(9.6f, 13.6f, 1.6f)); addPath(circle(15.6f, 15.4f, 1.2f))
        }
    }
    private val fullMoon: androidx.compose.ui.graphics.Path by lazy { circle(12f, 12f, 9.5f) }

    private val crescentDays: androidx.compose.ui.graphics.Path by lazy {
        val crescent = androidx.compose.ui.graphics.Path().apply {
            op(circle(9.5f, 12f, 7.5f), circle(12.6f, 10.6f, 6.4f), androidx.compose.ui.graphics.PathOperation.Difference)
        }
        androidx.compose.ui.graphics.Path().apply {
            addPath(crescent)
            for (y in floatArrayOf(7.4f, 12f, 16.6f)) addPath(circle(19.6f, y, 1.55f))
        }
    }

    private class Glyph(val path: androidx.compose.ui.graphics.Path, val pale: androidx.compose.ui.graphics.Path? = null) : androidx.compose.ui.graphics.painter.Painter() {
        override val intrinsicSize = androidx.compose.ui.geometry.Size.Unspecified
        override fun androidx.compose.ui.graphics.drawscope.DrawScope.onDraw() {
            val k = size.minDimension / 24f
            translate((size.width - 24f * k) / 2f, (size.height - 24f * k) / 2f) {
                scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                    if (pale == null) drawPath(path, Color.White)
                    else {
                        val lit = androidx.compose.ui.graphics.Path().apply { op(path, pale, androidx.compose.ui.graphics.PathOperation.Difference) }
                        drawPath(lit, Color.White)
                        drawPath(pale, Color.White.copy(alpha = 0.62f))
                    }
                }
            }
        }
    }

    private val moonPainter by lazy { Glyph(fullMoon, seas) }
    private val tashreeqPainter by lazy { Glyph(crescentDays) }

    fun of(e: IslamicEvent): androidx.compose.ui.graphics.painter.Painter? = when (e) {
        IslamicEvent.WHITE_DAYS -> moonPainter
        IslamicEvent.DAYS_OF_TASHREEQ -> tashreeqPainter
        else -> null
    }
}

/** "Today", "Tomorrow", "In 23 days". */
@Composable
fun daysAway(n: Long, f: Formatter): String =
    // (0.30 review) One form everywhere, the calendar's card and the coming days: "in 23 days", "tomorrow", "today".
    if (n <= 0L) stringResource(R.string.day030_today_mid)
    else pluralStringResource(R.plurals.day030_in_days_mid, n.toInt().coerceAtMost(9999), f.number(n.toInt()))

/**
 * The home screen's way into the day (under the sky, after the Hijri date): the day's sign, its name and a small ⓘ, one
 * thing to touch, no taller than the line of text it sits in (the date line keeps its height whether a day has one or
 * not). Touched, it opens the day's sheet ([EventSheetContent]).
 */
@Composable
fun EventChip(e: IslamicEvent, f: Formatter, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = NoorTheme.colors
    val desc = stringResource(R.string.day030_open_desc, EventLook.name(e, f))
    Row(
        modifier.testTag("day_chip").clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = withTick(onClick))
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clearAndSetSemantics { contentDescription = desc; role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EventDisc(e, 16.dp)
        if (!compact) {
            Spacer(Modifier.width(5.dp))
            Text(EventLook.name(e, f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium), color = c.goldText,
                maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Outlined.Info, null, tint = c.goldText, modifier = Modifier.size(14.dp))
    }
}

/**
 * The day's sheet: its sign and name, what to do in a line (only what its hadith says), and its evidence as the times of
 * du'a show theirs: the Arabic exactly, the published English translation in English, the reference with its grading,
 * the grader and the translator ([com.noor.app.ui.dua.EvidenceTexts]).
 */
@Composable
fun EventSheetContent(e: IslamicEvent, f: Formatter, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    Column(modifier.fillMaxWidth().testTag("day_evidence")) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            EventDisc(e, 36.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(EventLook.name(e, f), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.semantics { heading() })
                Text(eventDeed(e, f), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Hairline()
        com.noor.app.ui.dua.EvidenceTexts(e.evidence, f)
    }
}

/** One run of an Islamic day in a month on show: the event, its first and last day there. */
data class DayRun(val event: IslamicEvent, val from: LocalDate, val to: LocalDate)

/** The runs of Islamic days among [dates] (a month on show), in order. */
fun dayRuns(dates: List<LocalDate>, adjust: Int): List<DayRun> {
    val out = ArrayList<DayRun>()
    for (d in dates) {
        val e = occasionOf(HijriDate.of(d, adjust)) ?: continue
        val last = out.lastOrNull()
        if (last != null && last.event == e && last.to.plusDays(1) == d) out[out.size - 1] = last.copy(to = d)
        else out.add(DayRun(e, d, d))
    }
    return out
}

/**
 * (0.30) The calendar's line of the month's Islamic days, under its days: one line of fixed height, whatever the month
 * holds (the owner: the list of 0.27 "will just push the calendar up"), each day a small capsule with its sign, its
 * day(s) and its name, scrolled sideways when there are more than fit. The run that holds the day on show stands out.
 * Touched, a capsule opens the day's sheet.
 */
@Composable
fun MonthDaysLine(runs: List<DayRun>, selected: LocalDate, adjust: Int, hijriDays: Boolean, f: Formatter, onOpen: (IslamicEvent) -> Unit) {
    val c = NoorTheme.colors
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val chosen = runs.indexOfFirst { selected in it.from..it.to }
    // The capsule of the day on show is brought into view.
    LaunchedEffect(runs, chosen) { list.scrollToItem(chosen.coerceAtLeast(0)) }
    val h = 40.dp * minOf(LocalDensity.current.fontScale, 1.3f).coerceAtLeast(1f)
    // (0.30 review) Inset as the cards under it are; a fling comes to rest on a whole capsule (it snaps to one); and a
    // capsule the row's ends cut is hidden, but for its sign where it begins (its ⓘ where it ends), never a word, so that
    // a name is never seen cut. Drawn by cutting plain shapes out of the row's own layer (DstOut): no gradient on a stroke.
    // (26 December 2026) The sign is whole and the capsule goes softly after it; it was cut through the sign, and where the
    // soft part met the hidden one, on a part of a pixel, a thin line stood. They overlap by a pixel now.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().height(h + 8.dp).testTag("month_days")
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val info = list.layoutInfo
                val pad = -info.viewportStartOffset.toFloat()
                val vw = size.width
                // How much of a cut capsule stays: to the end of its sign, of its ⓘ; it goes in the room before its words.
                val sign = 32.dp.toPx(); val letter = 26.dp.toPx(); val soft = 8.dp.toPx(); val softEnd = 6.dp.toPx()
                // Cuts the span [a, b] (from the row's start, in reading order) out, fading in towards [fadeTo].
                fun cut(a: Float, b: Float, solidFromA: Boolean) {
                    if (b <= a) return
                    val x0 = if (rtl) vw - b else a
                    val x1 = if (rtl) vw - a else b
                    // The solid end is towards the row's edge.
                    val solidLeft = solidFromA != rtl
                    drawRect(Brush.horizontalGradient(if (solidLeft) listOf(Color.Black, Color.Transparent) else listOf(Color.Transparent, Color.Black), startX = x0, endX = x1),
                        topLeft = androidx.compose.ui.geometry.Offset(x0, 0f), size = androidx.compose.ui.geometry.Size(x1 - x0, size.height),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                }
                fun hide(a: Float, b: Float) {
                    if (b <= a) return
                    val x0 = if (rtl) vw - b else a
                    val x1 = if (rtl) vw - a else b
                    drawRect(Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x0, 0f), size = androidx.compose.ui.geometry.Size(x1 - x0, size.height),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                }
                info.visibleItemsInfo.firstOrNull { it.offset + pad < 0f }?.let { first ->
                    val e = first.offset + pad + first.size
                    // (Less than its ⓘ in the row: all that is there goes softly to the row's end.)
                    if (e < letter + softEnd) cut(0f, e, solidFromA = true)
                    else { hide(0f, e - letter - softEnd + 1f); cut(e - letter - softEnd, e - letter, solidFromA = true) }
                }
                info.visibleItemsInfo.lastOrNull { it.offset + pad + it.size > vw }?.let { last ->
                    val st = last.offset + pad
                    if (vw - st < sign + soft) cut(st, vw, solidFromA = false)
                    else { cut(st + sign, st + sign + soft, solidFromA = false); hide(st + sign + soft - 1f, vw) }
                }
            },
        state = list,
        flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(list),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        items(runs.size) { i -> val run = runs[i]
            fun day(d: LocalDate) = f.number(if (hijriDays) HijriDate.of(d, adjust).day else d.dayOfMonth)
            val days = if (run.from == run.to) day(run.from) else "⁦" + day(run.from) + "–" + day(run.to) + "⁩"
            val name = EventLook.name(run.event, f)
            val desc = stringResource(R.string.day030_open_desc, "$days, $name")
            val on = i == chosen
            val shape = RoundedCornerShape(50)
            Row(
                Modifier.testTag("day_capsule").height(h).clip(shape).background(TonalColors.fill(c))
                    .then(if (on) Modifier.border(1.2.dp, c.gold, shape) else Modifier)
                    .clickable(role = Role.Button, onClick = withTick { onOpen(run.event) })
                    .clearAndSetSemantics { contentDescription = desc; role = Role.Button; this.selected = on }
                    .padding(start = 6.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EventDisc(run.event, 26.dp)
                Spacer(Modifier.width(8.dp))
                Text(days, style = MaterialTheme.typography.labelLarge.merge(Tabular), color = c.goldText, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.Info, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * (0.30) The calendar's way to the year's great days (the owner: "a feature to know when the beginning of Ramadan is,
 * or when Eid is, or when Arafah is"): the next of them, its sign, name and how soon; touched, the whole list.
 */
@Composable
fun ComingEntry(today: LocalDate, adjust: Int, f: Formatter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val next = remember(today, adjust) { IslamicCalendar.coming(today, adjust).firstOrNull() } ?: return
    val title = stringResource(R.string.day030_coming)
    val soon = daysAway(next.daysUntil, f)
    val line = EventLook.name(next.event, f) + " · " + soon
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(TonalColors.fill(c))
            .clickable(role = Role.Button, onClick = withTick(onClick))
            .semantics(mergeDescendants = true) {}
            .testTag("coming_entry")
            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EventDisc(next.event, 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(22.dp))
    }
}

/**
 * (0.30) "Coming days": the start of Ramadan, Eid al-Fitr, the Day of Arafah, Eid al-Adha and Ashura, each with its
 * date in both calendars and how far away it is, soonest first, by the app's Hijri calendar and the user's adjustment;
 * and the one line that matters: a month begins when its crescent is seen, so the day may differ by one. Touched, a day
 * opens its sheet.
 */
@Composable
fun ComingContent(today: LocalDate, adjust: Int, f: Formatter, onOpen: (IslamicEvent) -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val list = remember(today, adjust) { IslamicCalendar.coming(today, adjust) }
    Column(modifier.fillMaxWidth().testTag("coming")) {
        Text(stringResource(R.string.day030_coming), style = MaterialTheme.typography.titleLarge, color = c.textPrimary,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp).semantics { heading() })
        BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(TonalColors.fill(c))) {
            // How soon is said beside the names, or under the dates with large text and (25 December 2026) where a word of a
            // name would be broken for it ("Курбан-байра / м" beside "через 95 дней"); in the whole list, so that it stays even.
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current
            val names = comingNameStyle(); val soon = comingSoonStyle(under = false)
            val days = list.map { daysAway(it.daysUntil, f) }
            val width = constraints.maxWidth
            val under = density.fontScale > 1.15f || remember(list, days, f, width, density, names, soon) {
                val rest = with(density) { COMING_ROW_REST.roundToPx() }
                list.indices.any { i -> measurer.scaleForWords(EventLook.name(list[i].event, f), names, width - rest - measurer.measure(days[i], soon, softWrap = false, maxLines = 1).size.width) < 1f }
            }
            Column(Modifier.fillMaxWidth()) {
                list.forEachIndexed { i, u ->
                    if (i > 0) Hairline(inset = 64.dp)
                    ComingRow(u, f, days[i], under) { onOpen(u.event) }
                }
            }
        }
        // (0.30 text pass: the calendar's own one line on the moon sighting; it was two sentences here.)
        Text(stringResource(R.string.calendar_hijri_note), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp), color = c.textMuted,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
    }
}

@Composable
private fun comingNameStyle() = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)

@Composable
private fun comingSoonStyle(under: Boolean) = (if (under) MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp) else MaterialTheme.typography.bodyMedium).merge(Tabular)

/** What a row of [ComingRow] takes beside the name and how soon: its edges, the day's sign, the info sign and what is between them. */
private val COMING_ROW_REST = (16 + 32 + 16 + 10 + 8 + 18 + 12).dp

/** One coming day; [soon]: "in 23 days", beside its name or, with [under], under its dates (the same in the whole list). */
@Composable
private fun ComingRow(u: UpcomingEvent, f: Formatter, soon: String, under: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = withTick(onClick))
            .semantics(mergeDescendants = true) {}
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EventDisc(u.event, 32.dp)
        Spacer(Modifier.width(16.dp))
        // (0.30 review) The day's name is the strongest; how soon is said quietly.
        val howSoon: @Composable () -> Unit = {
            Text(soon, style = comingSoonStyle(under), color = if (u.daysUntil == 0L) c.goldText else c.textSecondary, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Text(EventLook.name(u.event, f), style = comingNameStyle(), color = c.textPrimary)
            // The two dates on lines of their own (one line cut "1 Ramadan" in two); the era never alone on a line.
            val small = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            // (Where the line is too narrow it breaks beside the weekday: never "Вт, 15" over "июн. 2027 г.".)
            Text(f.shortDate(u.date, weekday = true, year = true).let { d -> f.shortDate(u.date, year = true).let { date -> d.replace(date, date.replace(' ', '\u00A0')) } },
                style = small, color = c.textSecondary)
            Text(com.noor.prayer.text.Joined.of(com.noor.shared.CoreWords.eraKept(f.hijri(u.hijri))), style = small, color = c.textMuted)
            if (under) Box(Modifier.padding(top = 2.dp)) { howSoon() }
        }
        Spacer(Modifier.width(10.dp))
        if (!under) { howSoon(); Spacer(Modifier.width(8.dp)) }
        Icon(Icons.Outlined.Info, null, tint = c.goldText, modifier = Modifier.size(18.dp))
    }
}
