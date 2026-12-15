package com.noor.app.sky

/**
 * (0.37) The clouds of the ringing screen's sky. How much cloud there is stays the day's own, as on the home screen (the
 * real weather where it is followed, otherwise the day's drawn weather: [SkyDirector.programme]): a level the programme
 * leaves empty stays empty (a clear sky is clear), and a closed sky stays closed. Within that, each level shows the baked
 * set that looks best in the light of the moment, chosen with the owner from contact sheets of every prayer and scenery:
 *
 * - In the hour of colour (the Sun within [GLOW] degrees of the horizon: Maghrib, sunrise), the set the owner chose for
 *   the Maghrib Adhan on 11 December 2026 ("AO"): a high veil and a middle veil over the low cloud the day has, which
 *   take the sunset's pinks and purples. Not the middle sheet (it goes to mud at sunset).
 * - At any hour, never the middle bands (streaks across the top of the screen) nor the middle patches or the high
 *   ripples (their ribbed patch stands out on the ringing screen's tall sky): the middle veil, or the high wisps, instead.
 * - The low sets, the storms and the fronts are the day's own.
 */
internal object RingClouds {
    enum class Light { GLOW, DAY, NIGHT }

    /** The Sun within this many degrees of the horizon: the hour of colour. */
    const val GLOW = 8.0

    fun lightOf(sunEl: Double): Light = when {
        sunEl >= -GLOW && sunEl <= GLOW -> Light.GLOW
        sunEl > GLOW -> Light.DAY
        else -> Light.NIGHT
    }

    /** The set shown at [level] (0 high, 1 middle, 2 low) where the programme has [set], in [light]. */
    fun pick(light: Light, level: Int, set: String): String = when (level) {
        0 -> when {
            light == Light.GLOW -> "hi_veil"
            set == "hi_ripples" -> "hi_wisps"
            else -> set
        }
        1 -> if (set == "mi_sheet" && light != Light.GLOW) set else "mi_veil"
        // (The hour of colour, the approved look: low clouds broken, lit from under, where the day has a part of the sky's
        // worth of them; heaped cumulus there reads grey and heavy. A few stay a few; a closed sky stays closed.)
        else -> if (light == Light.GLOW && set in GLOW_BROKEN) "lo_broken" else set
    }

    /** The low sets between a few clouds and a closed sky that the hour of colour shows as broken cloud. */
    private val GLOW_BROKEN = setOf("lo_scattered", "lo_towers", "lo_congestus", "lo_front")

    fun prefer(light: Light): (Int, String) -> String = { level, set -> pick(light, level, set) }
}
