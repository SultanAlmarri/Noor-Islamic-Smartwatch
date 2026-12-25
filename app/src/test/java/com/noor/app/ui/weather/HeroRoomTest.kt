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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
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
 * (Night hunt, 25 December 2026) The weather's words on the sky end above the land's melt into the cards, however short the
 * header: at the largest text "Feels like" was half faded in it. Where there is room their spaces stay as they were.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class HeroRoomTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var lang by mutableStateOf("en")
    private var room by mutableStateOf<Dp?>(null)

    /** The texts' tops and feet, from the top down (px): the degrees, the sky's word, the high and low, the feel. */
    private fun lines(): List<Pair<Float, Float>> {
        rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.positionInRoot.y to it.positionInRoot.y + it.size.height }.sortedBy { it.first }
    }

    @Test fun theLastLineIsNeverInTheLandsMelt() {
        val x = WxFixture(); val now = x.today(6, 30); val r = x.reading(now)
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl) {
                val units = WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false)
                key(lang, room) {
                    Box(Modifier.width(360.dp).height(500.dp)) { WeatherHero(r, units, now, away = false, onNow = {}, room = room) }
                }
            }
        }
        val px = rule.density.density
        for (l in listOf("en", "ar", "ur")) {
            lang = l; room = null
            val free = lines(); assertEquals(l, 4, free.size)
            val whole = free.last().second / px
            // Room enough: nothing moves.
            room = (whole + 4).dp
            assertEquals("$l, with room", free, lines())
            // 10 dp too little: the last line ends where the melt begins, and only the two small lines have moved.
            room = (whole - 10).dp
            val short = lines(); assertEquals(l, 4, short.size)
            assertEquals("$l: the degrees and the word", free.take(2), short.take(2))
            assertTrue("$l: the last line ends at ${short.last().second / px} dp, the melt begins at ${whole - 10} dp", short.last().second / px <= whole - 10 + 1)
            // (The degrees' own box reaches under them by design.)
            for (i in 1 until 3) assertTrue("$l: line ${i + 1} over line ${i + 2}", short[i].second <= short[i + 1].first)
            // Far too little (no phone): the lines still stand under each other, whole.
            room = (whole - 90).dp
            val least = lines()
            assertEquals("$l: no line cut", free.map { it.second - it.first }, least.map { it.second - it.first })
            assertTrue("$l: under the word", least[1].second <= least[2].first)
        }
    }
}
