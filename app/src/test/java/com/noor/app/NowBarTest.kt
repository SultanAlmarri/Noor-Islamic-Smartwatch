package com.noor.app

import android.app.Notification
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.data.WearSync
import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * (0.35) The owner, 7 December 2026, with a photo of his Galaxy's lock screen (One UI 8, Android 16, the phone in Arabic,
 * Minhad in Arabic with Western digits): "this is the little thing, the timer I see on my lock screen. Is there any way to
 * optimize this lock screen timer thing so it looks right? This is on Samsung." Samsung's Now Bar, the pill at the foot of
 * the lock screen, showed Minhad's Live Update as «الفجر...  −6:45:33» over «−6:45:33»: One UI writes the notification's
 * title on its first line and the chip's text (setShortCriticalText) on its second, and the title then held the countdown
 * as well, so it was there twice and the prayer was cut.
 *
 * Now the title is the prayer and its time (StatusNotification.fitTitle, fitted to the Now Bar's line,
 * [StatusNotification.NOW_BAR_DP]), the second line the countdown. Held here, through the posted notification
 * ([StatusNotification.buildLive], One UI's room, a 411 dp phone): for every prayer (Fajr, Shuruq, Dhuhr, Jumu'ah, Asr,
 * Maghrib, Isha), in Arabic and English, 12- and 24-hour, Western and Arabic-Indic digits, at text sizes 1.0 and 1.3: the
 * first line holds the whole name and no countdown; at the usual size its time too, never cut in the Now Bar's line; the
 * second line is the whole countdown, sign first.
 *
 * Renders (`app/build/nowbar/`): a mock of the Now Bar at the size of the owner's photo, a dark pill about 300 dp wide,
 * Minhad's icon at its start, its two lines in a box of [StatusNotification.NOW_BAR_DP] beside it (the first at 16 sp
 * bold, the second at 14 sp: Minhad's measure of the template's sizes; One UI's own sizes and font are not known, and the
 * pill's width is read from one photo). Software renders (Robolectric's native graphics, Roboto and Noto Naskh), not the
 * phone. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class NowBarTest {
    private val out = File("build/nowbar").apply { mkdirs() }

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    /** One line as a notification's template draws it: one line, dots at its end, aligned to the start of the view. */
    private fun line(ctx: android.content.Context, text: CharSequence, sp: Float, bold: Boolean, color: Int) = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setTextColor(color)
        this.text = text
    }

    /** The Now Bar as in the owner's photo: a dark pill, Minhad's icon at its start, the title over the chip's text. */
    private fun pill(ctx: android.content.Context, title: CharSequence, second: CharSequence, rtl: Boolean): Triple<View, TextView, TextView> {
        val dp = ctx.resources.displayMetrics.density
        val t = line(ctx, title, 16f, true, 0xFFF4F4F4.toInt())
        val s = line(ctx, second, 14f, false, 0xFFA8A8AE.toInt())
        val textBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            // (The room of the two lines, outlined faintly so the renders show it.)
            background = GradientDrawable().apply { setStroke((1 * dp).toInt(), 0x33FFFFFF); cornerRadius = 4 * dp }
            addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(s, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val icon = FrameLayout(ctx).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFB4883A.toInt()) }
            addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_notification); setColorFilter(0xFFFFFFFF.toInt()) },
                FrameLayout.LayoutParams((22 * dp).toInt(), (22 * dp).toInt(), Gravity.CENTER))
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply { setColor(0xFF1C1C1E.toInt()); cornerRadius = 32 * dp }
            addView(icon, LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply { marginEnd = (10 * dp).toInt() })
            addView(textBox, LinearLayout.LayoutParams((StatusNotification.NOW_BAR_DP * dp).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        lay(row, (300 * dp).toInt())
        return Triple(row, t, s)
    }

    /** Pills in a grid, each with its label above it, on the lock screen's dark wallpaper. */
    private fun sheet(name: String, title: String, cells: List<List<Pair<String, View>>>) {
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; color = 0xFFDDDDDD.toInt() }
        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f; color = 0xFFFFFFFF.toInt(); isFakeBoldText = true }
        val gap = 24; val labelH = 40
        val colW = cells.flatten().maxOf { it.second.measuredWidth }
        val rowH = cells.map { r -> r.maxOf { it.second.measuredHeight } }
        val cols = cells.maxOf { it.size }
        val w = gap + cols * (colW + gap)
        val h = 70 + rowH.sumOf { it + labelH + gap }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFF2B3440.toInt())
        c.drawText(title, gap.toFloat(), 46f, head)
        var y = 70
        for ((ri, r) in cells.withIndex()) {
            for ((ci, cell) in r.withIndex()) {
                val x = gap + ci * (colW + gap)
                c.drawText(cell.first, x.toFloat(), y + 30f, label)
                c.save(); c.translate(x.toFloat(), (y + labelH).toFloat()); cell.second.draw(c); c.restore()
            }
            y += rowH[ri] + labelH + gap
        }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theNowBarShowsThePrayerOverItsCountdown() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Paint() // native graphics up
        val samsung = CountdownFit.samsung
        val rtlShade = StatusNotification.shadeRtl
        try {
            CountdownFit.samsung = { true }
            val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
            val config = WearSync.configFor(base, 0L, app.container.timetables)!!
                .copy(placeEn = "Umm Suqeim Second, Dubai", placeAr = "أم سقيم الثانية، دبي", placeNames = emptyMap())
            val zone = config.zone
            // Each prayer at a moment before it: Fajr as in the owner's photo (6:45:33 before it, 7 December 2026, a Monday:
            // Fajr 5:24 AM in Dubai), Jumu'ah on Friday 11 December, Shuruq
            // 25:15 before it (after Fajr's "since" half hour), Isha 35:15
            // before it (after Maghrib's), the others 1:23:45 before them on the 7th.
            val monday = LocalDate.of(2026, 12, 7); val friday = LocalDate.of(2026, 12, 11)
            fun at(day: LocalDate, p: Prayer) = config.day(day).instant(p)!!
            val cases = listOf(
                Triple("fajr", Prayer.FAJR, at(monday, Prayer.FAJR).minusSeconds(6L * 3600 + 45 * 60 + 33)),
                Triple("shuruq", Prayer.SHURUQ, at(monday, Prayer.SHURUQ).minusSeconds(25L * 60 + 15)),
                Triple("dhuhr", Prayer.DHUHR, at(monday, Prayer.DHUHR).minusSeconds(1L * 3600 + 23 * 60 + 45)),
                Triple("jumuah", Prayer.DHUHR, at(friday, Prayer.DHUHR).minusSeconds(4L * 3600 + 23 * 60 + 45)),
                Triple("asr", Prayer.ASR, at(monday, Prayer.ASR).minusSeconds(1L * 3600 + 23 * 60 + 45)),
                Triple("maghrib", Prayer.MAGHRIB, at(monday, Prayer.MAGHRIB).minusSeconds(1L * 3600 + 23 * 60 + 45)),
                Triple("isha", Prayer.ISHA, at(monday, Prayer.ISHA).minusSeconds(35L * 60 + 15)),
            )
            var checked = 0
            val formsSeen = java.util.TreeMap<String, java.util.TreeMap<Int, Int>>()
            for (arabic in listOf(true, false)) for (scale in listOf(1.0f, 1.3f)) {
                // The phone's language as the sheet's: Arabic for Minhad in Arabic (the owner's), English for English.
                StatusNotification.shadeRtl = { arabic }
                val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
                    fontScale = scale; if (arabic) setLocale(java.util.Locale("ar"))
                })
                val grid = ArrayList<List<Pair<String, View>>>()
                // The owner's photo as 0.34 wrote the title (the countdown, an en space, the prayer and its time), in the same
                // pill: the countdown twice, the prayer cut.
                if (scale == 1f) {
                    val f = Formatter(arabic, Numerals.WESTERN, TimeFormat.H12)
                    val (_, _, now) = cases.first()
                    val c = StatusNotification.content(config, base, now, arabic)
                    val cd = c.countdown(now, f)
                    if (arabic) assertEquals("the owner's moment", "−6:45:33", cd)
                    val mark = if (arabic) "‏" else "‎"
                    val old = if (arabic) "$mark${StatusNotification.ltr(cd)}$mark ${c.prayer} ${c.time}" else "$mark${StatusNotification.ltr(cd)}$mark ‪${c.prayer} ${c.time}‬"
                    val (vOld, tOld, _) = pill(ctx, old, StatusNotification.chipText(cd), arabic)
                    val n = StatusNotification.buildLive(ctx, app, c, now, f, nowBar = true)
                    val (vNew, tNew, _) = pill(ctx, n.extras.getCharSequence(Notification.EXTRA_TITLE)!!, StatusNotification.chipText(cd), arabic)
                    println("the owner's moment, ${if (arabic) "ar" else "en"}: 0.34's first line cut ${tOld.layout.getEllipsisCount(0)} characters; now ${tNew.layout.getEllipsisCount(0)}")
                    if (arabic) assertTrue("0.34's line was cut in the pill, as in the photo", tOld.layout.getEllipsisCount(0) > 0)
                    assertEquals("now: not cut", 0, tNew.layout.getEllipsisCount(0))
                    grid += listOf("0.34 (as in the owner's photo)" to vOld, "0.35" to vNew)
                    if (arabic) {
                        // What the photo says of the Now Bar's line, in Minhad's measure of the title (at the usual text size):
                        // «−6:45:33  الفجر…» fitted it, «−6:45:33  الفجر 5…» did not (One UI cut at the name). The room
                        // assumed ([StatusNotification.NOW_BAR_DP] less the margin) is never more than the photo shows.
                        val paint = StatusNotification.titlePaint(app)
                        val d = app.resources.displayMetrics.density
                        val fitted = android.text.Layout.getDesiredWidth("−6:45:33 الفجر…", paint) / d
                        val cut = android.text.Layout.getDesiredWidth("−6:45:33 الفجر 5…", paint) / d
                        val assumed = StatusNotification.NOW_BAR_DP * StatusNotification.LIVE_MARGIN
                        println("the Now Bar's line from the owner's photo: at least ${"%.1f".format(fitted)} dp, less than ${"%.1f".format(cut)} dp " +
                            "(Minhad's measure, 16 sp bold); assumed ${"%.1f".format(assumed)} dp")
                        assertTrue("the room assumed ($assumed dp) more than the photo shows ($fitted dp)", assumed <= fitted + 0.5f)
                    }
                }
                for ((name, prayer, now) in cases) {
                    val row = ArrayList<Pair<String, View>>()
                    for (tf in listOf(TimeFormat.H12, TimeFormat.H24)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
                        val s = base.copy(numerals = numerals, timeFormat = tf)
                        val f = Formatter(arabic, numerals, tf)
                        val c = StatusNotification.content(config, s, now, arabic)
                        assertEquals(name, prayer, c.event)
                        if (name == "jumuah") assertEquals(if (arabic) "الجمعة" else "Jumu’ah", c.prayer)
                        val n = StatusNotification.buildLive(ctx, app, c, now, f, nowBar = true)
                        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)!!
                        val cd = c.countdown(now, f)
                        val chip = StatusNotification.chipText(cd)
                        val label = "$name ${if (arabic) "ar" else "en"} ${scale}x $tf $numerals"
                        val form = StatusNotification.liveTitle(ctx, c).second
                        formsSeen.getOrPut("${if (arabic) "ar" else "en"} ${scale}x") { java.util.TreeMap() }.merge(form, 1, Int::plus)
                        // The first line: the whole name, no countdown; at the usual size its time too, within the Now Bar's line.
                        val t = title.toString()
                        assertTrue("$label: the name: $t", t.contains(c.prayer))
                        assertTrue("$label: a countdown on the first line: $t", !t.contains('⁦') && !t.contains(cd))
                        if (scale == 1f) assertTrue("$label: the time left the first line: $t (form $form)", form < StatusNotification.TITLE_NAME_ONLY)
                        // Drawn in the mock pill: nothing cut where the line was measured to fit, the countdown whole.
                        val (v, tv, sv) = pill(ctx, title, chip, arabic)
                        val fits = StatusNotification.titleFits(ctx)(title)
                        if (fits) assertEquals("$label: the first line cut in the pill: $t", 0, tv.layout.getEllipsisCount(0))
                        else println("$label: the first line wider than the Now Bar's line as measured: '$t' (form $form)")
                        assertEquals("$label: the countdown cut", 0, sv.layout.getEllipsisCount(0))
                        assertEquals(label, 1, tv.layout.lineCount)
                        // The second line, as the chip's text: the countdown, sign first, left to right.
                        assertEquals(label, "⁦‎$cd⁩", chip)
                        // The shade's card: the countdown opens the second line and the expanded text.
                        assertTrue(label, n.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains(StatusNotification.ltr(cd)))
                        assertTrue(label, n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().startsWith(StatusNotification.ltr(cd)))
                        row += "$name, ${if (tf == TimeFormat.H12) "12 h" else "24 h"}, ${if (numerals == Numerals.WESTERN) "Western" else "Arabic-Indic"} (form $form)" to v
                        checked++
                    }
                    grid += row
                }
                sheet("nowbar_${if (arabic) "ar" else "en"}_${(scale * 100).toInt()}",
                    "Now Bar mock, Minhad in ${if (arabic) "Arabic (phone in Arabic)" else "English (phone in English)"}, text ${scale}x: line 1 the title, line 2 the chip's text", grid)
            }
            println("Now Bar cases checked: $checked; forms of the first line (0 whole, 1 narrow spaces, 2/3 without the implied AM/PM, 4 the name alone): $formsSeen")
            assertEquals(2 * 2 * cases.size * 4, checked)
        } finally {
            CountdownFit.samsung = samsung
            StatusNotification.shadeRtl = rtlShade
        }
    }
}
