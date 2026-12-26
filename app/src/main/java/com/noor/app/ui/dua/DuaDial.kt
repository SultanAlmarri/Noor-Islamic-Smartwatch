package com.noor.app.ui.dua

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.WholeWords
import com.noor.app.ui.components.scaleForWords
import com.noor.app.ui.components.scaled
import com.noor.app.ui.components.withTick
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.theme.tight
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.DuaWindow
import com.noor.prayer.dua.NightMarks
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * (0.35) The page's heart: the day and the night on one dial, as a clock's face (midnight at the top, noon at the foot,
 * the hours going round clockwise as on every clock, in Arabic too). Its ring is the sky at each hour of today (the deep
 * night, the blue before Fajr, sunrise's peach, the day's blue, the golden hour, Maghrib's afterglow, Isha's plum), drawn
 * from today's own prayer times; outside it, a thread of gold for every time of du'a of the next day (the part already
 * come of the one under way bright and glowing); on it, the night's four moments (Maghrib, midnight, the last third,
 * Fajr) as small coloured beads, named with their times under the dial in the same colours; and now, a small sun or
 * moon. In its middle what matters: the time of du'a under way (or the next), and the time left (or until it begins).
 *
 * The owner, 7 December 2026, seeing 0.35's first page (a card, a band, a list): "I don't think this is what Apple would
 * ship. I want it totally redesigned ... Think outside the box." The clock is read while drawing (and by the countdown
 * only), so the page is never composed again each second.
 */
@Composable
internal fun DuaDial(u: DuaUi, zone: ZoneId, f: Formatter, clock: () -> Instant, open: (DuaItem) -> Unit) {
    val c = NoorTheme.colors
    val first = u.active.firstOrNull()
    val next = if (first == null) u.next.values.minByOrNull { it.start } else null
    val w = first ?: next
    val waitFrom = if (first == null) u.since else null
    val horizon = u.now.plus(Duration.ofHours(24))
    // The times of du'a of the next day (and those under way), each once.
    val threads = remember(u) {
        (u.active + u.next.values.filter { it.start.isBefore(horizon) })
            .filter { Duration.between(it.start, it.end) < Duration.ofHours(24) }
            .distinctBy { it.kind to it.start }
    }
    val sky = remember(u.day, zone, c.isDark) { skyStops(u, zone, c.isDark) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val d = minOf(maxWidth, 330.dp)
            Box(
                Modifier.size(d).clip(CircleShape)
                    .then(if (w != null) Modifier.clickable(role = Role.Button, onClick = withTick { open(DuaItem.of(w.kind)) }) else Modifier)
                    .testTag("dua_now"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(d).clearAndSetSemantics { }) { dial(u, zone, sky, threads, first, clock(), c.gold, c.isDark) }
                if (w != null) Column(Modifier.width(d * 0.58f), horizontalAlignment = Alignment.CenterHorizontally) {
                    // (Journeys, 25 December 2026) With the phone's text large, the name and the figure under it are written
                    // smaller where the dial has no room for them ("Satu saat pada ha…", "3:18 دو").
                    val nameStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 21.sp, lineBreak = LineBreak.Heading)
                    val name = windowName(w, f)
                    val measurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val k = remember(name, nameStyle, d, density) {
                        val room = with(density) { (d * 0.58f).roundToPx() }
                        var k = measurer.scaleForWords(name, nameStyle, room)
                        while (k > 0.5f && measurer.measure(name, nameStyle.scaled(k), maxLines = 2, constraints = androidx.compose.ui.unit.Constraints(maxWidth = room)).hasVisualOverflow) k -= 0.05f
                        k
                    }
                    Text(name, style = nameStyle.scaled(k),
                        color = if (first != null) c.goldText else c.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    val caption = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
                    when {
                        first != null -> { WholeWords(stringResource(R.string.w033_big_left), caption, c.textMuted, asOneLine = true, least = 0.6f); Countdown(first.end, clock, f, big = true, room = d * 0.58f) }
                        // Under an hour away: the countdown. Further: the hour it begins, and how long until then (to the minute).
                        waitFrom != null && Duration.between(clock(), w.start) < Duration.ofHours(1) -> {
                            WholeWords(stringResource(R.string.dua_begins_in), caption, c.textMuted, asOneLine = true, least = 0.6f); Countdown(w.start, clock, f, big = true, room = d * 0.58f)
                        }
                        waitFrom != null -> {
                            WholeWords(dayText(w.start.dayIn(zone), u.today!!, f), caption, c.textMuted, asOneLine = true, least = 0.6f)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                f.timeAt(w.start, zone).let { WholeWords(it, BigFigure(it), c.textPrimary, asOneLine = true, least = 0.5f) }
                            }
                            val left = Duration.between(clock(), w.start).let { it.minusSeconds(it.seconds % 60) }
                            WholeWords(stringResource(R.string.today_in, duaDuration(left, f)), caption.merge(Tabular), c.textSecondary, asOneLine = true, least = 0.6f)
                        }
                        else -> {
                            WholeWords(dayText(w.start.dayIn(zone), u.today!!, f), caption, c.textMuted, asOneLine = true, least = 0.6f)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                f.timeAt(w.start, zone).let { WholeWords(it, BigFigure(it), c.textPrimary, asOneLine = true, least = 0.5f) }
                            }
                        }
                    }
                }
            }
        }
        // Another under way at the same time (a night of the last ten is in its last third too): a small gold capsule.
        u.active.drop(1).forEach { o ->
            Row(
                Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(c.gold.copy(alpha = 0.14f))
                    .clickable(role = Role.Button, onClick = withTick { open(DuaItem.of(o.kind)) }).padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(c.gold))
                Spacer(Modifier.width(8.dp))
                Text(windowName(o, f), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp), color = c.goldText, maxLines = 1)
                Text("  ·  " + stringResource(R.string.cd_until, f.timeAt(o.end, zone)), style = MaterialTheme.typography.labelLarge.merge(Tabular).copy(letterSpacing = 0.sp), color = c.textSecondary, maxLines = 1)
            }
        }
        u.night?.let { n -> Spacer(Modifier.height(10.dp)); NightLegend(n, zone, f, open) }
    }
}

