package com.noor.app.ui.moon

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.rounded.Undo
import kotlin.math.abs
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.astro.Moon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * (0.29) Travelling through the month by touch: where the page is in time ([position], days from now, continuous under
 * the finger), what is shown there ([stop]: a whole day or a principal phase's exact moment, [MoonTimeline.stopAt]),
 * and whether a finger is moving it ([touching]). The scrubber and the drag on the Moon both move it; letting go glides
 * it to the stop shown, so the thumb rests where the picture is.
 */
@Stable
internal class MoonTravel(private val scope: CoroutineScope) {
    var timeline by mutableStateOf<MoonTimeline?>(null)
    var position by mutableFloatStateOf(0f)
        private set
    /** A finger is on the Moon or the scrubber and moving it. */
    var touching by mutableStateOf(false)
        private set
    /** Moving by a finger or gliding: the picture is made small meanwhile (fast), and full when it rests. */
    var moving by mutableStateOf(false)
        private set
    private var glide: Job? = null

    val stop: MoonTimeline.Stop? by derivedStateOf { timeline?.stopAt(position.toDouble()) }
    val atNow: Boolean by derivedStateOf { stop?.isNow ?: true }

    private val limit: Float get() = (timeline?.days ?: 15).toFloat()

    fun start() { glide?.cancel(); touching = true; moving = true }
    fun dragBy(days: Float) { position = (position + days).coerceIn(-limit, limit) }
    fun dragTo(days: Float) { position = days.coerceIn(-limit, limit) }
    /** The finger lifts: glide to the stop it left, so the thumb rests on what is shown. */
    fun end() { touching = false; stop?.let { glideTo(it.position.toFloat()) } ?: run { moving = false } }

    fun glideTo(target: Float) {
        glide?.cancel()
        moving = true
        glide = scope.launch {
            try {
                animate(position, target.coerceIn(-limit, limit), animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) { v, _ -> position = v }
            } finally { if (!touching) moving = false }
        }
    }

    /** Straight to a stop (TalkBack's steps, tests): no glide. */
    fun jumpTo(stop: MoonTimeline.Stop) { glide?.cancel(); position = stop.position.toFloat(); moving = false }

    fun backToNow() = glideTo(0f)
}

/**
 * (0.29) The scrubber's geometry: a position (days from now) to a point across the track and back. The track runs from
 * [edge] to width - [edge]; -days at its start, +days at its end; mirrored in a right-to-left language (later to the left).
 */
internal object ScrubGeometry {
    fun xOf(position: Double, width: Float, edge: Float, days: Int, rtl: Boolean): Float {
        val u = ((position + days) / (2.0 * days)).toFloat().coerceIn(0f, 1f)
        return edge + (width - 2 * edge) * (if (rtl) 1f - u else u)
    }

    fun daysAt(x: Float, width: Float, edge: Float, days: Int, rtl: Boolean): Float {
        val u = ((x - edge) / (width - 2 * edge)).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
        return (u * 2 - 1) * days
    }
}

/** How far (dp) a finger moves on the large Moon for one day. */
internal const val MOON_DRAG_DP_PER_DAY = 14f

/**
 * Horizontal drags on the large Moon move [travel] (the thumb follows the finger: to the right is later in a
 * left-to-right language, earlier in Arabic, as the scrubber under it). Vertical movement is left to the page's scroll.
 */
internal fun Modifier.moonDrag(travel: MoonTravel, rtl: Boolean): Modifier = pointerInput(travel, rtl) {
    val perDay = MOON_DRAG_DP_PER_DAY.dp.toPx()
    detectHorizontalDragGestures(
        onDragStart = { travel.start() },
        onDragEnd = { travel.end() },
        onDragCancel = { travel.end() },
        onHorizontalDrag = { change, dx -> change.consume(); travel.dragBy((if (rtl) -dx else dx) / perDay) },
    )
}

/**
 * The scrubber under the Moon: the month around today as a thin track, a tick for every day, today's taller, in gold;
 * the four principal phases above it as small Moons at their exact moments; the thumb where the page is. A tap goes to
 * a day (a tap on a phase's Moon to that phase), a drag travels, and while a finger moves the offset from today is shown
 * over the thumb ("+3 days"). Today is always the track's middle: under it "Today", or, while another moment is shown,
 * "Now" ([onBackToNow]), where the thumb is. TalkBack moves it one day per step (an adjustable control) and reads the day
 * and the phase. Mirrored in Arabic (later is to the left).
 *
 * [describe] gives TalkBack's words for a stop; [offsetLabel] the words for an offset in days (never 0).
 */
@Composable
internal fun MoonScrubber(
    travel: MoonTravel, label: String, todayLabel: String, nowLabel: String, backLabel: String, southern: Boolean,
    describe: (MoonTimeline.Stop) -> String, offsetLabel: (Int) -> String, onBackToNow: () -> Unit, modifier: Modifier = Modifier,
) {
    val c = NoorTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val timeline = travel.timeline
    val haptics = LocalHapticFeedback.current
    // A light tick for each day the finger passes, a firmer one on a phase and on now (it follows the phone's own
    // touch-feedback setting: View.performHapticFeedback).
    LaunchedEffect(travel) {
        snapshotFlow { travel.stop }.distinctUntilChanged().drop(1).collect { s ->
            if (s != null && travel.touching) haptics.performHapticFeedback(if (s.isPhase || s.isNow) HapticFeedbackType.SegmentTick else HapticFeedbackType.SegmentFrequentTick)
        }
    }
    val measurer = rememberTextMeasurer()
    val pillStyle = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    val stop = travel.stop
    val days = timeline?.days ?: 15
    val describeNow by rememberUpdatedState(describe)
    val offsetNow by rememberUpdatedState(offsetLabel)
    val a11y = if (stop != null) Modifier.semantics {
        contentDescription = label
        stateDescription = describeNow(stop)
        progressBarRangeInfo = ProgressBarRangeInfo(stop.position.toFloat(), -days.toFloat()..days.toFloat(), steps = 2 * days - 1)
        setProgress { v ->
            val t = travel.timeline ?: return@setProgress false
            travel.jumpTo(t.stopAt(v.toDouble())); true
        }
    } else Modifier
    val edge = 14.dp
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(46.dp).then(a11y)
                .pointerInput(travel, rtl) {
                    val e = edge.toPx()
                    fun daysAt(x: Float): Float = ScrubGeometry.daysAt(x, size.width.toFloat(), e, travel.timeline?.days ?: 15, rtl)
                    detectTapGestures { o ->
                        val t = travel.timeline ?: return@detectTapGestures
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        // On the row of the phases' Moons: the nearest phase within reach of a finger.
                        val glyph = if (o.y < 24.dp.toPx()) t.phases.minByOrNull { abs(ScrubGeometry.xOf(it.position, size.width.toFloat(), e, t.days, rtl) - o.x) }
                            ?.takeIf { abs(ScrubGeometry.xOf(it.position, size.width.toFloat(), e, t.days, rtl) - o.x) <= 20.dp.toPx() } else null
                        travel.glideTo((glyph?.position ?: t.stopAt(daysAt(o.x).toDouble()).position).toFloat())
                    }
                }
                .pointerInput(travel, rtl) {
                    val e = edge.toPx()
                    fun daysAt(x: Float): Float = ScrubGeometry.daysAt(x, size.width.toFloat(), e, travel.timeline?.days ?: 15, rtl)
                    detectHorizontalDragGestures(
                        onDragStart = { o -> travel.start(); travel.dragTo(daysAt(o.x)) },
                        onDragEnd = { travel.end() },
                        onDragCancel = { travel.end() },
                        onHorizontalDrag = { change, _ -> change.consume(); travel.dragTo(daysAt(change.position.x)) },
                    )
                },
        ) {
            if (timeline == null) return@Canvas
            val e = edge.toPx()
            val w = size.width - 2 * e
            fun x(p: Double): Float = ScrubGeometry.xOf(p, size.width, e, days, rtl)
            val trackY = 33.dp.toPx()
            // The track.
            drawLine(c.separator, Offset(e, trackY), Offset(e + w, trackY), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            // A tick for every day; longer every seventh from today; today's in gold.
            for (d in -days..days) {
                val xx = x(d.toDouble())
                val len = when { d == 0 -> 0f; d % 7 == 0 -> 9.dp.toPx(); else -> 5.dp.toPx() }
                if (len > 0f) drawLine(c.textMuted.copy(alpha = if (d % 7 == 0) 0.7f else 0.4f), Offset(xx, trackY - len / 2), Offset(xx, trackY + len / 2), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            }
            val todayX = x(0.0)
            drawLine(c.goldText, Offset(todayX, trackY - 8.dp.toPx()), Offset(todayX, trackY + 8.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            // The principal phases, as small Moons over the track.
            for (p in timeline.phases) phaseGlyph(p.kind, Offset(x(p.position), 11.dp.toPx()), 6.dp.toPx(), southern, c.textMuted.copy(alpha = 0.6f))
            // The thumb: where the page is.
            val tx = x(travel.position.toDouble())
            val th = 24.dp.toPx(); val tw = 5.dp.toPx()
            drawRoundRect(c.background.copy(alpha = 0.9f), Offset(tx - tw / 2 - 2.dp.toPx(), trackY - th / 2 - 2.dp.toPx()), Size(tw + 4.dp.toPx(), th + 4.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(tw))
            drawRoundRect(c.textPrimary, Offset(tx - tw / 2, trackY - th / 2), Size(tw, th), androidx.compose.ui.geometry.CornerRadius(tw / 2))
            // While a finger moves it: how far from today, over the thumb (over the phases' row, which it hides meanwhile).
            val s = travel.stop
            if (travel.touching && s != null && s.day != 0) {
                val t = measurer.measure(offsetNow(s.day), pillStyle.copy(color = c.background))
                val pw = t.size.width + 14.dp.toPx(); val ph = t.size.height + 4.dp.toPx()
                val left = (tx - pw / 2).coerceIn(0f, size.width - pw); val top = 0f
                drawRoundRect(c.textPrimary, Offset(left, top), Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(ph / 2))
                drawText(t, topLeft = Offset(left + 7.dp.toPx(), top + 2.dp.toPx()))
            }
        }
        // Under today's tick: "Today", or the way back to now while another moment is shown (room kept for both).
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
            if (travel.atNow) androidx.compose.material3.Text(todayLabel, style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = c.goldText, modifier = Modifier.padding(top = 1.dp))
            else NowChip(nowLabel, backLabel, onBackToNow)
        }
    }
}

/** "Now": the way back to the present, a gold capsule under today's tick (48 dp to touch). */
@Composable
private fun NowChip(text: String, label: String, onClick: () -> Unit) {
    val c = NoorTheme.colors
    androidx.compose.foundation.layout.Box(
        Modifier.height(38.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = com.noor.app.ui.components.withTick(onClick))
            .semantics { contentDescription = label }.padding(horizontal = 4.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(c.gold.copy(alpha = if (c.isDark) 0.20f else 0.15f))
                .padding(start = 10.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Undo, null, tint = c.goldText, modifier = Modifier.size(16.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            androidx.compose.material3.Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 14.sp),
                color = c.goldText)
        }
    }
}

/**
 * A principal phase as a small Moon: new (dark), first quarter, full (lit), last quarter. The lit half is on the
 * right of a waxing Moon as it is seen from the northern hemisphere, on the left from the southern ([southern]).
 */
internal fun DrawScope.phaseGlyph(kind: Int, at: Offset, r: Float, southern: Boolean, outline: Color) {
    // A small Moon in the same colours on either page: its dark part night-blue, its lit part moonlight, a hairline round it.
    drawCircle(GLYPH_DARK, r, at)
    when (kind) {
        Moon.FULL -> drawCircle(GLYPH_LIT, r, at)
        Moon.FIRST_QUARTER, Moon.LAST_QUARTER -> {
            // First quarter lit on the right (seen from the north), last quarter on the left.
            val right = (kind == Moon.FIRST_QUARTER) != southern
            val half = Path().apply {
                addArc(androidx.compose.ui.geometry.Rect(at, r), if (right) -90f else 90f, 180f)
                close()
            }
            drawPath(half, GLYPH_LIT)
        }
    }
    drawCircle(outline, r, at, style = Stroke(1.dp.toPx()))
}

private val GLYPH_DARK = Color(0xFF1B2133)
private val GLYPH_LIT = Color(0xFFF1EBDC)
