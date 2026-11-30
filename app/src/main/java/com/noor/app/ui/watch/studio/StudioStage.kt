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

/** How strongly the places show when nothing may move (animations off, tests): there, and quiet. */
private const val PLACES_AT_REST = 0.6f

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
        fun slotAt(o: Offset): Slot? = FaceGeometry.slotAt((o.x - w / 2f) / (w / 2f), (o.y - w / 2f) / (w / 2f), current)
        fun centre(s: Slot): Offset = FaceGeometry.extent(s, current).let { Offset(w / 2f + it.cx * w / 2f, w / 2f + it.cy * w / 2f) }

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
                        if (s != over) { over = s; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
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
                when {
                    a != null && s == over && s != a -> outline(s, design, accent, 1f, filled = 0.2f)
                    a != null && s == a -> outline(s, design, Color.White, 0.5f * up, dashed = true, scrim = 0.62f * up)
                    a != null -> outline(s, design, Color.White, 0.3f * up, dashed = true)
                    s == selected -> outline(s, design, accent, 1f, filled = 0.12f)
                    has -> if (v > 0f) outline(s, design, Color.White, 0.34f * v)
                    // A free place shows where it is free; one under another's element (left and right under a wide
                    // centre) is reached from the list instead, so nothing is drawn over the time.
                    Slot.entries.none { o -> o != s && design.at(o) != null && overlaps(FaceGeometry.box(s, design), FaceGeometry.extent(o, design)) } ->
                        outline(s, design, Color.White, 0.2f + 0.3f * v, dashed = true, plus = true)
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

/** A place's outline on the face: a soft rounded box, dashed and with a plus when free, filled when it is the one meant. */
private fun DrawScope.outline(
    s: Slot, d: FaceDesign, color: Color, alpha: Float, dashed: Boolean = false, filled: Float = 0f, plus: Boolean = false, scrim: Float = 0f,
) {
    val w = size.width
    val r = w / 2f
    val b = if (filled > 0f || scrim > 0f) FaceGeometry.extent(s, d) else FaceGeometry.box(s, d)
    val left = r + b.left * r; val top = r + b.top * r
    val bw = b.hw * 2f * r; val bh = b.hh * 2f * r
    val corner = CornerRadius(if (s.small) minOf(bw, bh) / 2f else minOf(bh * 0.35f, w * 0.06f))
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
