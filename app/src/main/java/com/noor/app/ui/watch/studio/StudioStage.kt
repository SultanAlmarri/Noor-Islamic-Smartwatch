package com.noor.app.ui.watch.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.Slot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/** How strongly the places show when nothing may move (animations off, tests): there, and quiet. */
private const val PLACES_AT_REST = 0.5f

/**
 * The watch one edits on (0.33): the face as the watch draws it, and over it the places that can hold something.
 *
 * The owner, of 0.32's editor: "not really intuitive ... see what's easy for humans to use". There the face was a small
 * picture in a corner and a line of grey text said what to do with it. Here the face is the editor and shows it:
 * - **The places show themselves.** When the editor opens, and at every touch, each place is outlined softly, the free
 *   ones with a plus; a moment later the outlines fade and the face is itself again (the free places keep a faint plus).
 *   With the phone's animations off they stay, quietly, so nothing is said by motion alone.
 * - **A tap** on a place opens what goes there ([onTap]).
 * - **A drag** moves what is under the finger to another place, and the two swap ([onMove]): the piece of the face lifts
 *   (it grows a little and casts a shadow, a tick under the finger), follows the finger, each place it passes lights
 *   (a tick each), and on release it settles into the place with a spring (a firmer tick). Touch and hold lifts it too,
 *   for a hand that cannot start a drag at once. Without a drag at all: every place's row under the watch has "Move to".
 *
 * The lifted piece is the face's own picture of that place, cut out: nothing is drawn a second way, so it cannot look
 * different from what the watch will show. [editing] off (the gallery, always-on): the face alone.
 */
@Composable
internal fun StudioStage(
    design: FaceDesign, config: WatchConfig?, ambient: Boolean, selected: Slot?, editing: Boolean,
    onTap: (Slot?) -> Unit, onMove: (Slot, Slot) -> Unit, modifier: Modifier = Modifier,
    deviceArabic: Boolean = false, description: String? = null, clock: ZonedDateTime? = null,
) {
    val accent = NoorTheme.colors.gold
    val motion = LocalAmbientMotion.current
    androidx.compose.runtime.SideEffect { StudioPerf.stage++ }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(design)
    val tap by rememberUpdatedState(onTap)
    val move by rememberUpdatedState(onMove)
    val scope = rememberCoroutineScope()
    // The drag: where it started, the place under the finger, how far the finger has gone, how far the piece has lifted.
    var from by remember { mutableStateOf<Slot?>(null) }
    var over by remember { mutableStateOf<Slot?>(null) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val lift = remember { Animatable(0f) }
    // The places' outlines: 1 shown, 0 faded away.
    val places = remember { Animatable(0f) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(editing, touches, motion) {
        when {
            !editing -> places.snapTo(0f)
            !motion -> places.snapTo(PLACES_AT_REST)
            else -> { places.animateTo(1f, tween(160)); delay(1500); places.animateTo(0f, tween(900)) }
        }
    }
    BoxWithConstraints(modifier.aspectRatio(1f).clip(CircleShape).background(Color.Black)) {
        val w = constraints.maxWidth
        FaceCanvas(design, config, ambient, Modifier.fillMaxSize(), clock = clock, deviceArabic = deviceArabic, description = description)
        if (!editing) return@BoxWithConstraints
        // (0.37 bug hunt) The width now: the touches are read by one gesture loop for as long as the page is open, and
        // the picture's size changes when the phone is turned. Until 0.36 the loop kept the first size, and after a turn
        // a touch on one place opened its neighbour.
        val side by rememberUpdatedState(w)
        fun slotAt(o: Offset): Slot? = (side / 2f).let { r -> FaceGeometry.slotAt((o.x - r) / r, (o.y - r) / r, current) }
        fun centre(s: Slot): Offset = FaceGeometry.extent(s, current).let { Offset(side / 2f * (1f + it.cx), side / 2f * (1f + it.cy)) }

        /** The piece comes down: into [to] (the two places swap) or back where it was. */
        fun drop(a: Slot, to: Slot?) {
            scope.launch {
                val target = if (to != null && to != a) centre(to) - centre(a) else Offset.Zero
                if (to != null && to != a) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                if (motion) animate(Offset.VectorConverter, offset, target, animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f)) { v, _ -> offset = v }
                if (to != null && to != a) {
                    val before = current
                    move(a, to)
                    // (The piece stays until the face itself shows the change: no frame with neither.)
                    withTimeoutOrNull(400) { snapshotFlow { current }.first { it != before } }
                }
                lift.snapTo(0f); from = null; over = null; offset = Offset.Zero
            }
        }

        val boxes = remember(design) { outlineBoxes(design) }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (from != null) return@awaitEachGesture // (a piece is still settling)
                    touches++
                    val start = slotAt(down.position)
                    var held = false
                    val moved = try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) { awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } }
                    } catch (e: PointerEventTimeoutCancellationException) { held = true; null }
                    // Let go before it moved or was held: a tap.
                    if (moved == null && !held) { tap(start); return@awaitEachGesture }
                    if (start == null || current.at(start) == null) {
                        // Nothing here to lift: held and let go is still a tap; a drag over an empty place does nothing.
                        val up = drag(down.id) { it.consume() }
                        if (held && up) tap(start)
                        return@awaitEachGesture
                    }
                    from = start; over = start; offset = (moved?.position ?: down.position) - down.position
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch { if (motion) lift.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 480f)) else lift.snapTo(1f) }
                    val finished = drag(down.id) { change ->
                        change.consume()
                        offset = change.position - down.position
                        val s = slotAt(change.position) ?: start
                        if (s != over) { over = s; haptics.feel(Feel.TICK) }
                    }
                    drop(start, if (finished) over else null)
                }
            },
        ) {
            val a = from
            val v = places.value
            val up = lift.value
            for (s in Slot.entries) {
                val has = design.at(s) != null
                val b = boxes[s] ?: (if (has) FaceGeometry.extent(s, design) else FaceGeometry.box(s, design))
                when {
                    a != null && s == over && s != a -> outline(s, b, accent, 1f, filled = 0.2f)
                    a != null && s == a -> outline(s, b, Color.White, 0.5f * up, dashed = true, scrim = 0.62f * up)
                    a != null -> outline(s, b, Color.White, 0.3f * up, dashed = true)
                    s == selected -> outline(s, b, accent, 1f, filled = 0.12f)
                    has -> if (v > 0f) outline(s, b, Color.White, 0.34f * v)
                    // A free place shows where it is free; one under another's element (left and right under a wide
                    // centre) is reached from the list instead, so nothing is drawn over the time.
                    s in boxes -> outline(s, b, Color.White, 0.2f + 0.3f * v, dashed = true, plus = true)
                }
            }
        }

        // The lifted piece: this place of the face's own picture, under the finger.
        val a = from
        if (a != null) {
            val box = FaceGeometry.extent(a, design)
            val left = (w / 2f + box.left * w / 2f).roundToInt(); val top = (w / 2f + box.top * w / 2f).roundToInt()
            val bw = (box.hw * w).roundToInt().coerceAtLeast(1); val bh = (box.hh * w).roundToInt().coerceAtLeast(1)
            val shape = RoundedCornerShape(if (a.small) 50 else 28)
            Box(
                Modifier.layout { m, c -> val p = m.measure(Constraints.fixed(bw, bh)); layout(c.maxWidth, c.maxHeight) { p.place(left, top) } }
                    .graphicsLayer {
                        translationX = offset.x; translationY = offset.y
                        val k = 1f + 0.1f * lift.value; scaleX = k; scaleY = k
                        shadowElevation = 14.dp.toPx() * lift.value; this.shape = shape; clip = true
                    }
                    .background(Color.Black).border(1.5.dp, accent, shape),
            ) {
                FaceCanvas(design, config, ambient, Modifier.layout { m, c ->
                    val p = m.measure(Constraints.fixed(w, w)); layout(c.maxWidth, c.maxHeight) { p.place(-left, -top) }
                }, clock = clock, deviceArabic = deviceArabic)
            }
        }
    }
}

