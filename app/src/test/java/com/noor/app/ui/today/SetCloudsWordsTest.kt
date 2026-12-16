package com.noor.app.ui.today

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.app.sky.CloudLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * (16 December 2026) The ringing screen writes the Adhan's words in the middle of its sky, where at Asr the Sun and the
 * brightest cloud stand (SceneLayout.words). Behind them the brightest of the medium sky's clouds is eased down, as
 * behind the header's text: no cloud there is left brighter than [SetClouds.WORDS_CAP] (relative luminance), while far
 * above and below the words every cloud keeps its light, and the shade comes on by degrees, never as an edge.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SetCloudsWordsTest {
    @Test fun theCloudsBehindTheWordsAreEasedAndNoWhereElse() {
        val assets = RuntimeEnvironment.getApplication().assets
        val set = CloudSets.load(assets, "lo_broken")
        assertNotNull("lo_broken must load", set); set!!
        // The ringing screen on a 1080 x 2400 phone (SetCloudsDeckTest's), its words' middle 1000 px down, at Asr.
        val w = 1080f; val h = 2400f; val hy = 1560f; val focal = SetClouds.FOCAL * w; val dp = 2.625f
        val ring = CloudView(w, hy, focal, false) { y -> SkyView.ALT_TOP * ((hy - y) / hy).toDouble().coerceIn(0.0, 1.0).let { Math.pow(it, SkyView.ALT_POW) } }
        val el = 25.0
        val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
        val lt = Atmosphere.frame(el, 0.3, Math.toRadians(el), 2.1, 60.0, lut)
        val words = 1000f
        fun light(wordsY: Float) = CloudLight(
            el = el, sunAz = 0.05, sunElSeen = el, side = 0.5,
            moonLight = false, moonEl = 30.0, moonW = 0.0, moon = doubleArrayOf(0.04, 0.05, 0.08),
            glow = 0.0, light = lt, lut = lut, haze = 1.0, sunPart = 0.6,
            sunX = w * 0.55f, sunY = hy - focal * Math.tan(Math.toRadians(el)).toFloat(), dp = dp, glare = 0.8, glareColor = doubleArrayOf(1.0, 0.9, 0.7),
            textY = 15f, textR = 0.125f * h, textCap = SetClouds.TEXT_CAP,
            wordsY = wordsY, wordsR = if (wordsY > 0) 0.14f * h else 0f,
        )
        val leg = CloudLeg("lo_broken", 0f, 1f)
        val plain = SetClouds.compose(set, light(0f), leg, 0f, ring)
        val eased = SetClouds.compose(set, light(words), leg, 0f, ring)
        assertEquals(plain.w, eased.w); assertEquals(plain.h, eased.h)
        fun lum(p: Int): Double {
            fun lin(c: Int) = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * lin((p shr 16) and 0xFF) + 0.7152 * lin((p shr 8) and 0xFF) + 0.0722 * lin(p and 0xFF)
        }
        val rowY = { y: Int -> plain.y0 + (y + 0.5f) / plain.h * (plain.y1 - plain.y0) }
        val colX = { x: Int -> plain.x0 + (x + 0.5f) / plain.w * (plain.x1 - plain.x0) }
        var brightest = 0.0; var brightestBefore = 0.0; var farChanged = 0; var far = 0
        var nearest = Float.MAX_VALUE; var worst = 0.0
        val again = SetClouds.compose(set, light(0f), leg, 0f, ring)
        assertTrue("lit twice, alike", (0 until plain.px.size).all { plain.px[it] == again.px[it] })
        val rowShade = DoubleArray(plain.h)
        for (y in 0 until plain.h) {
            val sy = rowY(y)
            var s0 = 0.0; var s1 = 0.0
            for (x in 0 until plain.w) {
                val sx = colX(x)
                val i = y * plain.w + x
                if ((plain.px[i] ushr 24) < 8 || sx < 0f || sx > w) continue
                val l0 = lum(plain.px[i]); val l1 = lum(eased.px[i])
                // Far from the words (beyond the shade's reach): untouched, the thin deck over the window's top too.
                if (abs(sy - words) > 0.24f * h) { far++; if (plain.px[i] != eased.px[i]) { farChanged++; nearest = minOf(nearest, abs(sy - words)); worst = max(worst, abs(l1 - l0)) } }
                if ((plain.px[i] ushr 24) < 128) continue
                s0 += l0; s1 += l1
                if (abs(sy - words) < 0.03f * h) { brightest = max(brightest, l1); brightestBefore = max(brightestBefore, l0) }
            }
            rowShade[y] = if (s0 > 0) s1 / s0 else 1.0
        }
        if (farChanged > 0) println("Changed far from the words: $farChanged of $far, the nearest ${nearest / h} of the height away, by at most $worst")
        println("Behind the words the brightest cloud: ${"%.3f".format(brightestBefore)} -> ${"%.3f".format(brightest)}")
        assertTrue("the test has bright cloud behind the words ($brightestBefore)", brightestBefore > SetClouds.WORDS_CAP)
        // (Within 3 % of the height of their middle the shade is all but whole; 8-bit colour rounds up by a little more.)
        assertTrue("behind the words no cloud brighter than the cap ($brightest)", brightest <= SetClouds.WORDS_CAP + 0.02)
        assertTrue("far from the words the clouds keep their light ($farChanged of $far changed)", far > 1000 && farChanged == 0)
        // By degrees: where two neighbouring pixels, one above the other, were lit alike, the shade leaves them alike
        // (an edge in the shade would part them). (A row's light against the plain row's depends on how much bright
        // cloud the row holds, and so steps with the clouds' own shapes wherever the shade is not quite even.)
        var step = 0.0; var pairs = 0
        for (y in 1 until plain.h) for (x in 0 until plain.w) {
            val a = (y - 1) * plain.w + x; val b = y * plain.w + x
            if ((plain.px[a] ushr 24) < 250 || (plain.px[b] ushr 24) < 250) continue
            val la = lum(plain.px[a]); val lb = lum(plain.px[b])
            if (la < 0.2 || abs(la - lb) > 0.003) continue
            pairs++
            step = max(step, abs(lum(eased.px[a]) / la - lum(eased.px[b]) / lb))
        }
        var rowStep = 0.0
        for (y in 1 until plain.h) if (rowShade[y] < 1.0 || rowShade[y - 1] < 1.0) rowStep = max(rowStep, abs(rowShade[y] - rowShade[y - 1]))
        val rowPx = (plain.y1 - plain.y0) / plain.h
        println("Largest change of the shade between neighbours lit alike: ${"%.4f".format(step)} over $pairs pairs (rows of ${"%.1f".format(rowPx)} px; row against row ${"%.3f".format(rowStep)})")
        assertTrue("the test has neighbours lit alike in the shade ($pairs)", pairs > 1000)
        assertTrue("the shade comes on by degrees ($step between neighbours)", step < 0.02)
    }
}
