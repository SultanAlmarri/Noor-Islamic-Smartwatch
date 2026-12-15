package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.noor.alerts.AdhanService.Playing
import com.noor.app.adhan.RingPhase
import com.noor.app.adhan.RingScreen
import com.noor.app.adhan.RingSky
import com.noor.app.adhan.RingType
import com.noor.app.adhan.RingUi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.dp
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
 * (0.33) The ringing screen in every state a person can meet it in (docs/RING_033_NOTES.md lists them by file name):
 * one of the user's alarms and each prayer's alert under the sky of its own hour, in English and Arabic (Western and
 * Arabic-Indic digits, 12 and 24 hours), started softly, after the clock has moved on, ended, snoozed, leaving; on a
 * small phone, a tall one, a foldable's inner screen and a phone lying down; with text at 85%, 130% and 200%; and, as
 * rows of stills, what moves: the entrance, the light's breathing, Stop pressed, the leaving.
 *
 * It fails if a screen shows text in the other language, if any words leave the screen, or if the words over the sky
 * reach lower than where their contrast is measured to (`RingSky.TEXT_FLOOR`, `RingContrastTest`).
 * Pictures: build/design/ring/. Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h940dp-xhdpi")
class RingDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dubai = ZoneId.of("Asia/Dubai")
    private fun at(day: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 11, day, h, m, 0, 0, dubai).toInstant().toEpochMilli()

    private var ui by mutableStateOf<RingUi?>(null)
    private var phase by mutableStateOf(RingPhase.RINGING)
    private var clock by mutableStateOf<Pair<String, String?>?>(null)
    private val progress = mutableFloatStateOf(-1f)
    private var remaining by mutableStateOf<String?>(null)
    private val level = mutableFloatStateOf(1f)
    private var until by mutableStateOf<Pair<String, String?>?>(null)
    private val problems = mutableListOf<String>()
    /** Each still's words' top, in dp (0.33 review: one anchor for every variant). */
    private val tops = mutableMapOf<String, Float>()
    private val withDua = mutableSetOf<String>()
    private lateinit var h: RingShots
    private var type by mutableStateOf(RingType.Chosen)

    /** A phone's bars: the status bar over the top, the gesture bar under the foot (a phone lying down has thinner ones). */
    private fun bars(): WindowInsets = if (h.widthDp > h.heightDp) WindowInsets(top = 24.dp, bottom = 20.dp) else WindowInsets(top = 32.dp, bottom = 24.dp)

    /** The Sun's height over Dubai on 4 November at each alert (degrees; after noon?), as the app's engine gives it to a degree. */
    private val night = -23.5 to false
    private val fajrSun = -18.0 to false
    private val sunrise = -0.8 to false
    private val noon = 49.0 to false
    private val asrSun = 26.0 to true
    private val sunset = -1.0 to true
    private val ishaSun = -18.0 to true

    private fun sky(sun: Pair<Double, Boolean>) = RingSky.of(sun.first, sun.second)

    private fun alarm(ar: Boolean, indic: Boolean = false, h24: Boolean = false, label: String? = null, snooze: Boolean = true, sun: Pair<Double, Boolean> = night): RingUi {
        val t = if (h24) (if (indic) "٠٥:١٢" else "05:12") else if (ar) (if (indic) "٥:١٢ ص" else "5:12 ص") else "5:12 AM"
        val relation = if (ar) (if (indic) "٢٥ دقيقة قبل الفجر" else "25 دقيقة قبل الفجر") else "25 minutes before Fajr"
        val body = listOfNotNull(if (label != null) relation else null, (if (ar) "الفجر " else "Fajr ") + t, if (ar) "دبي" else "Dubai").joinToString(" · ")
        return ringUi(Playing(label ?: relation, body, at(4, 4, 47), 2, if (!snooze) null else if (ar) (if (indic) "غفوة ١٠\u00A0دقائق" else "غفوة 10\u00A0دقائق") else "Snooze 10\u00A0min",
            loop = true, maxSeconds = 600, snoozeMinutes = if (snooze) 10 else 0), ar, dubai, sky(sun))
    }

    private fun prayer(p: Prayer, ar: Boolean, time: String, sun: Pair<Double, Boolean>, sound: String?, day: Int = 4, parted: Boolean = false, friday: Boolean = false): RingUi {
        val name = if (friday) (if (ar) "الجمعة" else "Jumu’ah") else if (ar) p.ar else p.en
        val title = if (p == Prayer.SHURUQ) (if (ar) "الشروق · انتهى وقت الفجر" else "Shuruq · Fajr time has ended") else if (ar) "حان وقت صلاة $name" else "Time for $name"
        // (Every voice named here is one of the library's Adhans; Shuruq's is an alert sound.)
        return ringUi(Playing(title, "$time · ${if (ar) "دبي" else "Dubai"}", at(if (friday) 6 else day, 12, 0), prayer = p), ar, dubai, sky(sun), sound, parted, adhan = sound != null)
    }

    private fun set(u: RingUi, time: Pair<String, String?>, p: Float = -1f, left: String? = null, ph: RingPhase = RingPhase.RINGING, lvl: Float = 1f, snoozed: Pair<String, String?>? = null) {
        ui = u; clock = time; progress.floatValue = p; remaining = left; phase = ph; level.floatValue = lvl; until = snoozed
    }

    /** Saves the screen as it stands, and checks its words. */
    private fun shot(name: String, settle: Boolean = true): Bitmap {
        val bmp = if (settle) h.shot(name) else h.save(name)
        check(name)
        return bmp
    }

    /** (0.37) Whether [n] is within the du'a's card. */
    private fun inDua(n: androidx.compose.ui.semantics.SemanticsNode): Boolean {
        var p: androidx.compose.ui.semantics.SemanticsNode? = n
        while (p != null) { if (p.config.getOrNull(SemanticsProperties.TestTag) == "ring_dua") return true; p = p.parent }
        return false
    }

    private fun check(name: String) {
        val d = rule.density.density
        val w = h.widthDp * d; val ht = h.heightDp * d
        val nodes = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        for (n in nodes) {
            val texts = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            for (t in texts) {
                if (h.arabic && Regex("[A-Za-z]").containsMatchIn(t)) problems += "$name (Arabic screen): \"$t\""
                // (0.37) The du'a after the Adhan and its two hadiths are Arabic in every language (as on the Du'a page:
                // DuaDesignTest); everything else on an English screen is English.
                if (!h.arabic && Regex("[\\u0600-\\u06FF]").containsMatchIn(t) && !inDua(n)) problems += "$name (English screen): \"$t\""
            }
            if (n.config.contains(SemanticsProperties.Text)) {
                val b = n.boundsInRoot
                if (b.left < -0.5f || b.top < -0.5f || b.right > w + 0.5f || b.bottom > ht + 0.5f) problems += "$name: \"${texts.firstOrNull()}\" leaves the screen ($b in ${w}x$ht)"
            }
        }
        val words = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "ring_words" }?.boundsInRoot
        val foot = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "ring_foot" }?.boundsInRoot
        if (words == null || foot == null) { problems += "$name: the screen's parts were not found"; return }
        if (words.bottom > foot.top * RingSky.TEXT_FLOOR + 1f) problems += "$name: the words reach ${"%.2f".format(words.bottom / foot.top)} of the way down the sky (the light over the edge begins at ${RingSky.TEXT_FLOOR})"
        if (words.top < 0f) problems += "$name: the words are cut at the top"
        // (0.37 review, the owner's mock) With the du'a's card, the words move up and become smaller to stay in sight
        // above it: they stand clear of it, and are not held to the top anchor below.
        val dua = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "ring_dua" }?.boundsInRoot
        if (dua != null) {
            withDua += name
            // (Once settled, on a phone held upright; lying down, the card rises over the words and they give way.)
            if (!name.startsWith("motion_") && h.heightDp > h.widthDp && words.bottom > dua.top + 0.5f) problems += "$name: the words (${words.bottom / d} dp) reach under the du'a's card (${dua.top / d} dp)"
        }
        tops[name] = words.top / d
        // (0.33 review) Never touching the status bar: the bar the renders give (32 dp, 24 lying down) and a clear gap under it.
        val bar = if (h.widthDp > h.heightDp) 24f else 32f
        if (h.bars && words.top / d < bar + 11.5f) problems += "$name: the words come within ${"%.1f".format(words.top / d - bar)} dp of the status bar"
    }

    @Test fun everyState() {
        h = RingShots(rule)
        h.screen = { ui?.let { u -> RingScreen(u, phase, { clock }, {}, {}, {}, {}, progress = { progress.floatValue }, remaining = { remaining }, level = { level.floatValue }, snoozedAt = until, insets = bars(), type = type) } }
        h.start()

        // ---- What leads: the sizes of the name and the time, side by side (the first pass's, the chosen, a larger name) ----
        val types = listOf(RingType(name = 44f, nameAr = 48f, clock = 88f, label = 22f, alarmClock = 88f), RingType.Chosen, RingType(name = 72f, nameAr = 68f, clock = 34f, label = 34f, alarmClock = 60f))
        for (ar in listOf(false, true)) {
            h.arabic = ar
            val tag = if (ar) "ar" else "en"
            val am = if (ar) "ص" else "AM"
            h.sheet("type_adhan_$tag", types.mapIndexed { i, t -> type = t; set(prayer(Prayer.FAJR, ar, "5:12 $am", fajrSun, if (ar) "مكة المكرمة" else "Makkah"), "5:12" to am, 0.31f, "2:52"); shot("type_${i}_adhan_$tag") })
            h.sheet("type_alarm_$tag", types.mapIndexed { i, t -> type = t; set(alarm(ar), "4:47" to am); shot("type_${i}_alarm_$tag") })
        }
        type = RingType.Chosen; h.arabic = false

        // ---- A phone (360 x 800), English and Arabic ----
        for (ar in listOf(false, true)) {
            h.arabic = ar
            val tag = if (ar) "ar" else "en"
            val am = if (ar) "ص" else "AM"; val pm = if (ar) "م" else "PM"
            val makkah = if (ar) "مكة المكرمة" else "Makkah"
            set(alarm(ar), "4:47" to am); shot("alarm_fajr_$tag")
            set(prayer(Prayer.FAJR, ar, "5:12 $am", fajrSun, makkah), "5:12" to am, 0.31f, "2:52"); shot("adhan_fajr_$tag")
            set(prayer(Prayer.SHURUQ, ar, "6:25 $am", sunrise, if (ar) "عصفور" else "Sparrow"), "6:25" to am, 0.4f, "0:05"); shot("shuruq_$tag")
            set(prayer(Prayer.DHUHR, ar, "12:05 $pm", noon, makkah), "12:05" to pm, 0.62f, "1:16"); shot("adhan_dhuhr_$tag")
            set(prayer(Prayer.MAGHRIB, ar, "5:40 $pm", sunset, makkah), "5:40" to pm, 0.12f, "2:56"); shot("adhan_maghrib_$tag")
            set(prayer(Prayer.ISHA, ar, "6:55 $pm", ishaSun, makkah), "6:55" to pm, 0.86f, "0:28"); shot("adhan_isha_$tag")
            // Ended: what it was, and Done.
            set(prayer(Prayer.FAJR, ar, "5:12 $am", fajrSun, makkah, parted = true), "5:16" to am, 1f, null, RingPhase.ENDED); shot("ended_fajr_$tag")
            // Snoozed.
            set(alarm(ar), "4:47" to am, ph = RingPhase.SNOOZED, snoozed = "4:57" to am); shot("snoozed_$tag")
            // (0.33 review) Shuruq's alert sound played to its end: "Sound finished", not "Adhan".
            set(prayer(Prayer.SHURUQ, ar, "6:25 $am", sunrise, if (ar) "عصفور" else "Sparrow"), "6:25" to am, 1f, null, RingPhase.ENDED); shot("shuruq_ended_$tag")
        }
        // ---- English only: the rest of the day and the other kinds ----
        h.arabic = false
        set(prayer(Prayer.ASR, false, "3:14 PM", asrSun, "Madinah"), "3:14" to "PM", 0.5f, "1:44"); shot("adhan_asr_en")
        set(prayer(Prayer.DHUHR, false, "12:05 PM", noon, "Makkah", friday = true), "12:05" to "PM", 0.05f, "3:10"); shot("jumuah_en")
        set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, "Makkah", parted = true), "5:42" to "PM", 0.7f, "0:58"); shot("adhan_maghrib_clock_moved_on_en")
        set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, null), "5:40" to "PM"); shot("adhan_before_the_sound_en")
        set(alarm(false, snooze = false), "4:47" to "AM"); shot("alarm_no_snooze_en")
        set(alarm(false, label = "Wake the children for suhoor"), "4:47" to "AM"); shot("alarm_named_en")
        set(alarm(false, label = "Wake the children for suhoor"), "4:47" to "AM", ph = RingPhase.SNOOZED, snoozed = "4:57" to "AM"); shot("snoozed_named_en")
        set(alarm(false), "16:47" to null, ph = RingPhase.SNOOZED, snoozed = "16:57" to null); shot("snoozed_24h_en")
        set(alarm(false, sun = 38.0 to true).copy(title = "10 minutes after Dhuhr", facts = listOf("Dhuhr 12:05 PM", "Dubai")), "12:15" to "PM"); shot("alarm_by_day_en")
        // 24 hours, and Arabic-Indic digits.
        set(prayer(Prayer.ISHA, false, "18:55", ishaSun, "Makkah"), "18:55" to null, 0.2f, "2:40"); shot("adhan_isha_24h_en")
        h.arabic = true
        set(prayer(Prayer.FAJR, true, "٥:١٢ ص", fajrSun, "مكة المكرمة"), "٥:١٢" to "ص", 0.31f, "٢:٥٢"); shot("adhan_fajr_ar_indic")
        set(alarm(true, indic = true), "٤:٤٧" to "ص"); shot("alarm_fajr_ar_indic")
        set(alarm(true, indic = true, h24 = true), "٠٤:٤٧" to null); shot("alarm_fajr_ar_indic_24h")
        set(alarm(true, indic = true), "٤:٤٧" to "ص", ph = RingPhase.SNOOZED, snoozed = "٤:٥٧" to "ص"); shot("snoozed_ar_indic")
        h.arabic = false

        // ---- Text sizes ----
        for ((scale, tag) in listOf(0.85f to "085", 1.3f to "130", 2f to "200")) {
            h.fontScale = scale
            set(alarm(false, label = "Wake the children for suhoor"), "4:47" to "AM"); shot("alarm_text_${tag}_en")
            set(alarm(false), "4:47" to "AM"); shot("alarm_plain_text_${tag}_en")
            set(alarm(false), "4:47" to "AM", ph = RingPhase.SNOOZED, snoozed = "4:57" to "AM"); shot("snoozed_text_${tag}_en")
            h.arabic = true
            set(alarm(true), "4:47" to "ص"); shot("alarm_text_${tag}_ar")
            h.arabic = false
            set(prayer(Prayer.FAJR, false, "5:12 AM", fajrSun, "Makkah", parted = true), "5:14" to "AM", 0.5f, "1:40"); shot("adhan_text_${tag}_en")
            h.arabic = true
            set(prayer(Prayer.FAJR, true, "5:12 ص", fajrSun, "مكة المكرمة", parted = true), "5:14" to "ص", 0.5f, "1:40"); shot("adhan_text_${tag}_ar")
            h.arabic = false
        }
        h.fontScale = 1f

        // ---- Other screens: a small phone, a tall one, a foldable's inner screen, a phone lying down ----
        for ((w, ht, tag) in listOf(Triple(320, 568, "small"), Triple(412, 915, "tall"), Triple(673, 841, "fold"), Triple(800, 360, "landscape"), Triple(568, 320, "landscape_small"))) {
            h.size(w, ht)
            for (ar in listOf(false, true)) {
                h.arabic = ar
                val l = if (ar) "ar" else "en"
                set(alarm(ar), "4:47" to if (ar) "ص" else "AM"); shot("${tag}_alarm_$l")
                set(prayer(Prayer.MAGHRIB, ar, if (ar) "5:40 م" else "5:40 PM", sunset, if (ar) "مكة المكرمة" else "Makkah"), "5:40" to if (ar) "م" else "PM", 0.45f, "1:50"); shot("${tag}_adhan_$l")
            }
            h.arabic = false
            set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, "Makkah", parted = true), "5:44" to "PM", 1f, null, RingPhase.ENDED); shot("${tag}_ended_en")
            set(alarm(false), "4:47" to "AM", ph = RingPhase.SNOOZED, snoozed = "4:57" to "AM"); shot("${tag}_snoozed_en")
            h.arabic = true
            set(alarm(true), "4:47" to "ص", ph = RingPhase.SNOOZED, snoozed = "4:57" to "ص"); shot("${tag}_snoozed_ar")
            h.arabic = false
            if (tag == "small" || tag == "landscape") {
                h.fontScale = 2f
                set(alarm(false, label = "Wake the children for suhoor"), "4:47" to "AM"); shot("${tag}_alarm_text_200_en")
                set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, "Makkah", parted = true), "5:42" to "PM", 0.45f, "1:50"); shot("${tag}_adhan_text_200_en")
                set(alarm(false), "4:47" to "AM"); shot("${tag}_alarm_plain_text_200_en")
                h.arabic = true
                set(prayer(Prayer.MAGHRIB, true, "5:40 م", sunset, "مكة المكرمة", parted = true), "5:42" to "م", 0.45f, "1:50"); shot("${tag}_adhan_text_200_ar")
                h.arabic = false
                set(alarm(false, snooze = false), "4:47" to "AM"); shot("${tag}_alarm_no_snooze_text_200_en")
                set(alarm(false), "4:47" to "AM", ph = RingPhase.SNOOZED, snoozed = "4:57" to "AM"); shot("${tag}_snoozed_text_200_en")
                h.arabic = true
                set(alarm(true), "4:47" to "ص"); shot("${tag}_alarm_text_200_ar")
                h.arabic = false
                h.fontScale = 1f
            }
        }
        h.size(360, 800)

        // ---- The sky through a day and a night, one row (the Adhan's layout, the Sun at each height) ----
        val through = listOf(-30.0 to false, -18.0 to false, -12.0 to false, -6.0 to false, -0.8 to false, 6.0 to false, 20.0 to false, 60.0 to false, 20.0 to true, 6.0 to true, -0.8 to true, -6.0 to true, -12.0 to true, -18.0 to true)
        h.sheet("sky_through_the_day", through.mapIndexed { i, sun ->
            set(prayer(Prayer.ASR, false, "3:14 PM", sun, "Makkah"), "3:14" to "PM", 0.5f, "1:44"); shot("sky_%02d_%s_%s".format(i, sun.first.toInt().toString().replace("-", "m"), if (sun.second) "evening" else "morning"))
        })

        // ---- What moves, as stills ----
        h.bars = false
        // "Start softly": the light rises with the sound.
        h.sheet("motion_start_softly", listOf(0.05f, 0.3f, 0.65f, 1f).map { l ->
            set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, "Makkah"), "5:40" to "PM", 0.01f + l * 0.04f, "3:1${(9 - l * 9).toInt()}", lvl = l); shot("motion_soft_${(l * 100).toInt()}")
        })
        // (0.35) Stop pressed: the finger on it (the button gives under it), and let go of nowhere (no hand lifts here).
        set(prayer(Prayer.MAGHRIB, false, "5:40 PM", sunset, "Makkah"), "5:40" to "PM", 0.3f, "2:20")
        val pressed = mutableListOf(shot("motion_stop_0"))
        val stop = rule.onNodeWithTag("ring_stop")
        stop.performTouchInput { down(center) }
        h.advance(200)
        pressed += shot("motion_stop_pressed", settle = false)
        stop.performTouchInput { moveTo(Offset(center.x, -400f)); up() }
        h.advance(400)
        h.sheet("motion_stop", pressed)
        // The entrance, the breathing and the leaving, with the phone's animations on.
        h.motion = true
        h.generation++
        set(prayer(Prayer.FAJR, false, "5:12 AM", -14.0 to false, "Makkah"), "5:12" to "AM", 0.02f, "3:16")
        h.advance(16)
        var t = 0L
        h.sheet("motion_entrance", listOf(0L, 120L, 240L, 400L, 600L, 900L, 1400L).map { at -> h.advance(at - t); t = at; shot("motion_entrance_%04d".format(at), settle = false) })
        h.advance(2600 - t); t = 2600
        h.sheet("motion_breath", listOf(2600L, 3800L, 5000L, 6200L).map { at -> h.advance(at - t); t = at; shot("motion_breath_%04d".format(at), settle = false) })
        set(alarm(false), "4:47" to "AM")
        h.sheet("motion_alarm_beat", listOf(0L, 330L, 650L, 980L).map { step -> h.advance(if (step == 0L) 400 else 330); shot("motion_alarm_beat_%04d".format(step), settle = false) })
        set(prayer(Prayer.FAJR, false, "5:12 AM", -14.0 to false, "Makkah"), "5:12" to "AM", 0.5f, "1:40"); h.advance(600)
        phase = RingPhase.LEAVING
        h.sheet("motion_leaving", listOf(0L, 80L, 160L, 260L).map { step -> h.advance(if (step == 0L) 16 else 90); shot("motion_leaving_%04d".format(step), settle = false) })
        // The sound's end: the controls give way to Done.
        set(prayer(Prayer.FAJR, false, "5:12 AM", -14.0 to false, "Makkah"), "5:15" to "AM", 0.99f, "0:01"); h.advance(600)
        set(prayer(Prayer.FAJR, false, "5:12 AM", -14.0 to false, "Makkah", parted = true), "5:16" to "AM", 1f, null, RingPhase.ENDED)
        h.sheet("motion_ending", listOf(0L, 100L, 200L, 450L).map { step -> h.advance(if (step == 0L) 16 else 120); shot("motion_ending_%04d".format(step), settle = false) })
        // (0.33 review) Snoozing: Snooze goes, "Snoozed until" comes over the time it rings again, Stop stays (its gold goes out).
        set(alarm(false), "4:47" to "AM"); h.advance(600)
        set(alarm(false), "4:47" to "AM", ph = RingPhase.SNOOZED, snoozed = "4:57" to "AM")
        h.sheet("motion_snoozing", listOf(0L, 120L, 240L, 480L).map { step -> h.advance(if (step == 0L) 16 else 120); shot("motion_snoozing_%04d".format(step), settle = false) })

        // (0.33 review) One top anchor: every alarm of a size (with or without Snooze, by night or by day, ringing or
        // snoozed) puts its words' top at one height, and so does the Adhan with its ended screen and Shuruq: nothing
        // moves when one becomes another (0.37: but for an ended Adhan whose du'a is there, checked above instead). (An alarm and the Adhan are different pages, with different words, and the
        // alarm's stand higher, clear of the light over its taller controls; a name of the user's long enough to need
        // more lines rises with its own snoozed screen.)
        for (group in listOf(listOf("alarm_fajr_en", "alarm_no_snooze_en", "alarm_by_day_en", "snoozed_en"), listOf("alarm_named_en", "snoozed_named_en"),
                listOf("adhan_fajr_en", "ended_fajr_en", "shuruq_en"), listOf("alarm_fajr_ar", "snoozed_ar"), listOf("adhan_fajr_ar", "ended_fajr_ar"),
                listOf("tall_alarm_en", "tall_snoozed_en"), listOf("tall_adhan_en", "tall_ended_en"))) {
            val at = group.filter { it !in withDua }.associateWith { tops[it] }
            if (at.values.any { it == null } || at.values.filterNotNull().let { it.max() - it.min() } > 0.5f) problems += "the words' top differs between $at"
        }
        assertTrue("${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
        assertTrue("no picture was saved", h.saved.size > 80)
    }
}
