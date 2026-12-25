package com.noor.app.ui.weather

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.LocalSkyDiscs
import com.noor.app.ui.today.SkyDiscs
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.pow

/** The weather's header over a ground of one's own, and the contrast of its white letters with what is right beside them. */
abstract class HeroOverGround {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected var lang by mutableStateOf("en")
    /** The Moon, painted and told to the header; none: lit snow alone. */
    protected var moon by mutableStateOf<Offset?>(null)
    private val discs = SkyDiscs()

    protected fun show() {
        val x = WxFixture(); val now = x.today(15, 30); val r = x.reading(now)
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config, LocalSkyDiscs provides discs,
                LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize().onPlaced { discs.header = it }.drawBehind {
                    val m = moon
                    if (m == null) drawRect(Color(0xFFE6ECF2)) else {
                        drawRect(Color(0xFF101A38))
                        drawCircle(Brush.radialGradient(0f to Color(0xB07F92CC), 1f to Color(0x007F92CC), center = m, radius = 120f), 120f, m)
                        drawCircle(Color(0xFFE4E4E2), MOON, m)
                    }
                }) {
                    key(lang) {
                        Box(Modifier.padding(top = 86.dp, start = 22.dp, end = 22.dp)) {
                            WeatherHero(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, away = false, onNow = {})
                        }
                    }
                }
            }
        }
    }
    protected fun moonAt(at: Offset?) { moon = at; discs.moon = at?.let { SkyDiscs.Disc(it.x, it.y, MOON, 1f, 45f) } }
    protected fun picture(): Bitmap {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }
    private fun light(c: Int): Double {
        fun f(v: Int): Double { val s = v / 255.0; return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255)
    }
    protected fun lines(): List<Rect> = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }

    /** White against the ground right beside a line's letters (2 to 3 pixels off, past their soft edge), where [within] says: the middle of all. */
    protected fun beside(p: Bitmap, b: Rect, within: (Int, Int) -> Boolean = { _, _ -> true }): Double {
        val v = mutableListOf<Double>()
        for (y in b.top.toInt() until b.bottom.toInt()) for (x in b.left.toInt() - 4..b.right.toInt() + 4) {
            if (!within(x, y) || (-1..1).any { light(p.getPixel(x + it, y)) > 0.97 }) continue
            if (listOf(-3, -2, 2, 3).any { light(p.getPixel(x + it, y)) > 0.97 }) v += 1.05 / (light(p.getPixel(x, y)) + 0.05)
        }
        return v.sorted()[v.size / 2]
    }
    protected fun onMoon(at: Offset): (Int, Int) -> Boolean = { x, y -> hypot(x - at.x, y - at.y) < MOON - 2f }
    protected companion object { const val MOON = 17f }
}

/**
 * (Night hunt, 25 December 2026) "↑24° / ↓14°" and "Feels like 19°" stand on the scenery's land: over the arctic's lit snow they were
 * white on white, 2 to 1 beside the letters. Large bold words need 3 to 1 (WCAG 2, 1.4.3), whatever the land.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h400dp-420dpi")
class HeroReadsOverSnowTest : HeroOverGround() {
    @Test fun theSmallLinesReadOverLitSnow() {
        show(); val poor = mutableListOf<String>()
        for (l in listOf("en", "ar", "ur", "bn")) {
            lang = l; val p = picture()
            for ((i, b) in lines().takeLast(2).withIndex()) {
                val said = "$l, small line ${i + 1}: %.2f to 1".format(Locale.ROOT, beside(p, b).also { if (it < 3.0) poor += "$l, small line ${i + 1}: %.2f".format(Locale.ROOT, it) })
                println(said)
            }
        }
        assertEquals("over lit snow", emptyList<String>(), poor)
    }
}

/**
 * (Night hunt, 25 December 2026) On a December night the rising Moon passes behind "Clear" and the lines under it: disc and letters were
 * hard to tell apart. The letters read over it now, 3 to 1 at the least.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h400dp-420dpi")
class HeroReadsOverTheMoonTest : HeroOverGround() {
    @Test fun theWordsReadOverTheMoon() {
        show(); val poor = mutableListOf<String>()
        for (l in listOf("en", "ar")) {
            lang = l; moonAt(null); rule.waitForIdle(); val b = lines()
            for ((name, q) in listOf("the sky's word" to b[1], "the high and low" to b[2], "the feel" to b[3])) {
                val at = Offset(if (l == "en") q.right - 8f else q.left + 8f, q.center.y); moonAt(at)
                val c = beside(picture(), q, onMoon(at)); println("$l, the Moon behind $name: %.2f to 1".format(Locale.ROOT, c))
                if (c < 3.0) poor += "$l, $name: %.2f".format(Locale.ROOT, c)
            }
        }
        assertEquals("over the Moon", emptyList<String>(), poor)
    }
}
