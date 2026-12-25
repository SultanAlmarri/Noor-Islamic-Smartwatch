package com.noor.wear.ui

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect

/**
 * 0.38: what moves in the watch's app, and when:
 * - the ring draws itself to now when the app is opened.
 * Each ends by itself; at rest nothing is drawn again. With Android's animations off or the battery saver on ([on] false)
 * every page is finished and still from its first frame.
 */
@Stable
internal class Alive {
    /** Whether anything may move: read again at each opening. */
    var on by mutableStateOf(false)
    /** Counts the openings: the app come to the front, not a page of it come back to. */
    var openings by mutableIntStateOf(0)
    /** The opening whose entrance has been shown already. */
    var shown = 0
}

/** Without [aliveApp] around it (a test, a preview) a page is at rest. */
internal val LocalAlive = staticCompositionLocalOf { Alive() }

/** The app's own [Alive], that follows its openings. */
@Composable
internal fun aliveApp(): Alive {
    val alive = remember { Alive() }
    val context = LocalContext.current
    LifecycleStartEffect(Unit) {
        alive.on = ValueAnimator.areAnimatorsEnabled() && context.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true
        alive.openings++
        onStopOrDispose { }
    }
    return alive
}

/** Quick away, slow to its place; no bounce. */
internal val Settle = CubicBezierEasing(0.16f, 0.84f, 0.28f, 1f)

/** 0 to 1 once at each opening of the app, in [ms] (1 at rest). Read it while drawing, not while composing. */
@Composable
internal fun rememberEntrance(ms: Int = 400): Animatable<Float, *> {
    val alive = LocalAlive.current
    val entrance = remember { Animatable(if (alive.on && alive.shown != alive.openings) 0f else 1f) }
    LaunchedEffect(alive.openings) {
        if (!alive.on || alive.shown == alive.openings) { entrance.snapTo(1f); return@LaunchedEffect }
        alive.shown = alive.openings
        entrance.snapTo(0f)
        // (The first picture stands before anything moves: a start still at work would swallow the movement.)
        withFrameNanos { }; withFrameNanos { }
        entrance.animateTo(1f, tween(ms, easing = Settle))
    }
    return entrance
}
