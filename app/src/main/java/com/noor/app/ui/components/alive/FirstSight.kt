package com.noor.app.ui.components.alive

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.noor.app.TabBarSpace
import com.noor.app.ui.components.LocalAmbientMotion

/**
 * (The owner, 25 December 2026: "make it more alive") An instrument that sets itself when it first comes into sight: [now] goes
 * from 0 to 1 in [FIRST_SIGHT_MS], once a visit, and stays there. Only what is drawn moves; every figure and word stands
 * from the first frame. With "Remove animations" it is 1 from the start: the finished picture.
 *
 * [now] is read while drawing, never while composing: nothing is laid out or composed again for it.
 */
@Stable
internal class FirstSight(still: Boolean) {
    /** 0 until it is first seen, then to 1. */
    var now by mutableFloatStateOf(if (still) 1f else 0f); private set
    /** Its middle has been on the screen once, over the tab bar. */
    var begun by mutableStateOf(still); private set
    /** It is on the screen (for what goes on living there, and only there). */
    var inSight by mutableStateOf(still); private set
    /** When it last moved over the screen (a finger scrolls the page), as [System.nanoTime]. */
    @Volatile var movedAt = 0L; private set
    /** Some of it is on the screen, its middle not yet. */
    var peeks by mutableStateOf(false); private set
    private var moves = 0

    /** It stands from [top] to [bottom]; the page is seen down to [foot]. */
    internal fun at(top: Int, bottom: Int, foot: Int) {
        movedAt = System.nanoTime(); moves++
        val middle = (top + bottom) / 2
        val seen = foot > 0 && bottom > top && middle in 0..foot
        if (inSight != seen) inSight = seen
        if (seen && !begun) begun = true
        val some = !begun && foot > 0 && bottom > 0 && top < foot
        if (peeks != some) peeks = some
    }
    /**
     * Begins it once the page has come to rest with some of it in sight. (Seen in the drawn film: stopped there, half a compass showed its arrow
     * at the north beside "W 263°", and an empty drop stood beside "19°", for as long as one looked.)
     */
    internal suspend fun atRest() {
        var seen = moves - 1; var since = 0L
        // (Asked at each frame, so that the time counts from the last movement: waiting in steps of [REST_MS] took up to twice as long.)
        while (peeks && !begun) withFrameNanos { t ->
            if (moves != seen) { seen = moves; since = t }
            else if (t - since >= REST_MS * 1_000_000L) { begun = true; peeks = false }
        }
    }
    internal suspend fun run() { if (now < 1f) sweep(FIRST_SIGHT_MS, Settle) { now = it } }
}

/**
 * From 0 to 1 in [ms], told to [to] at each frame, by [LONGEST_STEP] ms a frame at the most. (Filmed on a busy phone: a frame that took half a
 * second swallowed the whole way, and a gauge jumped from nothing to its figure. A way that loses frames now takes longer instead.)
 */
internal suspend fun sweep(ms: Int, easing: Easing, to: suspend (Float) -> Unit) {
    var gone = 0f; var last = 0L
    while (gone < ms) {
        withFrameNanos { t -> if (last != 0L) gone += ((t - last) / 1e6f).coerceIn(0f, LONGEST_STEP); last = t }
        to(if (gone >= ms) 1f else easing.transform(gone / ms))
    }
}

/** Two frames of a screen that draws sixty a second, and a little. */
private const val LONGEST_STEP = 36f

/** All of an entrance together (alive-1225: at most 450 ms, with the two or three frames before it moves). */
internal const val FIRST_SIGHT_MS = 400
/** The page has come to rest: nothing has moved for so long, three frames. (With [FIRST_SIGHT_MS] all stands within half a second.) */
internal const val REST_MS = 50L
/** Quick off the mark, a long soft arrival, no overshoot. */
private val Settle = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)

private val AS_IT_WAS = FirstSight(still = true)

@Composable
internal fun rememberFirstSight(): FirstSight {
    if (com.noor.app.ui.weather.TilesSwitch.old.value) return AS_IT_WAS
    val still = !LocalAmbientMotion.current
    val s = remember(still) { FirstSight(still) }
    LaunchedEffect(s, s.begun) { if (s.begun) s.run() }
    LaunchedEffect(s, s.peeks) { if (s.peeks) s.atRest() }
    return s
}

/** Marks what [s] waits to see. It gets a layer of its own: while it moves, only it is drawn again, not the page around it. */
@Composable
internal fun Modifier.firstSight(s: FirstSight): Modifier {
    if (s === AS_IT_WAS) return this
    val view = LocalView.current
    // (Behind the tab bar it is not seen: it would have set itself before it came out.)
    val bar = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this) + TabBarSpace.roundToPx() }
    return this.onGloballyPositioned { c -> val y = c.positionInWindow().y.toInt(); s.at(y, y + c.size.height, view.rootView.height - bar) }.graphicsLayer()
}

/** The part of [p] that belongs to the [i]th of [n] things that follow one another, each taking [each] of the whole. */
internal fun turnOf(p: Float, i: Int, n: Int, each: Float = 0.55f): Float {
    if (p >= 1f) return 1f
    val from = if (n <= 1) 0f else (1f - each) * i / (n - 1)
    return ((p - from) / each).coerceIn(0f, 1f)
}
