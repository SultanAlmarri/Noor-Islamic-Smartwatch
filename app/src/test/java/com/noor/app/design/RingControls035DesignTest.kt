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
import com.noor.app.adhan.VoiceEnvelope
import com.noor.app.adhan.ringSkyAt
import com.noor.app.adhan.ringUi
import com.noor.prayer.GeoPoint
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
 * stills: the halo's breath and Stop pressed; the light following the Adhan's voice (0.35 review: Makkah's real
 * envelope, at moments of a phrase and of a pause); and the chosen way at Fajr, Dhuhr, Asr, Maghrib and Isha over
 * Dubai on 13 November 2026 (a young crescent after sunset), and an alarm at 3 a.m. on 25 November 2026 (the Moon a day
 * after full, high in the west), with Snooze (its gold button snoozes) and without (its gold button stops), each under the sky of its own moment, worked out as the phone does ([ringSkyAt]).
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
    private var voice by mutableStateOf(-1f)
    private val dubaiPoint = GeoPoint(25.2048, 55.2708)
    private fun moment(d: Int, h: Int, m: Int) = ringSkyAt(ZonedDateTime.of(2026, 11, d, h, m, 0, 0, dubai).toInstant(), dubaiPoint, dubai)

    private fun alarm(ar: Boolean, sun: Pair<Double, Boolean>): RingUi = alarm(ar, RingSky.of(sun.first, sun.second))
    private fun alarm(ar: Boolean, sky: RingSky, relation: String = if (ar) "25 دقيقة قبل الفجر" else "25 minutes before Fajr"): RingUi {
        val body = listOf((if (ar) "الفجر 5:12 ص" else "Fajr 5:12 AM"), if (ar) "دبي" else "Dubai").joinToString(" · ")
        // (As the alert writes it since 0.35: a space that does not break between the number and its unit.)
        return ringUi(Playing(relation, body, at(4, 47), 2, if (ar) "غفوة 10\u00A0دقائق" else "Snooze 10\u00A0min", loop = true, maxSeconds = 600, snoozeMinutes = 10), ar, dubai, sky)
    }

    private fun adhan(p: Prayer, ar: Boolean, time: String, sun: Pair<Double, Boolean>): RingUi = adhan(p, ar, time, RingSky.of(sun.first, sun.second))
    private fun adhan(p: Prayer, ar: Boolean, time: String, sky: RingSky): RingUi {
        val name = if (ar) p.ar else p.en
        return ringUi(Playing(if (ar) "حان وقت صلاة $name" else "Time for $name", "$time · ${if (ar) "دبي" else "Dubai"}", at(12, 0), prayer = p), ar, dubai,
            sky, if (ar) "مكة المكرمة" else "Makkah", adhan = true)
    }

    @Test fun threeWays() {
        val h = RingShots(rule)
        h.screen = { ui?.let { u -> RingScreen(u, phase, { clock }, {}, {}, {}, {}, progress = { progress }, remaining = { remaining }, snoozedAt = until,
            voice = { voice }, insets = WindowInsets(top = 32.dp, bottom = 24.dp), controls = style) } }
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
                h.sheet("${name}_${k}_sheet", breath + pressed)
            }
            h.motion = false
        }
        // ---- The light following the voice: the Adhan of Makkah at five moments, from its real envelope ----
        style = RingControls.Chosen; h.motion = true; h.generation++
        val makkah = VoiceEnvelope.parse(java.io.File("src/main/assets/voice/adhan_makkah.env").readBytes())!!
        ui = adhan(Prayer.ASR, false, "3:05 PM", moment(13, 15, 5)); clock = "3:06" to "PM"; progress = 0.2f; remaining = "2:40"; phase = RingPhase.RINGING; until = null
        // (Moments of a pause, rising, a phrase at its fullest, and falling away: the light eases to each in about a tenth of a second.)
        val moments = (0 until makkah.lengthMs.toInt() step 250).map { it.toLong() }
        val quiet = moments.first { it > 8_000 && makkah.at(it) < 0.1f }
        val loud = moments.first { it > quiet && makkah.at(it) > 0.95f }
        val picks = listOf(quiet, moments.first { it > quiet && makkah.at(it) in 0.35f..0.6f }, loud, moments.first { it > loud && makkah.at(it) < 0.5f }, moments.first { it > loud + 3_000 && makkah.at(it) < 0.12f })
        voice = makkah.at(picks[0]); h.advance(1600)
        val voiced = picks.mapIndexed { i, t -> voice = makkah.at(t); h.advance(400); h.save("c035_voice_$i") }
        h.sheet("c035_voice_sheet", voiced)
        voice = -1f; h.motion = false
        // ---- The time of day: the chosen way at each prayer's moment over Dubai, and an alarm at 3 a.m. ----
        style = RingControls.Chosen; h.bars = true
        for (ar in listOf(false, true)) {
            h.arabic = ar
            val l = if (ar) "ar" else "en"
            val am = if (ar) "ص" else "AM"; val pm = if (ar) "م" else "PM"
            // (Dubai's times on 13 November 2026, to the minute.)
            val day = listOf(Triple(Prayer.FAJR, "5:12" to am, moment(13, 5, 12)), Triple(Prayer.DHUHR, "12:00" to pm, moment(13, 12, 0)), Triple(Prayer.ASR, "3:05" to pm, moment(13, 15, 5)),
                Triple(Prayer.MAGHRIB, "5:32" to pm, moment(13, 17, 32)), Triple(Prayer.ISHA, "6:46" to pm, moment(13, 18, 46))).map { (p, c, sky) ->
                ui = adhan(p, ar, "${c.first} ${c.second}", sky); clock = c; progress = 0.4f; remaining = "1:58"; phase = RingPhase.RINGING; until = null
                h.shot("c035_day_${p.name.lowercase()}_$l")
            }
            // (0.35 review: its words agree with its time: 3:00 is 2 h 12 min before Fajr at 5:12.)
            ui = alarm(ar, moment(25, 3, 0), if (ar) "قبل الفجر بساعتين و12 دقيقة" else "2 h 12 min before Fajr"); clock = "3:00" to am; progress = -1f; remaining = null
            val withSnooze = h.shot("c035_day_alarm_3am_$l")
            // (The same alarm without Snooze: its gold button is Stop.)
            ui = ui!!.copy(snoozeLabel = null)
            h.sheet("c035_day_sheet_$l", day + withSnooze + h.shot("c035_day_alarm_3am_nosnooze_$l"))
        }
        assertTrue("${h.saved.size} pictures", h.saved.size == RingControls.entries.size * 2 * 6 + 2 * 2 * 6 + 6 + 2 * 8)
    }
}
