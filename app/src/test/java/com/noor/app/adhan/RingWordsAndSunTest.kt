package com.noor.app.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
