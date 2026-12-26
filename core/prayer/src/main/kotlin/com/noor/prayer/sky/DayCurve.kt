package com.noor.prayer.sky

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.tanh

/**
 * The Sun's day as Minhad draws it everywhere: one constant curve, on the home screen, the ringing screens, the welcome,
 * the widgets and the watch (plain numbers, no Android).
 *
 * The owner, 26 December 2026: "for the sun path shape It does not have to match reality 100%. It just needs to look good.
 * So I don't want this changing throughout the year or changing when I'm changing my location. No, it should be constant."
 * And on 9 December: "like a sine wave ... the very top would be noon and the very bottom would be midnight."
 *
 * So the shape is a pure cosine over the whole width ([heightAt]): noon in the middle at the top, the true midnights at the
 * two edges at the bottom, and the horizon cuts it at [CROSSING] and 1 − [CROSSING] of the width, every day and in every
 * place. Only the pace along it is the day's ([across]): the morning from the true sunrise to noon spread evenly over its
 * side of the arch, the afternoon over the other, and each half of the night over its side under the horizon. So the
 * prayers' marks move along the curve through the year, the curve stands still, and the Sun meets the horizon exactly at
 * the true sunrise and sunset.
 *
 * [rise], [noon] and [set] are moments in any one unit (fractions of a day, seconds), [day] a whole day in that unit; the
 * midnights are half a day from [noon]. A day without a sunrise or a sunset has no such curve: the caller draws its own.
 *
 * [lead]: how much of the width a drawn disc runs ahead of the even pace, along the curve, in the minutes by the horizon
 * ([LEAD_MINUTES]), so that it does not hang on it (the home screen works it out from its disc's size). 0: the day evenly.
 */
class DayCurve(val rise: Double, val noon: Double, val set: Double, val day: Double = 1.0, val lead: Double = 0.0) {
    init { require(rise < noon && noon < set && noon - day / 2 < rise && set < noon + day / 2) { "Not a day with a sunrise and a sunset: $rise, $noon, $set of $day" } }

    /** The midnight before the day and the one after it: the curve's two ends. */
    val start: Double get() = noon - day / 2
    val end: Double get() = noon + day / 2
    private val fade = LEAD_MINUTES / 1440 * day
    // The night takes up the day's own pace at the horizon and passes to its own over a few minutes: no change of pace at a stroke.
    private val dusk = DUSK_MINUTES / 1440 * day
    private val leadBefore = takeUp(noon - rise, rise - start)
    private val leadAfter = takeUp(set - noon, end - set)
    private fun takeUp(half: Double, night: Double): Double =
        // (At most half of the night's side: where the whole day is an hour, by the polar night, more would carry the Sun past midnight and back.)
        (((0.5 - CROSSING) / half + lead * (1 / fade - tanh(half / fade) / half) - CROSSING / night) / (1 / dusk - tanh(night / dusk) / night)).coerceAtMost(CROSSING / 2)

    /** Where along the width the Sun is at [moment]: 0 at the midnight before, ½ at noon, 1 at the next one, and on into the days beside it. */
    fun across(moment: Double): Double = when {
        moment < start -> across(moment + day) - 1
        moment > end -> across(moment - day) + 1
        moment < rise -> CROSSING - part(rise - moment, rise - start, CROSSING, leadBefore, dusk)
        moment <= noon -> CROSSING + part(moment - rise, noon - rise, 0.5 - CROSSING, lead, fade)
        moment <= set -> 1 - CROSSING - part(set - moment, set - noon, 0.5 - CROSSING, lead, fade)
        else -> 1 - CROSSING + part(moment - set, end - set, CROSSING, leadAfter, dusk)
    }

    /** The way gone from the horizon, [far] of [whole] in time, over a stretch of [width]: evenly, but for the [ahead] won in the first minutes ([over]). */
    private fun part(far: Double, whole: Double, width: Double, ahead: Double, over: Double): Double {
        val k = far / whole
        // (The lead is all there, less than a thousandth, long before the stretch ends; what is missing goes with the rest, so noon and midnight are exact.)
        return if (ahead == 0.0) width * k else width * k + ahead * (tanh(far / over) - tanh(whole / over) * k)
    }

    /** How high the Sun stands at [moment], as [heightAt]. */
    fun height(moment: Double): Double = heightAt(across(moment))

    companion object {
        /** Where the horizon cuts the curve: this share of the width from each edge. The one number of the shape. */
        const val CROSSING = 0.22
        /** The minutes over which a [lead] is won. */
        const val LEAD_MINUTES = 25.0
        /** The minutes over which the night passes from the day's pace to its own. */
        const val DUSK_MINUTES = 10.0
        private val cut = cos(2 * PI * (CROSSING - 0.5))

        /** The curve: how high it stands at [across] of the width, in shares of the arch: 1 at noon, 0 where the horizon cuts it, [LOWEST] at the midnights. */
        fun heightAt(across: Double): Double = (cos(2 * PI * (across - 0.5)) - cut) / (1 - cut)

        /** Where on the morning's side the curve stands [height] high (the evening's: 1 less that). */
        fun acrossAt(height: Double): Double = 0.5 - acos((height * (1 - cut) + cut).coerceIn(-1.0, 1.0)) / (2 * PI)

        /** The curve's lowest place (under 0), in shares of the arch: the room it needs under the horizon. */
        val LOWEST: Double = -(1 + cut) / (1 - cut)

        /** How steeply it crosses the horizon: shares of the arch for the whole width. */
        val SLOPE: Double = 2 * PI * kotlin.math.sin(2 * PI * (0.5 - CROSSING)) / (1 - cut)
    }
}