private fun overlaps(a: FaceGeometry.Box, b: FaceGeometry.Box) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

/** Room left round what a place holds, sideways (its words reach the ends of its box), in the face's radius. */
private const val OUTLINE_PAD_X = 0.05f
/**
 * 0.37: half a side place's outline. It is drawn round the middle of what the place holds and holds all of it; where that
 * leaves the middle's outline less than [OUTLINE_GAP], the middle's gives way. Until 0.36 the side's inner edge was moved
 * in alone: the ring stood off the word's middle, and "Minhad" ran out of it on the right.
 */
internal const val SIDE_RING = 0.19f
/** The least space between two places' outlines, in the face's radius. */
internal const val OUTLINE_GAP = 0.05f

/**
 * Where each place's outline is drawn (0.33's review, `91_studio_customise_en`: "the outlines of the date, Hijri date and
 * time slots overlap each other, and the Hijri text touches its outline"): the places that show (what holds something,
 * by what it covers; a free place that nothing covers), each widened a little at its sides, and then any two that come
 * closer than [OUTLINE_GAP] moved apart at the middle of the space between them, along the way they meet (one above the
 * other: their facing edges; side by side: theirs). In the face's own units (the centre 0, the edge 1).
 */
internal fun outlineBoxes(d: FaceDesign): Map<Slot, FaceGeometry.Box> {
    val shown = Slot.entries.filter { s ->
        d.at(s) != null || Slot.entries.none { o -> o != s && d.at(o) != null && overlaps(FaceGeometry.box(s, d), FaceGeometry.extent(o, d)) }
    }
    // left, top, right, bottom
    val r = shown.associateWith { s ->
        val b = outlineBase(s, d, shown)
        if (s.small) floatArrayOf(b.cx - SIDE_RING, b.top, b.cx + SIDE_RING, b.bottom)
        else floatArrayOf(b.left - OUTLINE_PAD_X, b.top, b.right + OUTLINE_PAD_X, b.bottom)
    }
    for (i in shown.indices) for (j in i + 1 until shown.size) {
        val a = r.getValue(shown[i]); val b = r.getValue(shown[j])
        val ox = minOf(a[2], b[2]) - maxOf(a[0], b[0]); val oy = minOf(a[3], b[3]) - maxOf(a[1], b[1])
        if (ox <= -OUTLINE_GAP || oy <= -OUTLINE_GAP) continue
        if (ox < oy) {
            // Side by side: their facing sides.
            val (l, rr) = if (a[0] + a[2] < b[0] + b[2]) a to b else b to a
            val still = shown[i].small != shown[j].small
            if (still && (if (l === a) shown[i] else shown[j]).small) { rr[0] = maxOf(rr[0], l[2] + OUTLINE_GAP); continue }
            if (still) { l[2] = minOf(l[2], rr[0] - OUTLINE_GAP); continue }
            val mid = (l[2] + rr[0]) / 2f
            l[2] = minOf(l[2], mid - OUTLINE_GAP / 2f); rr[0] = maxOf(rr[0], mid + OUTLINE_GAP / 2f)
        } else {
            val (t, bb) = if (a[1] + a[3] < b[1] + b[3]) a to b else b to a
            val mid = (t[3] + bb[1]) / 2f
            t[3] = minOf(t[3], mid - OUTLINE_GAP / 2f); bb[1] = maxOf(bb[1], mid + OUTLINE_GAP / 2f)
        }
    }
    // (A side's ring stays round its middle: what one neighbour takes above, it gives up below as well.)
    for (s in shown) if (s.small) r.getValue(s).let { v ->
        val cy = FaceGeometry.box(s, d).cy; val hh = minOf(cy - v[1], v[3] - cy)
        v[1] = cy - hh; v[3] = cy + hh
    }
    return r.mapValues { (_, v) -> FaceGeometry.Box((v[0] + v[2]) / 2f, (v[1] + v[3]) / 2f, (v[2] - v[0]) / 2f, (v[3] - v[1]) / 2f) }
}

