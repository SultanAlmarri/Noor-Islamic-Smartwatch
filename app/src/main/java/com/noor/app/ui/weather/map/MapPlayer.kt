package com.noor.app.ui.weather.map

import kotlin.math.pow

/*
 * (Map round 17, the owner, 11 December 2026: "the player, in the weather map ... It's horrible ... so choppy, it's not
 * smooth one bit. It doesn't even make much sense ... There's some weird golden dots on the line ... Think of something
 * actually good.") How the map moves through time, as the best weather maps do it (Apple Weather's map, Windy, Zoom Earth,
 * RainViewer, MyRadar): the moment is a continuous position along the time bar, not a jump from step to step. While a
 * finger drags the bar or Play runs, the map shows the two pictures either side of that position, the nearer the
 * stronger ([Crossfade]); Play moves the position at a steady rate, resting on each picture and then gliding into the
 * next ([PlayClock]), round and round, with a longer rest at the end of the loop.
 */

/**
 * Two pictures drawn one over the other, cross-faded so that together they always cover the map as much as one picture
 * alone: with a plain cross-fade (one at 1 − s, the other at s) the map shows through in the middle of every change, a
 * flicker at each step of Play. Here, for one picture's opacity [opacity] (O), the first is drawn at 1 − (1 − O)^(1 − s)
 * and the second at 1 − (1 − O)^s: whatever [s], what shows through both is (1 − O), as through one.
 */
internal object Crossfade {
    /** The opacities of the picture left (`first`) and the picture coming (`second`), [s] of the way (0 to 1). */
    fun weights(s: Float, opacity: Float): Pair<Float, Float> {
        val t = s.coerceIn(0f, 1f)
        if (t <= 0f) return opacity to 0f
        if (t >= 1f) return 0f to opacity
        val q = 1.0 - opacity.coerceIn(0f, 0.999f)
        return (1.0 - q.pow(1.0 - t)).toFloat() to (1.0 - q.pow(t.toDouble())).toFloat()
    }

    /** How much of the map two pictures at [a] and [b] cover together. */
    fun cover(a: Float, b: Float): Float = 1f - (1f - a) * (1f - b)
}

/**
 * Play's clock: a loop of [n] pictures, each shown for [stepMs] — resting for [rest] of it, then gliding into the next
 * for the rest (an eased cross-fade) — and the last for [endRestMs] longer before gliding back to the first. A steady
 * rate, worked out from the time since Play began, never from how long the last frame took: a slow frame is skipped, the
 * pictures never fall behind.
 */
internal class PlayClock(val stepMs: Long, val rest: Float = 0.45f, val endRestMs: Long = 1_100L) {
    /** How long one turn of a loop of [n] pictures takes. */
    fun loopMs(n: Int): Long = if (n <= 1) stepMs else n * stepMs + endRestMs

    /** Where in the loop [ms] after its first picture: the picture shown ([Pair.first]) and how far it has glided into the next. */
    fun at(ms: Long, n: Int): Pair<Int, Float> {
        if (n <= 1) return 0 to 0f
        val t = Math.floorMod(ms, loopMs(n))
        val k = (t / stepMs).toInt().coerceAtMost(n - 1)
        val dur = if (k < n - 1) stepMs else stepMs + endRestMs
        val glide = (stepMs * (1f - rest)).toLong().coerceAtLeast(1L)
        val within = t - k * stepMs
        val x = ((within - (dur - glide)).toFloat() / glide).coerceIn(0f, 1f)
        return k to x * x * (3f - 2f * x)
    }

    /** The time into the loop at which picture [k] begins (Play starts there, from the moment shown). */
    fun startOf(k: Int): Long = k * stepMs
}

/** A position between two steps of the time bar: steps [a] and [b] ([b] = [a] at a step) and how far from [a] to [b]. */
internal class Between(val a: Int, val b: Int, val s: Float) {
    /** The step nearer the position. */
    val nearest get() = if (s < 0.5f) a else b
    override fun toString() = "Between($a, $b, $s)"
}

/**
 * The pictures Play loops through on [timeline] from step [i]: in the part [i] is in ([MapTimeline.part]), every picture
 * seen; in the forecast, [count] steps [every] hours apart from the part's start (an hour apart for rain, which moves fast;
 * three hours for the rest, two days in 16 pictures, as Windy's three-hour steps): few enough to be all on the phone
 * before Play starts, so that it never waits for one.
 */
internal fun MapTimeline.loop(i: Int, every: Int, count: Int = PLAY_FRAMES): List<Int> {
    val p = part(i)
    if (steps[i].seen) return p.toList()
    return (p.first..p.last step every.coerceAtLeast(1)).take(count)
}

/** The hours between pictures of Play on the forecast of [layer]: rain an hour (it moves fast), the rest three. */
internal fun playEvery(layer: MapLayer): Int = if (layer == MapLayer.RAIN) 1 else 3

/** Pictures in a loop of the forecast. */
internal const val PLAY_FRAMES = 16
