package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import com.noor.alerts.AdhanService
import com.noor.prayer.Prayer
import com.noor.wear.alert.WatchAdhanScreen
import com.noor.wear.alert.watchRing
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.hypot

/**
 * (Wear alerts audit, 16 December 2026) The watch's Adhan screen ([WatchAdhanScreen]) on the three round sizes (192 dp:
 * the smallest round watches; 208 dp; 225 dp: Galaxy Watch), in English, Arabic and Urdu: the prayer's name, its own time
 * (not the clock's), the place, "Hide and keep playing" and Stop, every one whole (not cut short) and inside the round
 * screen. Software renders to `build/screenshots/adhan_<size>_<lang>.png`, not photos of a watch. One class per size (the
 * size is the class's qualifiers), one test method each.
 */
abstract class WatchAdhanScreenCheck(private val dp: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Maghrib, 17:38 in Dubai, on a Friday (so Dhuhr would be Jumu'ah; Maghrib keeps its name). */
    private val maghrib = ZonedDateTime.of(2026, 11, 6, 17, 38, 0, 0, ZoneId.of("Asia/Dubai")).toInstant().toEpochMilli()
    private val jumuah = ZonedDateTime.of(2026, 11, 6, 12, 15, 0, 0, ZoneId.of("Asia/Dubai")).toInstant().toEpochMilli()

    private val expected = mapOf(
        "en" to listOf("Maghrib", "5:38 PM", "Hide and keep playing", "Stop"),
        "ar" to listOf("المغرب", "5:38 م", "إخفاء ومتابعة التشغيل", "إيقاف"),
        "ur" to listOf(null, null, "چھپائیں اور بجنے دیں", "روکیں"),
    )

    fun everyLanguageFitsTheRoundScreen() {
        var lang by androidx.compose.runtime.mutableStateOf("en")
        var at by androidx.compose.runtime.mutableLongStateOf(maghrib)
        rule.setContent {
            val config = TestConfigs.dubai(lang)
            androidx.compose.runtime.key(lang, at) {
                NoorWearTheme(config) { t ->
                    val p = AdhanService.Playing(title = "Time for Maghrib", body = "Dubai", atMs = at, prayer = if (at == jumuah) Prayer.DHUHR else Prayer.MAGHRIB)
                    WatchAdhanScreen(watchRing(p, config, t), onStop = {}, onHide = {})
                }
            }
        }
        val px = rule.activity.window.decorView.width.toFloat()
        val density = rule.activity.resources.displayMetrics.density
        assertEquals("the screen is $dp dp across", dp.toFloat(), px / density, 1f)
        for (l in listOf("en", "ar", "ur")) for (moment in listOf(maghrib, jumuah)) {
            lang = l; at = moment
            rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            val e = expected.getValue(l)
            if (moment == maghrib) {
                e[0]?.let { rule.onNodeWithText(it).assertExists() }
                e[1]?.let { rule.onNodeWithText(it).assertExists() }
            } else if (l == "en") rule.onNodeWithText("Jumu’ah").assertExists()
            rule.onNodeWithText(e[2]!!).assertExists()
            rule.onNodeWithText(e[3]!!).assertExists()
            rule.onNodeWithText("🇦🇪", substring = true).assertExists()   // (the place, with its flag)
            val where = "$dp dp, $l, ${if (moment == maghrib) "Maghrib" else "Jumu'ah"}"
            for (tag in listOf("ring_name", "ring_time", "ring_place")) whole(rule.onNodeWithTag(tag).fetchSemanticsNode(), "$tag ($where)")
            whole(rule.onNodeWithText(e[2]!!, useUnmergedTree = true).fetchSemanticsNode(), "Hide ($where)")
            whole(rule.onNodeWithText(e[3]!!, useUnmergedTree = true).fetchSemanticsNode(), "Stop ($where)")
            for (tag in listOf("ring_name", "ring_time", "ring_place", "ring_hide")) inside(rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot, px, "$tag ($where)")
            inside(rule.onNodeWithText(e[3]!!, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot, px, "Stop's word ($where)")
            // The two buttons apart: a sleepy tap for Stop never lands on Hide.
            val hide = rule.onNodeWithTag("ring_hide").fetchSemanticsNode().boundsInRoot
            val stop = rule.onNodeWithTag("ring_stop").fetchSemanticsNode().boundsInRoot
            assertTrue("Hide and Stop at least 6 dp apart ($where): $hide, $stop", stop.top - hide.bottom >= 6 * density)
            assertTrue("Stop at least 48 dp tall ($where)", stop.height >= 48 * density)
            val above = rule.onNodeWithTag("ring_place").fetchSemanticsNode().boundsInRoot
            assertTrue("the place and Hide do not meet ($where): $above, $hide", hide.top - above.bottom >= 2 * density)
            if (moment == maghrib) Shots.save(Shots.drawView(rule.activity.window.decorView), "adhan_${dp}_$l")
        }
    }

    /** A text shown whole: not ellipsized, nothing past its box. */
    private fun whole(n: SemanticsNode, what: String) {
        val results = mutableListOf<TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val r = results.single()
        // (A centred text is laid out across the whole room it is given, so Compose's own "overflows in width" says
        // nothing here: each line's ink is compared with the text's box instead.)
        assertFalse("$what overflows in height: '${r.layoutInput.text}'", r.didOverflowHeight)
        for (i in 0 until r.lineCount) {
            assertFalse("$what is cut short: '${r.layoutInput.text}'", r.isLineEllipsized(i))
            val w = r.getLineRight(i) - r.getLineLeft(i)
            assertTrue("$what is wider ($w px) than its box (${r.size.width} px): '${r.layoutInput.text}'", w <= r.size.width + 1f)
        }
    }

    /** [b] (px) inside the round screen [px] across: each of its corners within the circle (a pixel's grace). */
    private fun inside(b: Rect, px: Float, what: String) {
        val c = px / 2f
        for ((x, y) in listOf(b.left to b.top, b.right to b.top, b.left to b.bottom, b.right to b.bottom))
            assertTrue("$what reaches outside the round screen: $b on $px px", hypot(x - c, y - c) <= c + 1f)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class WatchAdhanScreen192Test : WatchAdhanScreenCheck(192) {
    @Test fun fitsTheSmallestRoundWatch() = everyLanguageFitsTheRoundScreen()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class WatchAdhanScreen208Test : WatchAdhanScreenCheck(208) {
    @Test fun fitsALargeRoundWatch() = everyLanguageFitsTheRoundScreen()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WatchAdhanScreen225Test : WatchAdhanScreenCheck(225) {
    @Test fun fitsAGalaxyWatch() = everyLanguageFitsTheRoundScreen()
}
