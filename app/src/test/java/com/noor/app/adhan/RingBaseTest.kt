package com.noor.app.adhan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * (16 December 2026) The ringing screen's own sky under its scene belongs to the prayer's hour: the coordinator saw Asr
 * open on a dark dusk blue that read as night. Each hour's colours, from the scene's sky model, and no jump between
 * neighbouring heights of the Sun.
 */
class RingBaseTest {
    private fun Color.desc() = "(%.2f %.2f %.2f, L %.3f)".format(red, green, blue, luminance())

    @Test fun eachPrayerOpensOnItsOwnHour() {
        // Dhuhr (the Sun high) and Asr (in Dubai's winter some 25 degrees): a daylight blue, light, the zenith bluer
        // than it is red, the sky towards the horizon lighter than at the top.
        for (el in listOf(48.0, 25.0)) {
            val b = RingBase.of(el)
            val top = b.skyAt(50.0); val low = b.skyAt(3.0)
            assertTrue("Sun $el: a blue sky at the top ${top.desc()}", top.blue > top.red + 0.15f && top.blue > 0.55f)
            assertTrue("Sun $el: daylight, not night ${top.desc()}", top.luminance() > 0.12f)
            assertTrue("Sun $el: lighter towards the horizon ${low.desc()} than at the top ${top.desc()}", low.luminance() > top.luminance())
            assertTrue("Sun $el: the land lit by day ${b.land.desc()}", b.land.luminance() > 0.08f)
        }
        // Maghrib (the Sun on the horizon, the view facing it): warm along the horizon.
        val m = RingBase.of(-0.8)
        val glow = m.skyAt(2.0)
        assertTrue("Maghrib: the horizon warm ${glow.desc()}", glow.red > glow.blue)
        // Isha (18 degrees down) and the hour of Fajr: night, dark at the top.
        for (el in listOf(-18.0, -17.0)) {
            val top = RingBase.of(el).skyAt(50.0)
            assertTrue("Sun $el: night ${top.desc()}", top.luminance() < 0.03f)
        }
    }

    /**
     * A quarter of a degree of the Sun (about a minute) changes the base only a little: the sky (15 and 45 degrees up) by
     * at most 0.07, the horizon by at most 0.14. Both are reached only in deep twilight, where its glow comes up fastest
     * (the sky model's own, as on the home screen: with the Sun 15 to 13 degrees down the horizon reddens by some 0.12 a
     * quarter degree, the sky over it by some 0.055); by day and by night the steps are far smaller.
     */
    @Test fun neighbouringHeightsOfTheSunGiveNeighbouringSkies() {
        var last: RingBase? = null
        var el = -20.0
        while (el <= 60.0) {
            val b = RingBase.of(el)
            last?.let { a ->
                for ((alt, most) in listOf(2.0 to 0.14f, 15.0 to 0.07f, 45.0 to 0.07f)) {
                    val p = a.skyAt(alt); val q = b.skyAt(alt)
                    val d = maxOf(abs(p.red - q.red), abs(p.green - q.green), abs(p.blue - q.blue))
                    assertTrue("Sun ${el - 0.25} to $el at $alt degrees: $d", d <= most)
                }
            }
            last = b
            el += 0.25
        }
    }
}