/**
 * What a place's outline is drawn round, before it is padded and kept apart from the others: what it holds, by what it
 * covers; a free place, by its box. A free middle with a free side shown beside it is drawn narrow, between the sides,
 * as a touch finds it there (the sides win a touch over the middle: `FaceGeometry.slotAt`), not as three dashed boxes
 * laid over each other (0.33's review: a free face, or Classic's, showed the middle across both sides).
 */
internal fun outlineBase(s: Slot, d: FaceDesign, shown: Collection<Slot>): FaceGeometry.Box = when {
    d.at(s) != null -> FaceGeometry.extent(s, d)
    s == Slot.CENTER && (Slot.LEFT in shown || Slot.RIGHT in shown) ->
        FaceGeometry.box(Slot.CENTER, d.with(if (Slot.LEFT in shown) Slot.LEFT else Slot.RIGHT, com.noor.prayer.face.Placement(com.noor.prayer.face.Element.BATTERY)))
    else -> FaceGeometry.box(s, d)
}

/** A place's outline on the face, round [b]: a soft rounded box, dashed and with a plus when free, filled when it is the one meant. */
private fun DrawScope.outline(
    s: Slot, b: FaceGeometry.Box, color: Color, alpha: Float, dashed: Boolean = false, filled: Float = 0f, plus: Boolean = false, scrim: Float = 0f,
) {
    val w = size.width
    val r = w / 2f
    val left = r + b.left * r; val top = r + b.top * r
    val bw = b.hw * 2f * r; val bh = b.hh * 2f * r
    val corner = CornerRadius(if (s.small) minOf(bw, bh) / 2f else minOf(bh * 0.45f, w * 0.06f))
    if (scrim > 0f) drawRoundRect(Color.Black.copy(alpha = scrim), Offset(left, top), Size(bw, bh), corner)
    if (filled > 0f) drawRoundRect(color.copy(alpha = filled), Offset(left, top), Size(bw, bh), corner)
    if (alpha <= 0f) return
    val stroke = Stroke(width = w * 0.006f, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(w * 0.02f, w * 0.014f)) else null)
    drawRoundRect(color.copy(alpha = alpha.coerceAtMost(1f)), Offset(left, top), Size(bw, bh), corner, style = stroke)
    if (plus) {
        val cx = r + b.cx * r; val cy = r + b.cy * r; val k = w * 0.02f
        val ink = color.copy(alpha = (alpha * 1.7f).coerceAtMost(1f))
        drawLine(ink, Offset(cx - k, cy), Offset(cx + k, cy), strokeWidth = w * 0.007f)
        drawLine(ink, Offset(cx, cy - k), Offset(cx, cy + k), strokeWidth = w * 0.007f)
    }
}
