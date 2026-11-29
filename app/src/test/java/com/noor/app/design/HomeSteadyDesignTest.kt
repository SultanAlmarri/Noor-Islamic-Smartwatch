package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.30) The home screen's large numbers stand still (the owner, 29 November 2026: "when I interact with it, like
 * scrolling through the day, for some reason the timer shifts to the left"):
 * - the time the Sun is dragged to (the readout's clock time) keeps its left and right edges wherever the Sun is taken,
 *   through 9:59 → 10:00, noon (AM → PM) and 12:59 → 1:00, in English and Arabic, Western and Arabic-Indic digits;
 * - the countdown keeps its edges from one second to the next (the Arabic-Indic digits are not tabular in Plex).
 * Measured on the laid-out text with the real font (Robolectric's native graphics); a few frames are saved for review
 * (build/design/steady_*). Software renders, not a phone.
 *
 * (0.32) And the dragged-to time stands in the middle of the screen, whatever the time: measured on the drawn pixels
 * (its white letters), within 3.5% of the screen's width of the middle, at every moment of the drag (the owner, 29
 * November 2026: "when I have the phone's or the app's language in Arabic, when I scroll through the day, the timer is
 * shifted to the left": 0.30 kept room for "ص" at the right, and the narrower "م" of the afternoon and evening left the
 * time well left of the middle). In every combination: the app in English or Arabic, Western or Arabic-Indic digits,
 * 12- or 24-hour, and the app in English on a phone in Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HomeSteadyDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var scrub by mutableStateOf<Double?>(null)

    private fun harness(): RenderHarness {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, previewScrub = scrub)
        }
        return h
    }

    private fun edges(tag: String): Pair<Float, Float> {
        rule.mainClock.advanceTimeBy(700)
        rule.waitForIdle()
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return b.left to b.right
    }

    /** The middle of the white letters drawn within the dragged-to time's bounds (px), and the screen's middle. */
    private fun inkMiddle(): Pair<Float, Float> {
        val b = rule.onNodeWithTag("scrub_time", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val root = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        var lo = Int.MAX_VALUE; var hi = -1
        val y0 = b.top.toInt().coerceAtLeast(0); val y1 = b.bottom.toInt().coerceAtMost(bmp.height - 1)
        val x0 = b.left.toInt().coerceAtLeast(0); val x1 = b.right.toInt().coerceAtMost(bmp.width - 1)
        fun white(x: Int, y: Int) = bmp.getPixel(x, y).let { c -> (c shr 16 and 255) >= 238 && (c shr 8 and 255) >= 238 && (c and 255) >= 238 }
        // (A letter's stroke: four white pixels side by side, within the time's own bounds; a star at night is smaller.)
        for (y in y0..y1) { var run = 0; for (x in x0..x1) { if (white(x, y)) { run++; if (run >= 4) { if (x - 3 < lo) lo = x - 3; if (x > hi) hi = x } } else run = 0 } }
        return (lo + hi) / 2f to root.width / 2f
    }

    private fun assertSteady(what: String, seen: List<Pair<String, Pair<Float, Float>>>) {
        val lefts = seen.map { it.second.first }; val rights = seen.map { it.second.second }
        val report = seen.joinToString { (k, e) -> "$k: ${"%.1f".format(e.first)}..${"%.1f".format(e.second)}" }
        println("$what: $report")
        assertTrue("$what moves sideways: $report", lefts.max() - lefts.min() <= 1f && rights.max() - rights.min() <= 1f)
    }

    @Test fun theNumbersStandStill() {
        val h = harness()
        h.start()
        rule.waitUntil(20_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // Dragging the Sun through the day: 6:30 to 18:30, across 9:59 → 10:00, 11:59 → 12:00 and 12:59 → 13:00.
        // (0.32: on into the night, through 10, 11 and 12 PM, where the Arabic time stood furthest left.)
        val minutes = listOf(6 * 60 + 30, 9 * 60 + 14, 9 * 60 + 59, 10 * 60, 11 * 60 + 41, 11 * 60 + 59, 12 * 60, 12 * 60 + 59, 13 * 60, 15 * 60 + 11, 17 * 60 + 47, 18 * 60 + 30,
            22 * 60 + 10, 23 * 60 + 41, 1 * 60 + 5)
        val inks = StringBuilder()
        val offMiddle = mutableListOf<String>()
        for ((name, s) in listOf(
            "en" to RenderHarness.DUBAI,
            "en_arabic_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC),
            "en_24h" to RenderHarness.DUBAI.copy(timeFormat = TimeFormat.H24),
            "ar" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC),
            // (0.32) Arabic with Western digits; Arabic with the 24-hour clock; the app in English on a phone in Arabic
            // (the phone's language is the process's default locale: String.format writes its digits, Formatter mends them).
            "ar_western_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.WESTERN),
            "ar_24h" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC, timeFormat = TimeFormat.H24),
            "phone_ar_app_en" to RenderHarness.DUBAI,
        )) {
            h.arabic = name.startsWith("ar")
            h.settings = s
            val before = java.util.Locale.getDefault()
            if (name.startsWith("phone_ar")) java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-AE"))
            val seen = minutes.map { m ->
                scrub = m / 1440.0
                val e = edges("scrub_time")
                val (ink, middle) = inkMiddle()
                val off = ink - middle
                inks.append("$name ${"%02d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60)} ink ${(off * 10).toInt() / 10f} px; ")
                // (3.5%: the colon stands still, so a one-digit hour (1 to 9) leaves its first slot empty on the left and
                // the drawn time's middle moves by half a slot between 9:59 and 10:00 (some 55 px of 1236 here, in every
                // 12-hour form); balanced about the middle, that alone is 2.2% either side, and in Arabic the wider "ص" of
                // the morning adds 0.5%.)
                if (kotlin.math.abs(off) > 0.035f * rule.activity.window.decorView.width)
                    offMiddle.add("$name at ${m / 60}:${m % 60} stands ${off.toInt()} px off the middle (more than 3.5% of ${rule.activity.window.decorView.width} px)")
                "%02d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60) to e
            }
            assertSteady("The dragged-to time ($name)", seen)
            scrub = 22 * 60.0 / 1440 + 10.0 / 1440; h.shot("steady_scrub_2210_$name"); scrub = 6 * 60.0 / 1440 + 30.0 / 1440; h.shot("steady_scrub_0630_$name")
            java.util.Locale.setDefault(before)
            scrub = 9 * 60.0 / 1440 + 59.0 / 1440; h.shot("steady_scrub_0959_$name")
            scrub = 10 * 60.0 / 1440; h.shot("steady_scrub_1000_$name")
            scrub = null
            rule.mainClock.advanceTimeBy(1000)
        }
        // The countdown, second by second (each digit's own width differs in Arabic-Indic).
        for ((name, s) in listOf("en" to RenderHarness.DUBAI, "en_arabic_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC), "ar" to RenderHarness.DUBAI.copy(numerals = Numerals.ARABIC_INDIC),
                "ar_western_digits" to RenderHarness.DUBAI.copy(numerals = Numerals.WESTERN), "phone_ar_app_en" to RenderHarness.DUBAI)) {
            h.arabic = name.startsWith("ar")
            h.settings = s
            val before = java.util.Locale.getDefault()
            if (name.startsWith("phone_ar")) java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-AE"))
            val seen = (0 until 12).map { i ->
                h.clock = RenderHarness.DEFAULT_NOW.plusSeconds(i * 7L)
                "+${i * 7}s" to edges("countdown")
            }
            assertSteady("The countdown ($name)", seen)
            h.shot("steady_countdown_$name")
            java.util.Locale.setDefault(before)
        }
        h.arabic = false
        h.clock = RenderHarness.DEFAULT_NOW
        println("Where the dragged-to time is drawn, off the middle: $inks")
        assertTrue("The dragged-to time stands off the middle: ${offMiddle.joinToString("; ")}", offMiddle.isEmpty())
    }
}
