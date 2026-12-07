package com.noor.app.ui.dua

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.Hairline
import com.noor.app.ui.components.withTick
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DawudCount
import com.noor.prayer.dua.DawudPlan
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.NightMarks
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * (0.35) Tonight, in one card (the owner, 7 December 2026: "for the progress bars for tonight and the prayer of Dawood
 * ... I want something out of the box, something very creative to show the progress of the night leading up to the
 * last third ... Make it very beautiful, but not that it takes so much of the screen space").
 *
 * Until 0.34 two cards, each a grey bar and a list of rows (seven rows in all). Now: one line that says where the night
 * stands ("The last third begins in 2 h 10 min"); the night itself as a small sky, Maghrib's afterglow at one end and the
 * blue before dawn at the other, its stars brightest in its middle, the last third lit from above in gold, midnight a
 * dotted line, and now a small moon on the night's arc (the way already come brighter than the way to go); under it the
 * four moments at their places on the same line of time; then the prayer of Dawud on that same line (awake until Isha,
 * asleep, standing in gold, asleep), so its standing is seen against the last third, with its three spans and its
 * reckoning (from Maghrib, the default, or from Isha: [DawudPlan]).
 *
 * Everything is mirrored in Arabic (Maghrib on the right), as the 0.27 bars were. The clock is read while drawing, and
 * by the words only once a minute ([derivedStateOf]), so the page is not composed again each second.
 */
@Composable
internal fun TonightCard(
    n: NightMarks, plan: DawudPlan, zone: ZoneId, f: Formatter, clock: () -> Instant,
    open: (DuaItem) -> Unit, onCount: (DawudCount) -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        NightHeadline(n, f, clock, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
        NightBand(n, plan, clock, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        NightRuler(n, zone, f, open, Modifier.padding(horizontal = 10.dp).padding(top = 4.dp, bottom = 4.dp))
        Hairline(inset = 16.dp)
        DawudPart(n, plan, zone, f, clock, open, onCount)
    }
}

/** Where the night stands, in words, changed once a minute. */
@Composable
private fun NightHeadline(n: NightMarks, f: Formatter, clock: () -> Instant, modifier: Modifier) {
    val c = NoorTheme.colors
    val minute by remember(n) { derivedStateOf { clock().epochSecond / 60 } }
    val now = Instant.ofEpochSecond(minute * 60)
    val inThird = !now.isBefore(n.lastThird) && now.isBefore(n.fajr)
    val text = when {
        now.isBefore(n.maghrib) -> stringResource(R.string.dua_night_begins_in, duaDuration(Duration.between(now, n.maghrib), f))
        now.isBefore(n.lastThird) -> stringResource(R.string.dua_third_begins_in, duaDuration(Duration.between(now, n.lastThird), f))
        else -> stringResource(R.string.dua_third_left, duaDuration(Duration.between(now, n.fajr), f))
    }
    Text(text, modifier = modifier, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (inThird) c.goldText else c.textPrimary)
}

// The night's colours, Maghrib to Fajr: the afterglow, plum, the deep of the night, the blue before dawn.
private val Afterglow = Color(0xFF9A5070)
private val Plum = Color(0xFF3B2658)
private val Dusk = Color(0xFF191A44)
private val Deep = Color(0xFF0A0D28)
private val Late = Color(0xFF101739)
private val Blue = Color(0xFF243462)
private val Dawn = Color(0xFF557AAE)
private val Ember = Color(0xFFE59A62)
private val Pale = Color(0xFFFBEFD2)
private val Light = Color(0xFFF2CB7E)

/** The fraction of the night at [t], 0 at Maghrib and 1 at Fajr. */
private fun NightMarks.at(t: Instant): Float {
    val total = Duration.between(maghrib, fajr).seconds.coerceAtLeast(1).toFloat()
    return (Duration.between(maghrib, t).seconds / total).coerceIn(0f, 1f)
}

/** The night's arc: low at its ends, highest at its middle (a fraction of the band's height from its top). */
private fun arcY(p: Float): Float = 0.80f - 0.52f * sin(PI * p).toFloat()

/** The night as a small sky (76 dp), mirrored in Arabic. */
@Composable
private fun NightBand(n: NightMarks, plan: DawudPlan, clock: () -> Instant, modifier: Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val third = n.at(n.lastThird)
    val mid = n.at(n.midnight)
    val isha = (plan.sleepFrom.takeIf { it.isAfter(n.maghrib) }?.let { n.at(it) } ?: 0.10f).coerceIn(0.04f, 0.3f)
    Canvas(modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(18.dp)).clearAndSetSemantics { }) {
        val w = size.width; val h = size.height
        fun x(p: Float) = if (rtl) w * (1f - p) else w * p
        // The sky across the night, at the night's own hours.
        val stops = listOf(0f to Afterglow, isha to Plum, (isha + mid) / 2f to Dusk, mid to Deep, third to Late, (third + 1f) / 2f to Blue, 1f to Dawn)
            .map { (p, col) -> (if (rtl) 1f - p else p) to col }.sortedBy { it.first }.toTypedArray()
        drawRect(Brush.horizontalGradient(*stops))
        // Darker overhead.
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.6f to Color.Transparent))
        // The glow of the set Sun at Maghrib's end, and the first light at Fajr's.
        drawCircle(Brush.radialGradient(listOf(Ember.copy(alpha = 0.55f), Color.Transparent), Offset(x(0f), h * 1.15f), h * 1.25f), h * 1.25f, Offset(x(0f), h * 1.15f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9CC0E8).copy(alpha = 0.40f), Color.Transparent), Offset(x(1f), h * 1.2f), h * 1.1f), h * 1.1f, Offset(x(1f), h * 1.2f))
        // The stars, fewest near the ends, brightest in the middle of the night.
        for (s in STARS) {
            val a = s.bright * sin(PI * s.p).toFloat().coerceAtLeast(0f)
            if (a > 0.06f) drawCircle(Color.White.copy(alpha = a), s.r.dp.toPx(), Offset(x(s.p), h * s.y))
        }
        // The last third, lit from above.
        val a = x(third); val b = x(1f)
        val l = minOf(a, b); val r = maxOf(a, b)
        drawRect(Brush.verticalGradient(0f to Light.copy(alpha = 0.30f), 0.9f to Light.copy(alpha = 0f)), Offset(l, 0f), Size(r - l, h))
        // Its beginning: a soft edge of light, not a wall.
        val soft = 14.dp.toPx()
        // (Outside the third, fading away from its start: left of it in English, right of it in Arabic.)
        val edgeL = if (rtl) a else a - soft
        val fade = listOf(Light.copy(alpha = 0f), Light.copy(alpha = 0.16f)).let { if (rtl) it.reversed() else it }
        drawRect(Brush.horizontalGradient(fade, startX = edgeL, endX = edgeL + soft), Offset(edgeL, 0f), Size(soft, h * 0.8f))
        drawRect(Light, Offset(l, 0f), Size(r - l, 2.dp.toPx()))
        // Midnight: a dotted line (plain dots: a dashed stroke has broken an emulator's graphics, CLAUDE.md).
        val mx = x(mid)
        var y = h * 0.14f
        while (y < h * 0.90f) { drawCircle(Color.White.copy(alpha = 0.42f), 0.9.dp.toPx(), Offset(mx, y)); y += 4.5.dp.toPx() }
        // The night's arc, and the moon where now stands on it.
        val now = clock()
        val pn = if (now.isBefore(n.maghrib) || !now.isBefore(n.fajr)) -1f else n.at(now)
        val step = 7.dp.toPx() / w
        var p = step / 2f
        while (p < 1f) {
            val past = pn >= 0f && p <= pn
            drawCircle(Pale.copy(alpha = if (past) 0.62f else 0.24f), (if (past) 1.3f else 1.0f).dp.toPx(), Offset(x(p), h * arcY(p)))
            p += step
        }
        if (pn >= 0f) moon(Offset(x(pn), h * arcY(pn)))
    }
}

