package com.noor.app.ui.components.alive

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.today.NightSky
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

/**
 * The pages' living sky (25 December 2026): what is read on it stays readable at every hour, it is the still sky when it
 * rests and always at the bars, it moves so slowly that no moment of it is seen as a movement, and its light and its stars
 * stand where they are.
 */
class LivingBackdropTest {
    private val aspect = 2400f / 1080f
    private val moments = listOf(0f, 9f, 23f, 41f, 58f, 77f, 120f, 303f)
    private fun light(e: Int, evening: Boolean) = PageLight(if (evening) 0.85f else 0.15f, e.toFloat(), emptyList())
    private fun BackdropField.at(x: Int, y: Int): Color { val k = (y * w + x) * 3; return Color(rgb[k].coerceIn(0f, 1f), rgb[k + 1].coerceIn(0f, 1f), rgb[k + 2].coerceIn(0f, 1f)) }

    @Test fun everyTextStaysReadableOnIt() {
        val f = BackdropField(); val worst = mutableMapOf<String, Pair<Double, String>>()
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) {
            val text = mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted,
                "goldText" to c.goldText, "success" to c.success, "danger" to c.danger)
            for (e in -90..90 step 2) for (evening in listOf(false, true)) for (t in moments) {
                f.paint(Backdrop.of(e.toDouble(), evening, c.isDark), light(e, evening), t, 1f, aspect)
                for (y in 0 until f.h step 3) for (x in 0 until f.w step 3) for (glass in listOf(c.glass, c.glassRaised)) {
                    val bg = glass.compositeOver(f.at(x, y))
                    for ((tn, fg) in text) {
                        val r = Sky.contrast(fg.compositeOver(bg), bg); val key = "$name $tn"
                        if (r < (worst[key]?.first ?: 99.0)) worst[key] = r to "e=$e evening=$evening t=$t x=$x y=$y"
                    }
                }
            }
        }
        println("LIVING contrast: $worst")
        assertTrue("below 4.5:1: ${worst.filterValues { it.first < 4.5 }}", worst.values.all { it.first >= 4.5 })
    }

    /** (The headings between the panes and the notes under them stand on the bare page.) */
    @Test fun whatStandsOnTheBarePageReadsToo() {
        val f = BackdropField(); val worst = mutableMapOf<String, Pair<Double, String>>()
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) for (e in -90..90 step 2) for (evening in listOf(false, true)) for (t in moments) {
            f.paint(Backdrop.of(e.toDouble(), evening, c.isDark), light(e, evening), t, 1f, aspect)
            for (y in f.h / 8..f.h * 88 / 100 step 2) for (x in 0 until f.w step 2) for ((tn, fg) in mapOf("textSecondary" to c.textSecondary, "textMuted" to c.textMuted, "goldText" to c.goldText)) {
                val bg = f.at(x, y); val r = Sky.contrast(fg.compositeOver(bg), bg); val key = "$name $tn"
                if (r < (worst[key]?.first ?: 99.0)) worst[key] = r to "e=$e evening=$evening t=$t x=$x y=$y"
            }
        }
        println("LIVING bare page: $worst")
        assertTrue("below 4.5:1 on the bare page: ${worst.filterValues { it.first < 4.5 }}", worst.values.all { it.first >= 4.5 })
    }

    @Test fun atRestItIsTheStillSky() {
        val f = BackdropField(); var most = 0f
        for (dark in listOf(true, false)) for (e in -30..80 step 5) for (evening in listOf(false, true)) {
            val b = Backdrop.of(e.toDouble(), evening, dark).let { it.copy(glow = it.glow.copy(alpha = 0f)) }
            f.paint(b, light(e, evening), 33f, 0f, aspect)
            for (y in 0 until f.h) for (x in 0 until f.w step 5) most = maxOf(most, apart(f.at(x, y), b.at(y / (f.h - 1f))))
        }
        assertTrue("at rest it differs from the still sky by $most of 255", most < 1.2f)
    }

    /** (The tab bar's fade and a page's bar are painted in the still sky's colours at the foot and at the head.) */
    @Test fun nothingDriftsAtTheBars() {
        val f = BackdropField(); val still = BackdropField(); var most = 0f
        for (dark in listOf(true, false)) for (e in -30..80 step 5) for (t in moments) {
            val b = Backdrop.of(e.toDouble(), true, dark).let { it.copy(glow = it.glow.copy(alpha = 0f)) }
            f.paint(b, light(e, true), t, 1f, aspect); still.paint(b, light(e, true), t, 0f, aspect)
            for (x in 0 until f.w) for (y in listOf(0, 1, 2, f.h - 1)) most = maxOf(most, apart(f.at(x, y), still.at(x, y)))
        }
        assertTrue("the bars' ground drifts by $most of 255", most < 1f)
    }

    /**
     * Too little is as wrong as too much (measured on the emulator, 25 December 2026: the first form changed half the page by
     * 0.5 of 255 in five seconds, and nobody saw it live): within five seconds a tenth of the page changes by 4 of 255 or more,
     * and no place by a whole step from one picture to the next, so no step of it is ever seen. In every five seconds of
     * its round, not on the whole (26 December 2026: the finished piece was filmed in ten seconds in which it all but stood).
     */
    @Test fun itLivesAndNoStepOfItIsSeen() {
        val fields = List(6) { BackdropField() }; val said = StringBuilder(); val wrong = StringBuilder()
        for (dark in listOf(true, false)) for ((name, e) in listOf("noon" to 42, "afternoon" to 20, "low Sun" to 4, "17:20" to 1, "dusk" to -6, "19:00" to -18, "night" to -60)) {
            val b = Backdrop.of(e.toDouble(), true, dark); var step = 0f; var least = 99f; var most = 0f; var at = 0
            for (s in 0 until 100) {
                val now = fields[s % 6]; now.paint(b, light(e, true), s.toFloat(), 1f, aspect)
                if (s >= 1) { val z = fields[(s - 1) % 6]; for (k in now.rgb.indices) step = maxOf(step, abs(now.rgb[k] - z.rgb[k]) * 255f) }
                if (s >= 5) {
                    val z = fields[(s - 5) % 6]; val five = ArrayList<Float>()
                    for (k in now.rgb.indices step 3) five += maxOf(abs(now.rgb[k] - z.rgb[k]), abs(now.rgb[k + 1] - z.rgb[k + 1]), abs(now.rgb[k + 2] - z.rgb[k + 2])) * 255f
                    five.sort(); val tenth = five[five.size * 9 / 10]; if (tenth < least) { least = tenth; at = s }; most = maxOf(most, tenth)
                }
            }
            val picture = step / BackdropField.PACE
            val line = "$name ${if (dark) "dark" else "light"}: in five seconds a tenth of the page moves by $least at the least (at $at s) and $most at the most; from one picture to the next $picture at most, of 255\n"
            said.append(line); if (least < 4f || picture >= 1f) wrong.append(line)
        }
        println("LIVING\n$said")
        assertTrue("too little or too much:\n$wrong", wrong.isEmpty())
    }

    /**
     * (26 December 2026) No more pictures than it needs: drawn at the pace each picture asks for the next one, no place changes
     * by a whole step of 255 from one to the next, at any hour, and most hours need far fewer than six a second.
     */
    @Test fun itAsksForNoMorePicturesThanItNeeds() {
        val said = StringBuilder(); val wrong = StringBuilder(); var all = 0f; var hours = 0
        for (dark in listOf(true, false)) for (e in listOf(-60, -30, -18, -12, -8, -6, -4, -2, 0, 1, 2, 4, 7, 10, 20, 42, 65)) for (evening in listOf(false, true)) {
            val f = BackdropField(); val last = FloatArray(f.rgb.size); val b = Backdrop.of(e.toDouble(), evening, dark); val l = light(e, evening)
            var t = 3f; var step = 0f; var at = 0f; var pictures = 0
            f.paint(b, l, t, 1f, aspect); f.rgb.copyInto(last)
            while (t < 99f) {
                t += 1f / f.pace; f.paint(b, l, t, 1f, aspect); pictures++
                for (k in last.indices) { val d = abs(f.rgb[k] - last[k]) * 255f; if (d > step) { step = d; at = t } }
                f.rgb.copyInto(last)
            }
            val pace = pictures / 96f; all += pace; hours++
            val line = "${if (dark) "dark" else "light"} e=$e ${if (evening) "evening" else "morning"}: %.1f pictures a second, a step of %.2f of 255 at most (at %.0f s)\n".format(pace, step, at)
            said.append(line); if (step >= 1f || pace > BackdropField.PACE + 0.1f) wrong.append(line)
        }
        println("PACE on the whole %.2f\n$said".format(all / hours))
        assertTrue("a step that may be seen:\n$wrong", wrong.isEmpty()); assertTrue("${all / hours} pictures a second on the whole", all / hours < 4.5f)
    }

    /** Round sunset the horizon's colour is on the Sun's side of the page, in both themes: redder there against blue than across from it. */
    @Test fun theSunsetsColourIsWhereTheSunIs() {
        val f = BackdropField()
        for (dark in listOf(true, false)) for (e in listOf(2, -2)) for (evening in listOf(true, false)) {
            var near = 0f; var far = 0f
            for (t in 0 until 300 step 5) {
                f.paint(Backdrop.of(e.toDouble(), evening, dark), light(e, evening), t.toFloat(), 1f, aspect)
                for (y in f.h / 4 until f.h) for (x in 0 until f.w / 3) {
                    val l = (y * f.w + x) * 3; val r = (y * f.w + f.w - 1 - x) * 3
                    val left = f.rgb[l] - f.rgb[l + 2]; val right = f.rgb[r] - f.rgb[r + 2]
                    near += if (evening) right else left; far += if (evening) left else right
                }
            }
            assertTrue("dark=$dark e=$e evening=$evening: near the Sun $near, across from it $far", near > far)
        }
    }

    /**
     * (The lead's look at the first film, 25 December 2026: amber taken down to the text's limit was brown and read as a stain
     * behind the rows.) In the dark theme nothing above the page's lowest fifth is warmer than the still sky there.
     */
    @Test fun nothingBrownStandsAmongTheCards() {
        val f = BackdropField(); val still = BackdropField(); var most = 0f; var where = ""
        for (e in -20..14) for (evening in listOf(true, false)) {
            val b = Backdrop.of(e.toDouble(), evening, true); val l = light(e, evening)
            still.paint(b, l, 0f, 0f, aspect)
            for (t in moments) {
                f.paint(b, l, t, 1f, aspect)
                for (y in 0 until f.h * 4 / 5) for (x in 0 until f.w) {
                    val k = (y * f.w + x) * 3
                    val warm = f.rgb[k] - maxOf(f.rgb[k + 2], f.rgb[k + 1] + 0.03f); val was = maxOf(0f, still.rgb[k] - still.rgb[k + 2])
                    val more = (warm - was) * 255f
                    if (more > most) { most = more; where = "e=$e evening=$evening t=$t x=$x y=$y" }
                }
            }
        }
        assertTrue("brown among the cards by $most of 255 ($where)", most <= 2f)
    }

    /** The horizon's glow is there from Fajr to Isha, strongest round sunrise and sunset, never by day and by night, and comes and goes evenly. */
    @Test fun theHorizonGlowsWhenItGlows() {
        for (e in listOf(-60f, -18f, 9f, 40f)) assertEquals("at $e", 0f, HorizonGlow.strength(e), 0.001f)
        for (e in listOf(-6f, -2f, 0f, 2f)) assertTrue("at $e: ${HorizonGlow.strength(e)}", HorizonGlow.strength(e) > 0.9f)
        assertTrue("at Fajr", HorizonGlow.strength(-15.8f) in 0.05f..0.35f)
        var last = HorizonGlow.strength(-19f)
        for (i in -1900..1000) { val s = HorizonGlow.strength(i / 100f); assertTrue("a jump at ${i / 100f}", abs(s - last) < 0.01f); last = s }
    }

    @Test fun theLightStandsOnTheSunsSide() {
        val f = BackdropField()
        val place = GeoPoint(21.4225, 39.8262) // Makkah
        val morning = PageLight.of(Instant.parse("2026-12-25T05:30:00Z"), place, emptyList())
        val evening = PageLight.of(Instant.parse("2026-12-25T13:30:00Z"), place, emptyList())
        assertTrue("morning ${morning.sunX}", morning.sunX < 0.25f); assertTrue("evening ${evening.sunX}", evening.sunX > 0.75f)
        for ((l, left) in listOf(morning to true, evening to false)) {
            var west = 0f; var east = 0f
            for (t in 0 until 600 step 10) {
                f.paint(Backdrop.of(l.sunUpDeg.toDouble(), !left, true), l, t.toFloat(), 1f, aspect)
                for (y in 0 until f.h) { west += lum(f.at(2, y)); east += lum(f.at(f.w - 3, y)) }
            }
            assertTrue("the light does not stand on the Sun's side (left=$left: left $west, right $east)", if (left) west > east else east > west)
        }
    }

    /** Against the almanac: over Makkah at 19:30 UTC on 25 December 2026 Orion's belt stands high in the south-east. */
    @Test fun theStarsAreTheSkysOwn() {
        val alnilam = NightSky.Star(84.0534, -1.2019, 1.69f, 25000)
        val l = PageLight.of(Instant.parse("2026-12-25T19:30:00Z"), GeoPoint(21.4225, 39.8262), listOf(alnilam))
        assertEquals("Alnilam is not in the page's sky", 1, l.stars.size)
        // (Worked out apart: sidereal time 4 h 27 min, so 61.8 degrees up and 39 degrees east of south.)
        assertEquals("Alnilam from left to right", 0.11f, l.stars[0].x, 0.01f); assertEquals("Alnilam from the top, in the page's width", 0.162f, l.stars[0].y, 0.01f)
        assertTrue("by day no star", PageLight.of(Instant.parse("2026-12-25T09:00:00Z"), GeoPoint(21.4225, 39.8262), listOf(alnilam)).stars.isEmpty())
    }

    private fun apart(a: Color, b: Color) = maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)) * 255f
    private fun lum(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
}
