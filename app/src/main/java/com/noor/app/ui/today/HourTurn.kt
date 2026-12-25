package com.noor.app.ui.today

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.NoorMotion
import com.noor.prayer.Prayer
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp

/**
 * (26 December 2026) The hour turns: a prayer enters while Home is open. The lit pane glides from the row of the time that
 * ends to the one that begins and takes on the colour of its sky on the way, and that sky's light passes once down the page,
 * from the horizon over it. Only light moves: names, times, words and signs change at the prayer's own second, as they
 * always did, and nothing waits. (Before Fajr the new day has no lit row yet: there the pane comes up in its place.)
 *
 * The one larger movement of the home screen, five or six times a day; not when the app is opened or taken up later, not for
 * another place or day, and not without Android's animations: there the pane stands at once. It is longer than what a touch
 * may cause, because nobody touched: a finger on the page while it runs ends it at once ([hurry]).
 * At rest nothing of this is drawn (the lit row draws itself).
 */
@Stable
internal class HourTurn(val from: Prayer?, val to: Prayer) {
    private val clock = mutableFloatStateOf(0f)
    var over by mutableStateOf(false); private set

    /** How far the pane has come, 0 the old row .. 1 the new one. Read only while drawing. */
    val pane: Float get() = NoorMotion.Ease.transform((clock.floatValue * MS / PANE_MS).coerceAtMost(1f))
    /** How far the light has come, 0 .. 1. Read only while drawing. */
    val light: Float get() = clock.floatValue

    private var hurried by mutableStateOf(false)
    /** Somebody touched the page: the way that is left is gone in a moment. */
    fun hurry() { hurried = true }

    suspend fun run() {
        try {
            coroutineScope {
                val way = launch { animate(0f, 1f, animationSpec = tween(MS, easing = LinearEasing)) { v, _ -> clock.floatValue = v } }
                val touch = launch {
                    snapshotFlow { hurried }.first { it }; way.cancelAndJoin()
                    animate(clock.floatValue, 1f, animationSpec = tween(HURRY_MS, easing = LinearEasing)) { v, _ -> clock.floatValue = v }
                }
                way.join(); if (!hurried) touch.cancel()
            }
        } finally { over = true }
    }

    companion object {
        const val MS = 1600
        const val PANE_MS = 1100
        const val HURRY_MS = 120
        /** A prayer that began longer ago than this was not seen to begin. */
        val FRESH: Duration = Duration.ofSeconds(3)
    }
}

/** Sees the prayer change, and holds the turn while it runs. */
@Stable
internal class HourTurns {
    var turn by mutableStateOf<HourTurn?>(null); private set
    private var last: Prayer? = null
    private var lastOf: Any? = null

    /**
     * Told at every composition of today's list what is on now: [of] is whose times these are (the day and the place), [began]
     * the prayer's own time. A change to the next row, seen as it happens, begins a turn, in this same composition.
     */
    fun see(current: Prayer?, of: Any, began: Instant?, now: Instant, motion: Boolean): HourTurn? {
        val was = last; val same = lastOf == of
        last = current; lastOf = of
        if (was != current || !same) turn = if (same && motion && current != null && current.ordinal == (was?.ordinal ?: -1) + 1 &&
            began != null && !now.isBefore(began) && Duration.between(began, now) <= HourTurn.FRESH) HourTurn(was, current) else null
        return turn
    }
}

/** A finger anywhere on the page, whatever else it does there, ends the turn. */
internal fun Modifier.hurriesTheHour(turns: HourTurns): Modifier = pointerInput(turns) {
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.changes.any { it.pressed }) turns.turn?.hurry() } }
}

/** The rows' places in the list, kept as they are laid out and asked for only while the hour turns. */
internal class RowPlaces {
    var list: LayoutCoordinates? = null
    val rows = arrayOfNulls<LayoutCoordinates>(Prayer.entries.size)
    fun of(p: Prayer): Rect? {
        val l = list?.takeIf { it.isAttached } ?: return null; val r = rows[p.ordinal]?.takeIf { it.isAttached } ?: return null
        return l.localBoundingBoxOf(r, clipBounds = false)
    }
}

