package com.noor.app.ui.dua

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.path
import androidx.compose.material.icons.rounded.Hotel
import com.noor.app.ui.components.NamedIcon
import androidx.compose.ui.semantics.contentDescription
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
import com.noor.app.ui.components.scaleForWords
import com.noor.app.ui.components.scaled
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
 * (0.35) The prayer of Dawud tonight (Bukhari 1131, Muslim 1159: "he slept half the night, stood a third of it and slept
 * a sixth"): its name and how its night is counted (Maghrib, the default, or Isha: [DawudPlan], docs/DUA_TIMES.md 3.4)
 * on one line; the night as one bar, asleep, standing in gold, asleep, with now on it; and when each part begins. Whose
 * reckoning each count is, is in the sheet the card opens.
 */
@Composable
internal fun DawudCard(n: NightMarks, plan: DawudPlan, zone: ZoneId, f: Formatter, clock: () -> Instant, open: (DuaItem) -> Unit, onCount: (DawudCount) -> Unit) {
    val c = NoorTheme.colors
    val openIt = withTick { open(DuaItem.DAWUD) }
    // Which part of the night it is now (0 asleep, 1 standing, 2 asleep again; -1 outside them): read from the clock,
    // so the card is composed again only when the part changes, not each second.
    val part by remember(plan) { derivedStateOf { plan.partAt(clock()) } }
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
            // "Count the night from [Maghrib | Isha]", read as one phrase: the words right before the choice.
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(stringResource(R.string.dua_dawud_count), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = c.textSecondary,
                    modifier = Modifier.align(Alignment.CenterVertically))
                CountChoice(plan.count, f, onCount)
            }
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openIt).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
                DawudLane(plan, part, clock)
                Spacer(Modifier.height(8.dp))
                // Each part's name and start under where it begins on the line; the part under way stands out.
                // (Journeys, 25 December 2026) A time wider than its third of the card is written smaller, all three together
                // ("11:39 p. m.", large text): cut, it had lost which half of the day it is in.
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val times = listOf(plan.sleepFrom, plan.standFrom, plan.standTo).map { f.timeAt(it, zone) }
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val style = MaterialTheme.typography.bodyLarge.merge(Tabular).copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                val gap = with(LocalDensity.current) { LABEL_GAP.roundToPx() }
                val fit = remember(times, style, constraints.maxWidth, LocalDensity.current) { times.minOf { measurer.scaleForWords(it, style, labelRoom(constraints.maxWidth, gap), asOneLine = true) }.coerceAtLeast(0.6f) }
                val at = style.scaled(fit)
                DawudLabels(listOf(plan.at(plan.sleepFrom), plan.at(plan.standFrom), plan.at(plan.standTo))) {
                    DawudSpan(Icons.Rounded.Hotel, stringResource(R.string.dua_dawud_sleep_isha), times[0], at, false, part == 0)
                    DawudSpan(PrayingFigure, stringResource(R.string.dua_dawud_stand), times[1], at, true, part == 1)
                    DawudSpan(Icons.Rounded.Hotel, stringResource(R.string.dua_dawud_sleep_sixth), times[2], at, false, part == 2)
                }
                }
            }
        }
    }
}

/** The fraction of the prayer of Dawud's night at [t]: 0 when the first sleep begins, 1 at Fajr. */
private fun DawudPlan.at(t: Instant): Float {
    val total = Duration.between(sleepFrom, fajr).seconds.coerceAtLeast(1).toFloat()
    return (Duration.between(sleepFrom, t).seconds / total).coerceIn(0f, 1f)
}

/** The part of the night at [t]: 0 the first sleep, 1 standing, 2 the last sleep, -1 before it or after Fajr. */
private fun DawudPlan.partAt(t: Instant): Int = when {
    t.isBefore(sleepFrom) || !t.isBefore(fajr) -> -1
    t.isBefore(standFrom) -> 0
    t.isBefore(standTo) -> 1
    else -> 2
}

/** The gap between the three labels, and the widest one may be in a card [w] wide. */
private val LABEL_GAP = 10.dp
private fun labelRoom(w: Int, gap: Int) = (w - 2 * gap) / 3

/**
 * The three labels, each placed where its part of the night begins on the line above ([at]: fractions of the night,
 * from the start side), kept apart and inside the card; if they cannot all fit so, in three equal columns.
 */
