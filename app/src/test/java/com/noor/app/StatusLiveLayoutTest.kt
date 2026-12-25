package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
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
import java.util.TreeMap

/**
 * (0.33) The owner, 30 November 2026, with two screenshots of his Galaxy (One UI, Arabic; docs/owner/): "The prayer name
 * should be beside the prayer time. This screenshot has the layout i want always (both for arabic and english)". Wanted
 * (`notification_033_wanted.jpg`): «−1:39:09  العصر 3:09 م», then the place, then the date. Not wanted
 * (`notification_033_owner.jpg`): «−7:48:06  الفجر», then «5:25 ص» on a line of its own, then the place and the date.
 *
 * The Live Update's first line holds the prayer's name AND its time beside the countdown for every prayer (Jumu'ah too),
 * every moment of a day (before each prayer and in its "since" period), twelve days through the year, in five cities
 * (Dubai, Makkah, London, Istanbul, Singapore), in English and Arabic, with Western and Arabic-Indic digits, 12- and
 * 24-hour times, in both directions of the shade, on One UI's room as measured from his screenshots
 * ([StatusNotification.ONE_UI_LIVE_DP]) at the usual text size, for both readings of his screen (360 dp, or 411 dp).
 * Larger text sizes, other widths and Android's own shade are counted and printed. Minhad's own notification shows the
 * prayer beside its time too, collapsed and expanded (held in StatusNotificationFitTest), and its expanded view the place
 * above the date.
 *
 * (0.35, the owner's photo of his Now Bar: StatusNotification.buildLive) The countdown has left the first line (it opens
 * the second, and is the chip's text, the Now Bar's second line): the first line is the prayer's name and its time, held
 * here as above, on One UI on the Now Bar's line ([StatusNotification.NOW_BAR_DP]), narrower than the card's.
 *
 * Renders (Robolectric's native graphics, Roboto: the layout, not One UI's drawing): `app/build/livelayout/`.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusLiveLayoutTest {
    private val out = File("build/livelayout").apply { mkdirs() }

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    /** A title as Android's template draws it: one line, dots at its end, bold. */
    private fun title(ctx: android.content.Context, text: CharSequence, rtl: Boolean, w: Int): TextView = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        setTextColor(0xFFF2F2F2.toInt())
        this.text = text
        lay(this, w)
    }

    /**
     * The Live Update's card as the shade shows it expanded: the first line, then (0.35) the countdown [cd], what moved, the
     * place, the date.
     */
    private fun card(ctx: android.content.Context, c: StatusNotification.Content, line: CharSequence, form: Int, rtl: Boolean, w: Int, cd: String): View {
        val moved = if (form >= StatusNotification.TITLE_NAME_ONLY) c.time else null
        // (As buildLive writes it: the date whole where it fits one line, else without its "AH".)
        val big = listOfNotNull(StatusNotification.ltr(cd), moved, c.place, StatusNotification.hijriFor(c.hijri) { StatusNotification.lineFits(ctx, (w + StatusNotification.ONE_UI_LIVE_DP * ctx.resources.displayMetrics.density + 0.5f).toInt(), true)(it) })
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(0xFF4A4A4C.toInt())
            addView(title(ctx, line, rtl, w))
            // (As Android's template: every line aligned to the start of the shade's direction, textAlignment viewStart,
            // whatever the language of its text; checked against Android's own template in the test.)
            for (t in big) addView(TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(0xFFC8C8C8.toInt()); text = t
            })
            lay(this, w)
        }
    }

    /** Draws [rows] (a label, a laid-out view, its width) one under another with their labels: a contact sheet. */
    private fun sheet(name: String, rows: List<Triple<String, View, Int>>) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; color = 0xFF202020.toInt() }
        val pad = 16
        val width = rows.maxOf { it.third } + 2 * pad
        val height = rows.sumOf { 44 + it.second.measuredHeight + pad } + pad
        val bmp = Bitmap.createBitmap(maxOf(width, 900), height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp); canvas.drawColor(0xFFF4F4F4.toInt())
        var y = pad
        for ((label, v, w) in rows) {
            canvas.drawText(label, pad.toFloat(), y + 32f, labelPaint)
            y += 44
            canvas.save(); canvas.translate(pad.toFloat(), y.toFloat())
            // (Android's own template is drawn in its own light theme: on white.)
            canvas.drawRect(0f, 0f, w.toFloat(), v.measuredHeight.toFloat(), Paint().apply { color = if (label.startsWith("Android's")) 0xFFFFFFFF.toInt() else 0xFF3A3A3C.toInt() })
            v.draw(canvas); canvas.restore()
            y += v.measuredHeight + pad
        }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun thePrayersTimeStaysBesideItsName() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Paint() // native graphics up
        val d = app.resources.displayMetrics
        val samsung = CountdownFit.samsung
        try {
            CountdownFit.samsung = { true }
            /** The rooms: One UI's as measured (asserted at the usual text size), and others (counted). */
            data class Room(val screen: Int, val scale: Float, val oneUi: Boolean) {
                val asserted get() = oneUi && scale == 1f && screen in listOf(360, 411)
                override fun toString() = "${if (oneUi) "oneui" else "aosp"} $screen dp ${scale}x"
            }
            val rooms = listOf(Room(360, 1f, true), Room(411, 1f, true), Room(384, 1f, true), Room(448, 1f, true),
                Room(360, 1.15f, true), Room(411, 1.15f, true), Room(360, 1.3f, true), Room(411, 1.3f, true), Room(411, 1f, false))
            val contexts = HashMap<String, android.content.Context>()
            fun ctxFor(arabic: Boolean, scale: Float) = contexts.getOrPut("$arabic|$scale") {
                app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale; if (arabic) setLocale(java.util.Locale("ar")) })
            }
            val fitsCache = HashMap<String, (CharSequence) -> Boolean>()
            val shadeCache = HashMap<String, (CharSequence) -> Boolean>()
            fun shadeFor(arabic: Boolean, r: Room) = shadeCache.getOrPut("$arabic|$r") {
                StatusNotification.shadeFits(ctxFor(arabic, r.scale), (r.screen * d.density).toInt(), r.oneUi)
            }
            // (The owner, 10 December 2026: "Fix it, totally fix it") The shade's first line, unlocked: the countdown, the
            // prayer and its time, «−1:39:09  العصر 3:09 م», in either direction of the shade.
            val shadeLacking = TreeMap<String, MutableList<String>>()
            fun fitsFor(arabic: Boolean, r: Room) = fitsCache.getOrPut("$arabic|$r") {
                StatusNotification.titleFits(ctxFor(arabic, r.scale), (r.screen * d.density).toInt(), r.oneUi)
            }

            // 1 · Every prayer, every period, through the year, in five cities: the time on the first line.
            val days = (0 until 12).map { LocalDate.of(2026, 1, 2).plusDays(31L * it) }   // a Friday first; every weekday met
            assertTrue("a Friday (Jumu'ah)", days.any { it.dayOfWeek == java.time.DayOfWeek.FRIDAY })
            val seen = HashSet<String>()
            val forms = TreeMap<String, TreeMap<Int, Int>>()
            val lacking = TreeMap<String, MutableList<String>>()
            val prayersMet = HashSet<String>()
            var lines = 0
            for (city in listOf("dxb", "mak", "lon", "ist", "sin")) {
                val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = city)
                val config = WearSync.configFor(base, 0L, app.container.timetables)!!
                for (day in days) for (half in 0 until 48) {
                    val now = day.atStartOfDay(config.zone).plusMinutes(30L * half + 7).toInstant()
                    for (arabic in listOf(false, true)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) for (tf in listOf(TimeFormat.H12, TimeFormat.H24)) {
                        val s = base.copy(numerals = numerals, timeFormat = tf)
                        val f = Formatter(arabic, numerals, tf)
                        val c = StatusNotification.content(config, s, now, arabic)
                        // The form is chosen once per period, for its longest countdown: one check per period and text.
                        val longest = StatusNotification.longestText(c, now, f, true)
                        if (!seen.add("$city|${c.prayer}|${c.time}|$longest|$arabic|$numerals|$tf|${c.elapsed}")) continue
                        prayersMet += c.prayer
                        // (0.35) The first line no longer holds the countdown: the same in either direction of the shade.
                        for (r in rooms) {
                            val (line, form) = StatusNotification.liveTitle(ctxFor(arabic, r.scale), c, fitsFor(arabic, r))
                            lines++
                            forms.getOrPut("$r ${if (arabic) "ar" else "en"}") { TreeMap() }.merge(form, 1, Int::plus)
                            val text = line.toString()
                            assertTrue("$r: the name whole: $text", text.contains(c.prayer))
                            assertTrue("$r: no countdown on the first line: $text", !text.contains('\u2066'))
                            if (form < StatusNotification.TITLE_NAME_ONLY) {
                                assertTrue("$r: the time on the line: $text", text.contains(c.time.substringBefore(' ')))
                                assertTrue("$r: the line fits: $text", fitsFor(arabic, r)(line))
                            } else lacking.getOrPut("$r") { ArrayList() } += "$city $day ${if (arabic) "ar" else "en"} $numerals $tf: $text"
                            if (r.asserted || !r.oneUi) for (rtl in listOf(true, false)) {
                                val (sl, sf) = StatusNotification.shadeTitle(ctxFor(arabic, r.scale), app, c, now, f, true, shadeFor(arabic, r), rtl)
                                val st = sl.toString()
                                assertTrue("$r shade: the countdown on the first line: $st", st.contains(StatusNotification.ltr(c.countdown(now, f))))
                                assertTrue("$r shade: the name whole: $st", st.contains(c.prayer))
                                if (sf < StatusNotification.SHADE_NAME_ONLY) assertTrue("$r shade: the time: $st", st.contains(c.time.substringBefore(' ')))
                                else shadeLacking.getOrPut("$r") { ArrayList() } += "$city $day ${if (arabic) "ar" else "en"} $numerals $tf rtl $rtl: $st"
                            }
                        }
                    }
                }
            }
            println("Live Update first lines checked: $lines; prayers met: ${prayersMet.sorted()}")
            forms.forEach { (k, v) -> println("  forms $k: $v") }
            lacking.forEach { (k, v) -> println("  the time on its own line, $k: ${v.size}" + v.take(6).joinToString("") { "\n    $it" }) }
            for (p in listOf("Fajr", "Shuruq", "Dhuhr", "Jumu’ah", "Asr", "Maghrib", "Isha", "الفجر", "الشروق", "الظهر", "الجمعة", "العصر", "المغرب", "العشاء"))
                assertTrue("$p met", p in prayersMet)
            // The owner's rule: at One UI's room as measured and the usual text size, never the time on a line of its own.
            // (0.35: One UI's room for the first line is now its Now Bar's, NOW_BAR_DP, narrower than the shade's card.)
            for (r in rooms.filter { it.asserted }) assertTrue("$r: the time left the first line: ${lacking["$r"]?.take(10)}", lacking["$r"].isNullOrEmpty())
            shadeLacking.forEach { (k, v) -> println("  shade: the time on its own line, $k: ${v.size}" + v.take(6).joinToString("") { "\n    $it" }) }
            for (r in rooms.filter { it.asserted }) assertTrue("$r shade: the time left the first line: ${shadeLacking["$r"]?.take(10)}", shadeLacking["$r"].isNullOrEmpty())

            // 2 · His two moments (29 November 1:29:52 PM, Asr in 1:39:09; 30 November 9:36:54 PM, Fajr in 7:48:06), his
            // settings (Minhad in Arabic, Western digits, 12-hour), his phone in Arabic (the shade right to left): the line he wants, «العصر 3:09 م» and «الفجر 5:25 ص» beside the countdown, the marker too.
            val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
            val config = WearSync.configFor(s, 0L, app.container.timetables)!!
            // (0.35) The names in every language cleared, so the two places below are the ones shown.
            val usual = config.copy(placeEn = "Zaa'beel First, Dubai", placeAr = "زعبيل الأولى، دبي", placeNames = emptyMap())
            val airport = config.copy(placeEn = "Umm Suqeim Second, Dubai", placeAr = "أم سقيم الثانية، دبي", placeNames = emptyMap())
            val asrAt = StatusNotification.content(usual, s, ZonedDateTime.of(2026, 11, 29, 13, 0, 0, 0, config.zone).toInstant(), true).countAt
            val fajrAt = StatusNotification.content(airport, s, ZonedDateTime.of(2026, 12, 1, 2, 0, 0, 0, config.zone).toInstant(), true).countAt
            val moments = listOf(Triple("asr", usual, asrAt.minusSeconds(1L * 3600 + 39 * 60 + 9)), Triple("fajr", airport, fajrAt.minusSeconds(7L * 3600 + 48 * 60 + 6)))
            val cards = ArrayList<Triple<String, View, Int>>()
            val custom = ArrayList<Triple<String, View, Int>>()
            val parent = FrameLayout(app)
            for ((name, cfg, now) in moments) for (arabic in listOf(true, false)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
                val f = Formatter(arabic, numerals, s.timeFormat)
                val c = StatusNotification.content(cfg, s.copy(numerals = numerals), now, arabic)
                if (arabic && numerals == Numerals.WESTERN) assertEquals(if (name == "asr") "−1:39:09" else "−7:48:06", c.countdown(now, f))
                // (0.33 design review) The place's apostrophe the typographic one at display, as "Jumu’ah"; and one minus sign,
                // U+2212, in the Live Update's line and in Minhad's own countdown (a bold face draws it shorter: the same
                // character, as the owner's own screenshot of One UI shows it).
                if (name == "asr" && !arabic) assertEquals("Zaa\u2019beel First, Dubai", c.place)
                for (r in rooms.filter { it.oneUi && (it.scale == 1f || it.screen == 411) && it.screen in listOf(360, 411) }) {
                    val ctx = ctxFor(arabic, r.scale)
                    val (line, form) = StatusNotification.liveTitle(ctx, c, fitsFor(arabic, r))
                    val label = "$name ${if (arabic) "ar" else "en"} $numerals, $r"
                    println("the owner's moment, $label: form $form, '$line'")
                    // (0.35, the owner's Now Bar) At the usual text size: the name and the whole time, its ص/م or AM/PM too, and
                    // no countdown (it opens the second line, and is the chip's text: the Now Bar's second line); at larger
                    // sizes, the time on the line.
                    // (Round 11, the owner, 9 December 2026: one layout for every prayer, StatusDayTest.) In Arabic, his own
                    // setting, his wanted line exactly at the usual text size, \u0635/\u0645 too. In English the form is the one every
                    // prayer line of the two days can take: on the Now Bar's narrow line "Maghrib 5:33 PM" does not fit, so
                    // at 360 dp every English line leaves out the AM/PM its prayer implies ("Asr 3:09", spoken in full),
                    // never only some of them.
                    val steady = (c.week + StatusNotification.Titled(c.prayer, c.time, c.event)).maxOf {
                        StatusNotification.fitTitle(it.name, it.time, { t -> fitsFor(arabic, r)(CountdownFit.widest(t.toString(), StatusNotification.titlePaint(ctx))) }, it.prayer).second }
                    if (r.scale == 1f && arabic) {
                        assertEquals(label, StatusNotification.TITLE_FIRST, form)
                        assertEquals(label, "\u200F${c.prayer} ${c.time}", line.toString())
                    } else if (r.scale == 1f) {
                        assertEquals(label, steady, form)
                        assertTrue("$label: the time left the line: $line", form < StatusNotification.TITLE_NAME_ONLY)
                    } else assertTrue("$label: the time left the line: $line", form < StatusNotification.TITLE_NAME_ONLY)
                    val cd = c.countdown(now, f)
                    assertTrue("$label: one minus sign: $cd", cd.contains('\u2212') && !cd.contains('-'))
                    val w = ((r.screen - StatusNotification.ONE_UI_LIVE_DP) * d.density).toInt()
                    if (numerals == Numerals.WESTERN || arabic) cards += Triple("Phone in Arabic: Live Update, $label, form $form", card(ctx, c, line, form, true, w, cd), w)
                    // (0.33 review) The same on a phone in English (the shade left to right): every line aligned left. (Until
                    // the review this sheet also showed the room as 0.27 to 0.32 estimated it, which no longer ships: taken out,
                    // it was read as the notification.)
                    if (r.scale == 1f && numerals == Numerals.WESTERN)
                        cards += Triple("Phone in English: Live Update, $name ${if (arabic) "ar" else "en"} $numerals, $r, form $form", card(ctx, c, line, form, false, w, cd), w)
                }
                // Minhad's own notification on One UI's room, collapsed and expanded: the prayer beside its time; expanded,
                // the place, then the date.
                for (screen in listOf(360, 411)) {
                    val ctx = ctxFor(arabic, 1f)
                    val room = CountdownFit.roomFor(screen.toFloat(), d.density, true)
                    val n = StatusNotification.build(ctx, app, c, now, f, room = room)
                    for ((kind, rv, wPx) in listOf(Triple("collapsed", n.contentView, room.collapsedPx), Triple("expanded", n.bigContentView, room.expandedPx))) {
                        val v = rv.apply(ctx, parent)
                        v.layoutDirection = View.LAYOUT_DIRECTION_RTL
                        lay(v, wPx.toInt())
                        val prayer = v.findViewById<TextView>(R.id.status_prayer)
                        val cd = v.findViewById<TextView>(R.id.status_countdown_text)
                        println("Minhad's own, $kind, $name ${if (arabic) "ar" else "en"} $numerals, One UI $screen dp: '${prayer.text}' at " +
                            "${"%.1f".format(prayer.textSize / d.scaledDensity)} sp, the countdown ${"%.1f".format(cd.textSize / d.density)} dp, " +
                            "the place and date ${"%.1f".format((v.findViewById<TextView>(R.id.status_place) ?: v.findViewById(R.id.status_line)).textSize / d.scaledDensity)} sp")
                        assertEquals("${c.prayer} ${c.time}", seen(prayer.text))
                        assertTrue("one minus sign: ${cd.text}", cd.text.contains('\u2212') && !cd.text.contains('-'))
                        assertEquals(1, prayer.layout.lineCount)
                        if (kind == "expanded") {
                            val place = v.findViewById<TextView>(R.id.status_place); val hijri = v.findViewById<TextView>(R.id.status_hijri)
                            assertEquals(c.place, place.text.toString())
                            assertTrue("the place above the date", place.bottom <= hijri.top)
                        }
                        if (numerals == Numerals.WESTERN || arabic) {
                            val primary = prayer.currentTextColor
                            (v as? android.view.ViewGroup)?.let { g -> for (i in 0 until g.childCount) recolor(g.getChildAt(i), primary) }
                            custom += Triple("Minhad's own, $kind, $name ${if (arabic) "ar" else "en"} $numerals, One UI $screen dp", v, wPx.toInt())
                        }
                    }
                }
            }
            sheet("live_update_cards", cards)
            sheet("custom_views", custom)

            // 3 · (0.33 design review: "every English card right-aligned ... confirm that this isn't just the mock-up".) What
            // Android's own template does with the Live Update's lines: its title, text and big text are laid out with
            // textAlignment viewStart (Android 16's layouts too: notification_template_part_line1, _text and
            // _material_big_text, read with aapt2 from android-36's android.jar), so each line is aligned to the start of
            // the shade's direction, the phone's language, whatever the language of its text. Here Robolectric's Android 14
            // template, applied in a right-to-left shade and in a left-to-right one: an English line stands right in an Arabic
            // phone's shade, left in an English one's; the cards above draw it so. A Live Update is Android's template only
            // (Android promotes no custom view), so Minhad cannot align its lines otherwise.
            val template = ArrayList<Triple<String, View, Int>>()
            val (_, cfgAsr, nowAsr) = moments.first()
            for (arabic in listOf(false, true)) {
                val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                val c = StatusNotification.content(cfgAsr, s, nowAsr, arabic)
                val ctx = ctxFor(arabic, 1f)
                val left = HashMap<Boolean, Float>()
                for (rtl in listOf(true, false)) {
                    // (The line written for the shade's direction, as on that phone: StatusNotification.shadeRtl.)
                    val shade = StatusNotification.shadeRtl
                    val n = try { StatusNotification.shadeRtl = { rtl }; StatusNotification.buildLive(ctx, app, c, nowAsr, f) } finally { StatusNotification.shadeRtl = shade }
                    val w = ((411 - StatusNotification.ONE_UI_LIVE_DP) * d.density).toInt()
                    val host = FrameLayout(ctx).apply { layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR }
                    val v = android.app.Notification.Builder.recoverBuilder(ctx, n).createBigContentView().apply(ctx, host)
                    host.addView(v)
                    lay(host, w)
                    val bigId = android.content.res.Resources.getSystem().getIdentifier("big_text", "id", "android")
                    for (id in listOf(android.R.id.title, bigId)) {
                        val tv = v.findViewById<TextView>(id) ?: continue
                        assertEquals("the template's line ${tv.text}: aligned to the shade's start", View.TEXT_ALIGNMENT_VIEW_START, tv.textAlignment)
                    }
                    val big = v.findViewById<TextView>(bigId)
                    v.findViewById<TextView>(android.R.id.title)?.let { t ->
                        val l = t.layout
                        println("Android's template title, ${if (arabic) "ar" else "en"}, shade ${if (rtl) "rtl" else "ltr"}: textDirection ${t.textDirection}, " +
                            "paragraph ${l?.getParagraphDirection(0)}, '${t.text.map { if (it.code < 0x2000 || it.code in 0x2212..0x2212) it.toString() else "\\u%04X".format(it.code) }.joinToString("")}', " +
                            "the prayer at x ${l?.getPrimaryHorizontal(t.text.indexOf(c.prayer))}")
                    }
                    // Where the template draws the place's line: its left edge.
                    big?.layout?.let { l -> left[rtl] = l.getLineLeft(0); println("Android's template, ${if (arabic) "ar" else "en"}, shade ${if (rtl) "rtl" else "ltr"}: '${big.text.lines().first()}' from x ${l.getLineLeft(0)} to ${l.getLineRight(0)} of ${big.width}") }
                    template += Triple("Android's own template (Android 14): Minhad ${if (arabic) "ar" else "en"}, phone ${if (rtl) "ar" else "en"}", host, w)
                }
                if (left.size == 2) assertTrue("${if (arabic) "ar" else "en"}: the template aligns a line to the shade's side: $left", left[true]!! > left[false]!!)
            }
            sheet("android_template", template)

            // 3 · (The owner, 10 December 2026, "THIS IS WHAT I WANT": «−1:39:09  العصر 3:09 م», «زعبيل الأولى، دبي»,
            // «19 جمادى الآخرة 1448 هـ».) His moment in Android's own template, his phone in Arabic (the shade right to left),
            // unlocked: collapsed and expanded, Minhad in Arabic and in English. And locked (the Now Bar's form), for comparison.
            val owner = ArrayList<Triple<String, View, Int>>()
            for (arabic in listOf(true, false)) for (locked in listOf(false, true)) {
                val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                val c = StatusNotification.content(cfgAsr, s, nowAsr, arabic)
                val ctx = ctxFor(arabic, 1f)
                val shade = StatusNotification.shadeRtl
                val n = try { StatusNotification.shadeRtl = { true }; StatusNotification.buildLive(ctx, app, c, nowAsr, f, nowBar = locked) } finally { StatusNotification.shadeRtl = shade }
                val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()
                val big = n.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString().lines()
                val cd = StatusNotification.ltr(c.countdown(nowAsr, f))
                if (!locked) {
                    if (arabic) assertEquals("−1:39:09", c.countdown(nowAsr, f))
                    assertTrue("his first line: $title", title.contains(cd) && title.contains("${c.prayer} ${c.time}"))
                    assertEquals("then the place, then the date: $big", 2, big.size)
                    assertEquals(c.place, big[0])
                    assertTrue("the date: $big", big[1].contains("1448"))
                    n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString().let { assertTrue("collapsed: the place first: $it", it.trimStart('\u200E', '\u200F').startsWith(c.place!!.trimStart('\u200E', '\u200F').substringBefore('،').substringBefore(','))) }
                } else assertTrue("locked: the countdown on its own line: $big", big.first() == cd)
                val w = ((411 - StatusNotification.ONE_UI_LIVE_DP) * d.density).toInt()
                for (expanded in listOf(false, true)) {
                    val host = FrameLayout(ctx).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
                    val b = android.app.Notification.Builder.recoverBuilder(ctx, n)
                    val v = (if (expanded) b.createBigContentView() else b.createContentView()).apply(ctx, host)
                    host.addView(v); lay(host, w)
                    owner += Triple("Android's template, phone ar, Minhad ${if (arabic) "ar" else "en"}, ${if (locked) "LOCKED (Now Bar form)" else "unlocked"}, ${if (expanded) "expanded" else "collapsed"}", host, w)
                }
            }
            sheet("owner_wanted_layout", owner)
        } finally { CountdownFit.samsung = samsung }
    }

    /**
     * Light text on the sheet's dark card, keeping the layout's own relation: the primary text (the prayer, the countdown)
     * light, the secondary (the place, the date: Android's secondary notification colour, their style's) dimmer, as a
     * dark shade draws them. (Until the 0.33 review this sheet drew both nearly alike.)
     */
    private fun recolor(v: View, primary: Int) {
        if (v is TextView && v.currentTextColor != 0) v.setTextColor(if (v.currentTextColor == primary) 0xFFF2F2F2.toInt() else 0xFFB4B4B4.toInt())
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) recolor(v.getChildAt(i), primary)
    }
}
