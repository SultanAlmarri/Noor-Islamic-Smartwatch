package com.noor.app.ui.weather.map

import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.abs

/**
 * (Map round 14, the owner, 10 December 2026: "I hate how it just keeps swapping between satellite view and the whatever
 * other view we have randomly") The weather map's time, and which picture each moment shows. One model, kept the way the
 * radar apps keep it (RainViewer: "replay data from the past ... or preview the next 2 hours of forecast"; Zoom Earth keeps
 * "Live Maps" apart from "Forecast Maps"):
 *
 * - The time bar is a row of **steps**. Before "Now": the pictures **seen** (radar or satellite), on the layers that have
 *   them (rain where a source may be used there, clouds), each at the time it was taken. From "Now" on: the **forecast**,
 *   every whole hour to its end.
 * - **Now** is the latest picture seen where the layer has pictures seen, else the forecast at this minute. It is marked on
 *   the bar; the part before it is tinted and named after what took the pictures, the part after it is named Forecast.
 * - A step always shows the same picture: a seen step its own picture, a forecast step the forecast for its hour. Nothing
 *   else decides it: not the zoom, not a move of the map, not a picture arriving, not a new grid of the forecast (the moment
 *   chosen is kept as a time, not as a place on one grid's hours).
 * - The moment changes only when the user changes it (a touch on the bar, Play, Now, another layer). Play loops the part
 *   the moment is in, the pictures seen or the forecast ([next]): it never runs from one into the other.
 * - On a layer that may have pictures seen, the map shows nothing for Now until they have come or failed to come (a few
 *   seconds at most; WeatherMapScreen): so the picture never turns from the forecast into the satellite's by itself.
 * - Another layer keeps the moment where it can: the same forecast hour; a moment in the past becomes Now ([indexOf]).
 *
 * [seen]: the times of the pictures seen (epoch seconds; empty on a layer without them); [now]: the moment the map opened;
 * [forecastEnd]: the forecast's last hour.
 */
class MapTimeline(seen: List<Long>, val now: Long, forecastEnd: Long) {
    class Step(val time: Long, val seen: Boolean)

    val steps: List<Step>
    /** The step called Now. */
    val nowIndex: Int
    /** The number of seen steps (they come first). */
    val seenCount: Int

    init {
        val s = seen.filter { it <= now }.distinct().sorted()
        val out = ArrayList<Step>(s.size + 50)
        s.forEach { out += Step(it, true) }
        if (s.isEmpty()) out += Step(now, false)
        var h = (now / 3600 + 1) * 3600
        while (h <= forecastEnd) { out += Step(h, false); h += 3600 }
        steps = out
        seenCount = s.size
        nowIndex = if (s.isEmpty()) 0 else s.size - 1
    }

    val hasSeen get() = seenCount > 0
    val last get() = steps.size - 1

    /** The steps of the part [i] is in: the pictures seen, or the forecast (Now included where nothing was seen). */
    fun part(i: Int): IntRange = if (steps[i].seen) 0 until seenCount else seenCount..last

    /** The step Play goes to after [i]: the next in its part, from its last back to its first. */
    fun next(i: Int): Int { val p = part(i); return if (i >= p.last) p.first else i + 1 }

    /**
     * The step that shows the moment [time] (null: Now). A seen moment shows its own picture, or the latest seen before
     * it; a moment in the past with no picture seen is Now; a moment ahead is the nearest forecast hour.
     */
    fun indexOf(time: Long?): Int {
        if (time == null) return nowIndex
        val exact = steps.indexOfFirst { it.time == time }
        if (exact >= 0) return exact
        if (time <= steps[nowIndex].time) {
            if (!hasSeen) return nowIndex
            return steps.indexOfLast { it.seen && it.time <= time }.coerceAtLeast(0)
        }
        var best = nowIndex
        for (i in seenCount..last) if (abs(steps[i].time - time) < abs(steps[best].time - time)) best = i
        return best
    }

