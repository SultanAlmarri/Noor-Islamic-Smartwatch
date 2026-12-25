package com.noor.app

import android.content.res.Configuration
import android.text.Layout
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.WearSync
import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.27) The owner, 28 November 2026 (his Galaxy, the phone in Arabic, Minhad in English): the notification "sometimes
 * shows the seconds as dots", and its countdown "should be adaptive ... smaller considering the room, and larger
 * considering how much space it has". This test holds both:
 *
 * 1 · The Live Update's first line (Android's template: one line, shortened at its end with dots). Measured as Android
 *     draws it (Android removes size spans from notification texts), and the countdown first in the text, so that where
 *     the line is still too long, the prayer's time is shortened, never the countdown; on screen the order stays (the
 *     countdown at the line's far end) in both directions of the shade. (0.27 review) Where the whole line does not fit
 *     the room measured, the time is left out whole ("Maghrib"), then the name (the countdown alone): nothing is cut.
 *     (0.35, the owner's photo of his Now Bar: StatusNotification.buildLive) The first line is now the prayer and its time
 *     only, fitted the same way (the spaces, then the implied AM/PM, then the time; the name never), and the countdown opens
 *     the second line, first in its text, so the dots of a line too long for the shade fall at its end, never in it.
 * 2 · Minhad's own notification (custom views; 0.28, the owner: "always use the most screen real estate ... not having
 *     any errors or like dots or missing information ... a normal sized notification"): each row shared out in
 *     proportions ([CountdownFit]) and each text sized at drawing to the width it really gets, so at the estimated room,
 *     a fifth and a third narrower and a fifth wider, the countdown, the prayer with its time and the date line are all
 *     whole, the countdown as large as its share allows and the same every second of a width class.
 *
 * Software renders (Robolectric's native graphics, Android 14, Roboto), not One UI: they show the layout, not the phone.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusNotificationFitTest {
    private companion object {
        /** (0.31) Live Update layouts where English still loses its time where Arabic keeps it (an upper bound, listed by the test). */
        // (8 since the review: the form without AM/PM keeps an en space before the countdown, not a thin one, so that
        // "Maghrib 5:40 −1:41:23" never reads as a subtraction; two more Maghrib layouts at 1.3x text send the time,
        // whole, to the next line. Every one of the 8 is Maghrib at 1.15–1.3x text; the owner's Asr case is never one.)
        // (0.35, the owner's Now Bar: on One UI the first line is fitted to the Now Bar's line, narrower than the card's: 16,
        // every one Maghrib at 1.3x text, "Maghrib 5:40" without its PM still wider than the room; at the usual text size
        // and at 1.15x, none.)
        const val BEHIND_AT_MOST = 16
    }

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun save(v: View, w: Int, name: String) = runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(w, v.measuredHeight.coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp); canvas.drawColor(0xFFF2F2F2.toInt()); v.draw(canvas)
        File(out, "55_status_notification_fit_$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    /** A title as Android's template draws it: one line, dots at its end, aligned to the view's start, bold. */
    private fun title(ctx: android.content.Context, text: CharSequence, rtl: Boolean, w: Int): TextView =
        TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            // (Android's template says singleLine; one line with dots at its end is the same layout, and Robolectric draws a
            // right-to-left singleLine view off its bitmap.)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setTextColor(0xFF1B1B1B.toInt())
            this.text = text
            lay(this, w)
        }

    @Test fun theCountdownIsNeverCutAndFitsItsRoom() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        android.graphics.Paint() // native graphics up
        val d = app.resources.displayMetrics

        // 1 · The Live Update's first line.
        run {
            val cd = "−1:41:23"
            // The owner's screenshot, as 0.26 wrote it: the prayer first, the countdown last, in a right-to-left shade (his
            // phone in Arabic). Where the line is a little too long for the shade, the dots fall in the countdown.
            val old = "⁨Maghrib · 5:32 PM⁩ ${StatusNotification.ltr(cd)}"
            val oldFull = title(app, old, true, 2000).layout.getLineWidth(0).toInt()
            val before = title(app, old, true, oldFull - (12 * d.density).toInt())
            assertTrue("0.26's line is cut in its countdown", before.layout.getEllipsisCount(0) > 0 && before.layout.getEllipsisStart(0) > old.indexOf('⁦'))
            save(before, before.width, "live_0_26_cut_rtl")
            // Why 0.22.3's measure let it through: it measured the AM/PM at 0.8 and the seconds at 0.86, which Android
            // removes before the shade draws the line.
            val spanned = android.text.SpannableStringBuilder(old).apply {
                setSpan(android.text.style.RelativeSizeSpan(0.8f), old.indexOf(" PM"), old.indexOf(" PM") + 3, 0)
                setSpan(android.text.style.RelativeSizeSpan(0.86f), old.lastIndexOf(':'), old.length, 0)
            }
            val posted = androidx.core.app.NotificationCompat.Builder(app, StatusNotification.CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(spanned).build().extras.getCharSequence(android.app.Notification.EXTRA_TITLE)
            val sizeSpans = (posted as? android.text.Spanned)?.getSpans(0, posted.length, android.text.style.RelativeSizeSpan::class.java)?.size ?: 0
            assertEquals("Android removes size spans from a notification's title", 0, sizeSpans)
            val paint = android.text.TextPaint().apply { textSize = 16f * d.scaledDensity; typeface = android.graphics.Typeface.DEFAULT_BOLD }
            val drawn = Layout.getDesiredWidth(old, paint) / d.density
            val measured = Layout.getDesiredWidth(spanned, paint) / d.density
            println("0.26's line: measured ${"%.1f".format(measured)} dp with its spans, drawn ${"%.1f".format(drawn)} dp without them")
            assertTrue(drawn > measured + 4f)

            // (0.35, the owner's photo of his Now Bar: StatusNotification.buildLive.) The countdown has left the first line: it
            // opens the second, first in the text, so where the shade has less room than measured the dots fall at the
            // line's end, never in the countdown; on screen it stands at the start of its line's language (left in English,
            // right in Arabic), its sign before its digits, in either direction of the shade.
            fun line14(text: CharSequence, rtl: Boolean, w: Int) = title(app, text, rtl, w).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); typeface = android.graphics.Typeface.DEFAULT; lay(this, w)
            }
            for (rtl in listOf(false, true)) for (arabicLine in listOf(false, true)) {
                val count = if (arabicLine) "−١:٤١:٢٣" else cd
                val place = if (arabicLine) "زعبيل الأولى، دبي" else "Zaa’beel First, Dubai"
                val hijri = if (arabicLine) "١٤ جمادى الآخرة ١٤٤٨ هـ" else "14 Jumada al-Akhirah 1448 AH"
                val line = StatusNotification.countLine(count, "$place  ·  $hijri")
                val wFull = line14(line, rtl, 4000).layout.getLineWidth(0).toInt()
                val tag = "${if (rtl) "rtl" else "ltr"} ${if (arabicLine) "ar" else "en"}"
                for ((label, w) in listOf("whole" to wFull + 4, "misjudged" to (wFull * 0.6f).toInt())) {
                    val tv = line14(line, rtl, w)
                    val l = tv.layout
                    val text = line
                    if (label == "whole") assertEquals("$tag: cut: $text", 0, l.getEllipsisCount(0))
                    else assertTrue("$tag $label: something must give", l.getEllipsisCount(0) > 0)
                    if (l.getEllipsisCount(0) > 0) assertTrue("$tag $label: the countdown is cut", l.getEllipsisStart(0) >= text.indexOf('⁩') + 1)
                    val x = { i: Int -> l.getPrimaryHorizontal(i) }
                    val sign = text.indexOf('−')
                    assertTrue("$tag $label: the sign before the digits", x(sign) < x(text.indexOfFirst { it.isDigit() }))
                    if (arabicLine) assertTrue("$tag $label: the countdown right of the place", x(sign) > x(text.indexOf(place)))
                    else assertTrue("$tag $label: the countdown left of the place", x(sign) < x(text.indexOf(place)))
                    save(tv, w, "live_second_${if (arabicLine) "ar" else "en"}_${label}_${if (rtl) "rtl" else "ltr"}")
                }
            }

            // The first line: the prayer and its time. Measured for the room it is given, never cut: where the whole does not
            // fit, the spaces narrow, then the AM/PM its prayer implies is left out (the full time spoken), then the time,
            // whole; the name stays. (Until 0.35 this line held the countdown too, and the countdown stood alone last.)
            for (rtl in listOf(false, true)) {
                val full = StatusNotification.fitTitle("Maghrib", "5:32 PM", { true }, com.noor.prayer.Prayer.MAGHRIB).first
                val wFull = title(app, full, rtl, 2000).layout.getLineWidth(0).toInt()
                val dir = if (rtl) "rtl" else "ltr"
                val forms = ArrayList<Int>()
                for ((label, w) in listOf("whole" to wFull + 4, "short" to wFull - (8 * d.density).toInt(), "very_short" to (wFull * 0.6f).toInt())) {
                    val fitsHere = { t: CharSequence -> title(app, t, rtl, 4000).layout.getLineWidth(0) <= w }
                    val (line, form) = StatusNotification.fitTitle("Maghrib", "5:32 PM", fitsHere, com.noor.prayer.Prayer.MAGHRIB)
                    forms += form
                    val tv = title(app, line, rtl, w)
                    val text = line.toString()
                    assertEquals("$dir $label: something is cut: $text", 0, tv.layout.getEllipsisCount(0))
                    assertTrue("$dir $label: the name: $text", text.contains("Maghrib"))
                    assertTrue("$dir $label: the time whole or not at all: $text", !text.contains("5:") || text.contains("5:32"))
                    assertFalse("$dir $label: a countdown: $text", text.contains('−'))
                    if (text.contains("5:32")) assertTrue("$dir $label: the name before the time", tv.layout.getPrimaryHorizontal(text.indexOf('M')) < tv.layout.getPrimaryHorizontal(text.indexOf("5:32")))
                    save(tv, w, "live_${label}_$dir")
                }
                println("the line's forms, $dir, whole / short / very short: $forms")
                assertEquals("$dir: whole", StatusNotification.TITLE_FIRST, forms[0])
                assertTrue("$dir: the time kept, closed up or without its PM: $forms", forms[1] in StatusNotification.TITLE_TIGHT..StatusNotification.TITLE_BARE_TIGHT)
                assertEquals("$dir: the name alone where nothing else fits", StatusNotification.TITLE_NAME_ONLY, forms[2])
            }
            // Each language of the prayer in each direction of the shade (Minhad in Arabic on an English phone, and the other way
            // round): the prayer in its own order ("المغرب ٥:٣٢ م" reads right to left, its name rightmost, its marker leftmost;
            // "Maghrib 5:32 PM" left to right), whole.
            for (rtl in listOf(false, true)) for (arabicPrayer in listOf(false, true)) {
                val name = if (arabicPrayer) "المغرب" else "Maghrib"
                val time = if (arabicPrayer) "٥:٣٢ م" else "5:32 PM"
                val line = StatusNotification.fitTitle(name, time, { true }).first
                val text = line.toString()
                val wFull = title(app, line, rtl, 2000).layout.getLineWidth(0).toInt()
                val tv = title(app, line, rtl, wFull + 4)
                val l = tv.layout
                val x = { i: Int -> l.getPrimaryHorizontal(i) }
                val tag = "${if (rtl) "rtl" else "ltr"} ${if (arabicPrayer) "ar" else "en"}"
                assertEquals("$tag: cut", 0, l.getEllipsisCount(0))
                assertFalse("$tag: a dot", text.contains('·'))
                val nameAt = text.indexOf(name); val timeAt = text.indexOf(time.substringBefore(' ')); val markAt = text.lastIndexOf(time.substringAfter(' '))
                if (arabicPrayer) assertTrue("$tag: the Arabic prayer out of order", x(nameAt) > x(timeAt) && x(timeAt) > x(markAt))
                else assertTrue("$tag: the prayer out of order", x(nameAt) < x(timeAt) && x(timeAt) < x(markAt))
                save(tv, wFull + 4, "live_${if (arabicPrayer) "ar" else "en"}_prayer_whole_${if (rtl) "rtl" else "ltr"}")
            }
            // The owner's case on his Galaxy's 411 dp (One UI: its Now Bar's line, the narrower): at the usual font Maghrib's
            // line fits with its time (its PM may be left out: Maghrib is always after noon).
            for (scale in listOf(1.0f, 1.15f)) {
                val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
                val fits = StatusNotification.titleFits(ctx, (411 * d.density).toInt(), samsung = true)
                val (line, form) = StatusNotification.fitTitle("Maghrib", "5:32 PM", fits, com.noor.prayer.Prayer.MAGHRIB)
                assertTrue("${scale}x: $line", line.toString().contains("Maghrib"))
                if (scale == 1.0f) assertTrue("${scale}x: $line", fits(line) && line.toString().contains("5:32"))
                println("the owner's line at ${scale}x on 411 dp: '$line', form $form, fits ${fits(line)}")
            }
        }

        // 2 · Minhad's own notification (0.28): each row shared out in proportions, each text sized at drawing to the
        // width it really gets. Laid out at the estimated room, at a fifth and at a third less (a narrower shade than
        // estimated), and a fifth more: nothing is ever cut or left out, and the countdown is as large as its share allows.
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val config = WearSync.configFor(s, 0L, app.container.timetables)!!
        val dubai = ZoneId.of("Asia/Dubai")
        val at = { day: Int, h: Int, m: Int, sec: Int -> ZonedDateTime.of(2026, 11, day, h, m, sec, 0, dubai).toInstant() }
        // −1:41:23 to Maghrib (17:40 on 4 Nov); −10:59:59 to Fajr (as far north in winter: Dubai's nights are shorter, so
        // the prayer's time is moved); +29:59 after Maghrib.
        val moments = listOf("maghrib_1h" to at(4, 15, 58, 37), "fajr_10h" to at(4, 19, 30, 0), "after" to at(4, 18, 9, 59))
        // (25 December 2026) Without the names the phone sends beside these: since 0.35 they are asked first, and every row
        // below was laid out with "Dubai" and "دبي" in place of the two names meant.
        val long = config.copy(placeEn = "Mohammed Bin Rashid Al Maktoum City, Dubai", placeAr = "مدينة محمد بن راشد آل مكتوم، دبي", placeNames = emptyMap())
        val usual = config.copy(placeEn = "Zaa'beel First, Dubai", placeAr = "زعبيل الأولى، دبي", placeNames = emptyMap())
        val parent = FrameLayout(app)
        val sizes = HashMap<String, Float>()
        var checked = 0
        val smallest = HashMap<String, Pair<Float, String>>()
        val placeLeftOut = HashSet<String>()
        // (0.31) Per layout, with the language taken out of its label: whether the prayer's time stands on one line with its
        // name, in the countdown's row (English and Arabic compared below).
        val timeBeside = HashMap<String, Boolean>()
        fun least(key: String, v: Float, label: String) { if ((smallest[key]?.first ?: Float.MAX_VALUE) > v) smallest[key] = v to label }
        fun cutIn(tv: TextView) = tv.layout?.let { l -> (0 until l.lineCount).sumOf { l.getEllipsisCount(it) } } ?: 0
        /** Whether every line of [tv] is drawn whole within its width (none wider than the view, none cut). */
        fun whole(tv: TextView): Boolean {
            val l = tv.layout ?: return tv.text.isEmpty()
            val avail = tv.width - tv.totalPaddingLeft - tv.totalPaddingRight
            // (Each line's text measured without the break or space it ends in: a layout's line width counts them.)
            return cutIn(tv) == 0 && (0 until l.lineCount).all {
                Layout.getDesiredWidth(tv.text.subSequence(l.getLineStart(it), l.getLineEnd(it)).trimEnd(), tv.paint) <= avail + 1f
            }
        }
        for (samsung in listOf(true, false)) for (screen in listOf(360, 384, 411, 448)) for (scale in listOf(1.0f, 1.3f))
            for (arabic in listOf(false, true)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) for ((mname, now) in moments)
                for (cfg in listOf(usual, long)) {
            val conf = Configuration(app.resources.configuration).apply { fontScale = scale; if (arabic) setLocale(java.util.Locale("ar")) }
            val ctx = app.createConfigurationContext(conf)
            val dm = ctx.resources.displayMetrics
            val f = Formatter(arabic, numerals, s.timeFormat)
            val c = StatusNotification.content(cfg, s.copy(numerals = numerals), now, arabic).let {
                if (mname != "fajr_10h") it else it.copy(countAt = now.plusSeconds(39599), refreshAt = now.plusSeconds(39599).plusMillis(500))
            }
            if (mname == "fajr_10h") assertEquals("−10:59:59", c.countdown(now, Formatter(false, Numerals.WESTERN, s.timeFormat)))
            val room = CountdownFit.roomFor(screen.toFloat(), dm.density, samsung)
            val n = StatusNotification.build(ctx, app, c, now, f, room = room)
            val cdText = c.countdown(now, f)
            for ((kind, view, wPx) in listOf(Triple("collapsed", n.contentView, room.collapsedPx), Triple("expanded", n.bigContentView, room.expandedPx))) {
                val bySpread = HashMap<Float, Float>()
                // (A third narrower only on phones 384 dp and wider at the usual text size: on One UI on a 360 dp phone,
                // or at 1.3x text, the prayer would need less than its smallest size, 7 sp.)
                val spreads = if ((screen >= 384 || !samsung) && scale == 1f) listOf(1f, 0.8f, 0.65f, 1.2f) else listOf(1f, 0.8f, 1.2f)
                for (spread in spreads) for (rtlShade in listOf(false, true)) {
                    val v = view.apply(ctx, parent)
                    v.layoutDirection = if (rtlShade || arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                    val w = (wPx * spread).toInt()
                    lay(v, w)
                    val label = "${if (samsung) "oneui" else "aosp"} $screen dp ${scale}x ${if (arabic) "ar" else "en"} $numerals $mname ${if (cfg === long) "long" else "usual"} $kind ×$spread ${if (rtlShade) "rtl" else "ltr"}"
                    // The countdown: shown, whole, on one line, within the row.
                    val cdv = v.findViewById<TextView>(R.id.status_countdown_text)
                    assertEquals(label, View.VISIBLE, cdv.visibility)
                    assertEquals(label, cdText, seen(cdv.text))
                    assertEquals(label, 1, cdv.layout.lineCount)
                    assertTrue("$label: the countdown is cut (${Layout.getDesiredWidth(cdv.text, cdv.paint) / dm.density} dp in ${cdv.width / dm.density} dp)", whole(cdv))
                    var p: View = cdv; var x = 0
                    while (p !== v) { x += p.left; p = p.parent as View }
                    assertTrue("$label: outside the row", x >= 0 && x + cdv.width <= w + 1)
                    // The prayer: its name and its time, always, whole, on one line (0.33: expanded too; until 0.32 the name
                    // over the time there).
                    val prayer = v.findViewById<TextView>(R.id.status_prayer)
                    val pt = seen(prayer.text); val raw = prayer.text.toString()
                    assertEquals(label, "${c.prayer} ${c.time}", pt)
                    assertEquals(label, 1, prayer.layout.lineCount)
                    assertTrue("$label: the prayer is cut: $pt at ${prayer.textSize / dm.scaledDensity} sp in ${prayer.width / dm.density} dp " +
                        "(lines ${(0 until prayer.layout.lineCount).map { "'" + raw.substring(prayer.layout.getLineStart(it), prayer.layout.getLineEnd(it)) + "' " + Layout.getDesiredWidth(raw.substring(prayer.layout.getLineStart(it), prayer.layout.getLineEnd(it)).trimEnd('\n'), prayer.paint) / dm.density + " dp, cut " + prayer.layout.getEllipsisCount(it) }}, " +
                        "padding ${prayer.totalPaddingLeft + prayer.totalPaddingRight}, height ${prayer.height / dm.density} dp, layout ${prayer.layout.height / dm.density} dp)", whole(prayer))
                    // The prayer and the countdown never overlap.
                    var px = 0; p = prayer
                    while (p !== v) { px += p.left; p = p.parent as View }
                    val pl = prayer.layout
                    val pLeft = px + prayer.totalPaddingLeft + (0 until pl.lineCount).minOf { pl.getLineLeft(it) }
                    val pRight = px + prayer.totalPaddingLeft + (0 until pl.lineCount).maxOf { pl.getLineRight(it) }
                    val cl = cdv.layout
                    val cLeft = x + cdv.totalPaddingLeft + cl.getLineLeft(0); val cRight = x + cdv.totalPaddingLeft + cl.getLineRight(0)
                    assertTrue("$label: the prayer and the countdown overlap", pRight <= cLeft + 0.5f || cRight <= pLeft + 0.5f)
                    // (0.31) The prayer's time on the same line as its name (the line holding the name holds the time too,
                    // whole) and that line in the countdown's row (their heights overlap).
                    run {
                        val nameLine = pl.getLineForOffset(pt.indexOf(c.prayer))
                        val timeLine = pl.getLineForOffset(pt.indexOf(c.time))
                        val timeEnd = pl.getLineForOffset(pt.indexOf(c.time) + c.time.length - 1)
                        var py = 0; p = prayer
                        while (p !== v) { py += p.top; p = p.parent as View }
                        var cy = 0; p = cdv
                        while (p !== v) { cy += p.top; p = p.parent as View }
                        val top = py + prayer.totalPaddingTop + pl.getLineTop(nameLine); val bottom = py + prayer.totalPaddingTop + pl.getLineBottom(nameLine)
                        val cTop = cy + cdv.totalPaddingTop + cl.getLineTop(0); val cBottom = cy + cdv.totalPaddingTop + cl.getLineBottom(0)
                        val beside = nameLine == timeLine && timeLine == timeEnd && top < cBottom && cTop < bottom
                        timeBeside[label.replace(" en ", " · ").replace(" ar ", " · ") + if (arabic) " |ar" else " |en"] = beside
                        // The name, its time and the countdown on one line, in either language (0.33: expanded too).
                        assertTrue("$label: the prayer's time is not beside its name and the countdown", beside)
                    }
                    // (0.28 review) The prayer's (last) line and the countdown on one baseline where the room is as estimated.
                    if (spread == 1f) {
                        var py = 0; p = prayer
                        while (p !== v) { py += p.top; p = p.parent as View }
                        var cy = 0; p = cdv
                        while (p !== v) { cy += p.top; p = p.parent as View }
                        val pb = py + prayer.totalPaddingTop + pl.getLineBaseline(pl.lineCount - 1)
                        val cb = cy + cdv.totalPaddingTop + cl.getLineBaseline(0)
                        least("$kind baseline gap (negated)", -kotlin.math.abs(pb - cb) / dm.density, label)
                        assertTrue("$label: the prayer's baseline ${(pb - cb) / dm.density} dp off the countdown's", kotlin.math.abs(pb - cb) <= 2f * dm.density)
                    }
                    if (kind == "collapsed") {
                        assertTrue("$label ${v.measuredHeight / dm.density} dp", v.measuredHeight <= 48 * dm.density + 0.5f)
                        val line = v.findViewById<TextView>(R.id.status_line)
                        // (The date and place line is held whole down to a fifth narrower than estimated; a third narrower, a
                        // long line would need less than its smallest size, 7 dp: the first row is held there too.)
                        if (spread >= 0.8f) assertTrue("$label: the date and place line is cut: ${line.text}", whole(line))
                        assertEquals("$label: the date and place line on one line (${line.textSize / dm.scaledDensity} sp, ${line.width / dm.density} dp)", 1, line.layout.lineCount)
                        // (Polish hunt, 15 December 2026) The invisible marks that keep an Arabic line's parts in their own direction aside.
                        val lineText = line.text.toString().replace('\u00A0', ' ').filter { it !in "\u200F\u2066\u2067\u2068\u2069" }
                        val date = c.hijri.removeSuffix(" AH").removeSuffix(" هـ")
                        // (0.33 design review) The place first, then the date, in the owner's order: the place whole or by its
                        // own name, the date whole or without its year; the place alone, or the date alone, only where the two
                        // do not fit together.
                        val name = c.place?.let(StatusNotification::shortPlace)
                        val day = CountdownFit.withoutYear(date)
                        val forms = if (c.place == null) listOf(date) else listOf("${c.place} · $date", "$name · $date", "$name · $day", name!!, date)
                        assertTrue("$label: the place, then the date: $lineText", lineText in forms)
                        // (26 December 2026) The usual place and the date both, on 360 dp in a shade as wide as estimated: for the sake of a
                        // narrower one the date was left out here for a moment; the letters give way there instead.
                        if (spread == 1f && screen == 360 && cfg === usual) assertTrue("$label: the place and the date both: $lineText", day in lineText && name!! in lineText)
                        if (spread == 1f && lineText == date) placeLeftOut += label.substringBefore(" ×")
                        // (0.28 review) The line a step under the prayer above it, never larger; readable down to a fifth narrower.
                        assertTrue("$label: the line (${line.textSize / dm.scaledDensity} sp) larger than the prayer (${prayer.textSize / dm.scaledDensity} sp)",
                            line.textSize <= prayer.textSize + 0.5f)
                        if (spread >= 0.8f && scale == 1f) least("collapsed line, a fifth narrower or wider, usual text", line.textSize / dm.scaledDensity, label)
                    } else {
                        for (id in intArrayOf(R.id.status_place, R.id.status_hijri)) {
                            val t = v.findViewById<TextView>(id)
                            if (t.visibility == View.VISIBLE) assertTrue("$label: cut: ${t.text}", whole(t))
                        }
                        // (0.33, the owner) The place under the prayer's row, then the date under it.
                        val place = v.findViewById<TextView>(R.id.status_place); val hijri = v.findViewById<TextView>(R.id.status_hijri)
                        assertTrue("$label: the place above the date", place.visibility != View.VISIBLE || place.bottom <= hijri.top)
                    }
                    if (!rtlShade) bySpread[spread] = cdv.textSize
                    if (spread == 1f && !rtlShade) {
                        sizes[label.substringBefore(" ×")] = cdv.textSize / dm.density
                        least("$kind countdown", cdv.textSize / dm.density, label)
                        if (scale == 1f) least("$kind countdown, usual text", cdv.textSize / dm.density, label)
                        least("$kind prayer", prayer.textSize / dm.scaledDensity / scale, label)
                        if (screen >= 384 && scale == 1f) least("$kind prayer, 384 dp and wider, usual text", prayer.textSize / dm.scaledDensity, label)
                    }
                    checked++
                    // A few renders to look at.
                    if (spread == 1f && screen in listOf(360, 411, 448) && cfg === usual && (rtlShade == arabic) &&
                        ((numerals == Numerals.WESTERN && !arabic) || (numerals == Numerals.ARABIC_INDIC && arabic)) && (scale == 1f || screen == 411))
                        save(v, w, "${kind}_${if (samsung) "oneui" else "aosp"}_${screen}_${if (arabic) "ar" else "en"}_${mname}${if (scale > 1f) "_font130" else ""}")
                    if (spread != 1f && scale == 1f && screen == 411 && samsung && !arabic && numerals == Numerals.WESTERN && mname == "maghrib_1h" && !rtlShade && cfg === usual)
                        save(v, w, "${kind}_oneui_411_en_maghrib_1h_x${(spread * 100).toInt()}")
                }
                // A wider shade never makes the countdown smaller.
                val order = spreads.sorted().map { bySpread[it]!! }
                assertTrue("$kind ${screen} dp: the countdown by width ${order.map { it / dm.density }}", order.zipWithNext().all { (a, b) -> b >= a - 0.01f })
            }
        }
        println("custom views checked: $checked (each whole: countdown, prayer with its time, date and place)")
        // (0.31, the owner: "Why do you have to put 3:09 PM under Asr? It should be beside it, just like the Arabic one".)
        // Minhad's own notification: in English the prayer's time stands beside its name and the countdown wherever it does
        // in Arabic (the same layout: beside it, collapsed and expanded, in both).
        run {
            var compared = 0
            for ((k, ar) in timeBeside) if (k.endsWith(" |ar")) {
                val en = timeBeside[k.removeSuffix(" |ar") + " |en"]!!
                if (ar) assertTrue("${k.removeSuffix(" |ar")}: beside the name in Arabic, not in English", en)
                assertEquals("${k.removeSuffix(" |ar")}: English and Arabic laid out alike", ar, en)
                compared++
            }
            assertEquals(checked, compared * 2)
            println("custom views, the time beside the name: English as Arabic in all $compared pairs")
        }
        // The collapsed line shows the date alone only where the place is too long for the row at a readable size (the
        // long name; the usual one on One UI's narrow row of a 360 dp phone, or at large text): on phones 384 dp and wider
        // at the usual text size, the usual place is always there.
        println("the place left to the expanded view in ${placeLeftOut.size} of ${sizes.size / 2} collapsed rows")
        val usualOut = placeLeftOut.filter { it.contains(" usual ") }
        println("  of them with the usual place: $usualOut")
        assertTrue(usualOut.toString(), usualOut.none { !it.contains(" 360 dp ") && it.contains(" 1.0x ") })
        smallest.toSortedMap().forEach { (k, v) -> println("smallest $k: ${"%.1f".format(v.first)} (${v.second})") }
        // Readable where the room is as estimated: the prayer at 11 sp or more on phones 384 dp and wider at the usual text
        // size (on a 360 dp Galaxy, the narrowest, it may be smaller: it is whole); the countdown at 15 dp or more collapsed
        // at the usual text size. (At 1.3x text on a 360 dp Galaxy, the hardest row, both are smaller, and whole.)
        assertTrue("${smallest["collapsed prayer, 384 dp and wider, usual text"]}", smallest["collapsed prayer, 384 dp and wider, usual text"]!!.first >= 11f - 0.01f)
        assertTrue("${smallest["collapsed countdown, usual text"]}", smallest["collapsed countdown, usual text"]!!.first >= 15f)
        // Larger where there is room: in Arabic (a shorter prayer line) and on a wider phone, never smaller.
        for ((k, v) in sizes) if (k.contains(" en ")) sizes[k.replace(" en ", " ar ")]?.let { assertTrue("$k: $v dp, Arabic $it dp", it >= v - 0.51f) }
        for (k in sizes.keys) if (k.contains(" 360 dp ")) {
            val wide = sizes[k.replace(" 360 dp ", " 448 dp ")]!!
            assertTrue("$k: ${sizes[k]} dp, at 448 dp $wide dp", wide >= sizes[k]!! - 0.01f)
        }
        sizes.entries.filter { it.key.contains("1.0x") && it.key.contains("usual") && it.key.contains("WESTERN") || it.key.contains("1.0x") && it.key.contains("usual") && it.key.contains(" ar ARABIC") }
            .sortedBy { it.key }.forEach { println("size: ${it.key} = ${it.value} dp") }

        // 3 · (0.31) The Live Update's first line, English beside Arabic. The owner's two photos (29 November 2026, his Galaxy,
        // its system in Arabic): Minhad in Arabic, "−1:39:09  العصر 3:09 م" on one line, then the place and the date; in
        // English, "−1:39:35  Asr", then "3:09 PM" on a line of its own. Android draws this line at its own fixed size, so
        // it cannot shrink: Minhad closes it up (form by form) before the time leaves it. Across the shades, phones, text
        // sizes, digit sets, moments and shade directions above (and 1.15x, and the owner's moment): wherever the Arabic
        // line keeps the prayer's time beside its name and the countdown, the English one does too, unless even its
        // narrowest form with the time is wider than the room (the English names and "AM/PM" are longer: then the time
        // opens the second line, whole); never in the owner's case. Every line chosen is drawn whole in the room measured.
        run {
            val asrAt = StatusNotification.content(usual, s, ZonedDateTime.of(2026, 11, 29, 13, 0, 0, 0, dubai).toInstant(), false).countAt
            val photo = asrAt.minusSeconds(1L * 3600 + 39 * 60 + 35)
            val liveMoments = moments + ("asr_photo" to photo)
            val kept = HashMap<String, Boolean>()
            val impossible = HashMap<String, Boolean>()
            var lines = 0
            var bare = 0
            /**
             * The card as the shade shows it: the first line, then the expanded text ((0.35) the countdown [cd], what moved,
             * the place, the date).
             */
            fun saveCard(ctx: android.content.Context, c: StatusNotification.Content, line: CharSequence, form: Int, rtl: Boolean, screen: Int, name: String, cd: String): Int {
                val moved = if (form >= StatusNotification.TITLE_NAME_ONLY) c.time else null
                val big = listOfNotNull(StatusNotification.ltr(cd), moved, c.place, c.hijri.replace(" AH", "\u00A0AH").replace(" هـ", "\u00A0هـ"))
                val w = ((screen - StatusNotification.ONE_UI_LIVE_DP) * d.density).toInt()
                val card = android.widget.LinearLayout(ctx).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                    addView(title(ctx, line, rtl, w))
                    for (t in big) addView(TextView(ctx).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(0xFF555555.toInt()); this.text = t
                    })
                }
                lay(card, w)
                save(card, w, name)
                return 1 + big.size
            }
            for (samsung in listOf(true, false)) for (screen in listOf(360, 384, 411, 448)) for (scale in listOf(1.0f, 1.15f, 1.3f))
                for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) for ((mname, now) in liveMoments) for (rtl in listOf(false, true))
                    for (arabic in listOf(false, true)) {
                val conf = Configuration(app.resources.configuration).apply { fontScale = scale; if (arabic) setLocale(java.util.Locale("ar")) }
                val ctx = app.createConfigurationContext(conf)
                val f = Formatter(arabic, numerals, s.timeFormat)
                val c = StatusNotification.content(usual, s.copy(numerals = numerals), now, arabic).let {
                    if (mname != "fajr_10h") it else it.copy(countAt = now.plusSeconds(39599), refreshAt = now.plusSeconds(39599).plusMillis(500))
                }
                if (mname == "asr_photo") assertEquals(if (arabic) "العصر" else "Asr", c.prayer)
                val cd = c.countdown(now, f)
                val fits = StatusNotification.titleFits(ctx, (screen * d.density).toInt(), samsung)
                val tried = ArrayList<CharSequence>()
                // (0.35) The line no longer depends on the shade's direction (it holds no countdown); drawn in either.
                val (line, form) = StatusNotification.fitTitle(c.prayer, c.time, { tried += it; fits(it) }, c.event)
                val text = line.toString()
                val key = "${if (samsung) "oneui" else "aosp"} $screen dp ${scale}x $numerals $mname ${if (rtl) "rtl" else "ltr"}"
                val label = "live $key ${if (arabic) "ar" else "en"}: $text"
                val digits = c.time.substringBefore(' ')
                val withTime = form < StatusNotification.TITLE_NAME_ONLY
                assertTrue("$label: the name", text.contains(c.prayer))
                assertFalse("$label: a countdown", text.contains(cd) || text.contains('\u2066'))
                assertEquals("$label: the time whole or not at all", withTime, text.contains(digits))
                if (withTime) {
                    assertTrue(label, fits(line))
                    assertTrue("$label: the name after its time", text.indexOf(c.prayer) in 0 until text.indexOf(digits))
                    // (0.31) The AM/PM on the line, but for the form without it, where the prayer implies it; then the full
                    // time is spoken from the line (a TtsSpan over the shortened time).
                    if (form == StatusNotification.TITLE_BARE || form == StatusNotification.TITLE_BARE_TIGHT) {
                        bare++
                        val morning = c.event == com.noor.prayer.Prayer.FAJR || c.event == com.noor.prayer.Prayer.SHURUQ
                        assertTrue(label, c.time.endsWith(if (arabic) (if (morning) " ص" else " م") else if (morning) " AM" else " PM"))
                        assertEquals(label, c.time.substringBefore(' '), StatusNotification.impliedMarkerDropped(c.time, c.event, arabic))
                        val tts = (line as android.text.Spanned).getSpans(0, line.length, android.text.style.TtsSpan::class.java).single()
                        assertEquals(label, c.time, tts.args.getString(android.text.style.TtsSpan.ARG_TEXT))
                        assertEquals(label, digits, text.substring(line.getSpanStart(tts), line.getSpanEnd(tts)))
                    } else assertTrue("$label: the AM/PM left out", c.time.substringAfter(' ', "").let { it.isEmpty() || text.contains(it) })
                }
                // (0.33 review: no "5:25AM" any more: the AM/PM never joined to the time.)
                assertFalse("$label: the AM/PM joined to the time", Regex("\\d(AM|PM)").containsMatchIn(text))
                // Drawn at the room measured, as the shade's title (0.35: on One UI, the Now Bar's line, the narrower): one
                // line, nothing cut; the name before the time.
                if (fits(line)) {
                    val shade = (screen - (if (samsung) StatusNotification.ONE_UI_LIVE_DP else 140f)) * d.density
                    val room = kotlin.math.ceil((if (samsung) minOf(shade, StatusNotification.NOW_BAR_DP * d.density) else shade) * StatusNotification.LIVE_MARGIN).toInt()
                    val tv = title(ctx, line, rtl, room)
                    val l = tv.layout
                    assertEquals("$label: cut", 0, l.getEllipsisCount(0))
                    val x = { i: Int -> l.getPrimaryHorizontal(i) }
                    if (withTime && !arabic) assertTrue("$label: the time before the name", x(text.indexOf(c.prayer)) < x(text.indexOf(digits)))
                    if (withTime && arabic) assertTrue("$label: the name right of the time", x(text.indexOf(c.prayer)) > x(text.indexOf(digits)))
                }
                kept["$key ${if (arabic) "ar" else "en"}"] = withTime
                // English: whether even its narrowest form with the time is wider than the room.
                if (!arabic) impossible[key] = !fits(ArrayList<CharSequence>().also { all ->
                    StatusNotification.fitTitle(c.prayer, c.time, { all += it; false }, c.event) }.last())
                lines++
                // The card as the shade shows it, for the owner's moment (his photos: these phones and text sizes).
                if (mname == "asr_photo" && numerals == Numerals.WESTERN && samsung &&
                    (screen to scale) in listOf(360 to 1.0f, 384 to 1.15f, 411 to 1.0f, 411 to 1.3f)) {
                    val n = saveCard(ctx, c, line, form, rtl, screen, "live_card_${if (arabic) "ar" else "en"}_oneui_${screen}_${(scale * 100).toInt()}_${if (rtl) "rtl" else "ltr"}", cd)
                    println("the owner's card, $key ${if (arabic) "ar" else "en"}: form $form, $n lines")
                }
                // (0.31) Maghrib's card where English lost its time before the AM/PM could be left out: now, and as it was
                // (the same line chosen without the prayer known, so without that form: _before).
                if (mname == "maghrib_1h" && numerals == Numerals.WESTERN && samsung && (screen to scale) in listOf(384 to 1.0f, 411 to 1.15f, 411 to 1.3f)) {
                    val tag = "${if (arabic) "ar" else "en"}_oneui_${screen}_${(scale * 100).toInt()}_${if (rtl) "rtl" else "ltr"}"
                    val n = saveCard(ctx, c, line, form, rtl, screen, "live_card_maghrib_$tag", cd)
                    val (old, oldForm) = StatusNotification.fitTitle(c.prayer, c.time, fits)
                    val m = saveCard(ctx, c, old, oldForm, rtl, screen, "live_card_maghrib_${tag}_before", cd)
                    println("Maghrib's card, $key ${if (arabic) "ar" else "en"}: form $form, $n lines (before: form $oldForm, $m lines)")
                }
            }
            val behind = kept.keys.filter { it.endsWith(" ar") && kept[it] == true && kept[it.removeSuffix(" ar") + " en"] == false }.map { it.removeSuffix(" ar") }
            for (k in behind) assertTrue("$k: in English the time left the line where its narrowest form fits", impossible[k] == true)
            assertTrue("the owner's moment: English without its time where Arabic has it: $behind", behind.none { it.contains("asr_photo") })
            // On the owner's Galaxy at the usual text size (as estimated: One UI, 360 to 448 dp), every English line keeps its time.
            assertTrue(kept.filter { (k, v) -> k.startsWith("oneui") && k.contains(" 1.0x ") && k.endsWith(" en") && k.contains("asr_photo") && !v }.keys.toString(),
                kept.none { (k, v) -> k.startsWith("oneui") && k.contains(" 1.0x ") && k.endsWith(" en") && k.contains("asr_photo") && !v })
            println("Live Update first lines checked: $lines (the time without its AM/PM in $bare); English without its time where Arabic has it (its narrowest form with the time " +
                "wider than the room): ${behind.size} of ${kept.size / 2}, by moment ${behind.groupingBy { it.split(' ')[5] }.eachCount()}")
            behind.sorted().forEach { println("  English without its time: $it") }
            // (0.31) With the AM/PM left out where the prayer implies it, at most this many remain (all of them listed above).
            assertTrue("English without its time where Arabic has it: ${behind.size}: ${behind.sorted()}", behind.size <= BEHIND_AT_MOST)
        }

        // (0.31) The AM/PM is left out only where the prayer's name says it, never where the time could be read the other way.
        run {
            fun drop(t: String, p: com.noor.prayer.Prayer, arabic: Boolean = false) = StatusNotification.impliedMarkerDropped(t, p, arabic)
            assertEquals("5:17", drop("5:17 AM", com.noor.prayer.Prayer.FAJR))
            assertEquals("6:33", drop("6:33 AM", com.noor.prayer.Prayer.SHURUQ))
            assertEquals("12:05", drop("12:05 PM", com.noor.prayer.Prayer.DHUHR))
            assertEquals("3:09", drop("3:09 PM", com.noor.prayer.Prayer.ASR))
            assertEquals("5:32", drop("5:32 PM", com.noor.prayer.Prayer.MAGHRIB))
            assertEquals("11:58", drop("11:58 PM", com.noor.prayer.Prayer.ISHA))
            assertEquals("٥:٣٢", drop("٥:٣٢ PM", com.noor.prayer.Prayer.MAGHRIB))
            // Kept: Isha after midnight (high latitudes), Maghrib after midnight (a polar summer), Fajr in the hour after
            // midnight, a 24-hour time, an Arabic time, no prayer known. (Until 0.35 a Dhuhr before noon too: below.)
            for ((t, p) in listOf("12:30 AM" to com.noor.prayer.Prayer.ISHA, "1:05 AM" to com.noor.prayer.Prayer.ISHA, "12:10 AM" to com.noor.prayer.Prayer.MAGHRIB,
                    "12:40 AM" to com.noor.prayer.Prayer.FAJR, "١٢:٤٠ AM" to com.noor.prayer.Prayer.FAJR,
                    "17:32" to com.noor.prayer.Prayer.MAGHRIB, "05:17" to com.noor.prayer.Prayer.FAJR))
                assertEquals("$p $t", null, drop(t, p))
            // (0.33) An Arabic 12-hour time too, by its markers ص and م, with the same exceptions.
            assertEquals("5:32", drop("5:32 م", com.noor.prayer.Prayer.MAGHRIB, arabic = true))
            assertEquals("٥:١٧", drop("٥:١٧ ص", com.noor.prayer.Prayer.FAJR, arabic = true))
            assertEquals("3:09", drop("3:09 م", com.noor.prayer.Prayer.ASR, arabic = true))
            for ((t, p) in listOf("12:30 ص" to com.noor.prayer.Prayer.ISHA, "١٢:٤٠ ص" to com.noor.prayer.Prayer.FAJR,
                    "5:32 PM" to com.noor.prayer.Prayer.MAGHRIB, "17:32" to com.noor.prayer.Prayer.MAGHRIB))
                assertEquals("ar $p $t", null, drop(t, p, arabic = true))
            assertEquals(null, StatusNotification.impliedMarkerDropped("5:32 PM", null, false))
            // (0.35, the owner's Now Bar) Dhuhr's marker either way: at midday its time cannot be read as the night's (until
            // 0.35 a Dhuhr before noon kept its AM). A 24-hour Dhuhr has none to leave out; an English marker is not an
            // Arabic one.
            assertEquals("11:58", drop("11:58 AM", com.noor.prayer.Prayer.DHUHR))
            assertEquals("12:05", drop("12:05 PM", com.noor.prayer.Prayer.DHUHR))
            assertEquals("11:58", drop("11:58 ص", com.noor.prayer.Prayer.DHUHR, arabic = true))
            assertEquals("١٢:٠٥", drop("١٢:٠٥ م", com.noor.prayer.Prayer.DHUHR, arabic = true))
            assertEquals(null, drop("11:58", com.noor.prayer.Prayer.DHUHR))
            assertEquals(null, drop("11:58 ص", com.noor.prayer.Prayer.DHUHR))
            // Isha at 12:30 AM in a room where only the time without its AM/PM would fit: the time leaves the line whole.
            val all = ArrayList<CharSequence>().also { a -> StatusNotification.fitTitle("Isha", "12:30 AM", { a += it; false }, com.noor.prayer.Prayer.ISHA) }
            assertTrue(all.toString(), all.none { it.toString().contains("12:30") && !it.toString().contains("AM") })
            val (isha, ishaForm) = StatusNotification.fitTitle("Isha", "12:30 AM", { !it.toString().contains("AM") }, com.noor.prayer.Prayer.ISHA)
            assertEquals(isha.toString(), StatusNotification.TITLE_NAME_ONLY, ishaForm)
            // The notification itself (One UI's room on this 411 dp screen, Maghrib, at the first text size from 1.0x up where
            // the line keeps its time only without its AM/PM: 1.15x until 0.33's room as measured): the line without "PM",
            // the full time spoken from it and in the ticker text; the expanded text keeps the place and the date (0.35: after
            // the countdown, on a line of its own).
            val samsung = CountdownFit.samsung
            try {
                CountdownFit.samsung = { true }
                val now = at(4, 15, 58, 37)
                val f12 = Formatter(false, Numerals.WESTERN, s.timeFormat)
                val scale = (0..40).map { 1f + it * 0.025f }.first { k ->
                    val cx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = k })
                    StatusNotification.liveTitle(cx, StatusNotification.content(usual, s, now, false)).second == StatusNotification.TITLE_BARE
                }
                println("Maghrib's line loses its PM first at ${scale}x on One UI's 411 dp")
                val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
                val c = StatusNotification.content(usual, s, now, false)
                assertEquals("Maghrib", c.prayer)
                val n = StatusNotification.buildLive(ctx, app, c, now, Formatter(false, Numerals.WESTERN, s.timeFormat), nowBar = true)
                val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)!!
                // (0.35: an ordinary space between the name and the time; until 0.35 a thin one in this form.)
                assertTrue(title.toString(), title.toString().contains("Maghrib " + c.time.substringBefore(' ')) && !title.toString().contains("PM"))
                val tts = (title as android.text.Spanned).getSpans(0, title.length, android.text.style.TtsSpan::class.java).single()
                assertEquals(c.time, tts.args.getString(android.text.style.TtsSpan.ARG_TEXT))
                assertEquals("Maghrib ${c.time}", n.tickerText.toString())
                val big = n.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString().lines()
                assertEquals(big.toString(), listOf(StatusNotification.ltr(c.countdown(now, f12)), c.place), big.take(2))
                println("Maghrib at ${scale}x on One UI's 411 dp: '$title', spoken '${tts.args.getString(android.text.style.TtsSpan.ARG_TEXT)}', ticker '${n.tickerText}'")
            } finally { CountdownFit.samsung = samsung }
        }

        // The same size every second while the text keeps its length; another only when it gains or loses a digit.
        run {
            val f = Formatter(false, Numerals.WESTERN, s.timeFormat)
            val room = CountdownFit.roomFor(411f, d.density, true)
            fun sizeAt(now: java.time.Instant): Pair<String, Float> {
                val c = StatusNotification.content(usual, s, now, false)
                val v = StatusNotification.build(app, app, c, now, f, room = room).contentView.apply(app, parent)
                lay(v, room.collapsedPx.toInt())
                val tv = v.findViewById<TextView>(R.id.status_countdown_text)
                return seen(tv.text) to tv.textSize
            }
            val bySize = HashMap<Int, MutableSet<Float>>()
            var t = at(4, 15, 45, 0)   // 1:55:00 before Maghrib, through 9:59 and 10:00 at 17:30
            val end = at(4, 17, 39, 0)
            while (t.isBefore(end)) { val (txt, px) = sizeAt(t); bySize.getOrPut(txt.length) { HashSet() } += px; t = t.plusSeconds(37) }
            for ((len, set) in bySize) assertEquals("text of $len characters: ${set.map { it / d.density }}", 1, set.size)
            println("sizes by length: " + bySize.mapValues { e -> e.value.map { it / d.density } })
        }

        // The Live Update's second line (0.28): what fits whole, never cut, on the owner's 411 dp Galaxy and a 360 dp one.
        // (0.35) It opens with the countdown, then what moved from the first line (the prayer's time), then the place and the
        // date; chosen for the countdown's longest text (sizing), so the same with every countdown of its period.
        run {
            val cd = "\u22121:41:23"
            for ((screen, scale) in listOf(411 to 1f, 360 to 1f, 411 to 1.3f)) {
                val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
                val fits = StatusNotification.lineFits(ctx, (screen * d.density).toInt(), samsung = true)
                for (moved in listOf(null, "5:32 PM")) {
                    val line = StatusNotification.secondLine(cd, moved, "Mohammed Bin Rashid Al Maktoum City, Dubai", "Mohammed Bin Rashid Al Maktoum City", "14 Jumada al-Ula 1448", fits,
                        sizing = "\u221210:00:00")
                    println("second line, $screen dp ${scale}x, moved '$moved': $line (fits ${fits(line)})")
                    assertTrue(line, line.startsWith("\u200E" + StatusNotification.ltr(cd) + "  ·  " + (moved ?: "")))
                    if (screen == 411 && scale == 1f) assertTrue(line, fits(line))
                    // The same form for a shorter countdown of the same period.
                    assertEquals(line.replace(cd, "\u22129:59"), StatusNotification.secondLine("\u22129:59", moved, "Mohammed Bin Rashid Al Maktoum City, Dubai",
                        "Mohammed Bin Rashid Al Maktoum City", "14 Jumada al-Ula 1448", fits, sizing = "\u221210:00:00"))
                }
            }
        }

        // Android's Chronometer (the phone's digits are the app's): sized for the longest it reads all day (round 11, the
        // owner, 9 December 2026: one layout all day), so after Maghrib (+29:59 at most) as for ten hours before a prayer.
        run {
            val now = at(4, 17, 40, 30)
            val c = StatusNotification.content(usual, s, now, false)
            assertTrue(c.elapsed)
            val text = StatusNotification.sizingText(app, c, now, null, true)
            assertEquals("−10:00:00", text)
        }
    }
}