/** Now on the night's arc: a small moon in its halo. */
private fun DrawScope.moon(at: Offset) {
    val halo = 16.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(Pale.copy(alpha = 0.55f), Pale.copy(alpha = 0f)), at, halo), halo, at)
    drawCircle(Color.White, 5.dp.toPx(), at)
    drawCircle(Pale, 3.6.dp.toPx(), at)
}

private class NightStar(val p: Float, val y: Float, val r: Float, val bright: Float)

/** Fixed stars (the same each night: a picture, not the real sky), spread by a scrambled sequence. */
private val STARS: List<NightStar> = run {
    var s = 0x2545F491L
    fun next(): Float { s = (s * 6364136223846793005L + 1442695040888963407L); return ((s ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF }
    List(54) { NightStar(next(), 0.08f + 0.62f * next(), 0.45f + 0.75f * next() * next(), 0.35f + 0.6f * next()) }
}

/**
 * The night's four moments under the band, each at its place (Maghrib at the start, Fajr at the end, midnight and the
 * last third over their marks), moved apart where they would touch; spread evenly if they cannot all fit.
 */
@Composable
private fun NightRuler(n: NightMarks, zone: ZoneId, f: Formatter, open: (DuaItem) -> Unit, modifier: Modifier) {
    val c = NoorTheme.colors
    val places = floatArrayOf(0f, n.at(n.midnight), n.at(n.lastThird), 1f)
    Layout(
        content = {
            Moment(f.prayerName(Prayer.MAGHRIB), f.timeAt(n.maghrib, zone), c.textMuted, null)
            Moment(stringResource(R.string.dua_midnight), f.timeAt(n.midnight, zone), c.textMuted) { open(DuaItem.MIDNIGHT) }
            Moment(stringResource(R.string.dua_last_third_short), f.timeAt(n.lastThird, zone), c.goldText) { open(DuaItem.LAST_THIRD) }
            Moment(f.prayerName(Prayer.FAJR), f.timeAt(n.fajr, zone), c.textMuted, null)
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val inset = 6.dp.roundToPx() // the band is 6 dp in from the ruler's sides
        val span = (width - 2 * inset).toFloat()
        val gap = 4.dp.roundToPx()
        val wants = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        // Too wide together (large text, a 12-hour clock in a narrow window): four equal columns, the times wrapping.
        val tight = wants.sum() + 3 * gap > width
        val cell = (width - 3 * gap) / 4
        val items = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = if (tight) cell else width)) }
        val ws = items.map { it.width }
        val xs = IntArray(4)
        if (tight) {
            for (i in 0 until 4) xs[i] = when (i) { 0 -> 0; 3 -> width - ws[3]; else -> i * (cell + gap) + (cell - ws[i]) / 2 }
        } else {
            // Each label centred on its mark and kept inside, then moved apart where two would touch.
            for (i in 0 until 4) xs[i] = (inset + places[i] * span - ws[i] / 2f).roundToInt().coerceIn(0, width - ws[i])
            xs[0] = 0; xs[3] = width - ws[3]
            for (i in 1 until 4) xs[i] = maxOf(xs[i], xs[i - 1] + ws[i - 1] + gap)
            xs[3] = minOf(xs[3], width - ws[3])
            for (i in 2 downTo 0) xs[i] = minOf(xs[i], xs[i + 1] - ws[i] - gap)
            xs[0] = maxOf(xs[0], 0)
        }
        val height = items.maxOf { it.height }
        layout(width, height) {
            items.forEachIndexed { i, pl -> pl.placeRelative(xs[i], 0) }
        }
    }
}

