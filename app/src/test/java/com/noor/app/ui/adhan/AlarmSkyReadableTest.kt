package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.adhan.RingPlace
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) An alarm's words are read over its sky at every minute of the day. Google took the picture behind its
 * alarm's time away because the time was hard to read on it: so the drawn pixels decide, not the look. Every ten minutes of a
 * whole day, over Dubai in June and December, Oslo in June (no night) and Suva, on a common phone and on a narrow one with
 * large text: white on whatever is drawn where the letters stand (without the shade under them, which only helps) has 4.5:1
 * for the small line and 3:1 for the large time, everywhere but on one part in a hundred of their box.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h400dp-xhdpi")
class AlarmSkyReadableTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Town(val name: String, val lat: Double, val lon: Double, val zone: String, val date: LocalDate)
    private val towns = listOf(
        Town("dubai_june", 25.2048, 55.2708, "Asia/Dubai", LocalDate.of(2027, 6, 21)),
        Town("dubai_december", 25.2048, 55.2708, "Asia/Dubai", LocalDate.of(2026, 12, 26)),
        Town("oslo_june", 59.9139, 10.7522, "Europe/Oslo", LocalDate.of(2027, 6, 21)),
        Town("suva_december", -18.1416, 178.4415, "Pacific/Fiji", LocalDate.of(2026, 12, 26)),
    )

    private fun lum(p: Int): Double {
        fun l(v: Int): Double { val c = v / 255.0; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * l(p shr 16 and 255) + 0.7152 * l(p shr 8 and 255) + 0.0722 * l(p and 255)
    }

    @Test fun theWordsAreReadAtEveryMinute() {
        var shown by mutableStateOf<Triple<RingPlace, java.time.Instant, Pair<Float, Float>>?>(null)
        var ink by mutableStateOf(false)
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                shown?.let { (place, at, look) ->
                    val (width, text) = look
                    CompositionLocalProvider(LocalAmbientMotion provides false, LocalDensity provides Density(LocalDensity.current.density, text)) {
                        Box(Modifier.width(width.dp).padding(horizontal = 16.dp)) {
                            key(place, at) {
                                AlarmSkyHead(place, at) { a, b, _, shade ->
                                    val big = MaterialTheme.typography.displayLarge.merge(com.noor.app.ui.theme.Tabular)
                                        .copy(fontSize = 58.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp, shadow = if (ink) shade else null)
                                    val t = at.atZone(place.zone)
                                    ClockText("%d:%02d".format(java.util.Locale.ROOT, (t.hour + 11) % 12 + 1, t.minute) to (if (t.hour < 12) "AM" else "PM"), big, if (ink) a else Color.Transparent,
                                        Modifier.testTag("alarm_time"), markerColor = if (ink) b else Color.Transparent)
                                    FactsLine(listOf("Tomorrow", "15 min before Fajr"), MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, shadow = if (ink) shade else null),
                                        if (ink) b else Color.Transparent, Modifier.fillMaxWidth().padding(top = 2.dp, start = 8.dp, end = 8.dp).testTag("alarm_line"), center = true)
                                }
                            }
                        }
                    }
                }
            }
        }
        val root = rule.activity.window.decorView
        fun picture(): Bitmap { rule.waitForIdle(); val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b)); return b }
        val out = File("build/design/alarmsky").apply { mkdirs() }
        val bad = ArrayList<String>(); val report = StringBuilder()
        for (town in towns) for ((width, text) in listOf(412f to 1f, 320f to 1.3f)) {
            val zone = ZoneId.of(town.zone)
            val place = RingPlace(GeoPoint(town.lat, town.lon), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)
            var worstTime = 99.0 to ""; var worstLine = 99.0 to ""
            for (m in 0 until 1440 step 10) {
                val at = town.date.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant()
                ink = false; shown = Triple(place, at, width to text)
                val b = picture()
                // (Of each box, the brightest but one part in a hundred: a star is a point, the Sun or the Moon is not.)
                fun contrast(tag: String, inner: Boolean): Double {
                    val r = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                    val row = if (inner) r.height * 0.18f else 0f
                    val ls = ArrayList<Double>()
                    for (y in (r.top + row).toInt() until (r.bottom - row).toInt()) for (x in r.left.toInt() until r.right.toInt()) ls += lum(b.getPixel(x, y))
                    ls.sort(); return 1.05 / (ls[(ls.size * 0.99).toInt()] + 0.05)
                }
                val time = contrast("alarm_time", true)
                val lineBox = contrast("alarm_line", false)
                val clock = "%02d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60)
                if (time < worstTime.first) worstTime = time to clock
                if (lineBox < worstLine.first) worstLine = lineBox to clock
                if (time < 3.0) bad += "${town.name} ${width.toInt()} dp $clock: the time ${"%.2f".format(java.util.Locale.ROOT, time)}"
                if (lineBox < 4.5) bad += "${town.name} ${width.toInt()} dp $clock: the line ${"%.2f".format(java.util.Locale.ROOT, lineBox)}"
                if (m % 60 == 0 && width == 412f || m % 240 == 0) {
                    ink = true
                    picture().let { p -> Bitmap.createBitmap(p, 0, 0, (width * 2).toInt().coerceAtMost(p.width), (260 * 2).coerceAtMost(p.height)) }
                        .let { p -> File(out, "${town.name}_${width.toInt()}_${clock.replace(":", "")}.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            }
            report.appendLine("READ ${town.name} ${width.toInt()} dp x$text: the time at least ${"%.2f".format(java.util.Locale.ROOT, worstTime.first)} (${worstTime.second}), the line ${"%.2f".format(java.util.Locale.ROOT, worstLine.first)} (${worstLine.second})")
        }
        println(report); File(out, "contrast.txt").writeText(report.toString() + bad.joinToString("\n"))
        assertTrue("not readable, ${bad.size} moments:\n" + bad.take(60).joinToString("\n"), bad.isEmpty())
    }
}
