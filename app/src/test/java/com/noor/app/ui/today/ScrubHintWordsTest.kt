package com.noor.app.ui.today

import android.content.res.Configuration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.noor.app.R
import com.noor.app.ui.theme.NoorTypography
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (22 December 2026, the lead: keep the drag hint clear of the Sun's line and its marks, in all 11 languages, at 360 and
 * 411 dp and at large text.) Its room is now what lies between the line's sides (ScrubHint.place, ScrubHintClearTest),
 * and the capsule is shown only where its words at their smallest fit on two lines (ScrubHint.withHand), so no word is
 * ever cut. Here, in each language and at text sizes 1.0, 1.3 and 2.0: the narrowest room (dp) the words fit in, alone
 * and with the hand, so that it is still shown in rooms the line leaves on a phone (ScrubHintClearTest prints them:
 * 120 to 257 dp). Measured with Robolectric's text layout and the app's own font: near the phone's, not the phone's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScrubHintWordsTest {
    @Test fun theWordsFitInTheRoomsTheLineLeaves() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        val problems = ArrayList<String>()
        for (lang in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val cfg = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
            val ctx = app.createConfigurationContext(cfg)
            val text = ctx.getString(R.string.sky_scrub_hint_short)
            val rtl = lang in setOf("ar", "ur")
            for (fs in listOf(1f, 1.3f, 2f)) {
                val density = Density(2.625f, fs)
                val measurer = TextMeasurer(createFontFamilyResolver(ctx), density, if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr)
                val grow = if (fs > 1.15f) 1.15f / fs else 1f
                val style = ScrubHint.style(NoorTypography.labelLarge, grow)
                fun narrowest(hand: Boolean): Int = (80..400).first { room ->
                    ScrubHint.withHand(measurer, text, style, room.toFloat(), density).let { if (hand) it == true else it != null }
                }
                val alone = narrowest(false); val withHand = narrowest(true)
                println("ScrubHintWordsTest $lang text $fs: the words alone from $alone dp, with the hand from $withHand dp \"$text\"")
                // The narrowest room ScrubHint.place gives is MIN_ROOM_DP; most rooms are 150 dp and more.
                if (alone > 150) problems += "$lang text $fs: needs $alone dp"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