/** A moment of the night: its name, small, over its time. Midnight and the last third open their evidence. */
@Composable
private fun Moment(name: String, time: String, tint: Color, onClick: (() -> Unit)?) {
    val c = NoorTheme.colors
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = withTick(onClick)) else Modifier)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = tint, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(time, style = MaterialTheme.typography.bodyMedium.merge(Tabular).copy(fontSize = 14.5.sp), color = c.textPrimary, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The prayer of Dawud tonight, on the night's own line of time, its spans, and how its night is counted. */
@Composable
private fun DawudPart(n: NightMarks, plan: DawudPlan, zone: ZoneId, f: Formatter, clock: () -> Instant, open: (DuaItem) -> Unit, onCount: (DawudCount) -> Unit) {
    val c = NoorTheme.colors
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = withTick { open(DuaItem.DAWUD) }).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dua_dawud), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Outlined.Info, null, tint = c.goldText, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(12.dp))
        DawudLane(n, plan, clock)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            DawudSpan(stringResource(R.string.dua_dawud_sleep_isha), f.timeAt(plan.sleepFrom, zone), f.timeAt(plan.standFrom, zone), false, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            DawudSpan(stringResource(R.string.dua_dawud_stand), f.timeAt(plan.standFrom, zone), f.timeAt(plan.standTo, zone), true, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            DawudSpan(stringResource(R.string.dua_dawud_sleep_sixth), f.timeAt(plan.standTo, zone), f.timeAt(plan.fajr, zone), false, Modifier.weight(1f))
        }
    }
    // How the night is counted: Maghrib (the default) or Isha, with a line on whose reckoning it is.
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dua_dawud_count), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        CountChoice(plan.count, f, onCount)
    }
    Text(stringResource(if (plan.count == DawudCount.ISHA) R.string.dua_dawud_note_isha else R.string.dua_dawud_note_maghrib),
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp), color = c.textMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp))
}

