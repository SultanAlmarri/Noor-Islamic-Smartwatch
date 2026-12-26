package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.adhan.RingPlace
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.testing.steadyComposeRule
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (26 December 2026) The words of an alarm that is off, or skipped, on its card's glass, wherever the card stands on the page: 3:1. */
class AlarmCardContrastTest {
    @Test fun anAlarmThatIsOffIsReadOnItsGlass() {
        val worst = sortedMapOf<String, Double>()
        for (c in listOf(NightColors, DayColors)) for ((state, dim) in listOf("off" to AlarmCardDim.onGlass(false, false), "skipped" to AlarmCardDim.onGlass(true, true)))
            for (evening in listOf(false, true)) for (e in -18..75) {
                val b = Backdrop.of(e.toDouble(), evening, c.isDark)
                for (k in 0..10) for (glass in listOf(c.glass, c.glassRaised)) for ((what, ink) in listOf("what it is" to c.textSecondary, "its days" to c.goldText)) {
                    val card = glass.compositeOver(b.at(k / 10f)); val key = "${if (c.isDark) "dark" else "light"}, $state: $what"
                    worst[key] = minOf(worst[key] ?: 99.0, Sky.contrast(ink.copy(alpha = ink.alpha * dim).compositeOver(card), card))
                }
            }
        println("GLASS " + worst.entries.joinToString { (k, v) -> "$k %.2f".format(Locale.ROOT, v) })
        for ((what, k) in worst) assertTrue("$what: $k", k >= 3.0)
        assertTrue("off is quieter than skipped, skipped than on", AlarmCardDim.onGlass(false, false) < AlarmCardDim.onGlass(true, true) && AlarmCardDim.onGlass(true, true) < 1f)
    }
}

