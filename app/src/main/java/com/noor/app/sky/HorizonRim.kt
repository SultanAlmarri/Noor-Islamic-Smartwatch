package com.noor.app.sky

/**
 * (0.27) The horizon that is seen, where a scenery's far land closes the true horizon all across: the green hills, at
 * the medium and the high graphics. Its crest stood 21 to 56 dp over the true horizon on a 412 dp screen, so the Sun's
 * path, which rose and set on the true horizon, began and ended halfway up the hills (the owner, 28 November 2026: "the
 * green hills scenery, the sun path ... looks weird. It's like totally covered in the terrain. I don't feel like it's
 * aligned with the horizon"). Now its ends stand on the crest ([com.noor.app.ui.today.SimpleArch]), and the medium
 * graphics' painting is set 0.04 of the width lower ([com.noor.app.ui.today.PaintedLand.dropOf]) so that its crest stands
 * about where the high graphics' does (20 to 39 dp up) and the arch keeps most of its height.
 *
 * Each array is the crest's height over the true horizon, in screen widths, at 41 even steps across the screen (never
 * mirrored), smoothed over 4 % of the width either side: made by `tools/medium/rim.py` from the scenery's own skyline
 * (the painting's `meta.json` less its drop, the real sky's `land.json`), and checked against them by `HorizonRimTest`.
 *
 * Only these: the other sceneries show the true horizon where the Sun rises and sets (the sea, a lake's or a fjord's far
 * shore, the desert floor); land standing in front of the Sun there (trees, spires, peaks) hides it, as in real life, and
 * a ring on the path shows where it is.
 */
object HorizonRim {
    val MEADOW_MEDIUM = floatArrayOf(0.0766f, 0.0713f, 0.067f, 0.0624f, 0.0611f, 0.0642f, 0.0715f, 0.0803f, 0.0876f, 0.0871f, 0.0831f, 0.0817f, 0.0849f, 0.0921f, 0.0955f, 0.091f, 0.0818f, 0.0716f, 0.0653f, 0.0637f, 0.0646f, 0.069f, 0.0777f, 0.0866f, 0.0928f, 0.0926f, 0.0871f, 0.0758f, 0.0639f, 0.0544f, 0.0495f, 0.0505f, 0.0504f, 0.0494f, 0.0496f, 0.0512f, 0.0558f, 0.057f, 0.0564f, 0.0542f, 0.0509f)
    val MEADOW_HIGH = floatArrayOf(0.0505f, 0.0513f, 0.0523f, 0.0544f, 0.0568f, 0.0595f, 0.062f, 0.0643f, 0.0657f, 0.0659f, 0.0636f, 0.0594f, 0.0584f, 0.0576f, 0.0589f, 0.0589f, 0.0596f, 0.0623f, 0.0649f, 0.066f, 0.0645f, 0.061f, 0.058f, 0.0561f, 0.0562f, 0.0586f, 0.0627f, 0.0672f, 0.0713f, 0.0743f, 0.0766f, 0.0782f, 0.0785f, 0.0784f, 0.0776f, 0.0768f, 0.0768f, 0.0762f, 0.0749f, 0.0738f, 0.0722f)

    /** The rim for a scenery at a level: [high] the real sky, else the medium graphics' painting; null: the true horizon is seen. */
    fun of(biome: Biome, high: Boolean): FloatArray? = when (biome) {
        Biome.MEADOW -> if (high) MEADOW_HIGH else MEADOW_MEDIUM
        else -> null
    }

    /** The rim [r]'s height at [u] (0 left .. 1 right of the screen), in screen widths, between its steps. */
    fun at(r: FloatArray, u: Float): Float {
        if (r.isEmpty()) return 0f
        val x = u.coerceIn(0f, 1f) * (r.size - 1)
        val i = x.toInt().coerceAtMost(r.size - 2).coerceAtLeast(0)
        val t = x - i
        return if (r.size == 1) r[0] else r[i] + (r[i + 1] - r[i]) * t
    }
}
