package com.noor.app.adhan

import com.noor.app.ui.today.Atmosphere

/**
 * (22 December 2026, the coordinator: over the lock screen with no picture of the scene drawn ahead, the window opened on
 * the app's dusk blue, lighter than a Fajr or Isha night, and the sky of the moment came in over it with a visible jump)
 * The colour the window opens on in that case: the colour of the sky of the moment as a whole ([openingSky], the
 * screen's own sky under its scene, [RingBase]), by the Sun's height alone. Worked out ahead (by RingOpeningTest from
 * [RingBase] itself, which keeps them in step), so that it costs nothing: the first frame waits for no sky model.
 */
internal object RingOpening {
    /** The Sun's heights of [COLOURS]: [RingBaseTables.ELS]. */
    val ELS: DoubleArray get() = RingBaseTables.ELS

    /** By [ELS]: the screen's sky of the moment (sky and land, clear, dunes) averaged in light, display sRGB 0xRRGGBB. */
    val COLOURS = intArrayOf(
        0x141B31, 0x1B1C31, 0x43284A, 0x4A2A4D, 0x553350, 0x594056, 0x604B63, 0x65536C, 0x6A5872, 0x77627D, 0x866B84, 0x8E7288,
        0x957E93, 0x96869C, 0x948CA4, 0x9696B1, 0x858DAA, 0x828AA6, 0x828BA7, 0x868DA8, 0x9394AA, 0x9193A8, 0x9090A5,
    )

    /**
     * The Sun's elevation (degrees, no refraction) at [epochMs] over [lat], [lon]: the short almanac formula, within a
     * few tenths of a degree, and nothing to load (the full one, SolarPosition, took longer cold than the window may wait).
     */
    fun elevation(epochMs: Long, lat: Double, lon: Double): Double {
        val d = epochMs / 86_400_000.0 - 10_957.5
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val l = Math.toRadians(280.459 + 0.98564736 * d + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l))
        val dec = Math.asin(Math.sin(e) * Math.sin(l))
        val h = Math.toRadians(18.697374558 * 15 + 24.06570982441908 * 15 * d + lon) - ra
        val la = Math.toRadians(lat)
        return Math.toDegrees(Math.asin(Math.sin(la) * Math.sin(dec) + Math.cos(la) * Math.cos(dec) * Math.cos(h)))
    }

    /** The opening colour (opaque ARGB) for the Sun at [elevationDeg]: between its two neighbours, in light. */
    fun colour(elevationDeg: Double): Int {
        val els = ELS
        var i = 0
        while (i < els.size - 2 && elevationDeg > els[i + 1]) i++
        val t = ((elevationDeg - els[i]) / (els[i + 1] - els[i])).coerceIn(0.0, 1.0)
        var out = 0xFF shl 24
        for (k in 0..2) {
            val sh = 16 - 8 * k
            val a = Atmosphere.linear(((COLOURS[i] shr sh) and 0xFF) / 255.0)
            val b = Atmosphere.linear(((COLOURS[i + 1] shr sh) and 0xFF) / 255.0)
            out = out or ((Atmosphere.srgb(a + (b - a) * t).coerceIn(0.0, 1.0) * 255 + 0.5).toInt() shl sh)
        }
        return out
    }
}
