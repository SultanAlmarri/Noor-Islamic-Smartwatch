package com.noor.app.ui.today

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (25 December 2026) On every screen the weather's words have their room before the first card, and the land's ground goes on under the cards' top. */
class WxMeltTest {
    @Test fun theWordsHaveTheirRoomOnEveryScreen() {
        var lowered = 0; var asBefore = 0
        for (height in 600..1000 step 10) for (status in listOf(24.dp, 38.dp, 52.dp)) for (font in listOf(1f, 1.3f, 2f)) for (bar in listOf(100.dp, 112.dp)) {
            val h = height.dp
            val hero = HomeLayout.of(h, status, bar, font, 380.dp).heroHeight
            val words = wxWordsTop(status, hero); val least = maxOf(164.dp, 156.dp * font.coerceAtMost(1.15f))
            val lift = WxMelt.lift(hero, h, words, 32.dp, font)
            val room = hero - lift + WxMelt.CARD - words
            assertTrue("$height dp, status bar $status, text $font: $room for the words", room >= least - 0.01.dp)
            // Where they have it, the cards stand where they did (40.5% of the screen, as measured on the owner's Samsung).
            val was = (hero + 10.dp - h * 0.405f).coerceAtLeast(0.dp) + 32.dp
            if (hero - was + WxMelt.CARD - words >= least) { assertEquals(was.value, lift.value, 0.001f); asBefore++ } else lowered++
            assertTrue("$height dp, status bar $status, text $font: the ground ends at the cards' top", hero - lift + 32.dp <= hero + WxMelt.UNDER)
        }
        assertTrue("both kinds of screen were tried ($lowered, $asBefore)", lowered > 0 && asBefore > 0)
    }
}
