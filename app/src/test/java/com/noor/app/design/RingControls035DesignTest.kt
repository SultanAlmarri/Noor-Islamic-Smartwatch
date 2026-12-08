package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.noor.alerts.AdhanService.Playing
import com.noor.app.adhan.RingControls
import com.noor.app.adhan.RingPhase
import com.noor.app.adhan.RingScreen
import com.noor.app.adhan.RingSky
import com.noor.app.adhan.RingUi
import com.noor.app.adhan.ringUi
import com.noor.prayer.Prayer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.35) The ringing screen's controls after the slide (the owner: "I couldn't swipe to turn it off ... easy to use even
 * for sleeping people"; "top notch, the best in the world"; "breathtaking ... think outside the box"), four ways
 * ([RingControls]), each in the same moments: the Adhan of Fajr by night and of Dhuhr by day, an alarm with Snooze by
 * night and by day, and that alarm snoozed; in English and Arabic. Then, for GLOW (chosen) and ORB, what moves, as
 * stills: the halo's breath, Stop pressed, and the calm after Stop (the ring of light going out, the sky dimming).
 * Pictures: build/design/ring/c035_*.png, a sheet per style and language. Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h940dp-xhdpi")
class RingControls035DesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dubai = ZoneId.of("Asia/Dubai")
    private fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 11, 4, h, m, 0, 0, dubai).toInstant().toEpochMilli()

    private var ui by mutableStateOf<RingUi?>(null)
    private var phase by mutableStateOf(RingPhase.RINGING)
    private var clock by mutableStateOf<Pair<String, String?>?>(null)
    private var until by mutableStateOf<Pair<String, String?>?>(null)
    private var progress by mutableStateOf(-1f)
    private var remaining by mutableStateOf<String?>(null)
    private var style by mutableStateOf(RingControls.Chosen)

    private fun alarm(ar: Boolean, sun: Pair<Double, Boolean>): RingUi {
        val relation = if (ar) "25 دقيقة قبل الفجر" else "25 minutes before Fajr"
        val body = listOf((if (ar) "الفجر 5:12 ص" else "Fajr 5:12 AM"), if (ar) "دبي" else "Dubai").joinToString(" · ")
        return ringUi(Playing(relation, body, at(4, 47), 2, if (ar) "غفوة 10 دقائق" else "Snooze 10 min", loop = true, maxSeconds = 600, snoozeMinutes = 10), ar, dubai, RingSky.of(sun.first, sun.second))
    }

    private fun adhan(p: Prayer, ar: Boolean, time: String, sun: Pair<Double, Boolean>): RingUi {
        val name = if (ar) p.ar else p.en
        return ringUi(Playing(if (ar) "حان وقت صلاة $name" else "Time for $name", "$time · ${if (ar) "دبي" else "Dubai"}", at(12, 0), prayer = p), ar, dubai,
            RingSky.of(sun.first, sun.second), if (ar) "مكة المكرمة" else "Makkah", adhan = true)
    }

    @Test fun threeWays() {
        val h = RingShots(rule)
        h.screen = { ui?.let { u -> RingScreen(u, phase, { clock }, {}, {}, {}, {}, progress = { progress }, remaining = { remaining }, snoozedAt = until,
            insets = WindowInsets(top = 32.dp, bottom = 24.dp), controls = style) } }
        h.start()
        for (s in RingControls.entries) for (ar in listOf(false, true)) {
            style = s; h.arabic = ar
            val l = if (ar) "ar" else "en"
            val am = if (ar) "ص" else "AM"; val pm = if (ar) "م" else "PM"
            val name = "c035_${s.name.lowercase()}"
            val shots = mutableListOf<android.graphics.Bitmap>()
            fun set(u: RingUi, c: Pair<String, String?>, p: Float = -1f, left: String? = null, ph: RingPhase = RingPhase.RINGING, snoozed: Pair<String, String?>? = null) {
                ui = u; clock = c; progress = p; remaining = left; phase = ph; until = snoozed
            }
            set(adhan(Prayer.FAJR, ar, "5:12 $am", -18.0 to false), "5:12" to am, 0.31f, "2:52"); shots += h.shot("${name}_adhan_night_$l")
            set(adhan(Prayer.DHUHR, ar, "12:05 $pm", 49.0 to false), "12:05" to pm, 0.62f, "1:16"); shots += h.shot("${name}_adhan_day_$l")
            set(alarm(ar, -23.5 to false), "4:47" to am); shots += h.shot("${name}_alarm_night_$l")
            set(alarm(ar, 38.0 to true), "4:47" to am).also { clock = "12:15" to pm }; shots += h.shot("${name}_alarm_day_$l")
            set(alarm(ar, -23.5 to false), "4:47" to am, ph = RingPhase.SNOOZED, snoozed = "4:57" to am); shots += h.shot("${name}_snoozed_$l")
            h.sheet("${name}_sheet_$l", shots)
        }
        // ---- What moves (the phone's animations on) ----
        h.arabic = false; h.bars = false
        for (s in listOf(RingControls.GLOW, RingControls.ORB)) {
            style = s; h.motion = true
            val name = "c035_${s.name.lowercase()}_motion"
            for (alarm in listOf(false, true)) {
                h.generation++
                ui = if (alarm) alarm(false, -23.5 to false) else adhan(Prayer.FAJR, false, "5:12 AM", -14.0 to false)
                clock = (if (alarm) "4:47" else "5:12") to "AM"; progress = if (alarm) -1f else 0.4f; remaining = if (alarm) null else "1:58"; phase = RingPhase.RINGING; until = null
                h.advance(3000)
                val k = if (alarm) "alarm" else "adhan"
                // The breath: four moments of one (the Adhan's is 4.8 s, an alarm's 1.3 s).
                val step = if (alarm) 330L else 1200L
                val breath = (0 until 4).map { i -> if (i > 0) h.advance(step); h.save("${name}_${k}_breath_$i") }
                // Pressed: the finger on Stop (it gives a little and brightens).
                val stop = rule.onNodeWithTag("ring_stop")
                stop.performTouchInput { down(center) }
                h.advance(120)
                val pressed = h.save("${name}_${k}_pressed")
                stop.performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(center.x, -2000f)); up() }
                h.advance(300)
                // Stopped: the calm (as Stop, a volume key or the notification leave it).
                phase = RingPhase.LEAVING
                var t = 0L
                val calm = listOf(16L, 120L, 260L, 450L, 700L).map { at -> h.advance(at - t); t = at; h.save("${name}_${k}_calm_%03d".format(at)) }
                h.sheet("${name}_${k}_sheet", breath + pressed + calm)
            }
            h.motion = false
        }
        assertTrue(h.saved.size == RingControls.entries.size * 2 * 6 + 2 * 2 * 11)
    }
}
