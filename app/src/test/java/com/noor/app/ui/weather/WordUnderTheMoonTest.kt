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
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (25 December 2026, version seven at 11 PM) The Moon stood right behind the last letter of "Clear", a bright piece of it between the letters.
 * It keeps its place; the word goes down under it where it has room, as slowly as the Moon moves, and stays clear of the high and low.
 * Where it has none (Arabic, or the Moon lower still) the disc stands back behind the letters. Robolectric (build/design/moon_word_*.png).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h400dp-420dpi")
class WordUnderTheMoonTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val discs = SkyDiscs()
    private var lang by mutableStateOf("en")
    private var words by mutableStateOf(true)
    private var moon by mutableStateOf<Offset?>(null)
    private val radius = 17f

    private fun picture(): Bitmap {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }
    private fun light(c: Int) = (c shr 16 and 255) * 0.2126 + (c shr 8 and 255) * 0.7152 + (c and 255) * 0.0722
    /** The lines where they stand: the degrees, the sky's word, the high and low, the feel. */
    private fun lines(): List<Rect> = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }
    private fun stand(at: Offset?) { moon = at; discs.moon = at?.let { SkyDiscs.Disc(it.x, it.y, radius, 1f, 60f) }; rule.waitForIdle() }
    /** The letters' pixels in [b]: its top, its bottom. */
    private fun letters(b: Rect): IntRange {
        stand(null); val p = picture()
        val rows = (b.top.toInt()..b.bottom.toInt()).filter { y -> (b.left.toInt()..b.right.toInt()).any { x -> light(p.getPixel(x, y)) > 200 } }
        return rows.first()..rows.last()
    }
    /** How many of the disc's pixels the letters lie on, and the light of the rest of it (255: the Moon's own). */
    private fun disc(at: Offset, name: String? = null): Pair<Int, Double> {
        stand(at); words = true; val with = picture(); words = false; val without = picture(); words = true; rule.waitForIdle()
        if (name != null) File("build/design").apply { mkdirs() }.resolve("moon_word_$name.png").outputStream().use { with.compress(Bitmap.CompressFormat.PNG, 100, it) }
        var on = 0; var sum = 0.0; var n = 0
        for (y in (at.y - radius).toInt()..(at.y + radius).toInt()) for (x in (at.x - radius).toInt()..(at.x + radius).toInt()) {
            if (hypot(x - at.x, y - at.y) > radius - 1.5f) continue
            val a = light(with.getPixel(x, y)); if (abs(a - light(without.getPixel(x, y))) > 12) on++
            sum += a; n++
        }
        return on to sum / n
    }

    @Test fun theWordStandsUnderTheMoonNotBeforeIt() {
        val x = WxFixture(); val now = x.today(23); val r = x.reading(now)
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr, LocalSkyDiscs provides discs) {
                Box(Modifier.fillMaxSize().onPlaced { discs.header = it }.drawBehind { drawRect(Color(0xFF0A1226)); moon?.let { drawCircle(Color(0xFFD8D6D0), radius, it) } }) {
                    if (words) key(lang) { Box(Modifier.padding(top = 86.dp, start = 22.dp, end = 22.dp)) {
                        WeatherHero(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, away = false, onNow = {})
                    } }
                }
            }
        }
        rule.waitForIdle()
        val wrong = mutableListOf<String>()
        // Latin: behind the last letter, at the letters' foot (as seen), at their middle and at their head; behind the first letter.
        for (l in listOf("en", "de", "ru")) {
            lang = l; stand(null); val word = lines()[1]; val seen = letters(word); val range = lines()[2]; val high = seen.last - seen.first
            for ((name, at) in listOf("foot" to Offset(word.right - 6f, seen.first + high * 0.9f), "middle" to Offset(word.right - 6f, seen.first + high * 0.5f),
                "head" to Offset(word.right - 6f, seen.first.toFloat()), "first letter" to Offset(word.left + 12f, seen.first + high * 0.5f))) {
                val (on, lit) = disc(at, "${l}_${name.replace(' ', '_')}"); val now1 = lines()
                println("$l, $name: letters on $on px of the disc, its light $lit; the word at ${now1[1].top}, rest ${word.top}, the high and low at ${range.top}")
                if (on > 0) wrong += "$l, the Moon at the word's $name: letters lie on $on px of its disc"
                if (lit < 200) wrong += "$l, $name: the free Moon is dimmed to $lit"
                if (now1[1].bottom > range.top + 1f) wrong += "$l, $name: the word runs into the high and low"
                if (now1[2] != range) wrong += "$l, $name: the high and low move"
            }
            // The Moon far off, or well under the word: the word where it belongs.
            for (at in listOf(Offset(word.right + 400f, word.center.y), Offset(word.right - 6f, seen.last + 60f), Offset(word.right - 6f, word.top - 90f))) {
                stand(at); if (abs(lines()[1].top - word.top) > 0.5f) wrong += "$l: the word stands at ${lines()[1].top}, not ${word.top}, with the Moon at $at"
            }
            // It passes from the side and from above without a jump: a dp of the Moon's way moves the word by 6 dp at the most.
            for ((name, way) in listOf<Pair<String, (Int) -> Offset>>("from the side" to { k -> Offset(word.right + 200f - k * 2.6f, seen.first + high * 0.5f) }, "downwards" to { k -> Offset(word.right - 6f, word.top - 80f + k * 2.6f) })) {
                stand(way(0)); var before = lines()[1].top; var most = 0f
                for (k in 1..100) { stand(way(k)); val t = lines()[1].top; most = maxOf(most, abs(t - before)); before = t }
                println("$l, $name: at most $most px a step"); if (most > 6 * 2.6f * 1.6f) wrong += "$l, $name: the word jumps by $most px"
            }
        }
        // (26 December, on the phone at 12:20 AM and 10:32 PM: a grey disc in its own bright glow.) Under the digits, or with its middle well
        // below the word's letters while that comes back up, the Moon keeps its light.
        lang = "en"; stand(null); val word1 = lines()[1]; val seen1 = letters(word1); val digits = lines()[0]
        val foot = letters(Rect(digits.left, digits.top, digits.right, word1.top)).let { all -> val p = picture()
            all.first { y -> y > all.first + 40 && (digits.left.toInt()..digits.right.toInt()).none { x -> light(p.getPixel(x, y)) > 200 } || y == all.last } }
        val dim = mutableListOf<String>(); var asked = 0
        fun look(name: String, at: Offset) { asked++; val (on, lit) = disc(at, if (asked % 8 == 1) "keeps_$asked" else null); if (lit < 200) dim += "$name $lit (letters on $on px)" }
        for (d in listOf(14f, 21f, 28f)) look("$d px under the digits", Offset(digits.right - 60f, foot + d))
        for (k in 0..70) { val at = Offset(word1.right - 6f, seen1.first + k * 2f); stand(at); val now1 = seen1.last + lines()[1].top - word1.top
            if (at.y > now1 + radius * 0.55f) look("%.0f px under the word".format(Locale.ROOT, at.y - now1), at) }
        println("the Moon beside letters, $asked places, dimmed at: $dim"); if (asked < 10) wrong += "only $asked places"
        if (dim.isNotEmpty()) wrong += "the Moon is dimmed at ${dim.size} of $asked places beside the letters: ${dim.take(4)}"
        // Arabic has no such room: the disc behind the letters stands back, and is still seen.
        lang = "ar"; stand(null); val word = lines()[1]; val seen = letters(word)
        val (on, lit) = disc(Offset(word.left + 14f, (seen.first + seen.last) / 2f), "ar"); println("ar: letters on $on px, the disc's light $lit")
        if (lit > 175) wrong += "ar: the disc behind the letters shines with $lit of 214"
        if (lit < 60) wrong += "ar: the disc behind the letters is all but gone ($lit)"
        assertEquals("the sky's word and the Moon", emptyList<String>(), wrong)
    }
}
