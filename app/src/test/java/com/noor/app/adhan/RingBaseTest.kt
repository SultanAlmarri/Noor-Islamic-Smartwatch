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
    private fun Color.desc() = String.format(java.util.Locale.ROOT, "(%.2f %.2f %.2f, L %.3f)", red, green, blue, luminance())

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

    /**
     * (16 December 2026, the coordinator's three "not perfect" points) The base is the scene's own in its light, its land
     * and its weather.
     */
    @Test fun theBaseIsTheScenesOwnInLandGlowAndWeather() {
        // Fajr in Dubai (the Sun 18 degrees down, drawn on the left of the view as the scene draws it): the pre-dawn glow
        // low on that side, warmer than the same sky turned away from the Sun, and warmer than on the other side.
        val fajr = RingBase.of(-18.1, RingBase.Sun(Math.toRadians(-13.6), Math.toRadians(-11.5)))
        val away = RingBase.of(-18.1)
        val left = fajr.skyAt(0.1, 2.0); val right = fajr.skyAt(0.9, 2.0)
        assertTrue("Fajr: the glow low on the Sun's side ${left.desc()} against ${away.skyAt(0.1, 2.0).desc()}", left.red > away.skyAt(0.1, 2.0).red + 0.05f)
        assertTrue("Fajr: warmer on the Sun's side ${left.desc()} than away from it ${right.desc()}", left.red > right.red + 0.03f)
        assertTrue("Fajr: still night overhead ${fajr.skyAt(50.0).desc()}", fajr.skyAt(50.0).luminance() < 0.03f)
        // The land is the scenery's own: the forest lake far darker than the sand, the red rock redder than it is blue.
        val sand = RingBase.of(25.0, landId = "dunes"); val forest = RingBase.of(25.0, landId = "pnw"); val rock = RingBase.of(25.0, landId = "canyon")
        assertTrue("Asr: the forest ${forest.land.desc()} darker than the sand ${sand.land.desc()}", forest.land.luminance() < sand.land.luminance() * 0.5f)
        assertTrue("Asr: the red rock ${rock.land.desc()} red", rock.land.red > rock.land.blue * 1.3f && rock.land.red > rock.land.green)
        // Under a closed deck at Asr: grey (not blue) and flat; under a high veil: whiter than the clear sky.
        val clear = RingBase.of(25.0); val deck = RingBase.of(25.0, cover = RingBase.Cover(1f, 0f)); val veil = RingBase.of(25.0, cover = RingBase.Cover(0f, 1f))
        val top = deck.skyAt(40.0); val low = deck.skyAt(8.0)
        assertTrue("Asr under a deck: grey ${top.desc()}", top.blue - top.red < 0.12f)
        assertTrue("Asr under a deck: flat (${low.desc()} against ${top.desc()})", abs(low.luminance() - top.luminance()) < 0.12f)
        assertTrue("Asr under a veil: whiter ${veil.skyAt(30.0).desc()} than clear ${clear.skyAt(30.0).desc()}",
            veil.skyAt(30.0).luminance() > clear.skyAt(30.0).luminance() + 0.15f && veil.skyAt(30.0).blue - veil.skyAt(30.0).red < clear.skyAt(30.0).blue - clear.skyAt(30.0).red)
        // (16 December 2026) The land under the deck is greyer than in sunshine, as the scene's (not an orange slab); and
        // where it meets the sky it is between the two, hazed, not the sky's colour laid straight onto the land's.
        fun chroma(c: Color) = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
        assertTrue("Asr: the sand under a deck ${deck.land.desc()} greyer than in the Sun ${clear.land.desc()}", chroma(deck.land) < chroma(clear.land) * 0.75f)
        for (b in listOf(clear, deck, veil)) {
            val s = b.skyAt(0.5)
            for ((x, y, z) in listOf(Triple(b.far.red, b.land.red, s.red), Triple(b.far.green, b.land.green, s.green), Triple(b.far.blue, b.land.blue, s.blue)))
                assertTrue("the far land ${b.far.desc()} between the land ${b.land.desc()} and the sky ${s.desc()}", x in minOf(y, z) - 0.01f..maxOf(y, z) + 0.01f && abs(x - y) > 0.2f * abs(z - y) - 0.01f)
        }
        // A covered sky changes with the Sun smoothly: by no more in a quarter of a degree than the scene's own deck does.
        // (Measured on the bench: as the Sun comes up to the horizon the closed deck lights by some 0.28 a degree at 15
        // degrees up, its steepest; the clear sky's limits below, 0.07 there, would hold it to a quarter of the scene's.)
        var last: RingBase? = null
        var el = -20.0
        while (el <= 60.0) {
            val b = RingBase.of(el, cover = RingBase.Cover(0.8f, 0.5f))
            last?.let { a ->
                for ((alt, most) in listOf(2.0 to 0.14f, 15.0 to 0.08f, 45.0 to 0.08f)) {
                    val p = a.skyAt(alt); val q = b.skyAt(alt)
                    val d = maxOf(abs(p.red - q.red), abs(p.green - q.green), abs(p.blue - q.blue))
                    assertTrue("covered: Sun ${el - 0.25} to $el at $alt degrees: $d", d <= most)
                }
                val d = maxOf(abs(a.land.red - b.land.red), abs(a.land.green - b.land.green), abs(a.land.blue - b.land.blue))
                assertTrue("covered: the land from Sun ${el - 0.25} to $el: $d", d <= 0.06f)
            }
            last = b
            el += 0.25
        }
    }
}
