package com.noor.app.ui.components.alive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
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
    private val p = Animatable(if (still) 1f else 0f)
    /** Its middle has been on the screen once. */
    var begun by mutableStateOf(still); private set
    /** It is on the screen (for what goes on living there, and only there). */
    var inSight by mutableStateOf(still); private set
    /** When it last moved over the screen (a finger scrolls the page), as [System.nanoTime]. */
    @Volatile var movedAt = 0L; private set
    val now: Float get() = p.value

    internal fun at(top: Int, bottom: Int, window: Int) {
        movedAt = System.nanoTime()
        val middle = (top + bottom) / 2
        val seen = window > 0 && bottom > top && middle in 0..window
        if (inSight != seen) inSight = seen
        if (seen && !begun) begun = true
    }
    internal suspend fun run() { if (p.value < 1f) p.animateTo(1f, tween(FIRST_SIGHT_MS, easing = Settle)) }
}

/** All of an entrance together (alive-1225: at most 450 ms, with the two or three frames before it moves). */
internal const val FIRST_SIGHT_MS = 400
/** Quick off the mark, a long soft arrival, no overshoot. */
private val Settle = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)

@Composable
internal fun rememberFirstSight(): FirstSight {
    val still = !LocalAmbientMotion.current
    val s = remember(still) { FirstSight(still) }
    LaunchedEffect(s, s.begun) { if (s.begun) s.run() }
    return s
}

/** Marks what [s] waits to see. */
@Composable
internal fun Modifier.firstSight(s: FirstSight): Modifier {
    val view = LocalView.current
    return this.onGloballyPositioned { c -> val y = c.positionInWindow().y.toInt(); s.at(y, y + c.size.height, view.rootView.height) }
}

/** The part of [p] that belongs to the [i]th of [n] things that follow one another, each taking [each] of the whole. */
internal fun turnOf(p: Float, i: Int, n: Int, each: Float = 0.55f): Float {
    if (p >= 1f) return 1f
    val from = if (n <= 1) 0f else (1f - each) * i / (n - 1)
    return ((p - from) / each).coerceIn(0f, 1f)
}
