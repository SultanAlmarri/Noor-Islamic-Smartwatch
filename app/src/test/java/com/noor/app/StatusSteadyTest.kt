package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.WearSync
import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TreeMap
import java.util.TreeSet

/**
 * (0.33) The owner, 30 November 2026, with a screenshot of his Galaxy (One UI, the phone in Arabic, Minhad in Arabic with
 * Western digits): "the notification layout is still changing (how is this not fixed by now?!)".
 *
 * Between one second and the next only the countdown's digits may change: every view's place and size, every text's size
 * and baseline, the countdown's drawn width (within a quarter of a pixel), and what each line of the Live Update holds stay
 * as they were, also when the countdown loses a character at −1:00:00 to −59:59, until what the notification says changes
 * (the prayer, or the date at midnight). At −10:00:00 to −9:59:59 (a night that begins over ten hours) the layout may
 * change once, the countdown a step larger, never smaller (StatusNotification.longestText says why). Held here on a font whose digits are not all one width (Arvo, from Android's own fonts, as a maker's
 * font may be: the owner's screenshot draws "1" narrower than "4"), in the shade (every text view of the notification
 * drawn with it) and in the app (what Minhad measures with), and on Robolectric's Roboto (tabular digits):
 *
 * - Minhad's own notification (custom views), collapsed and expanded, as the shade updates it each second (the views
 *   re-applied, as SystemUI does) and as it lays it out afresh; the owner's case through three hours of seconds, and
 *   other phones, both languages and narrower and wider shades through two turns of a character;
 * - the Live Update (Android 16's template, what the owner's screenshot shows): its first line's form (the prayer's time
 *   beside its name or on the next line) and its second line, every second, on phones 340 to 460 dp wide (0.35: the
 *   countdown opens the second line, whose form is held the same every second; the first line holds no countdown).
 *
 * Contact sheets of consecutive seconds and of the turns: `app/build/steady/`. Software renders (Robolectric's native
 * graphics), not One UI: what they hold is Android's layout of these views. One test method (DataStore allows one
 * instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
abstract class StatusSteadyTest(part: Int) {
    /**
     * (Round 11) Its runs of seconds dealt among [STEADY_PARTS] processes side by side ([com.noor.app.Part]), each run
     * whole in one part (its seconds are compared with each other): per font, a phone, language and shade width (its
     * three runs, collapsed and expanded), and a phone width of the Live Update (its two runs, both languages). The
     * owner's three hours, one run of over ten thousand seconds per font and view, are dealt apart by [longRuns] so no
     * part gets two of them. The first part also checks the rest (sent to the shade, the Live Update's sheets).
     */
    private val cases = com.noor.app.Part(part, STEADY_PARTS)
    private val longRuns = com.noor.app.Part(part, STEADY_PARTS)
    private val out = File("build/steady").apply { mkdirs() }
    private companion object {
        /** How far the countdown's drawn width may differ from one second to the next, in pixels (see where it is used). */
        const val WIDTH_PX = 0.25f
    }

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    /** A font from Android's own (in Robolectric's native graphics), loaded from its file. */
    private fun font(name: String): Typeface {
        val res = javaClass.classLoader!!.getResourceAsStream("fonts/$name") ?: error("fonts/$name not on the classpath")
        val f = File.createTempFile("steady", ".ttf").apply { deleteOnExit() }
        res.use { i -> f.outputStream().use { i.copyTo(it) } }
        return Typeface.createFromFile(f)
    }

    /** Every text view drawn with [regular] / [bold] (the shade's font). */
    private fun shadeFont(v: View, regular: Typeface?, bold: Typeface?) {
        if (regular == null || bold == null) return
        if (v is TextView) v.typeface = if (v.typeface?.isBold == true) bold else regular
        if (v is ViewGroup) for (i in 0 until v.childCount) shadeFont(v.getChildAt(i), regular, bold)
    }

    /**
     * What may not change from one second to the next: every view's id, visibility and bounds (in the notification), every
     * text's size, baseline, padding and number of lines, and the countdown's drawn width; not the texts themselves.
     */
    private val widthOut = FloatArray(2)

    private fun shape(root: View): List<String> {
        val all = ArrayList<String>()
        fun walk(v: View, x: Int, y: Int) {
            val ax = x + v.left; val ay = y + v.top
            val sb = StringBuilder("${v.id}:${v.visibility}@$ax,$ay ${v.width}x${v.height}")
            if (v is TextView && v.visibility == View.VISIBLE) {
                sb.append(" ts=${v.textSize} bl=${v.baseline} pad=${v.totalPaddingLeft},${v.totalPaddingTop},${v.totalPaddingRight},${v.totalPaddingBottom}")
                v.layout?.let { l ->
                    sb.append(" lines=${l.lineCount}")
                    // (The countdown's drawn width and place, to a hundredth of a pixel: with unrounded advances, the sum of
                    // other digits' advances differs in its last float bits.)
                    // (The countdown's width as its text lays out, unrounded: Layout.getLineWidth gives whole pixels here.)
                    if (v.id == R.id.status_countdown_text) { widthOut[0] = android.text.Layout.getDesiredWidth(v.text, v.paint); widthOut[1] = l.getLineLeft(0) }
                }
            }
            all += sb.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), ax, ay)
        }
        walk(root, -root.left, -root.top)
        return all
    }

    /** Every text the notification shows but the countdown. */
    private fun texts(root: View): String {
        val sb = StringBuilder()
        fun walk(v: View) {
            if (v is TextView && v.id != R.id.status_countdown_text && v.visibility == View.VISIBLE) sb.append(v.id).append('=').append(v.text).append('|')
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return sb.toString()
    }

    private class Frame(val bmp: Bitmap, val label: String, val inkLeft: Float, val inkRight: Float)

    private fun frame(v: View, w: Int, label: String): Frame {
        val bmp = Bitmap.createBitmap(w, v.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFFF2F2F2.toInt()); v.draw(c)
        val cd = v.findViewById<TextView>(R.id.status_countdown_text)
        var x = 0; var p: View = cd
        while (p !== v) { x += p.left; p = p.parent as View }
        val l = cd.layout
        return Frame(bmp, label, x + cd.totalPaddingLeft + l.getLineLeft(0), x + cd.totalPaddingLeft + l.getLineRight(0))
    }

    /** Frames one under another, each with its label, and two red lines where the first frame's countdown begins and ends. */
    private fun sheet(frames: List<Frame>, name: String) {
        if (frames.isEmpty()) return
        val labelW = 330; val gap = 6
        val w = labelW + frames.maxOf { it.bmp.width }
        val h = frames.sumOf { it.bmp.height + gap } + gap
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFFFFFFFF.toInt())
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; color = 0xFF333333.toInt() }
        var y = gap
        for (f in frames) { c.drawBitmap(f.bmp, labelW.toFloat(), y.toFloat(), null); c.drawText(f.label, 8f, y + f.bmp.height / 2f + 8f, text); y += f.bmp.height + gap }
        val red = Paint().apply { color = 0xFFE0303A.toInt(); strokeWidth = 1.5f }
        for (x in listOf(frames[0].inkLeft, frames[0].inkRight)) c.drawLine(labelW + x, 0f, labelW + x, h.toFloat(), red)
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A Live Update's card as the shade draws it (as StatusNotificationFitTest does): its title, bold, then its lines. */
    private fun card(ctx: android.content.Context, title: CharSequence, lines: List<String>, w: Int, font: Typeface): Bitmap {
        val box = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            addView(TextView(ctx).apply {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.create(font, Typeface.BOLD); maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END; textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(0xFF1B1B1B.toInt()); text = title
            })
            for (t in lines) addView(TextView(ctx).apply {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f); typeface = font; textAlignment = View.TEXT_ALIGNMENT_VIEW_START; setTextColor(0xFF555555.toInt()); text = t
            })
        }
        lay(box, w)
        val bmp = Bitmap.createBitmap(w, box.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(bmp).also { it.drawColor(0xFFF2F2F2.toInt()); box.draw(it) }
        return bmp
    }

    /** (0.35) Collapsed | expanded, one row per second. (Until 0.35: before, 0.32's choice of the first line | after.) */
    private fun liveSheet(rows: List<Pair<Bitmap, Bitmap>>, labels: List<String>, name: String) {
        val labelW = 200; val gap = 8
        val colW = rows.maxOf { maxOf(it.first.width, it.second.width) }
        val w = labelW + 2 * colW + 3 * gap
        val h = 50 + rows.sumOf { maxOf(it.first.height, it.second.height) + gap }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFFFFFFFF.toInt())
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; color = 0xFF333333.toInt() }
        c.drawText("collapsed", labelW + gap.toFloat(), 34f, text)
        c.drawText("expanded", labelW + 2f * gap + colW, 34f, text)
        var y = 50
        for ((i, r) in rows.withIndex()) {
            c.drawText(labels[i], 8f, y + 40f, text)
            c.drawBitmap(r.first, labelW + gap.toFloat(), y.toFloat(), null)
            c.drawBitmap(r.second, labelW + 2f * gap + colW, y.toFloat(), null)
            y += maxOf(r.first.height, r.second.height) + gap
        }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun nothingButTheDigitsChangeFromSecondToSecond() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Paint() // native graphics up
        val d = app.resources.displayMetrics
        val arvo = font("Arvo-Regular.ttf"); val arvoBold = font("Arvo-Bold.ttf")
        // Arvo's digits are not one width (Robolectric's Roboto's are).
        run {
            val p = Paint().apply { typeface = arvoBold; textSize = 100f }
            val widths = "0123456789".map { p.measureText(it.toString()) }
            println("Arvo's digits at 100 px: ${widths.map { "%.1f".format(it) }}")
            assertTrue("a font with digits of different widths", widths.max() - widths.min() > 15f)
            // (Advances as laid out: hinted, and unhinted with linear text, which the steady countdown asks for.)
            for (flags in listOf(Paint.ANTI_ALIAS_FLAG, Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG)) {
                val tp = android.text.TextPaint(flags).apply { typeface = arvo; textSize = 37.3f }
                println("Arvo at 37.3 px, flags $flags: '1' ${tp.measureText("1")}, '8' ${tp.measureText("8")}, '18' ${android.text.Layout.getDesiredWidth("18", tp)}")
            }
            val r = Paint().apply { textSize = 100f; typeface = Typeface.DEFAULT_BOLD }
            println("Roboto's digits at 100 px: ${"0123456789".map { "%.1f".format(r.measureText(it.toString())) }.distinct()}")
        }
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val dubai = ZoneId.of("Asia/Dubai")
        val dxb = WearSync.configFor(s, 0L, app.container.timetables)!!.copy(placeEn = "Umm Suqeim Second, Dubai", placeAr = "أم سقيم الثانية، دبي", placeNames = emptyMap())
        val ls = s.copy(manualCityId = "lon")
        val lon = WearSync.configFor(ls, 0L, app.container.timetables)!!
        val london = ZoneId.of("Europe/London")
        // The owner's screenshot: Monday 30 November 2026, 21:36:54 in Dubai, "−7:48:06" to Fajr at 5:25.
        val owner = ZonedDateTime.of(2026, 11, 30, 21, 36, 54, 0, dubai).toInstant()
        run {
            val c = StatusNotification.content(dxb, s, owner, true)
            println("the owner's moment: ${c.prayer} ${c.time}, ${c.countdown(owner, Formatter(true, Numerals.WESTERN, s.timeFormat))}")
        }
        /** The moment, within [from]..[from]+[span] seconds, the countdown loses a character (the last second before it). */
        fun turn(cfg: com.noor.prayer.WatchConfig, set: AppSettings, from: Instant, span: Long, f: Formatter): Instant {
            var t = from
            val len = { i: Instant -> StatusNotification.content(cfg, set, i, f.arabic).countdown(i, f).length }
            val l0 = len(t)
            repeat(span.toInt()) { if (len(t.plusSeconds(1)) != l0) return t; t = t.plusSeconds(1) }
            error("no turn after $from")
        }

        val problems = ArrayList<String>()
        val categories = TreeMap<String, Int>()
        val parent = FrameLayout(app)
        val samsung = CountdownFit.samsung
        val rtlShade = StatusNotification.shadeRtl
        var layouts = 0
        var contentChanges = 0
        var tenHourChanges = 0
        var narrowAlternating = 0
        try {
            CountdownFit.samsung = { true }
            // The owner's phone is in Arabic: its shade is right to left.
            StatusNotification.shadeRtl = { true }
            for ((fontName, reg, bold) in listOf(Triple("arvo", arvo, arvo), Triple("roboto", null, null))) {
                // (One face for every text: the app measures with the phone's font as the shade draws with it.)
                CountdownFit.font = reg

                // 1 · Minhad's own notification. [moments]: consecutive seconds; every [freshEvery] a fresh layout too.
                fun custom(tag: String, cfg: com.noor.prayer.WatchConfig, set: AppSettings, arabic: Boolean, screen: Int, spread: Float, moments: List<Instant>,
                           sheetAt: List<Instant> = emptyList(), freshEvery: Int = 60, tenHourTurn: Boolean = false, deal: com.noor.app.Part? = null) {
                    val conf = Configuration(app.resources.configuration).apply { if (arabic) setLocale(java.util.Locale("ar")) }
                    val ctx = app.createConfigurationContext(conf)
                    val f = Formatter(arabic, Numerals.WESTERN, set.timeFormat)
                    val room = CountdownFit.roomFor(screen.toFloat(), d.density, true)
                    for (kind in listOf("collapsed", "expanded")) {
                        // (A run dealt on its own, if [deal] is given: collapsed and expanded are two runs.)
                        if (deal != null && !deal.mine()) continue
                        val w =((if (kind == "collapsed") room.collapsedPx else room.expandedPx) * spread).toInt()
                        var v: View? = null
                        var first: List<String>? = null
                        var firstAt = ""
                        var firstW = 0f; var firstL = 0f
                        var firstSays: String? = null
                        var prevCd = ""
                        var firstPrayer: String? = null
                        val frames = ArrayList<Frame>()
                        val countSizes = TreeSet<Float>()
                        for ((i, now) in moments.withIndex()) {
                            val c = StatusNotification.content(cfg, set, now, arabic).let { k -> k.copy(place = StatusNotification.withCity(k.place, null, arabic)) }
                            val n = StatusNotification.build(ctx, app, c, now, f, room = room)
                            val rv = if (kind == "collapsed") n.contentView else n.bigContentView
                            // As the shade does each second: the new views applied onto those it shows.
                            if (v == null) { v = rv.apply(ctx, parent); v.layoutDirection = View.LAYOUT_DIRECTION_RTL; shadeFont(v, reg, bold) } else rv.reapply(ctx, v)
                            lay(v, w)
                            layouts++
                            val cd = c.countdown(now, f)
                            val label = "$fontName $tag $kind ${if (arabic) "ar" else "en"} $screen dp ×$spread $cd"
                            if (i == 0 && tag == "owner3h") v.findViewById<TextView>(R.id.status_countdown_text).let { println("$fontName $kind: the countdown's paint flags ${it.paintFlags}, bold ${it.typeface?.isBold}, '${it.text}'") }
                            val countSize = { l: List<String> -> l.first { it.startsWith("${R.id.status_countdown_text}:") }.let { Regex("ts=([^ ]+)").find(it)!!.groupValues[1].toFloat() } }
                            val whole = shape(v)
                            // (A shade narrower than estimated, with a font whose digits differ in width: the countdown is sized by
                            // its share's width, and its width matches its longest form only to within a few 64ths of a pixel; at
                            // rare widths it can take one size or the next. Held apart: everything else must not change, and the
                            // countdown takes at most two neighbouring sizes.)
                            val narrowUneven = reg != null && spread < 1f
                            if (narrowUneven) countSizes += countSize(whole)
                            val sh = if (narrowUneven) whole.filterNot { it.startsWith("${R.id.status_countdown_text}:") } else whole
                            val cw = if (narrowUneven) 0f else widthOut[0]; val cl = if (narrowUneven) 0f else widthOut[1]
                            if (firstPrayer != null && firstPrayer != c.prayer) error("$label: the prayer changed within the run")
                            firstPrayer = c.prayer
                            // What the notification says, but for the countdown: where it changes (the Hijri date at midnight), the
                            // layout may change with it.
                            val says = texts(v)
                            if (says != firstSays) { if (firstSays != null) contentChanges++; first = null; firstSays = says }
                            // (Where a period begins over ten hours, the layout changes once, as the countdown loses its tenth
                            // character: the countdown a step larger, never smaller. StatusNotification.longestText says why.)
                            if (tenHourTurn && first != null && prevCd.length == 9 && cd.length == 8) {
                                if (!narrowUneven && countSize(sh) < countSize(first!!)) problems += "$label: the countdown smaller after ten hours"
                                countSizes.clear()
                                tenHourChanges++
                                first = null
                            }
                            prevCd = cd
                            if (first == null) { first = sh; firstAt = cd; firstW = cw; firstL = cl }
                            // (Within a quarter of a pixel: glyph advances are laid out in steps of 1/64 px, so digits of
                            // different widths padded to one slot sum to the same width within a few 64ths.)
                            else if (kotlin.math.abs(cw - firstW) > WIDTH_PX || kotlin.math.abs(cl - firstL) > WIDTH_PX) {
                                val tv = v.findViewById<TextView>(R.id.status_countdown_text)
                                val described = (tv.text as? android.text.Spanned)?.let { sp -> sp.getSpans(0, sp.length, android.text.style.ScaleXSpan::class.java).joinToString { "${sp.getSpanStart(it)}:${"%.3f".format(it.scaleX)}" } }
                                problems += "$label: the countdown's drawn width or place changed since $firstAt: $firstW at $firstL → $cw at $cl ('${tv.text}' [$described] flags ${tv.paintFlags} ts ${tv.textSize} w ${tv.width} h ${tv.height} padTop ${tv.paddingTop} layout h ${tv.layout?.height})"
                                categories.merge("$fontName $kind: the countdown's width", 1, Int::plus)
                                first = sh; firstAt = cd; firstW = cw; firstL = cl
                            }
                            else if (sh != first) {
                                val diff = sh.indices.firstOrNull { sh[it] != first!![it] }
                                problems += "$label: changed since $firstAt: ${diff?.let { "${first!![it]}  →  ${sh[it]}" }}"
                                // What changed, for the summary: the countdown's size, its drawn width, or other views.
                                val what = TreeSet<String>()
                                for (k in sh.indices) if (sh[k] != first!![k]) {
                                    val a = first!![k]; val b = sh[k]
                                    val isCount = a.startsWith("${R.id.status_countdown_text}:")
                                    val field = { str: String, key: String -> Regex("$key=([^ ]+)").find(str)?.groupValues?.get(1) }
                                    if (isCount && field(a, "ts") != field(b, "ts")) what += "the countdown's size"
                                    else if (field(a, "ts") != field(b, "ts")) what += "another text's size"
                                    else what += "a view's place or size"
                                }
                                for (w in what) categories.merge("$fontName $kind: $w", 1, Int::plus)
                                first = sh; firstAt = cd; firstW = cw; firstL = cl
                            }
                            // Laid out afresh (the shade may inflate the views again): the same as re-applied.
                            if (i % freshEvery == 0) {
                                val fresh = rv.apply(ctx, parent); fresh.layoutDirection = View.LAYOUT_DIRECTION_RTL; shadeFont(fresh, reg, bold)
                                lay(fresh, w)
                                val fsh = shape(fresh).let { l -> if (narrowUneven) l.filterNot { it.startsWith("${R.id.status_countdown_text}:") } else l }
                                if (fsh != sh || (!narrowUneven && kotlin.math.abs(widthOut[0] - cw) > WIDTH_PX)) problems += "$label: laid out afresh, not as re-applied: " +
                                    (fsh.indices.firstOrNull { fsh[it] != sh.getOrNull(it) }?.let { "${sh.getOrNull(it)} re-applied, ${fsh[it]} afresh" } ?: "width ${widthOut[0]} afresh, $cw re-applied")
                            }
                            if (now in sheetAt) frames += frame(v, w, "${if (arabic) "ar" else "en"} $screen dp  $cd")
                        }
                        if (countSizes.size > 1) {
                            narrowAlternating++
                            if (countSizes.size > 2 || countSizes.last() - countSizes.first() > 0.5f * d.density + 0.6f)
                                problems += "$fontName $tag $kind $screen dp ×$spread: the countdown took sizes $countSizes"
                        }
                        if (frames.isNotEmpty()) sheet(frames, "${fontName}_${tag}_${kind}_${if (arabic) "ar" else "en"}_$screen${if (spread != 1f) "_x${(spread * 100).toInt()}" else ""}")
                    }
                }

                // The owner's case: his phone (One UI, 411 dp), Minhad in Arabic, Western digits, from his screenshot's second
                // through three hours of seconds (to −4:48:06), then through the last hour's turn (−1:00:00 to −59:59).
                val ownerSeconds = (0 until 3 * 3600L).map { owner.plusSeconds(it) }
                custom("owner3h", dxb, s, true, 411, 1f, ownerSeconds, sheetAt = ownerSeconds.take(10), deal = longRuns)
                // Every phone and language, the shade as estimated, a fifth narrower and a fifth wider: ten seconds, then the
                // last hour's turn and (London, a long night) the turn at ten hours.
                val lonStart = ZonedDateTime.of(2026, 11, 30, 19, 0, 0, 0, london).toInstant()
                val turns = listOf(true, false).associateWith { arabic ->
                    val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                    turn(dxb, s, owner.plusSeconds(6 * 3600L + 40 * 60), 600, f) to turn(lon, ls, lonStart, 3 * 3600L, f)
                }
                for (arabic in listOf(true, false)) for (screen in listOf(360, 384, 411)) for (spread in listOf(1f, 0.8f, 1.2f)) {
                    if (!cases.mine()) continue
                    val lang =if (arabic) "ar" else "en"
                    val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                    val ten = (0 until 10L).map { owner.plusSeconds(it) }
                    custom("10s", dxb, s, arabic, screen, spread, ten, sheetAt = if (spread == 1f) ten else emptyList())
                    val (h, lt) = turns.getValue(arabic)
                    val around = (-120L..120L).map { h.plusSeconds(it) }
                    custom("turn1h", dxb, s, arabic, screen, spread, around, sheetAt = if (spread == 1f) (-3L..4L).map { h.plusSeconds(it) } else emptyList())
                    val aroundTen = (-120L..120L).map { lt.plusSeconds(it) }
                    custom("turn10h", lon, ls, arabic, screen, spread, aroundTen, sheetAt = if (spread == 1f) (-3L..4L).map { lt.plusSeconds(it) } else emptyList(), tenHourTurn = true)
                    println("$fontName $lang $screen dp ×$spread: checked (turns at ${StatusNotification.content(dxb, s, h, arabic).countdown(h, f)} and ${StatusNotification.content(lon, ls, lt, arabic).countdown(lt, f)})")
                }

                // What keeps the countdown's width (stretched no-break spaces, a transparent filler, linear text) survives the
                // notification being sent to the shade (its views written to a Parcel and read back, as Android does).
                if (cases.part == 0) run {
                    val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(java.util.Locale("ar")) })
                    val f = Formatter(true, Numerals.WESTERN, s.timeFormat)
                    val room = CountdownFit.roomFor(411f, d.density, true)
                    val h = turns.getValue(true).first
                    for (now in listOf(owner, h.plusSeconds(1))) {
                        val c = StatusNotification.content(dxb, s, now, true)
                        val rv = StatusNotification.build(ctx, app, c, now, f, room = room).contentView
                        val parcel = android.os.Parcel.obtain()
                        rv.writeToParcel(parcel, 0); parcel.setDataPosition(0)
                        val back = android.widget.RemoteViews.CREATOR.createFromParcel(parcel); parcel.recycle()
                        val w = room.collapsedPx.toInt()
                        val a = rv.apply(ctx, parent).also { it.layoutDirection = View.LAYOUT_DIRECTION_RTL; shadeFont(it, reg, bold); lay(it, w) }
                        val aw = widthOut.let { shape(a); it[0] }
                        val b = back.apply(ctx, parent).also { it.layoutDirection = View.LAYOUT_DIRECTION_RTL; shadeFont(it, reg, bold); lay(it, w) }
                        val bw = widthOut.let { shape(b); it[0] }
                        val ta = a.findViewById<TextView>(R.id.status_countdown_text); val tb = b.findViewById<TextView>(R.id.status_countdown_text)
                        val spans = { t: TextView -> (t.text as? android.text.Spanned)?.let { it.getSpans(0, it.length, Any::class.java).size } ?: 0 }
                        println("$fontName, sent to the shade at ${c.countdown(now, f)}: '${tb.text}', ${spans(tb)} spans (${spans(ta)} before), flags ${tb.paintFlags} (${ta.paintFlags}), width $bw ($aw)")
                        if (shape(a) != shape(b) || kotlin.math.abs(aw - bw) > WIDTH_PX || spans(ta) != spans(tb) || ta.paintFlags != tb.paintFlags || ta.contentDescription != tb.contentDescription)
                            problems += "$fontName: the countdown at ${c.countdown(now, f)} is not the same once sent to the shade"
                    }
                }

                // The Live Update's card, ten consecutive seconds from the owner's moment, collapsed and expanded (buildLive),
                // side by side; on the owner's 411 dp and on 356 dp, where 0.32's choice of the first line moved with Arvo's
                // digits. (Until 0.35 the left column was the card as 0.32 chose its first line, which then held the countdown;
                // since 0.35 the countdown opens the second line, chosen as 0.33 chose the first.)
                if (reg != null && cases.part == 0) for (arabic in listOf(true, false)) for (screen in listOf(356, 411)) {
                    RuntimeEnvironment.setQualifiers("w${screen}dp-h891dp-xxhdpi")
                    val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { if (arabic) setLocale(java.util.Locale("ar")) })
                    val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                    val w = ((screen - StatusNotification.ONE_UI_LIVE_DP) * ctx.resources.displayMetrics.density).toInt()
                    val rows = ArrayList<Pair<Bitmap, Bitmap>>(); val labels = ArrayList<String>()
                    for (now in (0 until 10L).map { owner.plusSeconds(it) }) {
                        val c = StatusNotification.content(dxb, s, now, arabic)
                        val cd = c.countdown(now, f)
                        // (Expanded, as in the owner's screenshot: the title, then the countdown, what moved, the place and the date.)
                        val n = StatusNotification.buildLive(ctx, app, c, now, f)
                        val newTitle = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)!!
                        val newLine = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
                        val newText = n.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString().split("\n")
                        rows += card(ctx, newTitle, listOf(newLine), w, reg) to card(ctx, newTitle, newText, w, reg)
                        labels += cd
                    }
                    liveSheet(rows, labels, "arvo_live_${if (arabic) "ar" else "en"}_$screen")
                }
                RuntimeEnvironment.setQualifiers("w411dp-h891dp-xxhdpi")

                // 2 · The Live Update (the owner's screenshot): per phone width, every second of ten minutes from his moment and
                // the two minutes around the last hour's turn, its first line's form and its second line stay as they are.
                var liveChecked = 0
                var liveRuns = 0
                for (screen in 340..460 step 2) {
                    if (!cases.mine()) continue
                    // (buildLive measures the phone's own width.)
                    RuntimeEnvironment.setQualifiers("w${screen}dp-h891dp-xxhdpi")
                    for (arabic in listOf(true, false)) {
                        val conf = Configuration(app.resources.configuration).apply { if (arabic) setLocale(java.util.Locale("ar")) }
                        val ctx = app.createConfigurationContext(conf)
                        check(kotlin.math.abs(ctx.resources.displayMetrics.widthPixels / ctx.resources.displayMetrics.density - screen) < 1f) { "the screen is not $screen dp" }
                        val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
                        val h = turns.getValue(arabic).first
                        // (Two runs, each within one day: the second line holds the Hijri date, which changes at midnight.)
                        for (run in listOf((0 until 600L).map { owner.plusSeconds(it) }, (-60L..60L).map { h.plusSeconds(it) })) {
                        val seen = LinkedHashMap<String, String>()
                        for (now in run) {
                            val c = StatusNotification.content(dxb, s, now, arabic).let { k -> k.copy(place = StatusNotification.withCity(k.place, null, arabic)) }
                            val n = StatusNotification.buildLive(ctx, app, c, now, f)
                            val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()
                            val text = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
                            val cd = c.countdown(now, f)
                            // The first line and the second line without its countdown (the isolate LRI .. PDI holding it; 0.35: the
                            // countdown opens the second line, no longer the first).
                            val rest = (title + " | " + text).replace(Regex("⁦[^⁩]*⁩"), "[cd]")
                            seen.getOrPut(rest) { cd }
                            liveChecked++
                        }
                        liveRuns++
                        if (seen.size > 1) categories.merge("$fontName live: the first line's form or the second line", 1, Int::plus)
                        if (seen.size > 1) problems += "live $fontName ${if (arabic) "ar" else "en"} $screen dp: ${seen.size} forms: ${seen.entries.joinToString { "'${it.key}' (first at ${it.value})" }}"
                        }
                    }
                }
                RuntimeEnvironment.setQualifiers("w411dp-h891dp-xxhdpi")
                println("$fontName: Live Update lines checked: $liveChecked in $liveRuns runs (a phone width, a language, ten minutes or the two around −1:00:00)")
            }
        } finally {
            CountdownFit.font = null
            CountdownFit.samsung = samsung
            StatusNotification.shadeRtl = rtlShade
        }
        println("layouts checked: $layouts; changes found: ${problems.size}; what the notification says changed $contentChanges times (the date at midnight); " +
            "the layout changed at −10:00:00 to −9:59:59 in $tenHourChanges runs (the countdown never smaller); " +
            "a shade narrower than estimated with Arvo: the countdown between two neighbouring sizes in $narrowAlternating runs")
        categories.forEach { (k, v) -> println("  by kind: $k: $v") }
        File(out, "problems${cases.part + 1}.txt").writeText(problems.joinToString("\n"))
        problems.filter { it.startsWith("live") }.take(20).forEach { println("  $it") }
        problems.filter { !it.startsWith("live") }.distinctBy { it.substringBefore(" dp") }.take(30).forEach { println("  $it") }
        assertTrue("${problems.size} changes from one second to the next (first: ${problems.take(5)})", problems.isEmpty())
    }

}

private const val STEADY_PARTS = 7
class StatusSteadyTest1 : StatusSteadyTest(0)
class StatusSteadyTest2 : StatusSteadyTest(1)
class StatusSteadyTest3 : StatusSteadyTest(2)
class StatusSteadyTest4 : StatusSteadyTest(3)
class StatusSteadyTest5 : StatusSteadyTest(4)
class StatusSteadyTest6 : StatusSteadyTest(5)
class StatusSteadyTest7 : StatusSteadyTest(6)
