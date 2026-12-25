package com.noor.app

import androidx.compose.ui.graphics.compositeOver
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.NoorColors
import com.noor.app.ui.theme.Sky
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every text colour must stay readable (WCAG AA) on every surface it is used on, in both themes. */
class ThemeContrastTest {
    private fun check(name: String, c: NoorColors) {
        val backgrounds = mapOf("background" to c.background, "surface" to c.surface, "surfaceRaised" to c.surfaceRaised)
        val text = mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted,
            "goldText" to c.goldText, "success" to c.success, "danger" to c.danger)
        for ((bn, bg) in backgrounds) for ((tn, fg) in text) {
            val ratio = Sky.contrast(fg.compositeOver(bg), bg)
            assertTrue("$name $tn on $bn: $ratio", ratio >= 4.5)
        }
        // Accent graphics (icons, rings, switches) need 3:1; text on a gold fill needs 4.5:1.
        assertTrue("$name gold on background", Sky.contrast(c.gold, c.background) >= 3.0)
        assertTrue("$name onGold on gold", Sky.contrast(c.onGold, c.gold) >= 4.5)
        // (0.25) The accent as a fill (the main button, a chosen chip): what stands on it reads.
        assertTrue("$name onGold on goldFill", Sky.contrast(c.onGold, c.goldFill) >= 4.5)
    }

    /**
     * 0.15: the pages stand on the sky of the moment, their lists on glass over it. Every text colour must stay
     * readable on the glass wherever it lies on the page, at every height of the Sun, morning and evening, in both
     * themes; and the tab bar's names on its glass at the foot of the page.
     */
    @Test fun textOnTheGlassOverThePagesSkyIsAlwaysReadable() {
        val worst = mutableMapOf<String, Double>()
        val where = mutableMapOf<String, String>()
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) {
            val text = mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted,
                "goldText" to c.goldText, "success" to c.success, "danger" to c.danger)
            for (e in -90..90) for (evening in listOf(false, true)) {
                val b = com.noor.app.ui.theme.Backdrop.of(e.toDouble(), evening, c.isDark)
                for (k in 0..10) for (glass in listOf(c.glass, c.glassRaised)) {
                    val bg = glass.compositeOver(b.at(k / 10f))
                    for ((tn, fg) in text) {
                        val r = Sky.contrast(fg.compositeOver(bg), bg)
                        val key = "$name $tn"
                        if (r < (worst[key] ?: 99.0)) { worst[key] = r; where[key] = "e=$e evening=$evening at=${k / 10f} raised=${glass == c.glassRaised}" }
                    }
                }
                val bar = c.chrome.compositeOver(b.at(1f))
                for ((tn, fg) in mapOf("textSecondary" to c.textSecondary, "goldText" to c.goldText)) {
                    val r = Sky.contrast(fg.compositeOver(bar), bar)
                    val key = "$name tab bar $tn"
                    if (r < (worst[key] ?: 99.0)) worst[key] = r
                }
            }
        }
        val failing = worst.filter { it.value < 4.5 }
        assertTrue("below 4.5:1 somewhere in the day: $failing (where: ${where.filterKeys { it in failing }}; all: $worst)", failing.isEmpty())
    }

    /**
     * (25 December 2026) The home screen's list and the headings between the panes stand on the bare page, with no glass
     * under them: at night in the light theme the passed prayers were at 3.3:1 there and "Now" on the lit row at 2.7:1, in
     * version seven too. Every text colour on the bare page, from under the title to the tab bar, with the glow as the page
     * draws it, and every row's words on the lit row's own tint while that prayer's time runs; at every height of the Sun.
     */
    @Test fun textOnTheBarePageIsAlwaysReadable() {
        val worst = mutableMapOf<String, Pair<Double, String>>()
        fun see(key: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, where: String) {
            val r = Sky.contrast(fg.compositeOver(bg), bg); if (r < (worst[key]?.first ?: 99.0)) worst[key] = r to where
        }
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) for (e in -90..90) for (evening in listOf(false, true)) {
            val b = com.noor.app.ui.theme.Backdrop.of(e.toDouble(), evening, c.isDark)
            for (k in 8..88 step 4) {
                val f = k / 100f; val sky = if (f < 0.55f) Sky.mix(b.top, b.middle, f / 0.55f) else Sky.mix(b.middle, b.bottom, (f - 0.55f) / 0.45f)
                // (SkyBackdrop's glow: a round light about the foot, 0.62 of the page wide.)
                val page = b.glow.copy(alpha = b.glow.alpha * (1f - (1.02f - f) / 0.62f).coerceIn(0f, 1f)).compositeOver(sky)
                for ((tn, fg) in mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted, "goldText" to c.goldText))
                    see("$name $tn", fg, page, "e=$e evening=$evening at=$f")
                if (f >= 0.48f) for (p in com.noor.prayer.Prayer.entries) if (com.noor.app.ui.today.LitRow.runs(p, e, evening)) for (x in listOf(0f, 0.17f, 0.5f, 0.9f)) {
                    val lit = com.noor.app.ui.today.LitRow.tint(p, c.isDark, x).compositeOver(page)
                    see("$name lit row's name", c.textPrimary, lit, "$p e=$e evening=$evening at=$f x=$x")
                    see("$name lit row's small words", com.noor.app.ui.today.LitRow.words(c), lit, "$p e=$e evening=$evening at=$f x=$x")
                }
            }
        }
        println("BARE page: $worst")
        assertTrue("below 4.5:1 on the bare page: ${worst.filterValues { it.first < 4.5 }}", worst.values.all { it.first >= 4.5 })
    }

    @Test fun night() = check("night", NightColors)
    @Test fun day() = check("day", DayColors)

    @Test fun textOnTheSkyIsAlwaysReadable() {
        for (e in -90..90) for (evening in listOf(false, true)) {
            val sky = Sky.colors(e.toDouble(), evening)
            assertTrue("zenith $e", Sky.contrast(Sky.OnSky, sky.zenith) >= 7.0)
            assertTrue("secondary on zenith $e", Sky.contrast(Sky.OnSkySecondary.compositeOver(sky.zenith), sky.zenith) >= 4.5)
            assertTrue("countdown on mid $e", Sky.contrast(Sky.OnSky, sky.mid) >= 3.0)
        }
    }

    @Test fun goldOnSkyReadsOnTheUpperSky() {
        for (e in -90..90) {
            val z = Sky.colors(e.toDouble(), true).zenith
            assertTrue("gold on zenith $e: ${Sky.contrast(Sky.GoldOnSky, z)}", Sky.contrast(Sky.GoldOnSky, z) >= 4.5)
        }
    }

    /**
     * (26 December 2026) A bell in a row of Home can be touched, so its sign needs 3:1 on what it stands on: the bare page, or
     * the lit row's tint while that prayer's time runs (a passed prayer's row is never lit). Off stays fainter than Silent.
     */
    @Test fun theBellsCanBeSeen() {
        val worst = mutableMapOf<String, Pair<Double, String>>()
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) for (e in -90..90) for (evening in listOf(false, true)) {
            val b = com.noor.app.ui.theme.Backdrop.of(e.toDouble(), evening, c.isDark)
            for (k in 48..88 step 4) {
                val f = k / 100f; val sky = if (f < 0.55f) Sky.mix(b.top, b.middle, f / 0.55f) else Sky.mix(b.middle, b.bottom, (f - 0.55f) / 0.45f)
                val page = b.glow.copy(alpha = b.glow.alpha * (1f - (1.02f - f) / 0.62f).coerceIn(0f, 1f)).compositeOver(sky)
                val lit = com.noor.prayer.Prayer.entries.filter { com.noor.app.ui.today.LitRow.runs(it, e, evening) }.map { com.noor.app.ui.today.LitRow.tint(it, c.isDark, 0.9f).compositeOver(page) }
                for (tone in com.noor.app.ui.adhan.BellTone.entries) for (passed in listOf(false, true)) {
                    for (bg in if (passed) listOf(page) else lit + page) {
                        val r = Sky.contrast(com.noor.app.ui.adhan.bellInk(tone, c, passed).compositeOver(bg), bg); val key = "$name $tone${if (passed) " passed" else ""}"
                        if (r < (worst[key]?.first ?: 99.0)) worst[key] = r to "e=$e evening=$evening at=$f"
                    }
                }
            }
        }
        println("BELLS: $worst")
        assertTrue("below 3:1: ${worst.filterValues { it.first < 3.0 }}", worst.values.all { it.first >= 3.0 })
        for (n in listOf("night", "day")) assertTrue("Off fainter than Silent, $n", worst.getValue("$n FAINT").first < worst.getValue("$n GREY").first - 0.5)
    }
}
