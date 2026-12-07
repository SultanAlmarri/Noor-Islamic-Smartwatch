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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.graphics.StrokeCap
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

/** The fraction of the night at [t], 0 at Maghrib and 1 at Fajr. */
private fun NightMarks.at(t: Instant): Float {
    val total = Duration.between(maghrib, fajr).seconds.coerceAtLeast(1).toFloat()
    return (Duration.between(maghrib, t).seconds / total).coerceIn(0f, 1f)
}


/**
 * (0.35) The prayer of Dawud tonight (Bukhari 1131, Muslim 1159: "he slept half the night, stood a third of it and slept
 * a sixth"): its name and how its night is counted (Maghrib, the default, or Isha: [DawudPlan], docs/DUA_TIMES.md 3.4)
 * on one line; the night as one bar, asleep, standing in gold, asleep, with now on it; and when each part begins. Whose
 * reckoning each count is, is in the sheet the card opens.
 */
@Composable
internal fun DawudCard(n: NightMarks, plan: DawudPlan, zone: ZoneId, f: Formatter, clock: () -> Instant, open: (DuaItem) -> Unit, onCount: (DawudCount) -> Unit) {
    val c = NoorTheme.colors
    val openIt = withTick { open(DuaItem.DAWUD) }
    val large = LocalDensity.current.fontScale >= 1.3f
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            // The title, on one line, with the sign that the card opens its evidence.
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = openIt).padding(start = 16.dp, end = 10.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.dua_dawud), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(22.dp))
            }
            // How the night is counted, beside its choice (not a part of the card's tap).
            val label: @Composable () -> Unit = {
                Text(stringResource(R.string.dua_dawud_count), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = c.textSecondary)
            }
            if (large) Column(Modifier.padding(horizontal = 16.dp)) { label(); Spacer(Modifier.height(6.dp)); CountChoice(plan.count, f, onCount) }
            else Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { label() }
                Spacer(Modifier.width(8.dp))
                CountChoice(plan.count, f, onCount)
            }
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openIt).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
                DawudLane(n, plan, clock)
                Spacer(Modifier.height(8.dp))
                // Each part's name and start under where it begins on the line.
                DawudLabels(
                    listOf(n.at(plan.sleepFrom), n.at(plan.standFrom), n.at(plan.standTo)),
                ) {
                    DawudSpan(stringResource(R.string.dua_dawud_sleep_isha), f.timeAt(plan.sleepFrom, zone), false)
                    DawudSpan(stringResource(R.string.dua_dawud_stand), f.timeAt(plan.standFrom, zone), true)
                    DawudSpan(stringResource(R.string.dua_dawud_sleep_sixth), f.timeAt(plan.standTo, zone), false)
                }
            }
        }
    }
}

/**
 * The three labels, each placed where its part of the night begins on the line above ([at]: fractions of the night,
 * from the start side), kept apart and inside the card; if they cannot all fit so, in three equal columns.
 */
@Composable
private fun DawudLabels(at: List<Float>, content: @Composable () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    Layout(content) { ms, cs ->
        val w = cs.maxWidth
        val placeables = ms.map { it.measure(cs.copy(minWidth = 0, maxWidth = (w - 2 * gap) / 3 + gap)) }
        val widths = placeables.map { it.width }
        val xs = IntArray(3)
        val fits = widths.sum() + 2 * gap <= w
        if (fits) {
            for (i in 0 until 3) xs[i] = maxOf((at[i] * w).roundToInt(), if (i == 0) 0 else xs[i - 1] + widths[i - 1] + gap)
            if (xs[2] + widths[2] > w) { xs[2] = w - widths[2]; for (i in 1 downTo 0) xs[i] = minOf(xs[i], xs[i + 1] - gap - widths[i]) }
            if (xs[0] < 0) for (i in 0 until 3) xs[i] = (w / 3) * i
        } else for (i in 0 until 3) xs[i] = (w / 3) * i
        val h = placeables.maxOf { it.height }
        layout(w, h) {
            placeables.forEachIndexed { i, p -> p.place(if (rtl) w - xs[i] - p.width else xs[i], 0) }
        }
    }
}

/** Maghrib or Isha, as a small two-part capsule. */
@Composable
private fun CountChoice(count: DawudCount, f: Formatter, onCount: (DawudCount) -> Unit) {
    val c = NoorTheme.colors
    // The track: a tint of the text on the light page (white on a white card showed no shape).
    Row(Modifier.clip(RoundedCornerShape(50)).background(if (c.isDark) c.glassRaised else c.textPrimary.copy(alpha = 0.08f)).padding(3.dp)) {
        for ((k, p) in listOf(DawudCount.MAGHRIB to Prayer.MAGHRIB, DawudCount.ISHA to Prayer.ISHA)) {
            val on = k == count
            Box(
                Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(50)).background(if (on) c.goldFill else Color.Transparent)
                    .clickable(role = Role.RadioButton, onClick = withTick { onCount(k) }).semantics { selected = on }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(f.prayerName(p), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, letterSpacing = 0.sp),
                    color = if (on) c.onGold else c.textSecondary, maxLines = 1)
            }
        }
    }
}

/** One part of the prayer of Dawud: its name, and when it begins (it lasts until the next one's start). */
@Composable
private fun DawudSpan(name: String, from: String, lit: Boolean) {
    val c = NoorTheme.colors
    Column {
        Text(name, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = if (lit) c.goldText else c.textMuted, maxLines = 2)
        Text(from, style = MaterialTheme.typography.bodyLarge.merge(Tabular).copy(fontSize = 16.sp), color = if (lit) c.goldText else c.textPrimary, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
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
            // Now: a fine upright line across the bar (a disc read as a handle to drag).
            val xn = x(now)
            drawLine(c.background, Offset(xn, 0f), Offset(xn, h), 4.dp.toPx(), StrokeCap.Round)
            drawLine(c.textPrimary, Offset(xn, 0f), Offset(xn, h), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
