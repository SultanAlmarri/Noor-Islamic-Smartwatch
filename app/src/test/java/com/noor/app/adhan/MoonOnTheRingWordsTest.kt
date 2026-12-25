package com.noor.app.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.MoonLook
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * (26 December 2026, seen on a real ringing screen) The Moon lay on the title of an alarm: "25 minutes before Fajr", the F gone in
 * its disc. The ringing screen as it is, over the user's scene at that moment: the Moon is in sight and on none of its words.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class MoonOnTheRingWordsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @After fun back() { RingDebug.skyAtMs = 0L }

    private class Case(val name: String, val at: String, val ui: RingUi)
    private fun alarm(title: String, facts: List<String>) = RingUi(true, null, title, title, facts, null, "Snooze 10 min", RingSky.Unknown)
    private fun prayer(p: Prayer) = RingUi(false, p, p.en, "Time for ${p.en}", listOf("Dubai"), "Makkah", null, RingSky.Unknown, adhan = true, dua = true)

    @Test fun theMoonLiesOnNoWord() {
        val zone = ZoneId.of("Asia/Dubai")
        val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.LOW, 0, 77L)
        val cases = listOf(
            Case("alarm_0334", "2026-12-26T03:34", alarm("25 minutes before Fajr", listOf("Fajr 5:39 AM", "Dubai"))),
            Case("alarm_0230", "2026-12-26T02:30", alarm("Wake the children for suhoor", listOf("25 minutes before Fajr", "Fajr 5:39 AM", "Dubai"))),
            Case("alarm_0500", "2026-12-28T05:00", alarm("30 minutes before Fajr", listOf("Fajr 5:40 AM", "Dubai"))),
            Case("isha", "2026-12-21T19:00", prayer(Prayer.ISHA)),
            Case("fajr", "2026-12-29T05:40", prayer(Prayer.FAJR)),
        )
        rule.mainClock.autoAdvance = false
        var i by mutableIntStateOf(0)
        var shown by mutableStateOf(false)
        RingDebug.skyAtMs = LocalDateTime.parse(cases[0].at).atZone(zone).toInstant().toEpochMilli()
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                CompositionLocalProvider(LocalAmbientMotion provides false) {
                    key(i) {
                        RingScreen(cases[i].ui, RingPhase.RINGING, clock = { cases[i].at.takeLast(5).trimStart('0') to "AM" }, onStop = {}, onSnooze = {}, onHide = {}, onDone = {},
                            insets = WindowInsets(0, 63, 0, 63),
                            scenery = { horizon, foot, on -> RingScenery(place, horizon, Modifier.fillMaxSize(), wordsFoot = foot, onShown = { shown = true; on() }, hidden = { !shown }) })
                    }
                }
            }
        }
        val root = rule.activity.window.decorView
        val wrong = ArrayList<String>()
        for (k in cases.indices) {
            if (k > 0) {
                MoonLook.drawnForTests = null; shown = false
                RingDebug.skyAtMs = LocalDateTime.parse(cases[k].at).atZone(zone).toInstant().toEpochMilli(); i = k
            }
            val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            repeat(40) { rule.mainClock.advanceTimeBy(32); shadowOf(android.os.Looper.getMainLooper()).idleFor(32, TimeUnit.MILLISECONDS); if (it % 8 == 7) root.draw(Canvas(b)) }
            File("build/design").mkdirs(); File("build/design/ring_moon_${cases[k].name}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val m = MoonLook.drawnForTests!!
            val words = rule.onAllNodes(hasAnyAncestor(hasTestTag("ring_words")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
                .fetchSemanticsNodes().map { n -> n.config[SemanticsProperties.Text].joinToString(" ") { it.text } to n.boundsInRoot }
            assertTrue("${cases[k].name}: the words are there ($words)", words.size >= 2)
            assertTrue("${cases[k].name}: the Moon is up and in sight (${m.visibility} at ${m.x}, ${m.y})", m.visibility > 0.5f && m.x > 0 && m.x < root.width && m.y > 0)
            println("MOON ${cases[k].name}: (${m.x}, ${m.y}) r ${m.radius}; view ${MoonLook.viewForTests.toList()}; words $words")
            for ((w, r) in words) if (m.x + m.radius > r.left && m.x - m.radius < r.right && m.y + m.radius > r.top && m.y - m.radius < r.bottom)
                wrong += "${cases[k].name}: the Moon (${m.x.toInt()}, ${m.y.toInt()}) lies on \"$w\" (${r})"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