/** The large figure in the dial's middle: the countdown's or the hour's. */
@Composable
internal fun BigFigure(text: String) = MaterialTheme.typography.displaySmall.merge(Tabular).copy(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Light).tight(text, (-1).sp)

// The night's four moments, in the same colours on the dial and under it.
internal val MaghribBead = Color(0xFFE59A62)
internal val MidnightBead = Color(0xFFE8EAF6)
internal val ThirdBead = Color(0xFFF2CB7E)
internal val FajrBead = Color(0xFF8FB0E0)

/** The night's four moments under the dial: a bead of its colour, its name, its time. Midnight and the last third open their evidence. */
@Composable
private fun NightLegend(n: NightMarks, zone: ZoneId, f: Formatter, open: (DuaItem) -> Unit) {
    val c = NoorTheme.colors
    val marks: List<@Composable (TextStyle, Modifier) -> Unit> = listOf(
        { s, m -> Mark(f.prayerName(Prayer.MAGHRIB), s, f.timeAt(n.maghrib, zone), MaghribBead, c.textSecondary, null, m) },
        { s, m -> Mark(stringResource(R.string.dua_midnight), s, f.timeAt(n.midnight, zone), MidnightBead, c.textSecondary, { open(DuaItem.MIDNIGHT) }, m) },
        { s, m -> Mark(stringResource(R.string.dua_last_third_short), s, f.timeAt(n.lastThird, zone), ThirdBead, c.goldText, { open(DuaItem.LAST_THIRD) }, m) },
        { s, m -> Mark(f.prayerName(Prayer.FAJR), s, f.timeAt(n.fajr, zone), FajrBead, c.textSecondary, null, m) },
    )
    val names = listOf(f.prayerName(Prayer.MAGHRIB), stringResource(R.string.dua_midnight), stringResource(R.string.dua_last_third_short), f.prayerName(Prayer.FAJR))
    val style = markName()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        fun room(across: Int) = with(density) { ((maxWidth - MarkGap * (across - 1)) / across - MarkBead - MarkBeadGap).toPx() }
        val widest = names.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
        // Two by two with large text, so no time breaks over two lines, and where a name is longer than a quarter of
        // the row ("Letztes Drittel", "Sepertiga akhir"), so none is cut; where one is longer than a half too, with the
        // phone's largest text, the four are written smaller, together.
        val rows = if (density.fontScale >= 1.3f || widest > room(4)) marks.chunked(2) else listOf(marks)
        val fit = if (rows.size > 1 && widest > room(2)) style.copy(fontSize = style.fontSize * (0.98f * room(2) / widest)) else style
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in rows) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MarkGap)) { row.forEach { it(fit, Modifier.weight(1f)) } }
        }
    }
}

