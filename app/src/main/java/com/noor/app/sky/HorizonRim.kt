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
 * (0.30) And the dunes' far crest at the high graphics: a few dp over the true horizon, it hid the Sun's last minutes
 * before Maghrib and its first after Shuruq, and the Sun seemed to vanish just as it began to set (the owner, 29 November
 * 2026: "when it sets, or when it starts setting or rising, it just disappears ... It should be visible all the way down
 * until it fully sets"). Its ends now stand on the crest: the Sun sets on the land that is drawn. (The medium graphics'
 * dunes are their own ridges, LandProfile: they stand a few dp up at the ends and hide the lower half of the disc only in
 * its last minute or two, as a crest does.) The high graphics' arrays are in the picture's order, its first
 * strip on the left of the screen, as the renderer draws it: until 0.29 they were reversed (MEADOW_HIGH stood on its
 * crest mirrored).
 *
 * Only these: the other sceneries show the true horizon where the Sun rises and sets (the sea, a lake's or a fjord's far
 * shore), or land so high there (the forest's firs, the red rock and its trees, the Arctic's peaks: a third of the
 * arch's height and more) that the arch on it would be flattened (tried on the bench, 0.30); land standing in front of
 * the Sun there hides it, as in real life, and a ring on the path shows where it is.
 */
object HorizonRim {
    val MEADOW_MEDIUM = floatArrayOf(0.0766f, 0.0713f, 0.067f, 0.0624f, 0.0611f, 0.0642f, 0.0715f, 0.0803f, 0.0876f, 0.0871f, 0.0831f, 0.0817f, 0.0849f, 0.0921f, 0.0955f, 0.091f, 0.0818f, 0.0716f, 0.0653f, 0.0637f, 0.0646f, 0.069f, 0.0777f, 0.0866f, 0.0928f, 0.0926f, 0.0871f, 0.0758f, 0.0639f, 0.0544f, 0.0495f, 0.0505f, 0.0504f, 0.0494f, 0.0496f, 0.0512f, 0.0558f, 0.057f, 0.0564f, 0.0542f, 0.0509f)
    val MEADOW_HIGH = floatArrayOf(0.0722f, 0.0738f, 0.0749f, 0.0762f, 0.0768f, 0.0768f, 0.0776f, 0.0784f, 0.0785f, 0.0782f, 0.0766f, 0.0743f, 0.0713f, 0.0672f, 0.0627f, 0.0586f, 0.0562f, 0.0561f, 0.058f, 0.061f, 0.0645f, 0.066f, 0.0649f, 0.0623f, 0.0596f, 0.0589f, 0.0589f, 0.0576f, 0.0584f, 0.0594f, 0.0636f, 0.0659f, 0.0657f, 0.0643f, 0.062f, 0.0595f, 0.0568f, 0.0544f, 0.0523f, 0.0513f, 0.0505f)
    /** (0.30) The dunes' far crest at the high graphics: 1 to 11 thousandths of the width (a few dp), enough to hide the Sun's last minutes. */
    val DUNES_HIGH = floatArrayOf(0.0015f, 0.0016f, 0.0017f, 0.0018f, 0.0026f, 0.0051f, 0.0081f, 0.0105f, 0.0102f, 0.0095f, 0.0092f, 0.0104f, 0.0108f, 0.0108f, 0.0101f, 0.0089f, 0.0079f, 0.0078f, 0.009f, 0.0099f, 0.0101f, 0.0095f, 0.0091f, 0.0076f, 0.0061f, 0.0049f, 0.0049f, 0.005f, 0.0048f, 0.0048f, 0.0048f, 0.0048f, 0.0044f, 0.0041f, 0.0043f, 0.0047f, 0.0053f, 0.0055f, 0.0068f, 0.0077f, 0.0087f)

    /** The rim for a scenery at a level: [high] the real sky, else the medium graphics' painting; null: the true horizon is seen. */
    fun of(biome: Biome, high: Boolean): FloatArray? = when (biome) {
        Biome.MEADOW -> if (high) MEADOW_HIGH else MEADOW_MEDIUM
        Biome.DUNES -> if (high) DUNES_HIGH else null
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