/** The lit pane on its way, behind the rows. */
internal fun Modifier.hourPane(turn: HourTurn?, places: RowPlaces, dark: Boolean): Modifier = if (turn == null || turn.over) this else drawBehind {
    val b = places.of(turn.to) ?: return@drawBehind; val a = turn.from?.let(places::of) ?: b; val k = turn.pane
    val rtl = layoutDirection == LayoutDirection.Rtl; val old = PrayerSkies.of(turn.from ?: turn.to); val new = PrayerSkies.of(turn.to)
    val tint = lerp(old.middle, new.middle, k); val edge = lerp(old.bottom, new.bottom, k)
    if (turn.from == null) return@drawBehind pane(b, tint, edge, dark, rtl, k)
    // (On a wide screen the noon's row and the afternoon's stand in two columns: there the light goes out in the one and up in the other.)
    if (abs(a.left - b.left) < 1f) pane(lerp(a, b, k), tint, edge, dark, rtl, 1f)
    else { pane(a, tint, edge, dark, rtl, 1f - k); pane(b, tint, edge, dark, rtl, k) }
}

/** As the lit row draws itself (TimelineRow): strongest where the disc is. */
private fun DrawScope.pane(r: Rect, tint: Color, edge: Color, dark: Boolean, rtl: Boolean, share: Float) {
    fun across(from: Color, to: Color) = Brush.horizontalGradient(if (rtl) listOf(to, from) else listOf(from, to), r.left, r.right)
    val lit = LitRow.alpha(dark) * share; val round = 20.dp.toPx(); val w = 0.75.dp.toPx()
    drawRoundRect(across(tint.copy(alpha = lit), tint.copy(alpha = lit * 0.4f)), r.topLeft, r.size, CornerRadius(round))
    drawRoundRect(across(edge.copy(alpha = 0.35f * share), edge.copy(alpha = 0.14f * share)), r.topLeft + Offset(w / 2, w / 2), Size(r.width - w, r.height - w), CornerRadius(round - w / 2), style = Stroke(w))
}

/** The light of the hour that begins, passing once down the page: a soft band the colour of its horizon. */
internal fun Modifier.hourLight(turns: HourTurns, dark: Boolean): Modifier = drawBehind {
    val turn = turns.turn?.takeIf { !it.over } ?: return@drawBehind
    val colour = HourLight.colour(turn.to, dark); val soft = 72.dp.toPx() / size.height
    val stops = Array(HourLight.STOPS + 1) { i -> val y = i / HourLight.STOPS.toFloat(); y to colour.copy(alpha = HourLight.alpha(turn.light, y, dark, soft)) }
    // (Wider than the times' own column: on a wide screen it goes to the screen's sides, and has no edge there.)
    drawRect(Brush.verticalGradient(*stops), Offset(-size.width, 0f), Size(size.width * 3, size.height))
}

internal object HourLight {
    const val STOPS = 24
    /** By night the horizon's own colour; on the light page nearly white, which only makes the words on it plainer. */
    fun colour(p: Prayer, dark: Boolean): Color = PrayerSkies.of(p).bottom.let { if (dark) it else lerp(it, Color.White, 0.9f) }
    /** At [y] of the page's height (0 under the horizon, 1 its foot), [t] of the way. Nothing at the page's two ends ([soft] of it). */
    fun alpha(t: Float, y: Float, dark: Boolean, soft: Float): Float {
        fun smooth(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
        val at = -0.15f + 1.2f * t; val d = (y - at) / 0.20f
        return (if (dark) 0.13f else 0.45f) * exp(-d * d) * smooth(0f, 0.12f, t) * smooth(1f, 0.75f, t) * smooth(0f, soft, y) * smooth(1f, 1f - soft, y)
    }
}