/**
 * (26 December 2026) The words on a card's sky, by the pixels drawn, every ten minutes of the day: its name (40 letters, English
 * and Arabic) and "Skip" 4.5:1, its large time 3:1; an alarm that is off, all of them 3:1. And its sky is one picture, kept.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h700dp-xhdpi")
class AlarmCardReadableTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private val zone = ZoneId.of("Asia/Dubai")
    private val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)

    private class Card(val at: java.time.Instant, val name: String, val on: Boolean, val skipped: Boolean, val width: Float, val text: Float, val rtl: Boolean, val theme: ThemeMode)
    private var card by mutableStateOf<Card?>(null)
    /** The same sky alone, as large as on the card: what stands behind the words. */
    private var alone by mutableStateOf<Pair<Card, Rect>?>(null)

    private fun lum(p: Int, over: Int = 0, share: Double = 0.0): Double {
        fun l(k: Int): Double { val c = ((p shr k and 255) * (1 - share) + (over shr k and 255) * share) / 255; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * l(16) + 0.7152 * l(8) + 0.0722 * l(0)
    }

    @Test fun theWordsOnTheCardsAreReadAllDay() {
        val english = "Wake up for Fajr and read one page today"; val arabic = "استيقظ لصلاة الفجر واقرأ صفحة من القرآن "
        assertEquals(40, english.length); assertTrue("${arabic.trim().length} letters", arabic.trim().length in 38..40)
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                Column {
                    Box(Modifier.height(340.dp)) { card?.let { k ->
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, k.text), LocalLayoutDirection provides if (k.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            NoorTheme(k.theme) { Box(Modifier.width(k.width.dp)) { key(k) {
                                val a = PrayerAlarm(1, Prayer.FAJR, 25, after = false, label = k.name, enabled = k.on)
                                val ring = PlannedAlarm(a, k.at.atZone(zone).toLocalDate(), k.at.plusSeconds(1500), k.at)
                                AlarmCard(a, ring, true, zone, com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12), false, false, {}, {}, {},
                                    skipped = if (k.skipped) ring else null, place = place)
                            } } }
                        }
                    } }
                    alone?.let { (k, r) -> val d = LocalDensity.current.density
                        key(k, r) { AlarmSkyStrip(place, k.at, null, { AlarmCardDim.night(k.on, k.skipped) }, Modifier.width((r.width / d).dp).height((r.height / d).dp)) } }
                }
            }
        }
        val root = rule.activity.window.decorView; val density = root.resources.displayMetrics.density
        /** Until the sky of [k] is worked out (on another thread) and kept: then the strip that stands alone has it from its first frame. */
        fun untilItsSkyIsThere(k: Card, r: Rect) {
            val key = listOf(place, k.at, null, r.width.roundToInt(), r.height.roundToInt(), density); val end = System.nanoTime() + 20_000_000_000L
            while (SkyStrip.ready(key) == null) { assertTrue("no sky for ${k.at} at ${r.size} within 20 seconds", System.nanoTime() < end); rule.waitForIdle(); Thread.sleep(1) }
        }
        fun picture(): Bitmap { rule.waitForIdle(); val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b)); return b }
        val bad = ArrayList<String>(); val worst = sortedMapOf<String, Pair<Double, String>>(); val out = File("build/design/alarmcards").apply { mkdirs() }
        val day = LocalDate.of(2026, 12, 26)
        for ((name, rtl) in listOf(english to false, arabic.trim() to true)) for ((width, text) in listOf(380f to 1f, 288f to 1.3f)) for ((on, skipped) in listOf(true to false, false to false, true to true)) for (m in 0 until 1440 step 10) {
            val k = Card(day.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant(), name, on, skipped, width, text, rtl, if (m % 20 == 0) ThemeMode.DARK else ThemeMode.LIGHT)
            alone = null; card = k; rule.waitForIdle()
            // (The sky is worked out on another thread.)
            rule.waitUntil(20_000) { rule.onAllNodesWithTag("alarm_sky", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val sky = rule.onNodeWithTag("alarm_sky", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val label = rule.onNode(hasText(name), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val clock = "%d:%02d".format(Locale.ROOT, (m / 60 + 11) % 12 + 1, m % 60)
            val time = rule.onNode(hasText(clock), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val toggle = rule.onAllNodes(isToggleable(), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
            if (m == 0 && (toggle.width > 120f || label.overlaps(toggle))) bad += "the name $label runs into the switch $toggle, $width dp"
            untilItsSkyIsThere(k, sky); alone = k to sky
            val b = picture(); val top = (340 * 2);
            // (Until its sky is there the strip is the plain night, one colour, on which white is always read: such a picture proves nothing.)
            assertTrue("the sky of ${k.at} is not in the picture", (1..20).map { b.getPixel((sky.width / 2).toInt(), top + (sky.height * 0.6f * it / 20).toInt()) }.distinct().size > 1)
            fun contrast(r: Rect, dim: Float, inner: Float, wash: Double = 0.0): Double {
                val ls = ArrayList<Double>()
                for (y in (r.top - sky.top + r.height * inner).toInt() until (r.bottom - sky.top - r.height * inner).toInt()) for (x in (r.left - sky.left).toInt() until (r.right - sky.left).toInt()) {
                    val p = b.getPixel(x.coerceIn(0, b.width - 1), (top + y).coerceIn(0, b.height - 1))
                    // (White of the strength [dim] on that very pixel, the capsule's shade under it.)
                    val back = lum(p, 0x0B1226, wash); val ink = if (dim >= 1f) 1.0 else lum(p, 0xFFFFFF, dim.toDouble())
                    ls += (ink + 0.05) / (back + 0.05)
                }
                ls.sort(); return ls[(ls.size * 0.01).toInt()]
            }
            val dim = AlarmCardDim.onSky(on, skipped); val state = if (!on) "off" else if (skipped) "skipped" else "on"; val small = if (on && !skipped) 4.5 else 3.0
            fun note(what: String, v: Double, least: Double) {
                val key = "$state $what ${width.toInt()} dp"; if (v < (worst[key]?.first ?: 99.0)) worst[key] = v to "%02d:%02d".format(Locale.ROOT, m / 60, m % 60)
                if (v < least) bad += "$key at %02d:%02d: %.2f".format(Locale.ROOT, m / 60, m % 60, v)
            }
            note("name", contrast(label, dim, 0f), small); note("time", contrast(time, dim, 0.18f), 3.0)
            if (on && !skipped) note("Skip", contrast(rule.onNode(hasText("Skip"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot, 1f, 0f, 0.30), 4.5)
            if (m % 240 == 30 || m == 1050 || m == 420) File(out, "${state}_${if (rtl) "ar" else "en"}_${width.toInt()}_%02d%02d.png".format(Locale.ROOT, m / 60, m % 60)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val report = worst.entries.joinToString("\n") { (k, v) -> "CARD $k: %.2f at %s".format(Locale.ROOT, v.first, v.second) }
        println(report); File(out, "contrast.txt").writeText(report + "\n" + bad.joinToString("\n"))
        assertTrue("${bad.size}:\n" + bad.take(60).joinToString("\n"), bad.isEmpty())
    }
}
