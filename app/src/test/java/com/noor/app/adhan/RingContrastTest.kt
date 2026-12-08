package com.noor.app.adhan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.ui.theme.Sky
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.33) The ringing screen's words are read at every hour: white on the sky down to where words may stand
 * ([RingSky.TEXT_FLOOR]), with the light over the Earth's edge and the low Sun's own light at their strongest, at every
 * height of the Sun, morning and evening, and (0.35) in every afternoon's late light; the Adhan's "Hide and keep
 * playing" on the sky at the top; and the controls on the Earth, which takes some of the sky's blue by day. 4.5:1 for
 * text (WCAG AA), 3:1 for signs and large type. And each prayer's own light is what it is said to be (0.35).
 */
class RingContrastTest {
    private fun skies() = sequence {
        for (e10 in -900..900 step 5) for (evening in listOf(false, true)) {
            yield(Triple(e10 / 10.0, evening, RingSky.of(e10 / 10.0, evening)))
            // (0.35) The afternoon's late light, at every point of the afternoon.
            if (evening && e10 > 0) for (a in listOf(0.3f, 0.5f, 0.7f, 0.9f, 1f)) yield(Triple(e10 / 10.0, true, RingSky.of(e10 / 10.0, true, afternoon = a)))
        }
    }
    private fun Color.on(bg: Color) = compositeOver(bg)

    @Test fun wordsOnTheSky() {
        val bad = mutableListOf<String>()
        for ((e, evening, sky) in skies()) {
            var f = 0f
            while (f <= RingSky.TEXT_FLOOR + 1e-4f) {
                val bg = sky.at(f)
                val quiet = Sky.contrast(Sky.OnSkySecondary.on(bg), bg)
                if (quiet < 4.5) bad += "Sun %.1f° %s, %.2f of the way down: quiet text %.2f:1".format(e, if (evening) "evening" else "morning", f, quiet)
                if (f <= 0.4f && Sky.contrast(Sky.GoldOnSky, bg) < 3.0) bad += "Sun %.1f° %s, %.2f: the sign %.2f:1".format(e, if (evening) "evening" else "morning", f, Sky.contrast(Sky.GoldOnSky, bg))
                f += 0.02f
            }
            // (0.35 review) "Hide and keep playing" stands at the top of the sky, in the quiet text's colour.
            val top = sky.skyAt(0.02f)
            if (Sky.contrast(Sky.OnSkySecondary.on(top), top) < 4.5) bad += "Sun %.1f° %s: Hide at the top %.2f:1".format(e, if (evening) "evening" else "morning", Sky.contrast(Sky.OnSkySecondary.on(top), top))
        }
        assertTrue("${bad.size} places where the words cannot be read:\n" + bad.take(40).joinToString("\n"), bad.isEmpty())
    }

    @Test fun controlsOnTheEarth() {
        val bad = mutableListOf<String>()
        fun need(what: String, fg: Color, bg: Color, min: Double, at: String) { val c = Sky.contrast(fg.on(bg), bg); if (c < min) bad += "$at: $what %.2f:1".format(c) }
        for ((e, evening, sky) in skies()) {
            val at = "Sun %.1f° %s".format(e, if (evening) "evening" else "morning")
            for (earth in listOf(sky.earthTop, sky.earthFoot)) {
                val glass = RingInk.Track.on(earth)
                // (0.35) Snooze and Done are words on glass; Stop is a gold button, which must stand out from the Earth as
                // a shape (3:1, WCAG's for a control's edge), and its word on it.
                need("Snooze and Done on their glass", Sky.OnSky, glass, 4.5, at)
                need("Snooze's sign on its glass", Sky.GoldOnSky, glass, 3.0, at)
                // (Stop's gold is the sky's: the lamp's at night, deeper by day, goldFor.)
                val (top, foot) = goldFor(sky.night)
                need("Stop's gold against the Earth", foot, earth, 3.0, at)
                need("Stop's gold against the Earth", top, earth, 3.0, at)
                need("Stop on its gold", RingInk.OnGold, top, 4.5, at)
                need("Stop on its gold", RingInk.OnGold, foot, 4.5, at)
                need("the sound's name on the Earth", RingInk.Label, earth, 4.5, at)
                need("the time left on the Earth", RingInk.Quiet, earth, 4.5, at)
                need("the line of light on the Earth", Sky.GoldOnSky, earth, 3.0, at)
            }
        }
        for (g in listOf(RingInk.GoldTop, RingInk.GoldFoot, RingInk.GoldDayTop, RingInk.GoldDayFoot)) need("Stop on gold", RingInk.OnGold, g, 4.5, "always")
        assertTrue("${bad.size} controls that cannot be read:\n" + bad.take(40).joinToString("\n"), bad.isEmpty())
    }

    /** The picture's parts are what they are said to be: night has stars and day has none; the Sun's disc only low over the edge. */
    @Test fun thePictureFollowsTheSun() {
        assertTrue(RingSky.of(-20.0, false).night > 0.9f)
        assertTrue(RingSky.of(30.0, true).night == 0f)
        assertTrue(RingSky.of(-0.8, false).sunAlpha == 1f)
        assertTrue(RingSky.of(-14.0, false).sunAlpha == 0f)
        assertTrue(RingSky.of(40.0, true).sunAlpha == 0f)
        // The light over the edge is strongest at twilight.
        assertTrue(RingSky.of(-1.5, true).glow.alpha > RingSky.of(-20.0, true).glow.alpha)
        assertTrue(RingSky.of(-1.5, true).glow.alpha > RingSky.of(50.0, true).glow.alpha)
    }

    /**
     * (0.35, the owner: "each alarm and adhan screen matches the time of day") Fajr's true dawn is a band of white along
     * the horizon, there at the Sun's 18 degrees down in the morning and never in the evening (Isha, at the same depth,
     * has none); the afternoon's light warms as the afternoon goes, at one height of the Sun; by day the Earth takes some
     * of the sky's colour, at night it is as dark as before.
     */
    @Test fun eachPrayerHasItsOwnLight() {
        assertTrue("Fajr's dawn", RingSky.of(-18.0, false).dawn > 0.8f)
        assertTrue("Isha has no dawn", RingSky.of(-18.0, true).dawn == 0f)
        assertTrue("deep night has no dawn yet", RingSky.of(-21.0, false).dawn == 0f)
        assertTrue("the day has none", RingSky.of(10.0, false).dawn == 0f)
        fun warmth(c: Color) = c.red - c.blue
        val noon = RingSky.of(30.0, true, afternoon = 0.05f)
        val asr = RingSky.of(30.0, true, afternoon = 0.6f)
        assertTrue("Asr's low sky is warmer than noon's at the same height of the Sun", warmth(asr.low) > warmth(noon.low) + 0.08f)
        assertTrue("and its light over the edge", warmth(asr.glow) > warmth(noon.glow) + 0.05f)
        assertTrue("a morning has no late light", RingSky.of(30.0, false, afternoon = 0.6f).low == RingSky.of(30.0, false).low)
        val day = RingSky.of(50.0, true); val night = RingSky.of(-30.0, true)
        assertTrue("the Earth by day takes the sky's blue", day.earthTop.blue > night.earthTop.blue + 0.04f)
    }
}