private val MarkGap = 12.dp
private val MarkBead = 7.dp
private val MarkBeadGap = 5.dp

@Composable
private fun markName() = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp)

@Composable
private fun Mark(name: String, style: TextStyle, time: String, bead: Color, tint: Color, onClick: (() -> Unit)?, modifier: Modifier) {
    val c = NoorTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = withTick(onClick)) else Modifier)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // On the light page the pale beads (midnight's white, the last third's gold) get a fine dark rim to be seen.
            Box(Modifier.size(MarkBead).clip(CircleShape).background(bead)
                .then(if (c.isDark) Modifier else Modifier.border(0.8.dp, Color(0xFF0C1537).copy(alpha = 0.28f), CircleShape)))
            Spacer(Modifier.width(MarkBeadGap))
            Text(name, style = style, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(time, style = MaterialTheme.typography.bodyMedium.merge(Tabular).copy(fontSize = 15.sp), color = c.textPrimary, maxLines = 2, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp))
    }
}

/** The fraction of the day at [t] (0 at midnight), on the place's clock. */
private fun frac(t: Instant, zone: ZoneId): Float = t.clockIn(zone).toLocalTime().toSecondOfDay() / 86_400f

/**
 * The sky at each hour of today, as colour stops round the day (0 = midnight), from today's prayer times (where one is
 * missing, as in the far north's summer, a usual hour stands in; the colours are a picture, never a time shown).
 */
private fun skyStops(u: DuaUi, zone: ZoneId, dark: Boolean): Array<Pair<Float, Color>> {
    fun at(p: Prayer, hours: Double): Float = u.day?.instant(p)?.let { frac(it, zone) } ?: (hours / 24.0).toFloat()
    val fajr = at(Prayer.FAJR, 5.0); val rise = at(Prayer.SHURUQ, 6.4); val dhuhr = at(Prayer.DHUHR, 12.2)
    val asr = at(Prayer.ASR, 15.4); val maghrib = at(Prayer.MAGHRIB, 18.0); val isha = at(Prayer.ISHA, 19.4)
    val h = 1f / 24f
    val stops = listOf(
        fajr - h to Color(0xFF101739), fajr to Color(0xFF2B3D72), rise - h / 3f to Color(0xFF8E6A8F), rise to Color(0xFFE39A74),
        rise + h * 0.9f to Color(0xFF8DB6E3), dhuhr to Color(0xFFA8CCF0), asr to Color(0xFF97BCE4), maghrib - h * 0.8f to Color(0xFFE9B477),
        maghrib to Color(0xFFC8647A), isha to Color(0xFF3B2658), isha + h * 1.2f to Color(0xFF191A44),
    ).filter { it.first > 0.001f && it.first < 0.999f }.sortedBy { it.first }
    val all = listOf(0f to DeepNight) + stops + listOf(1f to DeepNight)
    // On the light page the night is lifted to a dusk blue, so the ring is not a black band on a pale page.
    return (if (dark) all else all.map { (fr, col) -> fr to lerp(col, NightOnLight, (1f - col.luminance() * 4f).coerceIn(0f, 1f) * 0.45f) }).toTypedArray()
}

