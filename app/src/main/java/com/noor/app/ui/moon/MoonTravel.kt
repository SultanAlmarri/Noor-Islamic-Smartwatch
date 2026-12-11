package com.noor.app.ui.moon

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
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
import kotlinx.coroutines.coroutineScope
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

    private val limit: Float get() = (timeline?.days ?: MoonTimeline.PAGE_DAYS).toFloat()

    fun start() { glide?.cancel(); touching = true; moving = true }
    fun dragBy(days: Float) { position = (position + days).coerceIn(-limit, limit) }
    fun dragTo(days: Float) { position = days.coerceIn(-limit, limit) }
    /** The finger lifts: glide to the stop it left, so the thumb rests on what is shown. */
    fun end() { touching = false; stop?.let { glideTo(it.position.toFloat()) } ?: run { moving = false } }

    /**
     * (December 2026) The finger lifts from the Moon moving at [velocity] (days a second): the month runs on, slows and
     * comes to rest on a stop ([planFling]), worked out in [pxPerDay] pixels of the drag. A stop behind the fling's way (a
     * slow lift) is reached by a spring that starts at the finger's own speed.
     *
     * (11 December 2026, the owner: "the scrolling is not that good ... I have to scroll my finger multiple times to get
     * to a certain place") Until then it slowed as Android's list fling does, whose reach grows far slower than the
     * finger's speed: a gentle flick (300 dp a second) carried the month under two days, a medium one (500 dp/s) four. It
     * now slows exponentially, starts at the finger's own speed and ends exactly on the stop nearest where it would have
     * ended: the slowing is made a little stronger or weaker for that, never the speed changed at the lift, so it never
     * snaps. Towards the window's end it brakes harder to stop there, instead of running into it at full speed.
     * (Review the same evening: a slow lift must add little, so a finger can make small, precise moves.) How far it runs
     * on grows with the square of the finger's speed ([GLIDE_K]): a slow lift (under 100 dp/s) a few hours, a medium
     * flick (~450 dp/s) 3 to 7 days, a fast one (over 1 000 dp/s) two weeks or more.
     */
    fun fling(velocity: Float, pxPerDay: Float) {
        touching = false
        val t = timeline ?: run { moving = false; return }
        val from = position
        val plan = planFling(from, velocity, t)
        if (abs(velocity * pxPerDay) < FLING_MIN_PX || plan == null) {
            glideTo(t.stopAt((from + velocity * glideTau(velocity)).toDouble()).position.toFloat(), velocity); return
        }
        val target = plan.target
        val decay = exponentialDecay<Float>(frictionMultiplier = plan.friction, absVelocityThreshold = 0.05f)
        glide?.cancel()
        moving = true
        glide = scope.launch {
            try {
                AnimationState(from * pxPerDay, plan.velocity * pxPerDay).animateDecay(decay) {
                    // (It nears the stop ever more slowly: the last hundredth of a day, under half a pixel, is not waited for.)
                    val p = value / pxPerDay
                    position = if (abs(target - p) < 0.01f || (target > from && p >= target) || (target < from && p <= target)) target else p
                    if (position == target) cancelAnimation()
                }
                position = target
            } finally { if (!touching) moving = false }
        }
    }

    fun glideTo(target: Float, velocity: Float = 0f) {
        glide?.cancel()
        moving = true
        glide = scope.launch {
            try {
                animate(position, target.coerceIn(-limit, limit), velocity, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) { v, _ -> position = v }
            } finally { if (!touching) moving = false }
        }
    }

    /** Straight to a stop (TalkBack's steps, tests): no glide. */
    fun jumpTo(stop: MoonTimeline.Stop) { glide?.cancel(); position = stop.position.toFloat(); moving = false }

    fun backToNow() = glideTo(0f)

    /**
     * What the Moon is drawn from while it moves: the look at [position], between the stops on either side
     * ([MoonTimeline.lookAt], into [out]), or null at rest (the stop's own Moon is drawn then). Read while drawing, so only the drawing follows
     * each frame, never the page's composition.
     */
    fun lookWhileMoving(out: FloatArray): FloatArray? {
        val t = timeline ?: return null
        if (!moving) return null
        t.lookAt(position.toDouble(), out, nowKey, north ?: t.anchorNorth)
        return out
    }

    /**
     * The Moon of now (what the page shows at rest on now), for day 0 while moving: [MoonTimeline.lookAt]'s `now`; and
     * (11 December 2026) the sky's turn every other moment is drawn in ([seen]).
     */
    fun nowIs(s: com.noor.prayer.astro.MoonState) {
        if (nowOf === s) return
        nowKey = FloatArray(MoonTimeline.KEY).also { MoonTimeline.keyOf(s, it) }; nowOf = s
        north = MoonTimeline.northOf(s).toFloat()
    }
    private var nowKey: FloatArray? = null
    private var nowOf: com.noor.prayer.astro.MoonState? = null
    /** Where the celestial north stands on the disc in the sky every moment is drawn in ([MoonTimeline.northOf]): now's. */
    private var north: Float? = null

    /**
     * (11 December 2026) [s] (a stop's Moon) as the page draws it: in the sky's turn of now ([MoonTimeline.turned]), as
     * the moving Moon is ([MoonTimeline.lookAt]), so nothing turns when it comes to rest. Its phase, lit side against the
     * sky's north, axis and libration are its own: only the sky's daily turn is now's (the owner: the Moon "flipping up and
     * down and left and right" from one day to the next). Now itself is exactly as seen.
     */
    fun seen(s: com.noor.prayer.astro.MoonState): com.noor.prayer.astro.MoonState {
        val n = north ?: timeline?.anchorNorth ?: return s
        return MoonTimeline.turned(s, n.toDouble())
    }

    /** A fling: it rests on [target] (days, a stop), starting at [velocity] (days a second) and slowing exponentially by [friction] (Compose's `exponentialDecay`: by e every 1 / (4.2 × friction) s). */
    class Fling(val target: Float, val velocity: Float, val friction: Float)

    companion object {
        /** Below this speed (px a second) a lift is not a fling: the thumb glides to the nearest stop. */
        const val FLING_MIN_PX = 50f

        /**
         * (11 December 2026, review) A fling at v dp a second runs on v² / [GLIDE_K] dp of the drag (an exponential slowing
         * whose time, v / [GLIDE_K] s, grows with the speed): 76 dp/s about 3 dp, 450 dp/s about 100 dp (4 days), 1 100
         * dp/s about 600 dp (25 days).
         */
        const val GLIDE_K = 2000f
        /** The time (s) in which a fling at [velocity] (days a second) slows by e: [GLIDE_K] in the drag's own dp. */
        fun glideTau(velocity: Float): Float = abs(velocity) * MOON_DRAG_DP_PER_DAY / GLIDE_K
        /** The strongest and the weakest slowing a fling is given to end on its stop (s for the speed to fall by e). */
        private const val TAU_MIN = 0.06f
        private const val TAU_MAX = 1.2f

        /**
         * (11 December 2026) Where a finger lifted at [from] (days) moving at [velocity] (days a second) comes to rest, and
         * how: on the stop nearest where an exponential slowing of [glideTau] would end, starting at the finger's own
         * speed, the slowing made as much stronger or weaker as it takes to end there exactly (within [TAU_MIN]..[TAU_MAX]
         * of a second; beyond that the start is made slower or faster). Null when the stop is not ahead (the nearest stop
         * is behind the finger, or where it is): a spring takes it there.
         */
        fun planFling(from: Float, velocity: Float, t: MoonTimeline): Fling? {
            val limit = t.days.toFloat()
            if (velocity == 0f || velocity.isNaN()) return null
            val natural = from + velocity * glideTau(velocity)
            val target = t.stopAt(natural.toDouble()).position.toFloat().coerceIn(-limit, limit)
            val dist = target - from
            if (abs(dist) < 0.02f || (dist > 0f) != (velocity > 0f)) return null
            // Exponential slowing: it goes on velocity × tau; tau = dist / velocity to end on the stop.
            val tau = (dist / velocity).coerceIn(TAU_MIN, TAU_MAX)
            return Fling(target, dist / tau, 1f / (4.2f * tau))
        }

        /** The initial speed (px a second, signed like [distance]) at which [decay] comes to rest [distance] px on. */
        fun velocityFor(decay: DecayAnimationSpec<Float>, distance: Float): Float {
            val d = abs(distance)
            var lo = 0f; var hi = 1000f
            while (abs(decay.calculateTargetValue(0f, hi)) < d && hi < 1e7f) hi *= 2f
            repeat(40) {
                val m = (lo + hi) / 2f
                if (abs(decay.calculateTargetValue(0f, m)) < d) lo = m else hi = m
            }
            return if (distance >= 0f) hi else -hi
        }
    }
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
/**
 * How far a finger drags the Moon for a day (it follows the finger one to one). (11 December 2026, review: 14 dp a day
 * made a short, slow drag of 114 dp eight days: too coarse for a small, precise move; flings carry the long ones.)
 */
