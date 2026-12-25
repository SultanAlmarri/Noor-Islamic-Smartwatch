package com.noor.app

import android.app.Notification
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.22) The prayer countdown as a chip in the status bar, as Samsung's Clock shows its timer (the owner's wish): an
 * Android 16 Live Update. Android promotes only its own templates, so this notification has no custom view; its
 * chronometer counts to the prayer (or from it), and it asks to be promoted. On by default, with the notification.
 * (Robolectric stops at Android 15: whether a phone shows the chip is seen on the phone.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class LiveUpdateTest {
    @Test fun theCountdownCanBeAChipInTheStatusBar() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        // On by default, both.
        assertTrue(AppSettings().statusNotification)
        assertTrue(AppSettings().statusBarChip)
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val config = WearSync.configFor(s, 0L, app.container.timetables)!!
        val dubai = ZoneId.of("Asia/Dubai")

        // 9:37:16 on 4 Nov 2026: Dhuhr (12:05) 2:27:44 away.
        val before = ZonedDateTime.of(2026, 11, 4, 9, 37, 16, 0, dubai).toInstant()
        val c = StatusNotification.content(config, s, before, arabic = false)
        val f = com.noor.app.util.Formatter(false, s.numerals, s.timeFormat)
        // (The owner, 10 Dec 2026) Unlocked, in the shade: his layout, the countdown and the prayer with its time on the
        // first line (the countdown first in the text, drawn at the line's far end in a left-to-right shade), then the place,
        // then the date.
        val shade = StatusNotification.buildLive(app, app, c, before, f, nowBar = false)
        assertEquals("‏⁦‎−2:27:44⁩‏ ‪Dhuhr 12:05 PM‬", shade.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(shade.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith(c.place!!))
        assertEquals(c.place, shade.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().lines().first())
        assertTrue(shade.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().lines()[1].contains("Jumada"))
        // Locked on a Galaxy (Samsung's Now Bar): the prayer and its time, the countdown on the second line.
        val n = StatusNotification.buildLive(app, app, c, before, f, nowBar = true)
        assertNull("a custom view is never promoted", n.contentView)
        assertNull(n.bigContentView)
        // (0.27, the owner) The timer always carries Minhad's icon (0.24's switch to leave it out, and 0.23.2's ways of filling
        // its slot, are gone), and its countdown is always Minhad's (0.23.2's timer counted by the phone itself is gone).
        assertEquals(R.drawable.ic_notification, n.smallIcon.resId)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        // (0.22, the owner: the countdown was small, in the header, and in the phone's Arabic-Indic digits.) The title is
        // the countdown, written by Minhad in the app's digits; no chronometer of Android's, no "Next prayer".
        // (0.27) The countdown first in the text, after a right-to-left mark that draws it at the line's end in a
        // left-to-right shade (where Android shortens a long title, the prayer's time is cut, not the countdown).
        // (0.33, the owner's screenshot: an en space after the countdown, no dot between the prayer and its time.)
        // (0.35, the owner's photo of his Now Bar: Samsung's pill shows the title over the chip's text, so the countdown
        // appeared twice and the prayer was cut.) The title is the prayer and its time; the countdown opens the second line,
        // kept left to right, first in the text (Android's dots at a line's end never fall in it).
        assertEquals("\u200EDhuhr 12:05 PM", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text, text.startsWith("\u200E\u2066\u200E\u22122:27:44\u2069  ·  ") && text.contains("Jumada"))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertNull(n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue("asks to be promoted", n.extras.getBoolean(StatusNotification.EXTRA_REQUEST_PROMOTED))
        val big = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertTrue(big, big.contains("Jumada"))
        // Expanded: the countdown on a line of its own, then the place, then the date.
        assertEquals(big, listOf("\u2066\u200E\u22122:27:44\u2069", c.place), big.lines().take(2))
        assertEquals("\u2066\u200E\u22122:27:44\u2069", StatusNotification.chipText(c.countdown(before, f)))
        // (0.22.2) The chip in the app's digits whatever the phone's language: with the phone in Arabic, Western digits
        // chosen in Minhad stay Western (and Arabic-Indic chosen stay Arabic-Indic).
        val phoneLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-AE"))
            android.os.LocaleList.setDefault(android.os.LocaleList(java.util.Locale.forLanguageTag("ar-AE")))
            val w = com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.WESTERN, s.timeFormat)
            assertEquals("\u2066\u200E\u22122:27:44\u2069", StatusNotification.chipText(c.countdown(before, w)))
            val ai = com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.ARABIC_INDIC, s.timeFormat)
            assertEquals("\u2066\u200E\u2212\u0662:\u0662\u0667:\u0664\u0664\u2069", StatusNotification.chipText(c.countdown(before, ai)))
        } finally { java.util.Locale.setDefault(phoneLocale) }
        // With Arabic-Indic digits chosen in the app, the countdown is in them, whatever the phone's language.
        val ai = com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.ARABIC_INDIC, s.timeFormat)
        assertTrue(StatusNotification.buildLive(app, app, c, before, ai, nowBar = true).extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("\u200E\u2066\u200E\u2212\u0662:\u0662\u0667:\u0664\u0664\u2069"))

        // After the prayer, during its "since" period: "+" and the time since it.
        val after = ZonedDateTime.of(2026, 11, 4, 12, 20, 0, 0, dubai).toInstant()
        val a = StatusNotification.content(config, s, after, arabic = false)
        val m = StatusNotification.buildLive(app, app, a, after, f, nowBar = true)
        assertTrue(a.elapsed)
        assertTrue(m.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("\u200E\u2066\u200E+15:00\u2069"))
        assertEquals("\u200EDhuhr 12:05 PM", m.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("\u2066\u200E+15:00\u2069", StatusNotification.chipText("+15:00"))

        // (0.22.2) Laid out right to left, as the shade of a phone whose system is in Arabic lays it out (the owner's Galaxy
        // wrote "2:08:17−"): the sign stays before the digits, "−" and "+" alike.
        for (txt in listOf(StatusNotification.ltr("\u22122:08:17"), StatusNotification.ltr("+15:21"))) {
            val paint = android.text.TextPaint().apply { textSize = 40f }
            val lay = android.text.StaticLayout.Builder.obtain(txt, 0, txt.length, paint, 1000)
                .setTextDirection(android.text.TextDirectionHeuristics.RTL).build()
            val sign = txt.indexOfFirst { it == '\u2212' || it == '+' }
            val digit = txt.indexOfFirst { it.isDigit() }
            assertTrue("$txt: the sign is drawn after the digits", lay.getPrimaryHorizontal(sign) < lay.getPrimaryHorizontal(digit))
        }
        // (0.35) The second line in either direction of the shade: an English line left to right, the countdown on its left
        // (its sign first), the place after it; an Arabic line right to left, the countdown on its right, read first. (Its
        // direction from the mark before the countdown, as a text view of either shade lays it out: from the first strong
        // character, the view's where there is none.)
        for (rtlShade in listOf(false, true)) for (arabicLine in listOf(false, true)) {
            val place = if (arabicLine) "\u062F\u0628\u064A" else "Dubai"
            val line = StatusNotification.countLine("\u22122:08:17", place)
            val lay = android.text.StaticLayout.Builder.obtain(line, 0, line.length, android.text.TextPaint().apply { textSize = 40f }, 2000)
                .setTextDirection(if (rtlShade) android.text.TextDirectionHeuristics.FIRSTSTRONG_RTL else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).build()
            val x = { i: Int -> lay.getPrimaryHorizontal(i) }
            val tag = "shade ${if (rtlShade) "rtl" else "ltr"}, ${if (arabicLine) "ar" else "en"}: $line"
            assertTrue("$tag: the sign before the digits", x(line.indexOf('\u2212')) < x(line.indexOf("2:08")))
            if (arabicLine) assertTrue("$tag: the countdown right of the place", x(line.indexOf('\u2212')) > x(line.indexOf(place)))
            else assertTrue("$tag: the countdown left of the place", x(line.indexOf('\u2212')) < x(line.indexOf(place)))
        }

        // (0.22.3) The first line always fits on one line (the owner's Galaxy cut it to "−1:…"): (0.35) the prayer and its
        // time, the longest names and times, in both languages and both digit sets, at three font sizes on phones from 360 to
        // 448 dp wide, on Android's own shade and on One UI (its Now Bar's line, NOW_BAR_DP, the narrower). Where a line does
        // not fit, it is counted: the name is never cut by Minhad, nor left out.
        run {
            val names = listOf("Maghrib", "Jumu\u2019ah", "Shuruq", "\u0627\u0644\u0645\u063A\u0631\u0628", "\u0627\u0644\u062C\u0645\u0639\u0629", "\u0627\u0644\u0634\u0631\u0648\u0642")
            val times = listOf("12:07 PM", "11:45 PM", "10:58 AM", "\u0661\u0662:\u0660\u0667 \u0645", "12:07 \u0645")
            var total = 0; var extremes = 0
            val tooLong = java.util.TreeMap<String, Int>()
            for (samsung in listOf(false, true)) for (scale in listOf(1.0f, 1.15f, 1.3f)) for (wdp in listOf(360, 384, 411, 448)) {
                val cfg = android.content.res.Configuration(app.resources.configuration).apply { fontScale = scale; screenWidthDp = wdp }
                val ctx = app.createConfigurationContext(cfg)
                val dm = ctx.resources.displayMetrics
                val fits = StatusNotification.titleFits(ctx, (wdp * dm.density).toInt(), samsung)
                for (n in names) for (t in times) {
                    val (line, form) = StatusNotification.fitTitle(n, t, fits)
                    total++
                    assertTrue("the name is not whole: $line", line.toString().contains(n))
                    assertTrue("a countdown on the first line: $line", !line.toString().contains('\u2066'))
                    // On Android's own shade every combination, even impossible ones, fits with its time at every size here.
                    if (!samsung) assertTrue("does not fit at ${scale}x, $wdp dp: $line", fits(line) && form < StatusNotification.TITLE_NAME_ONLY)
                    if (!fits(line)) { extremes++; tooLong.merge("oneui ${scale}x $wdp dp", 1, Int::plus) }
                    val tAt = line.toString().indexOf(t.substringBefore(' '))
                    assertTrue("the order changed: $line", tAt < 0 || line.toString().indexOf(n) in 0 until tAt)
                    assertEquals("the time whole or not at all: $line", form < StatusNotification.TITLE_NAME_ONLY, tAt >= 0)
                }
            }
            println("titles: $total, too long even as the name alone: $extremes, by size: $tooLong")
            // What can really happen, the prayer known (so its implied AM/PM may be left out): on One UI's Now Bar at the usual
            // text size the time stays on the first line for every one of these, on every phone width.
            val real = listOf(
                Triple("Fajr", "5:17 AM", com.noor.prayer.Prayer.FAJR), Triple("\u0627\u0644\u0641\u062C\u0631", "5:17 \u0635", com.noor.prayer.Prayer.FAJR),
                Triple("Jumu\u2019ah", "12:07 PM", com.noor.prayer.Prayer.DHUHR), Triple("\u0627\u0644\u062C\u0645\u0639\u0629", "12:07 \u0645", com.noor.prayer.Prayer.DHUHR),
                Triple("Maghrib", "10:45 PM", com.noor.prayer.Prayer.MAGHRIB), Triple("\u0627\u0644\u0645\u063A\u0631\u0628", "10:45 \u0645", com.noor.prayer.Prayer.MAGHRIB),
                Triple("Isha", "11:59 PM", com.noor.prayer.Prayer.ISHA), Triple("Shuruq", "6:33 AM", com.noor.prayer.Prayer.SHURUQ), Triple("\u0627\u0644\u0634\u0631\u0648\u0642", "6:33 \u0635", com.noor.prayer.Prayer.SHURUQ),
                Triple("\u0627\u0644\u0645\u063A\u0631\u0628", "\u0665:\u0663\u0664 \u0645", com.noor.prayer.Prayer.MAGHRIB))
            for (scale in listOf(1.0f, 1.15f, 1.3f)) for (wdp in listOf(360, 384, 411, 448)) {
                val ctx = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { fontScale = scale; screenWidthDp = wdp })
                val fits = StatusNotification.titleFits(ctx, (wdp * ctx.resources.displayMetrics.density).toInt(), samsung = true)
                for ((n, t, p) in real) {
                    val (line, form) = StatusNotification.fitTitle(n, t, fits, p)
                    assertTrue("a real case lost its name: $line", line.toString().contains(n))
                    if (scale == 1.0f) assertTrue("a real case loses its time at ${scale}x, $wdp dp: $line", form < StatusNotification.TITLE_NAME_ONLY && fits(line))
                    else if (form >= StatusNotification.TITLE_NAME_ONLY || !fits(line)) println("on the Now Bar at ${scale}x on $wdp dp: '$line' (form $form, fits ${fits(line)})")
                }
            }
        }
        // The place with its city (the owner): "Umm Suqeim Second, Dubai"; none added where there is no context or a comma.
        run {
            val p = com.noor.app.data.ResolvedPlace(com.noor.prayer.GeoPoint(25.15, 55.2), java.time.ZoneId.of("Asia/Dubai"), "Umm Suqeim Second", "\u0623\u0645 \u0633\u0642\u064A\u0645 \u0627\u0644\u062B\u0627\u0646\u064A\u0629",
                true, "AE", "DU", null, "Dubai, United Arab Emirates", "\u062F\u0628\u064A\u060C \u0627\u0644\u0625\u0645\u0627\u0631\u0627\u062A")
            assertEquals("Umm Suqeim Second, Dubai", StatusNotification.withCity("Umm Suqeim Second", p, false))
            assertEquals("\u0623\u0645 \u0633\u0642\u064A\u0645 \u0627\u0644\u062B\u0627\u0646\u064A\u0629\u060C \u062F\u0628\u064A", StatusNotification.withCity("\u0623\u0645 \u0633\u0642\u064A\u0645 \u0627\u0644\u062B\u0627\u0646\u064A\u0629", p, true))
            assertEquals("Al Barsha South, Dubai", StatusNotification.withCity("Al Barsha South, Dubai", p, false))
            assertEquals("Dubai", StatusNotification.withCity("Dubai", p.copy(contextEn = "Dubai"), false))
        }

        // Minhad's own notification says no "Next prayer" either (its header showed it).
        assertNull(StatusNotification.build(app, app, c, before, f).extras.getCharSequence(Notification.EXTRA_SUB_TEXT))

        // Below Android 16 the notification keeps Minhad's own look (no chip there).
        assertFalse(StatusNotification.liveWanted(app, s))
        assertFalse(StatusNotification.promotedAllowed(app))
    }
}