private val NightOnLight = Color(0xFF7D8BC4)

private val DeepNight = Color(0xFF0A0D28)

/** The dial: its glow, the sky ring and its hours, the gold threads of du'a, the night's beads, and now. */
private fun DrawScope.dial(
    u: DuaUi, zone: ZoneId, sky: Array<Pair<Float, Color>>, threads: List<DuaWindow>, under: DuaWindow?, now: Instant, gold: Color, dark: Boolean,
) {
    val ctr = center
    val ring = 15.dp.toPx()
    // (0.35 review: 32 dp, so the third lane and its bright head stay inside the dial's square.)
    val r = size.minDimension / 2f - 32.dp.toPx()
    fun ang(fr: Float) = -90f + 360f * fr
    fun pt(fr: Float, radius: Float): Offset { val a = ang(fr) * PI.toFloat() / 180f; return Offset(ctr.x + radius * cos(a), ctr.y + radius * sin(a)) }

    // A soft light in the middle: gold while a time of du'a is under way.
    val glow = if (under != null) gold.copy(alpha = if (dark) 0.16f else 0.20f) else Color(0xFF6F7FD0).copy(alpha = if (dark) 0.10f else 0.08f)
    drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), ctr, r), r, ctr)

    // The sky ring, with a faint shadow under it and a hairline of light along its outer edge.
    drawCircle(Color.Black.copy(alpha = if (dark) 0.35f else 0.10f), r, ctr, style = Stroke(ring + 3.dp.toPx()))
    rotate(-90f, ctr) { drawCircle(Brush.sweepGradient(*sky, center = ctr), r, ctr, style = Stroke(ring)) }
    drawCircle(Color.White.copy(alpha = if (dark) 0.16f else 0.35f), r + ring / 2f, ctr, style = Stroke(0.8.dp.toPx()))

    // The hours, inside the ring: a mark for each, longer at midnight, six, noon and eighteen.
    val tick = (if (dark) Color.White else Color(0xFF0C1537))
    for (hr in 0 until 24) {
        val major = hr % 6 == 0
        val r1 = r - ring / 2f - 5.dp.toPx(); val r2 = r1 - (if (major) 7.dp else 3.5.dp).toPx()
        drawLine(tick.copy(alpha = if (major) 0.42f else 0.20f), pt(hr / 24f, r1), pt(hr / 24f, r2), (if (major) 1.6.dp else 1.1.dp).toPx(), StrokeCap.Round)
    }
    // Midnight at the top (a small crescent) and noon at the foot (a small sun), so the dial reads as a day at once.
    val rg = r - ring / 2f - 21.dp.toPx()
    val glyph = tick.copy(alpha = 0.5f)
    val top = Offset(ctr.x, ctr.y - rg); val gm = 4.5.dp.toPx()
    drawPath(Path.combine(PathOperation.Difference, Path().apply { addOval(Rect(top, gm)) },
        Path().apply { addOval(Rect(Offset(top.x + gm * 0.5f, top.y - gm * 0.3f), gm * 0.85f)) }), glyph)
    val foot = Offset(ctr.x, ctr.y + rg)
    drawCircle(glyph, 2.6.dp.toPx(), foot)
    for (k in 0 until 8) {
        val a = k * PI.toFloat() / 4f; val d0 = 4.4.dp.toPx(); val d1 = 6.4.dp.toPx()
        drawLine(glyph, Offset(foot.x + d0 * cos(a), foot.y + d0 * sin(a)), Offset(foot.x + d1 * cos(a), foot.y + d1 * sin(a)), 1.1.dp.toPx(), StrokeCap.Round)
    }

    // The threads of gold: every time of du'a of the next day, outside the ring, each on its own lane when two meet.
    // Of the one under way, what is left is bright (it empties like a timer, with a bright head at now); what is past fades.
    val dim = if (dark) gold.copy(alpha = 0.42f) else Color(0xFF8A6420).copy(alpha = 0.78f)
    val bright = if (dark) gold else Color(0xFFB07D1E)
    val laneEnds = ArrayList<Instant>()
    for (w in threads.sortedBy { it.start }) {
        var lane = laneEnds.indexOfFirst { !it.isAfter(w.start) }
        if (lane < 0) { if (laneEnds.size == 3) continue; laneEnds.add(w.end); lane = laneEnds.lastIndex } else laneEnds[lane] = w.end
        // (0.35 review: 6.5 dp apart, not 5: two threads under way at once, 3.5 dp each, read as one drawn twice.)
        val rt = r + ring / 2f + (7f + 6.5f * lane).dp.toPx()
        val box = Rect(ctr.x - rt, ctr.y - rt, ctr.x + rt, ctr.y + rt)
        val start = ang(frac(w.start, zone))
        val sweep = 360f * Duration.between(w.start, w.end).seconds / 86_400f
        if (w.contains(now)) {
            val done = 360f * Duration.between(w.start, now).seconds / 86_400f
            drawArc(dim.copy(alpha = dim.alpha * 0.45f), start, done, false, box.topLeft, box.size, style = Stroke(2.dp.toPx(), cap = StrokeCap.Butt))
            drawArc(bright, start + done, sweep - done, false, box.topLeft, box.size, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Butt))
            val head = pt(frac(now, zone), rt)
            drawCircle(bright, 3.2.dp.toPx(), head)
        } else {
            drawArc(dim, start, sweep, false, box.topLeft, box.size, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Butt))
        }
    }

    // The night's four moments, as beads on the ring.
    u.night?.let { n ->
        for ((t, col) in listOf(n.maghrib to MaghribBead, n.midnight to MidnightBead, n.lastThird to ThirdBead, n.fajr to FajrBead)) {
            val p = pt(frac(t, zone), r)
            drawCircle(DeepNight.copy(alpha = 0.55f), 5.dp.toPx(), p)
            drawCircle(col, 3.4.dp.toPx(), p)
        }
    }

    // Now: the Sun by day, a crescent Moon by night, in its halo.
    val fr = frac(now, zone)
    val p = pt(fr, r)
    val rise = u.day?.instant(Prayer.SHURUQ); val set = u.day?.instant(Prayer.MAGHRIB)
    val day = rise != null && set != null && !now.isBefore(rise) && now.isBefore(set)
    val light = if (day) Color(0xFFFFC95A) else Color(0xFFFBEFD2)
    drawCircle(Brush.radialGradient(listOf(light.copy(alpha = 0.55f), light.copy(alpha = 0f)), p, 20.dp.toPx()), 20.dp.toPx(), p)
    if (day) {
        // The Sun: a warm disc with a brighter heart, no dark ring (it read as a radio button on the light page).
        drawCircle(Color(0xFFF2A93B), 8.5.dp.toPx(), p)
        drawCircle(light, 7.dp.toPx(), p)
        drawCircle(Color(0xFFFFF1C9), 3.2.dp.toPx(), p)
    } else {
        drawCircle(DeepNight.copy(alpha = 0.6f), 9.5.dp.toPx(), p)
        val m = 7.5.dp.toPx()
        val disc = Path().apply { addOval(Rect(p, m)) }
        val bite = Path().apply { addOval(Rect(Offset(p.x + m * 0.45f, p.y - m * 0.35f), m * 0.85f)) }
        drawPath(Path.combine(PathOperation.Difference, disc, bite), light)
    }
}