internal const val MOON_DRAG_DP_PER_DAY = 24f

/**
 * Horizontal drags on the large Moon move [travel] (the thumb follows the finger: to the right is later in a
 * left-to-right language, earlier in Arabic, as the scrubber under it). Vertical movement is left to the page's scroll.
 * (December 2026) Let go while moving, the month runs on as a fling and settles on a stop ([MoonTravel.fling]); a
 * finger that stops before it lifts does not fling (the speed is the finger's at the moment it lifts: every event of the
 * gesture, the lift too, goes to the [VelocityTracker], as Compose's own draggables do).
 */
internal fun Modifier.moonDrag(travel: MoonTravel, rtl: Boolean): Modifier = pointerInput(travel, rtl) {
    val perDay = MOON_DRAG_DP_PER_DAY.dp.toPx()
    val tracker = VelocityTracker()
    coroutineScope {
        // Every event of the first finger, seen before the drag below handles it (a new touch starts afresh).
        launch {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { tracker.addPointerInputChange(it) }
                }
            }
        }
        detectHorizontalDragGestures(
            onDragStart = { travel.start() },
            onDragEnd = {
                val vx = tracker.calculateVelocity().x
                travel.fling((if (rtl) -vx else vx) / perDay, perDay)
            },
            onDragCancel = { travel.end() },
            onHorizontalDrag = { change, dx -> change.consume(); travel.dragBy((if (rtl) -dx else dx) / perDay) },
        )
    }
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
    val days = timeline?.days ?: MoonTimeline.PAGE_DAYS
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
                    fun daysAt(x: Float): Float = ScrubGeometry.daysAt(x, size.width.toFloat(), e, travel.timeline?.days ?: MoonTimeline.PAGE_DAYS, rtl)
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
                    fun daysAt(x: Float): Float = ScrubGeometry.daysAt(x, size.width.toFloat(), e, travel.timeline?.days ?: MoonTimeline.PAGE_DAYS, rtl)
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
            // (The half disc as a wedge from the centre: no Path made for every frame the scrubber is drawn.)
            drawArc(GLYPH_LIT, if (right) -90f else 90f, 180f, useCenter = true, topLeft = Offset(at.x - r, at.y - r), size = Size(2 * r, 2 * r))
        }
    }
    drawCircle(outline, r, at, style = Stroke(1.dp.toPx()))
}

private val GLYPH_DARK = Color(0xFF1B2133)
private val GLYPH_LIT = Color(0xFFF1EBDC)
