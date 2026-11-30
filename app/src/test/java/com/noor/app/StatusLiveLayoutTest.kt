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

    /** The Live Update's card as the shade shows it expanded: the first line, then what moved, the place, the date. */
    private fun card(ctx: android.content.Context, c: StatusNotification.Content, line: CharSequence, form: Int, rtl: Boolean, w: Int): View {
        val moved = when { form == StatusNotification.TITLE_COUNT_ONLY -> "${c.prayer} ${c.time}"; form >= StatusNotification.TITLE_NAME_ONLY -> c.time; else -> null }
        val big = listOfNotNull(moved, c.place, c.hijri.replace(" AH", " AH").replace(" هـ", " هـ"))
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(0xFF4A4A4C.toInt())
            addView(title(ctx, line, rtl, w))
            for (t in big) addView(TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(0xFFE0E0E0.toInt()); text = t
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
            canvas.drawRect(0f, 0f, w.toFloat(), v.measuredHeight.toFloat(), Paint().apply { color = 0xFF3A3A3C.toInt() })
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
                        for (r in rooms) for (rtl in listOf(false, true)) {
                            val (line, form) = StatusNotification.liveTitle(ctxFor(arabic, r.scale), app, c, now, f, true, fitsFor(arabic, r), rtl)
                            lines++
                            forms.getOrPut("$r ${if (arabic) "ar" else "en"}") { TreeMap() }.merge(form, 1, Int::plus)
                            val text = line.toString()
                            assertTrue("$r: the countdown whole: $text", text.contains(c.countdown(now, f)))
                            if (form < StatusNotification.TITLE_NAME_ONLY) {
                                assertTrue("$r: the time on the line: $text", text.contains(c.time.substringBefore(' ')))
                                assertTrue("$r: the line fits: $text", fitsFor(arabic, r)(line))
                            } else lacking.getOrPut("$r") { ArrayList() } += "$city $day ${if (arabic) "ar" else "en"} $numerals $tf ${if (rtl) "rtl" else "ltr"}: $text"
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
            for (r in rooms.filter { it.asserted }) assertTrue("$r: the time left the first line: ${lacking["$r"]?.take(10)}", lacking["$r"].isNullOrEmpty())

            // 2 · His two moments (29 November 1:29:52 PM, Asr in 1:39:09; 30 November 9:36:54 PM, Fajr in 7:48:06), his
            // settings (Minhad in Arabic, Western digits, 12-hour), his phone in Arabic (the shade right to left): the line he wants, «العصر 3:09 م» and «الفجر 5:25 ص» beside the countdown, the marker too.
            val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
            val config = WearSync.configFor(s, 0L, app.container.timetables)!!
            val usual = config.copy(placeEn = "Zaa'beel First, Dubai", placeAr = "زعبيل الأولى، دبي")
            val airport = config.copy(placeEn = "Madinat Al Mataar, Dubai", placeAr = "مدينة المطار، دبي")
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
                for (r in rooms.filter { it.oneUi && (it.scale == 1f || it.screen == 411) && it.screen in listOf(360, 411) }) {
                    val ctx = ctxFor(arabic, r.scale)
                    val (line, form) = StatusNotification.liveTitle(ctx, app, c, now, f, true, fitsFor(arabic, r), true)
                    val label = "$name ${if (arabic) "ar" else "en"} $numerals, $r"
                    println("the owner's moment, $label: form $form, '$line'")
                    // At the usual text size: his screenshot's line exactly (the countdown, an en space, the name and the whole
                    // time, its ص/م or AM/PM too); at larger sizes, the time on the line.
                    if (r.scale == 1f) {
                        assertEquals(label, StatusNotification.TITLE_FIRST, form)
                        // (In a right-to-left shade a Latin line's marks are left-to-right ones: StatusNotification.titleForms.)
                        val mark = if (arabic) "\u200F" else "\u200E"
                        assertEquals(label, "$mark\u2066\u200E${c.countdown(now, f)}\u2069$mark\u2002" + if (arabic) "${c.prayer} ${c.time}" else "\u202A${c.prayer} ${c.time}\u202C", line.toString())
                    } else assertTrue("$label: the time left the line: $line", form < StatusNotification.TITLE_NAME_ONLY)
                    val w = ((r.screen - StatusNotification.ONE_UI_LIVE_DP) * d.density).toInt()
                    if (numerals == Numerals.WESTERN || arabic) cards += Triple("Live Update, $label, form $form", card(ctx, c, line, form, true, w), w)
                    // As 0.27 to 0.32 estimated One UI's room (189 dp), with 0.33's choice for the longest countdown:
                    if (r.scale == 1f && numerals == Numerals.WESTERN) {
                        val paint = StatusNotification.titlePaint(ctx)
                        val old = { t: CharSequence -> android.text.Layout.getDesiredWidth(t.toString(), paint) <= ((r.screen - 189f) * d.density) * StatusNotification.LIVE_MARGIN }
                        val (oldLine, oldForm) = StatusNotification.liveTitle(ctx, app, c, now, f, true, old, true)
                        val ow = ((r.screen - 189f) * d.density).toInt()
                        cards += Triple("  the room as estimated until now (screen less 189 dp), with this version's forms: form $oldForm", card(ctx, c, oldLine, oldForm, true, ow), ow)
                    }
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
                            "${"%.1f".format(prayer.textSize / d.scaledDensity)} sp, the countdown ${"%.1f".format(cd.textSize / d.density)} dp")
                        assertEquals("${c.prayer} ${c.time}", prayer.text.toString())
                        assertEquals(1, prayer.layout.lineCount)
                        if (kind == "expanded") {
                            val place = v.findViewById<TextView>(R.id.status_place); val hijri = v.findViewById<TextView>(R.id.status_hijri)
                            assertEquals(c.place, place.text.toString())
                            assertTrue("the place above the date", place.bottom <= hijri.top)
                        }
                        if (numerals == Numerals.WESTERN || arabic) {
                            (v as? android.view.ViewGroup)?.let { g -> for (i in 0 until g.childCount) recolor(g.getChildAt(i)) }
                            custom += Triple("Minhad's own, $kind, $name ${if (arabic) "ar" else "en"} $numerals, One UI $screen dp", v, wPx.toInt())
                        }
                    }
                }
            }
            sheet("live_update_cards", cards)
            sheet("custom_views", custom)
        } finally { CountdownFit.samsung = samsung }
    }

    /** Light text on the sheet's dark card. */
    private fun recolor(v: View) {
        if (v is TextView && v.currentTextColor != 0) v.setTextColor(if (v.id == R.id.status_prayer || v.id == R.id.status_countdown_text) 0xFFF2F2F2.toInt() else 0xFFD0D0D0.toInt())
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) recolor(v.getChildAt(i))
    }
}
