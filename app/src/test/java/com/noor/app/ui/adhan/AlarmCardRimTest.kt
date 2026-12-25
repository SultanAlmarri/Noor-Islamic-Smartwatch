package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (26 December 2026) In the light theme a hard white line ran round the sky at the top of every alarm's card: the light glass's lit edge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h700dp-xhdpi")
class AlarmCardRimTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var shown by mutableStateOf<Pair<Int, ThemeMode>?>(null)

    @Test fun noWhiteLineRoundTheSky() {
        val zone = ZoneId.of("Asia/Dubai"); val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)
        rule.setContent { CompositionLocalProvider(LocalAmbientMotion provides false) { shown?.let { (hour, theme) -> NoorTheme(theme) { Box(Modifier.width(380.dp)) { key(hour, theme) {
            val at = LocalDate.of(2026, 12, 26).atTime(hour, 0).atZone(zone).toInstant(); val a = PrayerAlarm(1, Prayer.FAJR, 25, after = false)
            AlarmCard(a, PlannedAlarm(a, LocalDate.of(2026, 12, 26), at, at), true, zone, Formatter(false, Numerals.WESTERN, TimeFormat.H12), false, false, {}, {}, {}, place = place)
        } } } } } }
        val root = rule.activity.window.decorView; val said = ArrayList<String>(); val bad = ArrayList<String>()
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) for (hour in listOf(1, 5, 12, 18, 22)) {
            shown = hour to theme; repeat(60) { rule.waitForIdle(); Thread.sleep(2) }
            val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            val r = rule.onNodeWithTag("alarm_sky", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            fun light(x: Int, y: Int) = b.getPixel(x, y).let { p -> ((p shr 16 and 255) * 0.30 + (p shr 8 and 255) * 0.59 + (p and 255) * 0.11) / 255 }
            // From the edge inwards, at the top's middle and at both sides (halfway down the sky, clear of the words): how much lighter than the sky just inside.
            val x = r.center.x.toInt(); val y = (r.top + 40).toInt(); val inside = 6
            val over = listOf("top" to (0..3).maxOf { light(x, r.top.toInt() + it) } - light(x, r.top.toInt() + inside),
                "start" to (0..3).maxOf { light(r.left.toInt() + it, y + 20) } - light(r.left.toInt() + inside, y + 20), "end" to (0..3).maxOf { light(r.right.toInt() - 1 - it, y + 20) } - light(r.right.toInt() - 1 - inside, y + 20))
            for ((where, v) in over) { val s = "$theme %02d:00 $where %.2f".format(Locale.ROOT, hour, v); said += s; if (v > 0.30) bad += s }
        }
        println("RIM " + said.joinToString("; "))
        assertTrue("lighter than the sky beside it by: " + bad.joinToString("; "), bad.isEmpty())
    }
}
