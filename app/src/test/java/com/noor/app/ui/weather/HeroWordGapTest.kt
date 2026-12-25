package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (25 December 2026, approved by the owner) In Arabic and Urdu the hamza, the tanwin and the dots of the sky's word all but touched
 * the degrees over it (4 to 7 px on the phone, English 46). At least 6 dp stand between the letters as drawn now, and nothing
 * else moves: the high and low stay where they were, and English is as it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class HeroWordGapTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private data class Case(val lang: String, val size: Float, val numerals: Numerals, val code: Int, val hour: Int)
    private var case by mutableStateOf<Case?>(null)

    /** A line: its top on the screen, its height, and its letters' own highest and lowest point (px). */
    private class Line(val text: String, val top: Float, val height: Int, val inkTop: Float, val inkFoot: Float)
    private fun lines(): List<Line> {
        rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { n ->
                val laid = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(laid) }
                val t = laid.single(); val ink = inkOf(t)
                Line(t.layoutInput.text.text, n.positionInRoot.y, n.size.height, n.positionInRoot.y + ink.first, n.positionInRoot.y + ink.second)
            }.sortedBy { it.top }
    }

    /** The highest and the lowest row the letters are drawn on, without their shadow, from the line's top. */
    private fun inkOf(t: TextLayoutResult): Pair<Float, Float> {
        val pad = 60
        val bmp = android.graphics.Bitmap.createBitmap(t.size.width + 2 * pad, t.size.height + 2 * pad, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(bmp))
        canvas.translate(pad.toFloat(), pad.toFloat())
        t.multiParagraph.paint(canvas, androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Shadow.None, null)
        val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val rows = (0 until bmp.height).filter { y -> (0 until bmp.width).any { x -> (px[y * bmp.width + x] ushr 24) > 100 } }
        assertTrue("nothing drawn: ${t.layoutInput.text.text}", rows.isNotEmpty())
        return (rows.first() - pad).toFloat() to (rows.last() + 1 - pad).toFloat()
    }

    @Test fun theSkysWordStandsClearOfTheDegrees() {
        rule.setContent {
            val it = case ?: return@setContent
            val x = WxFixture(); x.set(x.code, x.today(0), 24, it.code); if (it.code == 3) x.set(x.cloud, x.today(0), 24, 100f)
            val now = x.today(it.hour); val r = x.reading(now)
            val base = LocalContext.current; val locale = Locale.forLanguageTag(it.lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, it.size),
                LocalLayoutDirection provides if (it.lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl) {
                NoorTheme(ThemeMode.DARK) {
                    key(it) { Box(Modifier.width(360.dp).height(500.dp)) {
                        WeatherHero(r, WxUnits(Formatter(it.lang == "ar", it.numerals, TimeFormat.H12), false), now, away = false, onNow = {})
                    } }
                }
            }
        }
        val px = rule.density.density
        val seen = mutableListOf<String>(); val close = mutableListOf<String>(); val moved = mutableListOf<String>()
        for (lang in listOf("en", "ar", "ur")) for (size in listOf(1f, 1.15f)) for (numerals in Numerals.entries)
            for ((code, hour) in listOf(0 to 12, 0 to 21, 2 to 12, 3 to 12, 45 to 8, 51 to 12, 61 to 12, 80 to 12, 71 to 12, 95 to 12)) {
                case = Case(lang, size, numerals, code, hour)
                val l = lines(); assertEquals("$case", 4, l.size)
                val gap = (l[1].inkTop - l[0].inkFoot) / px
                val name = "$lang x$size \"${l[0].text}\" \"${l[1].text}\": %.1f dp".format(Locale.ROOT, gap)
                seen += name; if (gap < 6f) close += name
                // The digits' line gives back the room under it (HeroGap.underDigits); what follows is set by the two spaces.
                val foot = l[0].top + l[0].height - with(Density(px, size)) { (HeroGap.digits * HeroGap.underDigits).roundToPx() }
                val both = (l[2].top - foot - l[1].height) / px; val was = if (lang == "en") 17f + 38f else 20f
                if (kotlin.math.abs(both - was) > 0.7f) moved += "$name: the high and low, both spaces %.1f dp, were %.1f".format(Locale.ROOT, both, was)
                val word = (l[1].top - foot) / px
                if (lang == "en" && kotlin.math.abs(word - 17f) > 0.4f) moved += "$name: the word %.1f dp under the degrees, was 17".format(Locale.ROOT, word)
            }
        println("HERO GAPS\n" + seen.distinct().joinToString("\n"))
        assertEquals("the high and low, and English, stay where they were", emptyList<String>(), moved)
        assertEquals("under 6 dp between the letters", emptyList<String>(), close.distinct())
    }
}
