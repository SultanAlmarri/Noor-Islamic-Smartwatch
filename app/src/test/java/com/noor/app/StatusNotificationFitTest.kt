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
 * 2 · Minhad's own notification (custom views): the countdown's size follows the room ([CountdownFit]), the same every
 *     second of a width class, never cut (whatever the real room), the prayer whole wherever the room is as estimated
 *     (0.27 review: everywhere, its time left out whole where it would not fit).
 *
 * Software renders (Robolectric's native graphics, Android 14, Roboto), not One UI: they show the layout, not the phone.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusNotificationFitTest {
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

            // Now: the countdown first in the text, drawn at the far end, in both directions. (0.27 review) Measured for the
            // room it is given, the line is never cut: where it does not fit whole, the time is left out whole, then the
            // name. Where the shade has less room than measured (the estimate wrong), only the prayer can be cut.
            for (rtl in listOf(false, true)) {
                val full = StatusNotification.fittedTitle("Maghrib", "5:32 PM", cd, { true }, rtl = rtl)
                val tv0 = title(app, full, rtl, 2000)
                val wFull = tv0.layout.getLineWidth(0).toInt()
                val dir = if (rtl) "rtl" else "ltr"
                val forms = ArrayList<Int>()
                for ((label, w) in listOf("whole" to wFull + 4, "short" to wFull - (24 * d.density).toInt(), "very_short" to (wFull * 0.6f).toInt(), "tiny" to (wFull * 0.4f).toInt())) {
                    val fitsHere = { t: CharSequence -> title(app, t, rtl, 4000).layout.getLineWidth(0) <= w }
                    val (line, form) = StatusNotification.fitTitle("Maghrib", "5:32 PM", cd, fitsHere, rtl = rtl)
                    forms += form
                    val tv = title(app, line, rtl, w)
                    val l = tv.layout
                    val text = line.toString()
                    assertEquals("$dir $label: something is cut: $text", 0, l.getEllipsisCount(0))
                    assertTrue("$dir $label: the countdown", text.contains(cd))
                    assertTrue("$dir $label: the time whole or not at all: $text", !text.contains("5:") || text.contains("5:32"))
                    if (label == "whole") assertEquals(0, form)
                    // On screen: the prayer at the line's start side, the countdown at its end side, its sign before its digits.
                    val xSign = l.getPrimaryHorizontal(text.indexOf('−'))
                    val xDigit = l.getPrimaryHorizontal(text.indexOf("1:41"))
                    if (text.contains('M')) {
                        val xPrayer = l.getPrimaryHorizontal(text.indexOf('M'))
                        if (rtl) assertTrue("$dir $label: countdown left of the prayer", xSign < xPrayer) else assertTrue("$dir $label: prayer left of the countdown", xPrayer < xSign)
                    }
                    assertTrue("$dir $label: the sign before the digits", xSign < xDigit)
                    save(tv, w, "live_${label}_$dir")
                    // The estimate wrong: the whole line posted into a shade narrower than measured. The dots fall in the
                    // prayer, never in the countdown.
                    if (label != "whole" && label != "tiny") {
                        val mis = title(app, full, rtl, w)
                        val cdEnd = full.toString().indexOf('⁩') + 1
                        assertTrue("$dir $label: something must give", mis.layout.getEllipsisCount(0) > 0)
                        assertTrue("$dir $label: the countdown is cut", mis.layout.getEllipsisStart(0) >= cdEnd)
                        save(mis, w, "live_misjudged_${label}_$dir")
                    }
                }
                println("the line's forms, $dir, whole / short / very short / tiny: $forms")
                assertTrue("$dir: the time left out before the name", forms[1] in 1..5 && forms[2] >= StatusNotification.TITLE_NAME_ONLY)
                assertEquals("$dir: the countdown alone where nothing else fits", StatusNotification.TITLE_COUNT_ONLY, forms[3])
            }
            // Each language of the prayer in each direction of the shade (Minhad in Arabic on an English phone, and the other way
            // round): a Latin prayer's countdown at the line's end side, an Arabic prayer's on the right (read first), its
            // sign first; the prayer in its own order ("المغرب · ٥:٣٢ م" reads right to left, its name rightmost); too
            // long, only the prayer is cut.
            for (rtl in listOf(false, true)) for (arabicPrayer in listOf(false, true)) {
                val name = if (arabicPrayer) "\u0627\u0644\u0645\u063A\u0631\u0628" else "Maghrib"
                val time = if (arabicPrayer) "\u0665:\u0663\u0662 \u0645" else "5:32 PM"
                val count = if (arabicPrayer) "\u2212\u0661:\u0664\u0661:\u0662\u0663" else cd
                val line = StatusNotification.fittedTitle(name, time, count, { true }, rtl = rtl)
                val text = line.toString()
                val wFull = title(app, line, rtl, 2000).layout.getLineWidth(0).toInt()
                for ((label, w) in listOf("whole" to wFull + 4, "short" to wFull - (30 * d.density).toInt())) {
                    val tv = title(app, line, rtl, w)
                    val l = tv.layout
                    if (l.getEllipsisCount(0) > 0) assertTrue("$label: the countdown is cut", l.getEllipsisStart(0) >= text.indexOf('\u2069') + 1)
                    val x = { i: Int -> l.getPrimaryHorizontal(i) }
                    val sign = text.indexOf('\u2212')
                    val firstDigit = text.indexOfFirst { it.isDigit() }
                    val nameAt = text.indexOf(name)
                    val tag = "${if (rtl) "rtl" else "ltr"} ${if (arabicPrayer) "ar" else "en"} $label"
                    assertTrue("$tag: the sign before the digits", x(sign) < x(firstDigit))
                    if (rtl && !arabicPrayer) assertTrue("$tag: countdown left of the prayer", x(sign) < x(nameAt)) else assertTrue("$tag: prayer left of the countdown", x(nameAt) < x(sign))
                    if (label == "whole") {
                        // The prayer in its own order: the name before the time, in reading order.
                        val timeAt = text.indexOf(time.substringBefore(' '))
                        // (The dot between the name and the time, and the AM/PM mark after the time, in reading order too:
                        // an Arabic prayer drawn out of order still had its name right of its time.)
                        val dotAt = text.indexOf('·')
                        val markAt = text.lastIndexOf(time.substringAfter(' '))
                        if (arabicPrayer) assertTrue("$tag: the Arabic prayer out of order", x(nameAt) > x(dotAt) && x(dotAt) > x(timeAt) && x(timeAt) > x(markAt))
                        else assertTrue("$tag: the prayer out of order", x(nameAt) < x(dotAt) && x(dotAt) < x(timeAt) && x(timeAt) < x(markAt))
                    }
                    // (The whole line in a shade narrower than measured: "short" is the estimate wrong.)
                    save(tv, w, "live_${if (arabicPrayer) "ar" else "en"}_prayer_${if (label == "short") "misjudged" else label}_${if (rtl) "rtl" else "ltr"}")
                }
            }
            // The owner's case on his Galaxy's 411 dp (One UI's room as now estimated): at the usual font it fits whole, with
            // its seconds; at 1.15× it does not, and the countdown, first, stays whole while the prayer's time is shortened.
            for (scale in listOf(1.0f, 1.15f)) {
                val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
                val fits = StatusNotification.titleFits(ctx, (411 * d.density).toInt(), samsung = true)
                val (line, form) = StatusNotification.fitTitle("Maghrib", "5:32 PM", cd, fits, rtl = true)
                assertTrue("${scale}x: $line", line.toString().contains(cd))
                if (scale == 1.0f) assertTrue("${scale}x: $line", fits(line))
                println("the owner's line at ${scale}x on 411 dp: form $form, fits ${fits(line)}")
            }
        }

        // 2 · Minhad's own notification: the countdown sized to its room.
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val config = WearSync.configFor(s, 0L, app.container.timetables)!!
        val dubai = ZoneId.of("Asia/Dubai")
        val at = { day: Int, h: Int, m: Int, sec: Int -> ZonedDateTime.of(2026, 11, day, h, m, sec, 0, dubai).toInstant() }
        // −1:41:23 to Maghrib (17:40 on 4 Nov); −10:59:59 to Fajr (as far north in winter: Dubai's nights are shorter, so
        // the prayer's time is moved); +29:59 after Maghrib.
        val moments = listOf("maghrib_1h" to at(4, 15, 58, 37), "fajr_10h" to at(4, 19, 30, 0), "after" to at(4, 18, 9, 59))
        val long = config.copy(placeEn = "Mohammed Bin Rashid Al Maktoum City, Dubai", placeAr = "مدينة محمد بن راشد آل مكتوم، دبي")
        val usual = config.copy(placeEn = "Zaa'beel First, Dubai", placeAr = "زعبيل الأولى، دبي")
        val parent = FrameLayout(app)
        val sizes = HashMap<String, Float>()
        var checked = 0
        val prayerCut = ArrayList<String>()
        val narrowerCut = ArrayList<String>()
        var timeLeftOut = 0
        val nameOnly = HashSet<String>()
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
                // As estimated, and a fifth narrower than estimated (a shade with less room than measured): either way
                // the countdown is whole; the prayer whole as estimated.
                for (shrink in listOf(1f, 0.8f)) for (rtlShade in listOf(false, true)) {
                    if (shrink < 1f && (cfg === long || scale > 1f)) continue
                    val v = view.apply(ctx, parent)
                    v.layoutDirection = if (rtlShade || arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                    val w = (wPx * shrink).toInt()
                    lay(v, w)
                    val label = "${if (samsung) "oneui" else "aosp"} $screen dp ${scale}x ${if (arabic) "ar" else "en"} $numerals $mname ${if (cfg === long) "long" else "usual"} $kind ×$shrink ${if (rtlShade) "rtl" else "ltr"}"
                    val cdv = v.findViewById<TextView>(R.id.status_countdown_text)
                    assertEquals(label, View.VISIBLE, cdv.visibility)
                    assertEquals(label, cdText, cdv.text.toString())
                    val need = Layout.getDesiredWidth(cdv.text, cdv.paint)
                    assertTrue("$label: the countdown is cut (${need / dm.density} dp in ${cdv.width / dm.density} dp)", need <= cdv.width + 1f)
                    assertEquals(label, 0, cdv.layout.getEllipsisCount(0))
                    assertEquals(label, 1, cdv.layout.lineCount)
                    // Within the row, whole.
                    val loc = IntArray(2); var p: View = cdv; var x = 0
                    while (p !== v) { x += p.left; p = p.parent as View }
                    assertTrue("$label: outside the row", x >= 0 && x + cdv.width <= w + 1)
                    if (kind == "collapsed") {
                        assertTrue("$label ${v.measuredHeight / dm.density} dp", v.measuredHeight <= 48 * dm.density + 0.5f)
                        assertTrue("$label: the countdown's line is taller than its row", cdv.height <= 30 * dm.density + 0.5f)
                        assertTrue(label, cdv.textSize >= CountdownFit.COLLAPSED_MIN_DP * dm.density - 0.5f && cdv.textSize <= CountdownFit.COLLAPSED_MAX_DP * dm.density + 0.5f)
                    } else assertTrue(label, cdv.textSize >= CountdownFit.EXPANDED_MIN_DP * dm.density - 0.5f && cdv.textSize <= CountdownFit.EXPANDED_MAX_DP * dm.density + 0.5f)
                    val prayer = v.findViewById<TextView>(R.id.status_prayer)
                    val cut = (0 until prayer.layout.lineCount).sumOf { prayer.layout.getEllipsisCount(it) }
                    // Where the room is as estimated, the prayer is whole too, on phones 384 dp and wider at the usual font
                    // with its time. (0.27 review: everywhere, a time that would be cut, "Maghrib · 5:…", left out whole,
                    // "Maghrib": on One UI's collapsed row on a 360 dp phone, about 160 dp, and at large text.)
                    if (shrink == 1f && cut > 0) prayerCut += "$label: ${prayer.text}"
                    if (shrink < 1f && cut > 0) narrowerCut += "$label: ${prayer.text}"
                    val pt = prayer.text.toString()
                    assertTrue("$label: the prayer's text '$pt'", pt == c.prayer || (pt.startsWith(c.prayer) && pt.endsWith(c.time)))
                    if (shrink == 1f && pt == c.prayer) timeLeftOut++
                    if (shrink == 1f) assertEquals("$label: the prayer is cut: ${prayer.text}", 0, cut)
                    if (shrink == 1f && (screen >= 384 || !samsung) && scale == 1f && cfg === usual) assertTrue("$label: the time left out: $pt", pt != c.prayer)
                    if (shrink == 1f && !rtlShade) sizes["$label".substringBefore(" ×")] = cdv.textSize / dm.density
                    if (shrink == 1f && !rtlShade && pt == c.prayer) nameOnly += "$label".substringBefore(" ×")
                    checked++
                    // A few renders to look at.
                    if (shrink == 1f && screen in listOf(360, 411, 448) && cfg === usual && (rtlShade == arabic) &&
                        ((numerals == Numerals.WESTERN && !arabic) || (numerals == Numerals.ARABIC_INDIC && arabic)) && (scale == 1f || screen == 411))
                        save(v, w, "${kind}_${if (samsung) "oneui" else "aosp"}_${screen}_${if (arabic) "ar" else "en"}_${mname}${if (scale > 1f) "_font130" else ""}")
                    if (shrink < 1f && screen == 411 && samsung && !arabic && numerals == Numerals.WESTERN && mname == "maghrib_1h" && !rtlShade)
                        save(v, w, "${kind}_oneui_411_en_maghrib_1h_narrower")
                }
            }
        }
        println("custom views checked: $checked; the prayer shortened in ${prayerCut.size} as estimated; its time left out whole in $timeLeftOut")
        prayerCut.forEach { println("  $it") }
        // (Where the shade is a fifth narrower than estimated, the layout still shortens the prayer with dots in its own
        // view: the room cannot be known from inside a notification. Counted, not required; the countdown stays whole.)
        println("a fifth narrower than estimated, the prayer shortened by the view in ${narrowerCut.size} layouts, e.g. ${narrowerCut.take(3)}")
        // Larger where there is room: in Arabic (a shorter prayer line) and on a wider phone, never smaller. (0.27 review:
        // compared where both show the prayer alike: a prayer whose time is left out leaves its countdown more room.)
        for ((k, v) in sizes) if (k.contains(" en ")) {
            val arKey = k.replace(" en ", " ar ")
            if ((k in nameOnly) != (arKey in nameOnly)) continue
            sizes[arKey]?.let { assertTrue("$k: $v dp, Arabic ${it} dp", it >= v - 0.01f) }
        }
        for (k in sizes.keys) if (k.contains(" 360 dp ")) {
            val wideKey = k.replace(" 360 dp ", " 448 dp ")
            if ((k in nameOnly) != (wideKey in nameOnly)) continue
            val wide = sizes[wideKey]!!
            assertTrue("$k: ${sizes[k]} dp, at 448 dp $wide dp", wide >= sizes[k]!! - 0.01f)
        }
        sizes.entries.filter { it.key.contains("1.0x") && it.key.contains("usual") && it.key.contains("WESTERN") || it.key.contains("1.0x") && it.key.contains("usual") && it.key.contains(" ar ARABIC") }
            .sortedBy { it.key }.forEach { println("size: ${it.key} = ${it.value} dp") }

        // The same size every second while the text keeps its length; another only when it gains or loses a digit.
        run {
            val f = Formatter(false, Numerals.WESTERN, s.timeFormat)
            val room = CountdownFit.roomFor(411f, d.density, true)
            fun sizeAt(now: java.time.Instant): Pair<String, Float> {
                val c = StatusNotification.content(usual, s, now, false)
                val v = StatusNotification.build(app, app, c, now, f, room = room).contentView.apply(app, parent)
                lay(v, room.collapsedPx.toInt())
                val tv = v.findViewById<TextView>(R.id.status_countdown_text)
                return tv.text.toString() to tv.textSize
            }
            val bySize = HashMap<Int, MutableSet<Float>>()
            var t = at(4, 15, 45, 0)   // 1:55:00 before Maghrib, through 9:59 and 10:00 at 17:30
            val end = at(4, 17, 39, 0)
            while (t.isBefore(end)) { val (txt, px) = sizeAt(t); bySize.getOrPut(txt.length) { HashSet() } += px; t = t.plusSeconds(37) }
            for ((len, set) in bySize) assertEquals("text of $len characters: ${set.map { it / d.density }}", 1, set.size)
            println("sizes by length: " + bySize.mapValues { e -> e.value.map { it / d.density } })
        }

        // Android's Chronometer (the phone's digits are the app's): sized for the longest it reads before the next rebuild.
        run {
            val now = at(4, 17, 40, 30)
            val c = StatusNotification.content(usual, s, now, false)
            assertTrue(c.elapsed)
            val text = StatusNotification.sizingText(app, c, now, null, true)
            assertEquals("+29:59", text)
        }
    }
}
