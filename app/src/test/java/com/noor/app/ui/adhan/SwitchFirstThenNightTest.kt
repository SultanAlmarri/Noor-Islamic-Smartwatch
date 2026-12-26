package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.noor.app.adhan.RingPlace
import com.noor.app.data.Numerals
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.testing.steadyComposeRule
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) A touch on an alarm's switch: the switch sets off at once and is where it goes before the card's words and
 * its sky change; then the night falls, or lifts, and all of it is over within half a second.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h300dp-xhdpi")
class SwitchFirstThenNightTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    /** One picture: where the switch's white thumb begins (px), and the card's half with the words and the sky. */
    private class Look(val thumb: Int, val words: IntArray)

    @Test fun theSwitchIsThereBeforeTheNightFalls() {
        val zone = ZoneId.of("Asia/Dubai")
        val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)
        val at = LocalDateTime.parse("2026-12-26T12:34:00").atZone(zone).toInstant()
        var on by mutableStateOf(true)
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides true) {
                NoorTheme(ThemeMode.DARK) { Box(Modifier.width(380.dp)) {
                    val a = PrayerAlarm(1, Prayer.DHUHR, 10, after = true, label = "Leave", enabled = on)
                    AlarmCard(a, PlannedAlarm(a, at.atZone(zone).toLocalDate(), at.minusSeconds(600), at), true, zone,
                        Formatter(false, Numerals.WESTERN, TimeFormat.H12), false, false, {}, {}, { on = it }, place = place)
                } }
            }
        }
        val root = rule.activity.window.decorView
        fun picture() = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val sky = rule.onNodeWithTag("alarm_sky", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val toggle = rule.onAllNodes(isToggleable(), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        fun look(): Look {
            val b = picture(); val y = toggle.center.y.toInt()
            // (White, or greyed by the touch's own mark: neither the gold track nor the sky is.)
            val thumb = (toggle.left.toInt() until toggle.right.toInt()).firstOrNull { x ->
                val p = b.getPixel(x, y); val c = listOf(p shr 16 and 255, p shr 8 and 255, p and 255); c.min() > 195 && c.max() - c.min() < 14 } ?: -1
            val w = (sky.width * 0.5f).toInt(); val h = sky.height.toInt()
            return Look(thumb, IntArray(w * h).also { b.getPixels(it, 0, w, sky.left.toInt(), sky.top.toInt(), w, h) })
        }
        // (The hour's sky is worked out on another thread, and comes up softly.)
        rule.waitUntil(20_000) { rule.waitForIdle(); picture().getPixel(sky.center.x.toInt(), (sky.top + sky.height * 0.5f).toInt()) and 255 > 0x50 }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val wrong = mutableListOf<String>()
        for (to in listOf(false, true)) {
            val what = if (to) "switched on" else "switched off"
            val before = look()
            rule.onAllNodes(isToggleable(), useUnmergedTree = true).onFirst().performClick()
            assertEquals(what, to, on)
            val looks = (1..60).map { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); look() }
            assertTrue("$what: the thumb is not found", (looks + before).none { it.thumb < 0 })
            val end = looks.last(); val way = end.thumb - before.thumb
            assertTrue("$what: the switch did not move: $way px", kotlin.math.abs(way) > toggle.width * 0.25f)
            // (Its size changes under the finger by a few pixels; its way is more than half the switch.)
            val sets = looks.indexOfFirst { kotlin.math.abs(it.thumb - before.thumb) > kotlin.math.abs(way) * 0.25f }
            val there = looks.indexOfLast { kotlin.math.abs(it.thumb - end.thumb) > 1 } + 1
            val night = looks.indexOfFirst { !it.words.contentEquals(before.words) }
            val over = looks.indexOfLast { !it.words.contentEquals(end.words) } + 1
            println("SWITCH $what: sets off ${(sets + 1) * 16} ms, there ${(there + 1) * 16} ms, words and sky begin ${(night + 1) * 16} ms, over ${(over + 1) * 16} ms")
            if (sets !in 0..5) wrong += "$what: the switch sets off after ${(sets + 1) * 16} ms"
            if (night < 0) wrong += "$what: the words and the sky do not change"
            else if (night < there) wrong += "$what: the words and the sky begin after ${(night + 1) * 16} ms, the switch is there after ${(there + 1) * 16} ms"
            if ((over + 1) * 16 > 500) wrong += "$what: it is over after ${(over + 1) * 16} ms"
        }
        rule.mainClock.autoAdvance = true
        assertEquals("", wrong.joinToString("\n"))
    }
}
