package com.noor.app.adhan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.ui.theme.Sky
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.33) The ringing screen's words are read at every hour: white on the sky down to where words may stand
 * ([RingSky.TEXT_FLOOR]), with the light over the Earth's edge and the low Sun's own light at their strongest, at every
 * height of the Sun, morning and evening; and the controls on the Earth. 4.5:1 for text (WCAG AA), 3:1 for signs
 * and large type.
 */
class RingContrastTest {
    private fun skies() = sequence { for (e10 in -900..900 step 5) for (evening in listOf(false, true)) yield(Triple(e10 / 10.0, evening, RingSky.of(e10 / 10.0, evening))) }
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
                // (0.35) Snooze, a snoozed alarm's "Stop alarm" and Done are words on glass; Stop is a gold button, which
                // must stand out from the Earth as a shape (3:1, WCAG's for a control's edge), and its word on it.
                need("Snooze, Stop alarm and Done on their glass", Sky.OnSky, glass, 4.5, at)
                need("Snooze's sign on its glass", Sky.GoldOnSky, glass, 3.0, at)
                // (Stop's gold is the sky's: the lamp's at night, deeper by day, goldFor.)
                val (top, foot) = goldFor(sky.night)
                need("Stop's gold against the Earth", foot, earth, 3.0, at)
                need("Stop's gold against the Earth", top, earth, 3.0, at)
                need("Stop on its gold", RingInk.OnGold, top, 4.5, at)
                need("Stop on its gold", RingInk.OnGold, foot, 4.5, at)
                need("the sound's name on the Earth", RingInk.Label, earth, 4.5, at)
                need("the time left, and Hide, on the Earth", RingInk.Quiet, earth, 4.5, at)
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
}
