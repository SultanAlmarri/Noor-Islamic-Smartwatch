package com.noor.app.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** (0.38) The ringing screen's small words, and where its Sun stands under them. */
class RingWordsAndSunTest {
    /** Between the facts under the name: " · ", and the Arabic comma in Arabic. */
    @Test fun theFactsAreJoinedAsTheLanguageWrites() {
        assertEquals(" · ", factsSeparator(arabic = false))
        assertEquals("، ", factsSeparator(arabic = true))
    }

    /**
     * The Sun's highest point (the arch's top) stands under the prayer's words with room for its disc, so no name is
     * written over it (the owner, 15 Dec: Dhuhr's Sun behind "Dhuhr"); never higher than before, and the arch keeps a
     * height over the land.
     */
    @Test fun theSunNeverStandsBehindTheWords() {
        val horizon = 0.66f
        for (foot in listOf(0.18f, 0.225f, 0.26f, 0.30f)) {
            val top = RingSkyPlan.arcTop(foot, horizon)
            assertTrue("foot $foot: the Sun's top $top is under the words with room for its disc", top >= foot + RingSkyPlan.SUN_UNDER_WORDS - 1e-6f)
            assertTrue("foot $foot: the arch keeps its height ($top)", horizon - top >= RingSkyPlan.ARCH_LEAST - 1e-6f)
        }
        // Before the words are measured, and words that end high: the arch's top of 0.37 at most.
        assertEquals(RingSkyPlan.ARC_TOP, RingSkyPlan.arcTop(0f, horizon), 1e-6f)
        // Words that reach far down (the largest text on a small phone): the arch keeps its least height.
        assertEquals(horizon - RingSkyPlan.ARCH_LEAST, RingSkyPlan.arcTop(0.55f, horizon), 1e-6f)
    }

    /**
     * (16 December 2026) The Sun of the moment never stands behind the Adhan's words: on the arch (a half sine over the
     * horizon, base - (base - top) sin(pi u)) the top is moved so that it stands just above them where it can (not
     * over the name) or under them; left alone wherever it is clear already, and at sunrise, sunset and night.
     */
    @Test fun theSunOfTheMomentStandsClearOfTheAdhansWords() {
        val horizon = 0.65f; val words = 0.42f; val nameFoot = 0.235f
        val top0 = RingSkyPlan.arcTop(nameFoot, horizon)
        var moved = 0; var clears = 0
        for (i in 0..100) {
            val u = i / 100.0
            val sun = { t: Float -> horizon - (horizon - t) * kotlin.math.sin(Math.PI * u).toFloat() }
            val top = RingSkyPlan.clearOfWords(top0, horizon, words, nameFoot, sun)
            val y = sun(top)
            val y0 = sun(top0)
            val clear0 = y0 <= words - RingSkyPlan.CLEAR_ABOVE || y0 >= words + RingSkyPlan.CLEAR_BELOW
            if (clear0) assertEquals("u $u: clear already, the arch as it was", top0, top, 1e-6f)
            else {
                val clear = y <= words - RingSkyPlan.CLEAR_ABOVE + 1e-4f || y >= words + RingSkyPlan.CLEAR_BELOW - 1e-4f
                val bound = abs(top - RingSkyPlan.HIGHEST_TOP) < 1e-4f || abs(horizon - RingSkyPlan.ARCH_LEAST - top) < 1e-4f
                assertTrue("u $u: the Sun ($y, was $y0) clear of the words, or as far as the arch goes", clear || (bound && abs(y - words) > abs(y0 - words)))
                if (clear) clears++
                assertTrue("u $u: not over the name ($y)", y > nameFoot + 0.03f - 1e-4f)
                assertTrue("u $u: the arch's top within its bounds ($top)", top >= RingSkyPlan.HIGHEST_TOP - 1e-6f && horizon - top >= RingSkyPlan.ARCH_LEAST - 1e-6f)
                moved++
            }
        }
        // (The day crosses the words twice, morning and afternoon: most of those moments end clear of them.)
        assertTrue("some moments had the Sun behind the words ($moved)", moved > 10)
        assertTrue("all of them clear ($clears of $moved)", clears == moved)
        // At sunrise and sunset (u 0 and 1) and under the horizon, nothing moves.
        assertEquals(top0, RingSkyPlan.clearOfWords(top0, horizon, words, nameFoot) { horizon + 0.05f }, 1e-6f)
    }
}
