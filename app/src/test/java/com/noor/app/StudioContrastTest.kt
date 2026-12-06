package com.noor.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.ui.components.TonalColors
import com.noor.app.ui.watch.studio.skyInk
import com.noor.app.ui.watch.studio.tickInk
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.Sky
import com.noor.prayer.face.FaceTemplates
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Minhad Studio's words can be read (0.33; WCAG AA: 4.5:1 for text, 3:1 for large text and for signs), wherever they
 * stand on its page, at every height of the Sun, morning and evening, by night and by day:
 * - on the page's sky itself, where the gallery's name (large), its line, its tag, the line under the watch, the tools'
 *   names and the tabs' headings stand without glass under them;
 * - on a chosen picture (gold laid thinly over glass) and on a place's sheet (the glass made solid);
 * - a tool's sign on its round of glass; the tick on a chosen swatch, on every colour a face can have.
 * (Text on plain glass, on gold and on the segmented control's thumb is held by ThemeContrastTest and
 * SegmentedContrastTest.)
 */
class StudioContrastTest {
    @Test fun theStudiosWordsAreReadableEverywhere() {
        val worst = mutableMapOf<String, Double>()
        val where = mutableMapOf<String, String>()
        fun note(key: String, r: Double, at: String) { if (r < (worst[key] ?: 99.0)) { worst[key] = r; where[key] = at } }
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) {
            for (e in -90..90) for (evening in listOf(false, true)) {
                val b = Backdrop.of(e.toDouble(), evening, c.isDark)
                for (k in 0..10) {
                    val sky = b.at(k / 10f)
                    val at = "e=$e evening=$evening at=${k / 10f}"
                    fun on(ground: Color, ink: Color) = Sky.contrast(ink.compositeOver(ground), ground)
                    // On the sky itself, in the inks the page gives words there (skyInk: as they are, or darker where the
                    // light theme's night page is too dusky for its greys).
                    fun page(ink: Color) = skyInk(ink, c.textPrimary, b)
                    note("$name large name on sky", on(sky, c.textPrimary), at)
                    note("$name line on sky", on(sky, page(c.textSecondary)), at)
                    note("$name tag on sky", on(sky, page(c.goldText)), at)
                    note("$name heading on sky", on(sky, page(c.textMuted)), at)
                    // A chosen picture: gold at 16% over glass; its name in the ink of the text.
                    val tile = c.gold.copy(alpha = 0.16f).compositeOver(c.glass.compositeOver(sky))
                    note("$name chosen picture's name", on(tile, c.textPrimary), at)
                    // A place's sheet, and a chosen picture on it.
                    val sheet = c.glassRaised.compositeOver(b.at(0.5f))
                    for ((tn, ink) in mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted, "goldText" to c.goldText))
                        note("$name $tn on the sheet", on(sheet, ink), at)
                    // (What a place can hold: each picture's name in the ink of the text, round 1 of the critique: the
                    // grey read at 4.4:1 there at dawn.)
                    note("$name picture's name on the sheet", on(c.glass.compositeOver(sheet), c.textPrimary), at)
                    note("$name chosen picture's name on the sheet", on(c.gold.copy(alpha = 0.16f).compositeOver(c.glass.compositeOver(sheet)), c.textPrimary), at)
                    // A question (StudioAlert): its pane, a shade lighter than the sheet by night, over the page dimmed by half.
                    val pane = Color.White.copy(alpha = if (c.isDark) 0.07f else 0f).compositeOver(c.glassRaised.compositeOver(b.at(0.4f)))
                    // (Its words and its answers; no red on it: Reset's answer is gold, as Undo takes it back.)
                    for ((tn, ink) in mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "goldText" to c.goldText))
                        note("$name $tn on a question's pane", on(pane, ink), at)
                    // A tool: its sign on a round of glass on the sky (a sign: 3:1).
                    note("$name tool sign", on(TonalColors.fill(c).compositeOver(sky), c.textPrimary), at)
                }
            }
        }
        val large = setOf("large name on sky", "tool sign")
        val failing = worst.filter { (k, v) -> v < if (large.any { it in k }) 3.0 else 4.5 }
        assertTrue("unreadable somewhere in the day: $failing (where: ${where.filterKeys { it in failing }}; all: $worst)", failing.isEmpty())
        println("StudioContrastTest worst ratios: $worst")
    }

    /** The tick on a chosen swatch is dark on a light colour and white on a dark one: 3:1 at least on every colour offered. */
    @Test fun theTickOnAChosenSwatchShows() {
        val colours = FaceTemplates.Palette.entries.flatMap { listOf(it.accent, it.text, it.soft) } + FaceTemplates.swatches
        for (argb in colours) {
            val colour = Color(argb)
            val tick = tickInk(colour)
            val r = Sky.contrast(tick, colour)
            assertTrue("the tick on %08X: %.2f".format(argb, r), r >= 3.0)
        }
    }
}
