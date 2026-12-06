package com.noor.app.ui.support

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.data.Numerals
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.Sky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.34) What is read on the Support page and its card is readable at every height of the Sun, morning and evening, in
 * both themes (WCAG AA, 4.5:1; the heart on its disc, a sign, 3:1): the words written straight on the page's sky, the
 * prices on their panes (plain glass, and the one with the gold wash), the card's lines and its gold link. And the
 * store's price is shown as the store wrote it, in the digits chosen in Minhad.
 */
class SupportLookTest {
    @Test fun everythingReadIsReadableAtEveryHourInBothThemes() {
        val worst = mutableMapOf<String, Double>()
        val where = mutableMapOf<String, String>()
        var at = ""
        fun note(key: String, fg: Color, bg: Color) { val r = Sky.contrast(fg.compositeOver(bg), bg); if (r < (worst[key] ?: 99.0)) { worst[key] = r; where[key] = at } }
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) {
            for (e in -90..90) for (evening in listOf(false, true)) {
                val b = Backdrop.of(e.toDouble(), evening, c.isDark)
                for (k in 0..10) {
                    val sky = b.at(k / 10f)
                    at = "Sun $e°, ${if (evening) "evening" else "morning"}, ${k * 10}% down the page"
                    // Straight on the sky: the headline, the sentence, "Give again" and the small print.
                    note("$name headline on the sky", c.textPrimary, sky)
                    note("$name sentence on the sky", SupportInk.sentence(c), sky)
                    note("$name small print on the sky", SupportInk.quiet(c), sky)
                    // The prices: on plain glass, and on the pane with the gold wash (as Tile draws it).
                    note("$name price on glass", c.textPrimary, c.glass.compositeOver(sky))
                    note("$name the money's name on glass", c.textSecondary, c.glass.compositeOver(sky))
                    note("$name price on the pane whose sheet is open", c.textPrimary, c.glassRaised.compositeOver(sky))
                    note("$name the money's name on the pane whose sheet is open", c.textSecondary, c.glassRaised.compositeOver(sky))
                    // The card and the notices: raised glass.
                    val raised = c.glassRaised.compositeOver(sky)
                    note("$name card title", c.textPrimary, raised)
                    note("$name card line", c.textSecondary, raised)
                    note("$name card link", c.goldText, raised)
                    note("$name notice on glass", c.textPrimary, c.glass.compositeOver(sky))
                    note("$name unavailable line", c.textSecondary, c.glass.compositeOver(sky))
                }
            }
        }
        val failing = worst.filter { it.value < 4.5 }
        assertTrue("below 4.5:1 somewhere in the day: $failing (where: ${where.filterKeys { it in failing }}; all: $worst)", failing.isEmpty())

        // The heart on its disc of sky: white, and pale gold once the disc is lit (over the brightest the lit disc gets).
        val look = IconTileLook.of(Tints.Pink)
        val pale = Color(0xFFFBEBC6)
        for (k in 0..10) {
            val t = k / 10f
            assertTrue("white heart at $t", Sky.contrast(Color.White, look.at(t)) >= 3.0)
        }
        // (The heart stands in the disc's middle band, 0.27..0.73 of its height; lit, the glow there is at most a third.)
        for (k in 3..7) {
            val t = k / 10f
            val lit = Color(0xFFE3C27E).copy(alpha = 0.60f * ((t - 0.2f) / 0.8f).coerceIn(0f, 1f) * 0.55f).compositeOver(look.at(t))
            assertTrue("pale heart on the lit disc at $t: ${Sky.contrast(pale, lit)}", Sky.contrast(pale, lit) >= 3.0)
        }
    }

    @Test fun thePriceIsTheStoresInMinhadsDigits() {
        // As the store wrote it, when its digits are the chosen ones.
        assertEquals("AED 18.99", SupportPrice.shown("AED 18.99", Numerals.WESTERN))
        assertEquals("$4.99", SupportPrice.shown("$4.99", Numerals.WESTERN))
        assertEquals("Rp 1.599.000", SupportPrice.shown("Rp 1.599.000", Numerals.WESTERN))
        assertEquals("1 234,50 €", SupportPrice.shown("1 234,50 €", Numerals.WESTERN))
        // Arabic-Indic digits chosen in Minhad: the digits only. The marks between them stay the store's (a "." is a
        // decimal point in one country's prices and a thousands mark in another's).
        assertEquals("١٨.٩٩ د.إ.\u200F", SupportPrice.shown("18.99 د.إ.\u200F", Numerals.ARABIC_INDIC))
        assertEquals("AED ١٨.٩٩", SupportPrice.shown("AED 18.99", Numerals.ARABIC_INDIC))
        assertEquals("Rp ١.٥٩٩.٠٠٠", SupportPrice.shown("Rp 1.599.000", Numerals.ARABIC_INDIC))
        // The store wrote Arabic-Indic digits and Western ones are chosen in Minhad: the Arabic marks have one meaning each.
        assertEquals("18.99 ج.م.", SupportPrice.shown("١٨٫٩٩ ج.م.", Numerals.WESTERN))
        assertEquals("1,599.00 ر.س.", SupportPrice.shown("١٬٥٩٩٫٠٠ ر.س.", Numerals.WESTERN))
        // The dots of an abbreviation are untouched.
        assertEquals("د.إ. ٧.٤٩", SupportPrice.shown("د.إ. 7.49", Numerals.ARABIC_INDIC))
        // For the eye, the figure is strong and the money's name quiet; the characters are the same, in the same order.
        val quiet = androidx.compose.ui.text.SpanStyle(color = Color.Gray)
        fun quietParts(p: String) = SupportPrice.written(p, quiet).let { a -> assertEquals(p, a.text); a.spanStyles.map { p.substring(it.start, it.end) } }
        assertEquals(listOf("AED"), quietParts("AED 18.99"))
        assertEquals(listOf("$"), quietParts("$4.99"))
        assertEquals(listOf("US$"), quietParts("US$99.99"))
        assertEquals(listOf("Rp"), quietParts("Rp 1.599.000"))
        assertEquals(listOf("€"), quietParts("1 234,50 €"))
        assertEquals(listOf("د.إ.\u200F"), quietParts("18.99 د.إ.\u200F"))
        assertEquals(listOf("د.إ."), quietParts("د.إ. ٧.٤٩"))
        assertEquals(emptyList<String>(), quietParts("1599"))
        // Nothing but the digits ever changes: the same amount, the same money, there and back.
        for (p in listOf("AED 369.99", "US$99.99", "₹ 8,900.00", "¥15,000", "CHF 89.00", "R$ 549,90")) {
            val indic = SupportPrice.shown(p, Numerals.ARABIC_INDIC)
            assertEquals(p, SupportPrice.shown(indic, Numerals.WESTERN))
        }
    }
}