@Composable
private fun DawudLabels(at: List<Float>, content: @Composable () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gap = with(LocalDensity.current) { LABEL_GAP.roundToPx() }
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

/**
 * (0.35) Standing in prayer: a figure in sujood, the forehead on the ground, with no face and no features (the owner, 8
 * December 2026: "It should be like praying figure. Don't show a face or no physical features. It should be just a figure
 * praying"). In a 24-unit box like the Material icons, wide and low as the bed beside it; tinted by [Icon].
 */
private val PrayingFigure: ImageVector by lazy {
    val ink = SolidColor(Color.White)
    fun ImageVector.Builder.limb(w: Float, d: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
        path(stroke = ink, strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = d)
    ImageVector.Builder("praying", 24.dp, 24.dp, 24f, 24f).apply {
        // (0.35, the owner: "Why did you amputate his arms?") Sujood seen from the side: the forehead on the ground, the
        // back rising to the hips, the thighs down to the knees, the shins flat behind, and the arm from the shoulder to
        // the palm on the ground beside the head with the elbow raised off it, as the Sunnah describes (Muslim 494: "put
        // your palms down and raise your elbows"). The arm is thinner than the body, so it reads apart from it.
        // In the proportions of a body (the owner: "Why are his arms so small compared to his body?"): the arm, upper arm
        // and forearm, about as long as the thigh, a little thinner than the back; the forehead, the palm, the knees and
        // the feet on one line of ground; a small gap at the neck and between the palm and the head, so each part reads.
        path(fill = ink) { moveTo(2.3f, 18.0f); arcToRelative(2.3f, 2.3f, 0f, true, true, 4.6f, 0f); arcToRelative(2.3f, 2.3f, 0f, true, true, -4.6f, 0f); close() }
        limb(3.6f) { moveTo(7.0f, 13.8f); curveTo(9.4f, 10.0f, 12.6f, 7.4f, 16.1f, 7.0f) } // the back, rising to the hips
        limb(3.4f) { moveTo(16.4f, 7.4f); lineTo(15.5f, 18.2f) } // the thighs, down to the knees
        limb(3.0f) { moveTo(15.5f, 18.8f); lineTo(21.9f, 18.8f) } // the shins, on the ground
        limb(2.8f) { moveTo(7.7f, 14.2f); lineTo(11.8f, 16.6f); lineTo(8.8f, 18.9f) } // the arm: elbow raised, palm down
    }.build()
}

/**
 * One part of the prayer of Dawud: its sign (asleep: a bed; standing in prayer: a figure in prayer, [PrayingFigure])
 * and when it begins (it lasts until the next one's start). Its name is not written: a tap on the sign shows
 * it, as does a long press, and TalkBack reads it (the owner, 7 December 2026: "use icons where possible... the user can
 * click the icons and it would tell them what it means... don't overdo it").
 */
@Composable
private fun DawudSpan(icon: ImageVector, name: String, from: String, style: androidx.compose.ui.text.TextStyle, lit: Boolean, now: Boolean) {
    val c = NoorTheme.colors
    val tint = when { lit -> c.goldText; now -> c.textPrimary; else -> c.textMuted }
    Column {
        // (The shared sign that says its word: ui/components/NamedIcon.kt.)
        NamedIcon(icon, name, tint, iconSize = if (now) 24.dp else 22.dp, boxSize = 40.dp, boxHeight = 32.dp, contentAlignment = Alignment.CenterStart)
        Text(from, style = style.copy(fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal),
            color = if (lit) c.goldText else c.textPrimary, maxLines = 1)
    }
}

/**
 * The prayer of Dawud as one line, from the first sleep to Fajr: asleep, standing (gold), asleep. The part under way is
 * drawn full, the others quieter; and now is marked on it, with the word "Now" over the mark.
 */
@Composable
private fun DawudLane(plan: DawudPlan, part: Int, clock: () -> Instant) {
    val c = NoorTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val nowWord = stringResource(R.string.now)
    val gold = c.gold
    Layout({
        Text(nowWord, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            color = if (part == 1) c.goldText else c.textPrimary, maxLines = 1)
        Canvas(Modifier.fillMaxWidth().height(16.dp).clearAndSetSemantics { }) {
            val w = size.width; val h = size.height
            fun x(t: Instant) = plan.at(t).let { if (rtl) w * (1f - it) else w * it }
            val gap = 2.dp.toPx()
            fun seg(from: Instant, to: Instant, col: Color, on: Boolean) {
                val bar = (if (on) 8 else 6).dp.toPx(); val y = (h - bar) / 2f
                val l = minOf(x(from), x(to)) + gap / 2; val r = maxOf(x(from), x(to)) - gap / 2
                if (r > l) drawRoundRect(col, Offset(l, y), Size(r - l, bar), CornerRadius(bar / 2))
            }
            val sleep = c.textMuted.copy(alpha = if (c.isDark) 0.30f else 0.24f)
            val sleepNow = c.textSecondary.copy(alpha = if (c.isDark) 0.75f else 0.6f)
            seg(plan.sleepFrom, plan.standFrom, if (part == 0) sleepNow else sleep, part == 0)
            seg(plan.standFrom, plan.standTo, if (part == 1 || part == -1) gold else gold.copy(alpha = 0.55f), part == 1)
            seg(plan.standTo, plan.fajr, if (part == 2) sleepNow else sleep, part == 2)
            if (part >= 0) {
                val xn = x(clock())
                drawLine(c.background, Offset(xn, 0f), Offset(xn, h), 4.dp.toPx(), StrokeCap.Round)
                drawLine(c.textPrimary, Offset(xn, 0f), Offset(xn, h), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }) { ms, cs ->
        val w = cs.maxWidth
        val word = ms[0].measure(cs.copy(minWidth = 0))
        val lane = ms[1].measure(cs.copy(minWidth = w, maxWidth = w))
        val showWord = part >= 0
        val top = if (showWord) word.height + 2 else 0
        layout(w, top + lane.height) {
            if (showWord) {
                val f = plan.at(clock()).let { if (rtl) 1f - it else it }
                word.place((f * w - word.width / 2f).roundToInt().coerceIn(0, w - word.width), 0)
            }
            lane.place(0, top)
        }
    }
}