    /**
     * Where along the bar (0 to 1) a moment stands: the seen part in proportion to its time but at least [MIN_SEEN] of the
     * bar (two hours of pictures among two days were too thin to touch), the forecast in proportion to its.
     */
    fun fractionOf(time: Long): Float {
        val start = steps.first().time; val nowT = steps[nowIndex].time; val end = steps.last().time
        val seenShare = seenShare()
        return if (time <= nowT) {
            if (nowT == start) 0f else seenShare * ((time - start).toFloat() / (nowT - start)).coerceIn(0f, 1f)
        } else if (end == nowT) 1f else seenShare + (1f - seenShare) * ((time - nowT).toFloat() / (end - nowT)).coerceIn(0f, 1f)
    }

    fun fraction(i: Int): Float = fractionOf(steps[i].time)

    /** The share of the bar the pictures seen take. */
    fun seenShare(): Float {
        if (seenCount < 2) return 0f
        val start = steps.first().time; val nowT = steps[nowIndex].time; val end = steps.last().time
        if (end <= start) return 1f
        return maxOf(MIN_SEEN, (nowT - start).toFloat() / (end - start)).coerceAtMost(0.5f)
    }

    /** The step nearest a point along the bar ([fraction] 0 to 1); within [snapNow] of Now, Now. */
    fun nearest(fraction: Float, snapNow: Float = 0f): Int {
        if (abs(fraction - fraction(nowIndex)) <= snapNow) return nowIndex
        var best = 0; var d = Float.MAX_VALUE
        for (i in steps.indices) { val e = abs(fraction(i) - fraction); if (e < d) { d = e; best = i } }
        return best
    }

    // ---- (Map round 17) The moment as a position between steps: where the thumb is while it moves.

    /** The steps either side of [pos] (a position in steps, between two while Play or a finger moves it). */
    internal fun between(pos: Float): Between {
        val p = pos.coerceIn(0f, last.toFloat())
        val a = p.toInt().coerceAtMost(last)
        if (a >= last) return Between(last, last, 0f)
        return Between(a, a + 1, p - a)
    }

    /** Where along the bar (0 to 1) the position [pos] stands: a step's own place, or between two steps' places. */
    fun fractionAt(pos: Float): Float {
        val b = between(pos)
        return if (b.a == b.b) fraction(b.a) else fraction(b.a) + (fraction(b.b) - fraction(b.a)) * b.s
    }

    /**
     * The position at a point along the bar ([fraction] 0 to 1): between the two steps either side of it, so that a thumb
     * dragged along it moves as smoothly as the finger; within [snapNow] of Now, Now.
     */
    fun positionAt(fraction: Float, snapNow: Float = 0f): Float {
        if (abs(fraction - fraction(nowIndex)) <= snapNow) return nowIndex.toFloat()
        if (fraction <= fraction(0)) return 0f
        for (i in 0 until last) {
            val a = fraction(i); val b = fraction(i + 1)
            if (fraction <= b) return i + if (b > a) ((fraction - a) / (b - a)).coerceIn(0f, 1f) else 0f
        }
        return last.toFloat()
    }

    companion object {
        const val MIN_SEEN = 0.22f
    }
}

/**
 * The map's "Now" (epoch seconds): the moment it opened, and (night hunt, 25 December 2026) the moment it is looked at
 * again. It was the moment it first opened for as long as the map lived: left open in an app taken up again in the
 * evening, it showed the afternoon's hour and the afternoon's pictures as "Now". While the map is on the screen, Now
 * more than [MAP_NOW_KEPT_S] old (or ahead of a clock set back) is the clock's again; not while Play or a finger moves the
 * moment ([moving]).
 */
@androidx.compose.runtime.Composable
internal fun rememberMapNow(moving: Boolean, clock: () -> Long = { java.time.Instant.now().epochSecond }): Long {
    val at = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(clock()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.LaunchedEffect(lifecycle, moving) {
        if (moving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                val now = clock()
                if (now - at.value !in 0 until MAP_NOW_KEPT_S) at.value = now
                kotlinx.coroutines.delay(60_000)
            }
        }
    }
    return at.value
}

/** How old the map's Now may be: a quarter of an hour, the time between two of the satellite's pictures. */
internal const val MAP_NOW_KEPT_S = 15 * 60L