/** Maghrib or Isha, as a small two-part capsule. */
@Composable
private fun CountChoice(count: DawudCount, f: Formatter, onCount: (DawudCount) -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.clip(RoundedCornerShape(50)).background(c.glassRaised).padding(3.dp)) {
        for ((k, p) in listOf(DawudCount.MAGHRIB to Prayer.MAGHRIB, DawudCount.ISHA to Prayer.ISHA)) {
            val on = k == count
            Box(
                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).background(if (on) c.goldFill else Color.Transparent)
                    .clickable(role = Role.RadioButton, onClick = withTick { onCount(k) }).semantics { selected = on }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(f.prayerName(p), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, letterSpacing = 0.sp),
                    color = if (on) c.onGold else c.textSecondary, maxLines = 1)
            }
        }
    }
}

/** One span of the prayer of Dawud: its mark, its name, when it begins and until when. */
@Composable
private fun DawudSpan(name: String, from: String, to: String, lit: Boolean, modifier: Modifier) {
    val c = NoorTheme.colors
    // The name on top (one or two lines), the times at the foot: the three spans' times stay on one line across.
    Column(modifier.fillMaxHeight(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
        Column {
            Box(Modifier.size(width = 14.dp, height = 5.dp).clip(CircleShape).background(if (lit) c.gold else c.textMuted.copy(alpha = 0.5f)))
            Text(name, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = if (lit) c.goldText else c.textMuted, maxLines = 2,
                modifier = Modifier.padding(top = 5.dp))
        }
        Column {
        Text(from, style = MaterialTheme.typography.bodyLarge.merge(Tabular).copy(fontSize = 16.sp), color = c.textPrimary, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
        Text(stringResource(R.string.cd_until, to), style = MaterialTheme.typography.bodySmall.merge(Tabular), color = c.textSecondary, maxLines = 1)
        }
    }
}

/** The prayer of Dawud on the night's line: awake until Isha (dots), asleep, standing (gold), asleep; and now. */
@Composable
private fun DawudLane(n: NightMarks, plan: DawudPlan, clock: () -> Instant) {
    val c = NoorTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.fillMaxWidth().height(14.dp).clearAndSetSemantics { }) {
        val w = size.width; val h = size.height
        fun x(t: Instant) = n.at(t).let { if (rtl) w * (1f - it) else w * it }
        val bar = 6.dp.toPx(); val y = (h - bar) / 2f
        val gap = 2.dp.toPx()
        val sleep = c.textMuted.copy(alpha = if (c.isDark) 0.34f else 0.26f)
        // Awake from Maghrib until Isha.
        val a0 = x(n.maghrib); val a1 = x(plan.sleepFrom)
        if (kotlin.math.abs(a1 - a0) > 4.dp.toPx()) {
            val dir = if (a1 > a0) 1f else -1f
            var px = a0 + dir * 2.dp.toPx()
            while ((a1 - px) * dir > 3.dp.toPx()) { drawCircle(sleep, 1.1.dp.toPx(), Offset(px, h / 2f)); px += dir * 5.dp.toPx() }
        }
        fun seg(from: Instant, to: Instant, col: Color) {
            val l = minOf(x(from), x(to)) + gap / 2; val r = maxOf(x(from), x(to)) - gap / 2
            if (r > l) drawRoundRect(col, Offset(l, y), Size(r - l, bar), CornerRadius(bar / 2))
        }
        seg(plan.sleepFrom, plan.standFrom, sleep)
        seg(plan.standFrom, plan.standTo, c.gold)
        seg(plan.standTo, plan.fajr, sleep)
        val now = clock()
        if (!now.isBefore(n.maghrib) && now.isBefore(n.fajr)) {
            val at = Offset(x(now), h / 2f)
            drawCircle(c.background, 6.dp.toPx(), at)
            drawCircle(c.textPrimary, 4.dp.toPx(), at)
        }
    }
}
