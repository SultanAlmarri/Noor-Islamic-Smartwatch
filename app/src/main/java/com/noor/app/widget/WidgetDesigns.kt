package com.noor.app.widget

import com.noor.app.ui.qibla.wholeDegrees
import android.graphics.RectF
import com.noor.app.R
import com.noor.app.notify.StatusNotification
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.sky.DayCurve
import java.time.Instant
import java.time.LocalDate
import com.noor.app.widget.WidgetInk.Line
import com.noor.app.widget.WidgetInk.Run
import com.noor.app.widget.WidgetInk.Weight
import com.noor.app.widget.Sheet.Align
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn

/**
 * The widgets' compositions (0.24), one per kind and size class, as the design's mock (its dp are the spec at the
 * base sizes 2×1 176×84, 2×2 176×176, 4×1 360×84, 4×2 360×176, 4×4 360×372). Other sizes take their class's
 * composition scaled by min(w / base w, h / base h), so larger widgets get larger text. Text never goes under its
 * floor (names 10 dp, times 11 dp, the marked time 12 dp): content is dropped first, in the order each composition
 * says.
 */
internal class WidgetDesigns(val r: WidgetCtx, val sheet: Sheet, val minK: Float = 0f,
                             /** (0.35) The layout's base size: the surface ([sheet]) is as large or larger, to the widget's proportions. */
                             val baseW: Float = sheet.wDp, val baseH: Float = sheet.hDp) {
    companion object {
        /** The seconds wheel's largest text size (dp): its drawables are made at it (tools/widget/SecondsWheel.java; 0.35: 64, was 40). */
        const val MAX_WHEEL = 64f
        /** (0.35) The seconds beside the hours and minutes, as the home screen writes them. */
        const val SECONDS_K = 0.74f
        /** (0.32) The Hijri months' short English names, where the full one has no room ("Jum II"). */
        val HIJRI_SHORT = listOf("Muh", "Saf", "Rab I", "Rab II", "Jum I", "Jum II", "Raj", "Sha", "Ram", "Shaw", "Dhu Q", "Dhu H")
    }

    private val rtl = sheet.rtl
    private val W = sheet.wDp
    private val H = sheet.hDp
    /**
     * (0.35) How much wider ([gx]) and taller ([gy]) than its base size the widget is, at the scale it is shown at (each
     * 1 or more, one of them 1: [WidgetRender.surface]). Each composition spreads into the room and lets its text grow
     * into it, up to a cap ([grow]), so the widget is filled at every size, its shape kept.
     */
    private val gx = W / baseW
    private val gy = H / baseH
    /** (0.35) The text's growth into the spare room: the geometric mean of the two stretches, at most [cap]. */
    private fun grow(cap: Float) = minOf(cap, kotlin.math.sqrt(gx * gy))
    // (0.27) Never so small, with the scale the widget is shown at, that its text would go under 11 dp ([minK]).
    private val k = maxOf(minK, r.o.textScaleFactor * r.ctx.resources.configuration.fontScale.coerceIn(0.85f, 1.15f))
    private val o = r.o
    /** Where the text stands in the compositions that may choose (Next 2×1, 2×2 and tall, the Date 2×2). */
    private val al = if (r.o.align == WidgetAlign.CENTER) Align.CENTER else Align.START
    private val centred = r.o.align == WidgetAlign.CENTER

    // ---- Colours ----

    /** The colours chosen, kept legible ([WidgetLooks]). */
    val looks = WidgetLooks.of(r)
    private val light = looks.light
    private val clear = r.pal.background == WidgetBackground.CLEAR
    val ink: Int = looks.ink
    /** Over the sky, glass, a colour of one's own or a see-through background the quieter text is less quiet (3:1). */
    private val sky = looks.vivid
    private fun alpha(c: Int, f: Float) = (c and 0x00FFFFFF) or (((c ushr 24) * f).toInt().coerceIn(0, 255) shl 24)
    /** Secondary, tertiary and past text: 72 %, 52 %, 50 % of the ink (stronger where 4.5:1 or 3:1 asks it). */
    // Over the vivid sky (white reads at 4.6:1 at least there) the quieter text is less quiet, to keep 3:1.
    // (Each at the least strength that reads on the background: WidgetLooks.)
    val sec = alpha(ink, if (clear) 0.9f else looks.secK)
    val ter = alpha(ink, if (clear) 0.82f else looks.terK)
    private val pastK = if (o.past == PastStyle.NORMAL) 1f else if (clear) 0.8f else looks.pastK
    /** The accent: the design's warm gold (#FFD36B) on colour, or the one chosen (one's own where it reads). */
    val gold = looks.accent
    /** The prayers' signs: shown at all, and how. */
    private val iconsOn = o.icons != IconStyle.OFF && o.showIcon
    private fun iconSize(sz: Float) = if (iconsOn) sz else 0f
    private fun ig(gap: Float) = if (iconsOn) gap else 0f
    private fun icon(p: Prayer, x: Float, top: Float, size: Float, color: Int) { if (iconsOn && size > 0f) sheet.icon(p, x, top, size, color) }
    /** The prayers' signs in their own colours (deeper on light backgrounds), or the accent and the text's. */
    fun iconColor(p: Prayer, on: Boolean): Int {
        if (o.icons == IconStyle.MONO) return if (on) gold else sec
        val c = when (p) { Prayer.FAJR -> 0xFF8FD0FF; Prayer.SHURUQ -> 0xFFFFB14A; Prayer.DHUHR -> 0xFFFFD23F; Prayer.ASR -> 0xFFFFBE3B
            Prayer.MAGHRIB -> 0xFFFF8A4C; Prayer.ISHA -> 0xFFE9EDFF }.toInt()
        if (!light) return c
        return when (p) { Prayer.FAJR -> 0xFF2E86C9; Prayer.SHURUQ -> 0xFFD9801A; Prayer.DHUHR -> 0xFFC79A00; Prayer.ASR -> 0xFFD18A00
            Prayer.MAGHRIB -> 0xFFD9581C; Prayer.ISHA -> 0xFF4F5B93 }.toInt()
    }
    val track = if (light) 0x1A000000 else 0x38FFFFFF
    val divider = if (light) 0x1A000000 else 0x26FFFFFF

    // ---- Words ----

    private val c = r.c
    private val ws = r.ws
    /** The prayer counted to or from. */
    val counted: Prayer? = c?.event
    val countedAt: Instant? = c?.countAt

    fun name(p: Prayer, date: LocalDate = r.today) = r.f.prayerName(p, date)
    /**
     * The name of the prayer counted to, as the headings write it. (26 December 2026) One with a sign hanging into the line under it has
     * its short form there, as in the columns: the vowel sign under Urdu's sunrise ("طلوعِ آفتاب") stood in the countdown or in the time.
     */
    val countedName: String by lazy {
        val name = if (o.showName) r.prayer else ""
        if (counted == null || name.isEmpty() || WidgetInk.ink(sheet.context, line(run(name, 100f, Weight.SEMIBOLD, ink))).bottom <= 50f) name
        else r.f.prayerNameShort(counted, c?.eventDate ?: r.today)
    }

    fun run(text: String, size: Float, weight: Weight, color: Int, gap: Float = 0f) = Run(text, size, weight, color, gap)
    fun line(vararg runs: Run) = Line(runs.toList(), rtl)

    /** "3:14" and, in 12 hours, "PM" at 0.62 of the size in Medium. */
    fun time(at: Instant?, size: Float, weight: Weight, color: Int, suffix: Boolean = true): List<Run> {
        if (at == null) return listOf(run("—", size, weight, color))
        val z = at.clockIn(r.zone)
        val (t, s0) = r.f.time(z.hour * 60 + z.minute)
        val s = s0.takeIf { o.ampm }
        // The marker a thin space (U+2009) from the digits, on the reading side (an Arabic "3:14 م" has its م to the left).
        return if (s == null || !suffix) listOf(run(t, size, weight, color))
            else listOf(run(t, size, weight, color), Run(s, size * (if (r.f.arabic) 0.72f else 0.62f), Weight.MEDIUM, color, thinSpace(size), sep = "\u2009"))
    }

    /** The counted prayer's Adhan time beside its name, or (hidden) nothing; with the Adhan time as the large number, the countdown to the minute. */
    fun countedTime(size: Float, weight: Weight, color: Int): List<Run> = when {
        o.main == MainNumber.ADHAN && o.countdown -> listOf(run(minuteWords(), size, weight, color))
        o.main == MainNumber.ADHAN || !o.showTime -> listOf(run("", size, weight, color))
        else -> time(countedAt, size, weight, color)
    }

    private fun thinSpace(size: Float) = sheet.width(Line(listOf(Run("\u2009", size, Weight.REGULAR, 0)), false)).coerceAtLeast(size * 0.16f)

    /** [l] made smaller to fit [w], never under [floor]; null when it cannot. */
    fun fit(l: Line, w: Float, floor: Float): Line? {
        val lw = sheet.width(l)
        if (lw <= w) return l
        val f = w / lw * 0.995f
        if (l.runs.maxOf { it.size } * f < floor) return null
        return Line(l.runs.map { Run(it.text, it.size * f, it.weight, it.color, it.gapBefore * f, it.sep) }, l.rtl)
    }

    // ---- Times of the day ----

    /**
     * The day whose prayers are listed: the counted prayer's own. Today, or tomorrow once today's last is behind (counting
     * to tomorrow's Fajr). (25 December 2026) By the day the prayer belongs to, not the clock's date when it comes: an Isha
     * after midnight (Spain, France and north of them in summer) is still the evening's before, and until then the next
     * day's times were listed all evening, another day's Isha marked beside the countdown to tonight's.
     */
    val listDate: LocalDate get() = c?.eventDate ?: r.today
    fun at(p: Prayer, date: LocalDate = listDate): Instant? = ws?.config?.day(date)?.instant(p)
    /** The prayers listed: Shuruq as chosen (where there is room, by default), the past ones unless hidden. */
    val shown: List<Prayer> get() = Prayer.entries.filter { (it != Prayer.SHURUQ || o.shuruqShown != ShuruqChoice.HIDE) && !(o.past == PastStyle.HIDE && past(it)) }
    /** Whether Shuruq may give way where the room is short (not when it is asked for). */
    val shuruqMayGo: Boolean get() = o.shuruqShown == ShuruqChoice.AUTO
    /** The prayer marked in lists: the one counted to or from (the listed day is its own). */
    val marked: Prayer? get() = counted
    fun past(p: Prayer): Boolean {
        val m = marked ?: return false
        return p.ordinal < m.ordinal
    }
    /** A past prayer's text: the ink at the past's strength (whatever its own strength was), never fainter. */
    fun pastColor(color: Int, p: Prayer) = if (past(p)) alpha(ink, pastK) else color
    /**
     * The marked prayer's words: the accent where it reads on its capsule (dark, light, glass), the ink over the vivid
     * sky and the wallpaper (gold on a white capsule there is under 3:1; the gold stays in its sign).
     */
    val markText: Int get() = if (o.highlight != HighlightStyle.FILLED) looks.accentOnBack else if (clear) ink else looks.markOnCapsule

    /**
     * (0.33) The marked prayer's time, in the text's colour: on its capsule the ink where it reads there, else white or
     * the dark ink ([WidgetLooks.inkOnCapsule]: a colour of one's own was only looked at on the background); in an
     * outline or in colour only it stands on the background, as the others.
     */
    val markInk: Int get() = if (o.highlight == HighlightStyle.FILLED && !clear) looks.inkOnCapsule else ink

    /**
     * (0.33) [color] for the marked prayer's words in a row whose mark is an outline: where their ink reaches the
     * outline's line (a large text in a list's row; [l] on [base] in the row from [rowTop], [rowH] high), the colour must
     * read with that much of the line under it, or the ink is used. Elsewhere, and with any other mark, [color].
     */
    private fun onOutline(color: Int, l: Line, base: Float, rowTop: Float, rowH: Float): Int {
        if (o.highlight != HighlightStyle.OUTLINE || clear) return color
        val i = WidgetInk.ink(sheet.context, l)
        val top = base + i.top; val bottom = base + i.bottom
        if (bottom <= top) return color
        val under = (maxOf(0f, rowTop + 1.5f - top) + maxOf(0f, bottom - (rowTop + rowH - 1.5f))) / (bottom - top)
        if (under <= 0f) return color
        val stroke = if (light) 0x40000000 else 0x66FFFFFF
        val veil = ((((stroke ushr 24) * under.coerceAtMost(1f)).toInt()) shl 24) or (stroke and 0x00FFFFFF)
        return if (looks.readsUnder(color, veil)) color else ink
    }

    /** The marked prayer's mark: its capsule, an outline, or (only its colour) nothing. */
    fun mark(cv: android.graphics.Canvas, b: RectF, radius: Float): Unit = when (o.highlight) {
        HighlightStyle.FILLED -> WidgetInk.capsule(cv, b, radius, light, gold, looks.capsule)
        HighlightStyle.OUTLINE -> WidgetInk.outline(cv, b, radius, if (light) 0x40000000 else 0x66FFFFFF)
        HighlightStyle.COLOR -> Unit
    }

    /** The two prayers after the one counted, from today into tomorrow. */
    fun later(n: Int): List<Pair<Prayer, Instant>> {
        if (!o.showLater) return emptyList()
        val from = countedAt ?: return emptyList()
        val out = ArrayList<Pair<Prayer, Instant>>()
        for (d in 0..1) for (p in Prayer.entries) {
            if (p == Prayer.SHURUQ && o.shuruqShown == ShuruqChoice.HIDE) continue
            val t = at(p, r.today.plusDays(d.toLong())) ?: continue
            if (t.isAfter(from) && out.size < n) out += p to t
        }
        return out
    }

    // ---- The countdown ----

    private val wheel = r.mode == Widgets.CountMode.WHEEL && o.countStyle == CountStyle.TIMER && o.main == MainNumber.COUNTDOWN
    /** Something stands where the countdown does: the countdown, or the Adhan's time as the large number. */
    private val bigShown get() = o.countdown || o.main == MainNumber.ADHAN
    private val seconds get() = r.o.seconds && wheel
    /** Whether the countdown shows its seconds (the wheel). */
    val secondsShown: Boolean get() = seconds
    private fun leading(): String {
        val c = c ?: return ""
        return if (seconds) Widgets.leading(c, r.now, r.f) else Widgets.minuteCountdown(c, r.now, r.f)
    }

    /**
     * (0.24) The seconds beside hours and minutes of text size [size]: at most the wheel's own 40 dp (its drawables are
     * made at it; larger it would be a picture thousands of pixels across) and at most 0.74 of the minutes, on their
     * baseline, quieter, as the home screen writes them ("2:10" large, ":39" smaller).
     */
    fun secondsScale(size: Float) = if (!seconds) 1f else minOf(MAX_WHEEL, SECONDS_K * size) / size
    /** The countdown's width (dp) at text size [size]. */
    fun countWidth(size: Float) = bigLine(size)?.let { sheet.width(it) + 1f } ?: (CountPicture.widthDp(r.app, leading(), size / 40f, seconds, secondsScale = secondsScale(size)) + 1f)
    fun countHeight(size: Float) = CountPicture.heightDp(r.app, size / 40f)
    /**
     * (0.35) The room the countdown's digits take, from its picture's top to their foot: its picture is 8 % taller, air
     * under the digits (which have no descent), which until 0.34 stood as a gap under every countdown and pushed one at
     * a widget's foot up off its padding.
     */
    fun countBody(size: Float) = countAscent(size) + size * 0.02f

    /** "in 1 h 4 min" / "1 h 4 min ago": the countdown in words, to the minute. */
    fun minuteWords(): String {
        val c = c ?: return ""
        if (o.countStyle == CountStyle.TIMER) return Widgets.minuteCountdown(c, r.now, r.f)
        val total = Widgets.minuteCountdown(c, r.now, com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H24))
            .filter { it.isDigit() || it == ':' }.split(':').let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        val h = total / 60; val m = total % 60
        val span = com.noor.app.util.spanText(r.ctx.resources, r.f, h.toLong(), m.toLong())
        return r.ctx.getString(if (c.elapsed) R.string.widget_words_ago else R.string.widget_words_in, span)
    }

    /** The large number when it is not the live timer: the Adhan's time, or the countdown in words; null for the timer. */
    private fun bigLine(size: Float): Line? = when {
        o.main == MainNumber.ADHAN -> line(*time(countedAt, size * 0.92f, Weight.SEMIBOLD, ink).toTypedArray())
        o.countStyle == CountStyle.WORDS -> line(run(minuteWords(), maxOf(12f, size * 0.6f), Weight.SEMIBOLD, ink))
        else -> null
    }
    /** The countdown's text size that fits [w], at most [want]. */
    fun countFit(want0: Float, w: Float): Float {
        if (!o.countdown && o.main != MainNumber.ADHAN) return want0
        // (The seconds beside it are at most the wheel's own size: secondsScale.)
        // (Not proportional: the seconds stop growing at the wheel's size. Shrunk until it fits.)
        var size = want0
        repeat(6) { val cw = countWidth(size); if (cw <= w) return size; size *= w / cw * 0.99f }
        return size
    }

    /** The countdown with its text's top (cap height) at [top]... placed by its picture's top, in a start-relative box. */
    fun countdown(x: Float, top: Float, size: Float, boxW: Float, align: Align) {
        val c = c ?: return
        val w = countWidth(size); val h = countHeight(size)
        val inBox = when (align) { Align.START -> 0f; Align.END -> boxW - w; Align.CENTER -> (boxW - w) / 2 }
        bigLine(size)?.let { l ->
            // The Adhan's time or the words, standing on the countdown's baseline.
            sheet.block { sheet.text(l, x + inBox, top + countAscent(size), w, Align.START, "countdown") }
            return
        }
        // The countdown reads left to right: its box is mirrored, never its digits.
        if (wheel) sheet.countAt(x + inBox, top, size / 40f, w, h, leading(), size, ink, secondsScale(size), align, inkH = countBody(size))
        else {
            // (0.27) Drawn at the scale the widget shows it (the sheet's pixels per dp), so it is as sharp as the text.
            val sc = sheet.density / r.density
            val bmp = CountPicture.draw(r.app, CountPicture.Spec(leading(), size / 40f * sc, ink, alpha(ink, 0.62f), shadow = false, colon = false))
            val d = sheet.density
            sheet.picture(bmp, x + inBox, top, bmp.width / d, bmp.height / d, "countdown", leading(), size, ink, inkH = countBody(size))
        }
    }

    /** The countdown's baseline below its picture's top (its digits stand on it). */
    fun countAscent(size: Float) = size * 0.773f

    fun bar(x: Float, top: Float, w: Float, h: Float) {
        if (!o.showBar) return
        val p = r.progress
        sheet.shape(x, top, w, h, role = "bar") { cv, b -> WidgetInk.bar(cv, b, p, rtl, track, if (light) gold else gold) }
    }

    // =====================================================================================================
    // NEXT PRAYER
    // =====================================================================================================

    /**
     * (0.35) The largest growth of the text, from [grow]([cap]) down in steps of 5 %, at which [fits] holds; 1 if none
     * (as designed at the base size, where a composition always fits).
     */
    private fun fitGrow(cap: Float, fits: (Float) -> Boolean): Float {
        var g = grow(cap)
        while (g > 1f && !fits(g)) g -= 0.05f
        return maxOf(1f, g)
    }

    /** (0.35) The progress bar's height and the room above it, where a composition draws it under its content. */
    private val barH get() = 5f
    private val barRoom: Float get() = if (o.showBar) barH + 9f else 0f

    /** Next 2×2 (176×176): the sign and the name; the Adhan time; the bar; the countdown large. */
    fun next2x2() {
        val s = minOf(W / 176f, H / 176f)
        val p = 16f * s
        val inner = W - 2 * p
        val dates0 = dateLines(14f * s * k, inner, sec)
        // (0.35) The name, time and countdown grow into the room of a larger widget (at most a third), as long as the
        // whole still stands in it; what room is left spreads between the name at the top and the countdown at the foot.
        val g = fitGrow(1.35f) { g -> val tk = s * k * g
            2 * p + 22f * tk * 2.1f + 4f * s + (if (dates0.isEmpty()) 0f else linesHeight(dates0) + 8f * s) + (if (o.showBar) 18f * s else 0f) + (if (bigShown) countBody(37f * tk) else 0f) <= H }
        val t = s * k * g
        val cp = counted
        var textBottom = p
        sheet.block {
            var y = p
            val iconSz = iconSize(20f * s * g)
            val nameL = fit(line(run(countedName, 22f * t, Weight.SEMIBOLD, ink)), inner - iconSz - 8f * s, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            val nameSize = nameL.maxSize
            val base = y + nameSize * 0.86f
            // Centred, the sign and the name stand together in the middle.
            val off = if (centred) ((inner - iconSz - ig(8f * s) - sheet.width(nameL)) / 2).coerceAtLeast(0f) else 0f
            if (cp != null) icon(cp, p + off, base - nameSize * 0.36f - iconSz / 2, iconSz, iconColor(cp, true))
            sheet.text(nameL, p + off + iconSz + ig(8f * s), base, inner - iconSz - 8f * s - off, Align.START, "name")
            y += nameSize * 1.05f + 4f * s
            fit(line(*countedTime(22f * t, Weight.REGULAR, sec).toTypedArray()), inner, 11f)?.let { tl ->
                sheet.text(tl, p, y + tl.maxSize * 0.86f, inner, al, "time")
                if (tl.text.isNotBlank()) y += tl.maxSize * 1.05f
            }
            textBottom = y
        }
        // (0.32) The dates under the time, the countdown made smaller where they need the room.
        var dates = dateLines(14f * t, inner, sec)
        // (0.35) Where two lines of dates would leave the countdown under 13 dp as shown (Arabic's long month, large text),
        // they go on one line, smaller.
        if (bigShown && dates.size > 1) {
            val room = (H - p - textBottom - 8f * s - linesHeight(dates) - 6f * s - (if (o.showBar) 18f * s else 0f)) / countBodyK
            if (countFit(minOf(37f * t, room), inner) < 13f / shownAt) dates = dateLines(14f * t, inner, sec, maxLines = 1)
        }
        var below = textBottom
        if (dates.isNotEmpty()) sheet.block { below = drawLines(dates, p, textBottom + 8f * s, inner, al) }
        if (bigShown) {
            val room = if (dates.isEmpty()) Float.MAX_VALUE else (H - p - below - 6f * s - (if (o.showBar) 18f * s else 0f)) / countBodyK
            val size = countFit(minOf(37f * t, room), inner)
            // (0.35) The digits' foot on the padding (until 0.34 their picture's, which has air under the digits).
            val top = H - p - countBody(size)
            bar(p, top - 12f * s - 6f * s, inner, 6f * s)
            countdown(p, top, size, inner, al)
        } else bar(p, H - p - 6f * s, inner, 6f * s)
    }

    /** Next 4×2 (360×176): the name and time large, the place, the countdown large; "Later today" with the next two. */
    fun next4x2() {
        // Where the list after it would come out small (a 4×1.5, 300×130), it goes, and the rest is drawn larger.
        val withList = minOf(W / 360f, H / 176f) * k >= 0.9f
        val s = if (withList) minOf(W / 360f, H / 176f) else minOf(W / 330f, H / 150f)
        val p = 18f * s
        val inner = W - 2 * p
        val gap = 18f * s
        val rightW = if (withList) (inner - gap) / 2.45f else 0f
        val leftW = if (withList) inner - gap - rightW else inner
        // (0.35) The name, the place and the countdown grow into a larger widget's room, as far as the column holds them.
        val g = fitGrow(1.35f) { g -> val tk = s * k * g
            2 * p + 30f * tk * 1.1f + 6f * s + (if (infoOn) 14f * tk * 1.3f * (if (datesOn) 2 else 1) else 0f) + 8f * s + barRoom * s + (if (bigShown) countBody(54f * tk) else 0f) <= H }
        val t = s * k * g
        val cp = counted
        var infoBottom = 0f
        sheet.block {
            val iconSz = iconSize(26f * s * g)
            val nameRun = run(countedName, 30f * t, Weight.SEMIBOLD, ink)
            val timeRuns = countedTime(24f * t, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 10f * s)) + it.drop(1) }
            // The name and its time on one line beside the sign; the time drops before the name goes under its floor.
            val avail = leftW - iconSz - 10f * s
            val nameL = fit(Line(listOf(nameRun) + timeRuns, rtl), avail, 12f) ?: fit(line(nameRun), avail, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            val ns = nameL.runs[0].size
            val base = p + ns * 0.86f
            if (cp != null) icon(cp, p, base - ns * 0.36f - iconSz / 2, iconSz, iconColor(cp, true))
            sheet.text(nameL, p + iconSz + ig(10f * s), base, avail, Align.START, "name")
            if (infoOn && 14f * t >= 11f) infoBottom = placeLines(p, base + ns * 0.22f + 6f * s, leftW, 14f * t, ter,
                decideW = leftW - (W - baseW) * (if (withList) 1f - 1f / 2.45f else 1f), decideSize = 14f * s * k)
        }
        // (0.35) The bar at the column's foot, the countdown standing on it.
        val foot = H - p - barRoom * s
        if (o.showBar) bar(p, H - p - barH * s, leftW, barH * s)
        if (bigShown) {
            // (0.32) Under the place and the dates, smaller where they need the room.
            val room = if (!datesOn && !o.showBar) Float.MAX_VALUE else (foot - infoBottom - 4f * s) / countBodyK
            val size = countFit(minOf(54f * t, room), if (withList) leftW + gap * 0.5f else inner)
            countdown(p, foot - countBody(size), size, leftW, Align.START)
        }
        // Later today, at the foot of the other column.
        val later = if (withList) later(2) else emptyList()
        if (later.isNotEmpty()) sheet.block {
            val lt0 = s * k * minOf(g, 1.25f)
            val rowH = 33f * s * minOf(g, 1.25f)
            val x0 = p + leftW + gap
            var y = H - p - rowH * later.size
            val head = fit(line(run(r.ctx.getString(R.string.widget_later_today).let { if (r.f.arabic) it else it.uppercase(r.f.locale) }, maxOf(11f, 12f * lt0), Weight.SEMIBOLD, ter)), rightW, 11f)
            if (head != null) sheet.text(head, x0, y - 4f * s, rightW, Align.START, "later_head")
            for ((lp, lt) in later) {
                sheet.shape(x0, y, rightW, 1f) { cv, b -> cv.drawRect(b, android.graphics.Paint().apply { color = divider }) }
                val base = y + 7f * s + 18f * lt0 * 0.86f
                val tl = line(*time(lt, 17f * lt0, Weight.SEMIBOLD, ink, suffix = false).toTypedArray())
                val tw = sheet.width(tl)
                val nl = fit(line(run(name(lp, lt.dayIn(r.zone)), 17f * lt0, Weight.REGULAR, sec)), rightW - tw - 6f * s, 11f)
                if (nl != null) sheet.text(nl, x0, base, rightW - tw - 6f * s, Align.START, "later_name")
                sheet.text(tl, x0, base, rightW, Align.END, "later_time")
                y += rowH
            }
        }
    }

    /**
     * Next 4×1 (360×84): the sign, the name over its time, the countdown large at the end; (0.35) the bar under the
     * countdown (along the foot when there is no countdown), so the name and its time keep the whole height.
     */
    fun next4x1() {
        val s = minOf(W / 360f, H / 84f)
        val px = 18f * s
        val inner = W - 2 * px
        val cp = counted
        // (0.35) The bar under the countdown, or along the foot without one; the words stand in the height above it.
        val bh = if (o.showBar) barH * s else 0f
        // (Under the countdown at the banner's own height, where the foot's band would make the name and time smaller; a
        // taller banner has the room and keeps the bar along its foot.)
        val underCount = o.showBar && bigShown && gy < 1.15f
        val padB = if (o.showBar && !underCount) 9f * s else 0f
        val h0 = H - bh - padB
        // (The countdown's column: its digits, then 6 dp, then the bar.)
        val countRoom = H - 14f * s - (if (underCount) bh + 6f * s else 0f)
        // (0.35) A taller widget's room: the name, its time and the countdown grow (at most 40 %) as far as the height holds them.
        val g = fitGrow(1.4f) { g -> 24f * s * k * g * 1.05f + 2f * s + 17f * s * k * g * 1.05f + 16f * s <= h0 && (!bigShown || countBody(42f * s * k * g) <= countRoom) }
        val t = s * k * g
        val iconSz = iconSize(30f * s * minOf(g, 1.3f))
        val countSize = if (bigShown) countFit(minOf(42f * t, countRoom / countBodyK), inner * 0.6f) else 0f
        val countW = if (bigShown) countWidth(countSize) else 0f
        val textW = inner - iconSz - 14f * s - (if (bigShown) countW + 14f * s else 0f)
        sheet.block {
            // (0.32) The dates as a third line under the name and its time, the two made smaller if they need the room.
            val dates = dateLines(13f * t, textW, sec)
            val dh = if (dates.isEmpty()) 0f else 2f * s + linesHeight(dates)
            var nsz = 24f * t; var tsz = 17f * t
            run {
                val avail = h0 - 8f * s - dh; val need = nsz * 1.05f + 2f * s + tsz * 1.05f
                if (need > avail) { val f = (avail - 2f * s) / (need - 2f * s); nsz *= f; tsz *= f }
            }
            val nl = fit(line(run(countedName, nsz, Weight.SEMIBOLD, ink)), textW, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            val tl = fit(line(*countedTime(tsz, Weight.REGULAR, sec).toTypedArray()), textW, 11f)
            val ns = nl.maxSize; val ts = tl?.maxSize ?: 0f
            val blockH = ns * 1.05f + (if (tl != null && tl.text.isNotBlank()) 2f * s + ts * 1.05f else 0f) + dh
            val top = (h0 - blockH) / 2
            if (cp != null) icon(cp, px, h0 / 2 - iconSz / 2, iconSz, iconColor(cp, true))
            val x = px + iconSz + ig(14f * s)
            sheet.text(nl, x, top + ns * 0.86f, textW, Align.START, "name")
            if (tl != null) sheet.text(tl, x, top + ns * 1.05f + 2f * s + ts * 0.86f, textW, Align.START, "time")
            if (dates.isNotEmpty()) drawLines(dates, x, top + blockH - linesHeight(dates), textW, Align.START)
        }
        // The countdown's digits in the middle of the height (their picture has air under them).
        if (underCount) {
            val colH = countBody(countSize) + 6f * s + bh
            val top = (H - colH) / 2
            countdown(px, top, countSize, inner, Align.END)
            bar(px + inner - countW, top + countBody(countSize) + 6f * s, countW, bh)
        } else {
            if (bigShown) countdown(px, (h0 - countBody(countSize)) / 2, countSize, inner, Align.END)
            if (o.showBar) bar(px, H - padB * 0.55f - bh, inner, bh)
        }
    }

    /**
     * Next 2×1 (176×84): the name and its time on one line, the countdown under it; (0.35) the bar under the countdown.
     * Made wider than half again its height's share (a 2×1 stretched across a 4×1), the countdown goes to the end, beside
     * the name and its time, so the width is used. Under 64 dp high: one line.
     */
    fun next2x1() {
        val s = minOf(W / 176f, H / 84f)
        val px = 16f * s
        val inner = W - 2 * px
        if (H < 64f) {
            // The smallest 2×1 (a launcher's 110×40): the name at the start, the countdown to the minute at the end.
            val nameAt12 = sheet.width(line(run(countedName, 12f, Weight.SEMIBOLD, ink)))
            val countSize = if (bigShown) countFit(minOf(26f, (H - 10f) / 0.85f) * k, minOf(inner * 0.58f, inner - nameAt12 - 8f)) else 0f
            val cw = if (bigShown) countWidth(countSize) + 6f else 0f
            sheet.block {
                val nl = fit(line(run(countedName, minOf(17f * k, 15f), Weight.SEMIBOLD, ink)), inner - cw, 12f)
                    ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
                sheet.text(nl, px, H / 2 + nl.maxSize * 0.36f, inner - cw, al, "name")
            }
            if (bigShown) countdown(px, (H - countHeight(countSize)) / 2, countSize, inner, Align.END)
            return
        }
        val dates0 = dateLines(13f * s * k, inner, sec, maxLines = 1)
        val dh0 = if (dates0.isEmpty()) 0f else linesHeight(dates0) + 4f * s
        if (gx >= 1.5f && bigShown) { next2x1Wide(s, px, inner); return }
        // (0.35) A taller widget's room: the name and the countdown grow (at most 40 %) as far as the height holds them.
        val g = fitGrow(1.4f) { g -> 20f * s + 17f * s * k * g * 1.05f + 4f * s + (if (bigShown) countBody(33f * s * k * g) + 4f * s else 0f) + dh0 + barRoom * s <= H }
        val t = s * k * g
        val nameL = run(countedName, 17f * t, Weight.SEMIBOLD, ink)
        val tr = countedTime(15f * t, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 6f * s)) + it.drop(1) }
        val l = fit(Line(listOf(nameL) + tr, rtl), inner, 11f) ?: fit(line(nameL), inner, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
        val ns = l.runs[0].size
        // (0.32) The dates under the countdown, the countdown made smaller to make room for them.
        val dates = dateLines(13f * t, inner, sec, maxLines = 1)
        val dh = if (dates.isEmpty()) 0f else linesHeight(dates) + 4f * s
        val br = barRoom * s
        val countSize = if (!bigShown) 0f else if (dates.isEmpty() && !o.showBar) countFit(33f * t, inner)
            else countFit(minOf(33f * t, (H - 10f * s - ns * 1.05f - 4f * s - dh - br) / countBodyK), inner)
        val ch = if (bigShown) countBody(countSize) + 4f * s else 0f
        val content = ns * 1.05f + ch + dh + br
        // (0.35) Where a taller widget leaves room even so, the name keeps to the top and the countdown (its dates and
        // bar) to the foot, as a phone's own widgets do, instead of the whole floating in the middle with bands over and under.
        val spread = H - content > 44f * s
        val top = if (spread) 14f * s else (H - content) / 2
        val y2 = if (spread) maxOf(top + ns * 1.05f, H - 14f * s - (ch + dh + br)) else top + ns * 1.05f
        sheet.block { sheet.text(l, px, top + ns * 0.86f, inner, al, "name") }
        if (bigShown) countdown(px, y2 + 4f * s, countSize, inner, al)
        if (dates.isNotEmpty()) sheet.block { drawLines(dates, px, y2 + ch + 4f * s, inner, al) }
        if (o.showBar) bar(px, y2 + ch + dh + br - barH * s, inner, barH * s)
    }

    /** (0.35) Next 2×1 made wide: the name and its time at the start, the countdown at the end, the bar along the foot. */
    private fun next2x1Wide(s: Float, px: Float, inner: Float) {
        val bh = if (o.showBar) barH * s else 0f
        val padB = if (o.showBar) 8f * s else 0f
        val h0 = H - bh - padB
        val g = fitGrow(1.5f) { g -> countBody(33f * s * k * g) + 14f * s <= h0 }
        val t = s * k * g
        val countSize = countFit(minOf(36f * t, (h0 - 14f * s) / countBodyK), inner * 0.58f)
        val textW = inner - countWidth(countSize) - 12f * s
        sheet.block {
            val dates = dateLines(13f * t, textW, sec, maxLines = 1)
            // The name and its time on one line, as the 2×1 writes them (the same words at every size).
            val nameL = run(countedName, 17f * t, Weight.SEMIBOLD, ink)
            val tr = countedTime(15f * t, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 6f * s)) + it.drop(1) }
            val nl = fit(Line(listOf(nameL) + tr, rtl), textW, 11f) ?: fit(line(nameL), textW, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            val ns = nl.maxSize
            val dh = if (dates.isEmpty()) 0f else 3f * s + linesHeight(dates)
            val blockH = ns * 1.05f + dh
            val top = (h0 - blockH) / 2
            sheet.text(nl, px, top + ns * 0.86f, textW, Align.START, "name")
            if (dates.isNotEmpty()) drawLines(dates, px, top + blockH - linesHeight(dates), textW, Align.START)
        }
        countdown(px, (h0 - countBody(countSize)) / 2, countSize, inner, Align.END)
        if (o.showBar) bar(px, H - padB * 0.55f - bh, inner, bh)
    }

    /** The countdown's picture height per dp of its text size. */
    private val countHeightK: Float get() = countHeight(40f) / 40f
    /** (0.35) The countdown's digits' height ([countBody]) per dp of its text size. */
    private val countBodyK: Float get() = countBody(40f) / 40f

    /** Next, tall (2×4, 4×4): the name, its time and the place; the countdown and the bar; the prayers after it, spread. */
    fun nextTall() {
        val wide = W >= 250f
        val s = minOf(W / (if (wide) 360f else 176f), H / 372f)
        val p = 20f * s
        val inner = W - 2 * p
        val cp = counted
        val ts0 = (if (wide) 19f else 16f) * s * k
        val rowH = maxOf(30f * s, ts0 * 1.9f)
        val later = later(4)
        /** The height of everything above the prayers after it, with the text grown by [g]. */
        fun topH(g: Float): Float {
            val tk = s * k * g
            return p + (if (wide) 34f else 28f) * tk * 1.05f + 4f * s + (if (wide) 26f else 22f) * tk * 1.05f +
                (if (infoOn) 6f * s + maxOf(11f, 15f * tk) * 1.3f * (if (datesOn) 2 else 1) else 0f) + 16f * s +
                (if (bigShown) countBody((if (wide) 54f else 44f) * tk) + 16f * s else 0f) + 18f * s
        }
        // (0.35) The prayers listed are those that fit at the layout's own size (the same at every size), and the text
        // above them grows into a larger widget's room as far as they still fit under it.
        val n = minOf(later.size, ((baseH - p - topH(1f)) / rowH).toInt().coerceAtLeast(0))
        val g = fitGrow(1.3f) { g -> topH(g) + n * rowH + p <= H }
        val t = s * k * g
        var y = p
        sheet.block {
            val iconSz = iconSize((if (wide) 30f else 24f) * s * g)
            val nl = fit(line(run(countedName, (if (wide) 34f else 28f) * t, Weight.SEMIBOLD, ink)), inner - iconSz - 10f * s, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            val ns = nl.maxSize
            val base = y + ns * 0.86f
            val off = if (centred) ((inner - iconSz - ig(10f * s) - sheet.width(nl)) / 2).coerceAtLeast(0f) else 0f
            if (cp != null) icon(cp, p + off, base - ns * 0.36f - iconSz / 2, iconSz, iconColor(cp, true))
            sheet.text(nl, p + off + iconSz + ig(10f * s), base, inner - iconSz - 10f * s - off, Align.START, "name")
            y += ns * 1.05f + 4f * s
            fit(line(*countedTime((if (wide) 26f else 22f) * t, Weight.REGULAR, sec).toTypedArray()), inner, 11f)?.let { tl ->
                sheet.text(tl, p, y + tl.maxSize * 0.86f, inner, al, "time"); y += tl.maxSize * 1.05f
            }
            if (infoOn) { y += 6f * s; y = maxOf(placeLines(p, y, inner, maxOf(11f, 15f * t), ter, al, decideW = inner - (W - baseW), decideSize = maxOf(11f, 15f * s * k)), y + 15f * t * 1.05f) }
        }
        y += 16f * s
        if (bigShown) {
            val size = countFit((if (wide) 54f else 44f) * t, inner)
            countdown(p, y, size, inner, al); y += countBody(size) + 16f * s
        }
        bar(p, y, inner, 6f * s); y += 6f * s + 12f * s
        // The prayers after it: name and time the same size, each row in an equal share of what is left.
        if (n > 0) sheet.block {
            val step = (H - p - y) / n
            // (0.35) Their text grows with their share of the height (at most a quarter), as far as the width allows.
            val ts = ts0 * minOf(1.25f, maxOf(1f, step / rowH))
            for ((i, pair) in later.take(n).withIndex()) {
                val (lp, lt) = pair
                val ry = y + step * i + (step - rowH) / 2
                if (i > 0) sheet.shape(p, y + step * i, inner, 1f) { cv, b -> cv.drawRect(b, android.graphics.Paint().apply { color = divider }) }
                val iconSz = iconSize((if (wide) 22f else 20f) * s * minOf(1.25f, maxOf(1f, step / rowH)))
                icon(lp, p, ry + (rowH - iconSz) / 2, iconSz, iconColor(lp, false))
                val base = ry + rowH / 2 + ts * 0.36f
                val tl = line(*time(lt, ts, Weight.SEMIBOLD, ink, suffix = wide).toTypedArray())
                val tw = sheet.width(tl)
                val room = inner - iconSz - 12f * s - tw - 8f * s
                val nl = fit(line(run(name(lp, lt.dayIn(r.zone)), ts, Weight.REGULAR, sec)), room, 11f)
                if (nl != null) sheet.text(nl, p + iconSz + ig(12f * s), base, room, al, "later_name")
                sheet.text(tl, p, base, inner, Align.END, "later_time")
            }
        }
    }

    /** Whether the widget has an information line to show: the place, the Hijri date or the Gregorian date. */
    private val infoOn: Boolean get() = o.placeShown != PlaceMode.OFF || datesOn

    /**
     * The place line ("Umm Suqeim Second, Dubai", or the area alone as chosen) and (0.32) the dates the options ask for.
     * The place and the dates share one line where it fits in both languages ("Umm Suqeim Second, Dubai  ·  6 Jumada
     * al-Akhirah  ·  27 Nov"); otherwise the dates go on a line of their own under the place ([dateLines]). Until 0.31
     * the dates were the first thing dropped when the line was long, so on most widgets the Hijri and Gregorian switches
     * showed nothing (the owner, 29 November 2026: "when I turn on Hijri date or Gregorian date, it doesn't show up").
     * Returns the bottom of the last line drawn (dp), or [top] when nothing is drawn. [size] is the text's size.
     */
    fun placeLines(x: Float, top: Float, w: Float, size: Float, color: Int, align: Align = Align.START, decideW: Float = w, decideSize: Float = size): Float {
        fun place(arabic: Boolean): String? {
            if (o.placeShown == PlaceMode.OFF) return null
            val (area, city) = WidgetRender.placeParts(r, arabic)
            return if (area != null && city != null && o.placeShown == PlaceMode.FULL) area + (if (arabic) "، " else if (arabic == r.f.arabic) r.f.listComma else ", ") + city else area
        }
        fun areaOnly(arabic: Boolean): String? = if (o.placeShown == PlaceMode.OFF) null else WidgetRender.placeParts(r, arabic).first
        // (The place alone at its size, as before 0.32; with the dates, at least 11 dp as shown.)
        val sz = if (datesOn) readable(size) else size
        // (0.35) Which words, decided at the layout's own size ([decideW], [decideSize]): a larger widget shows the same
        // words larger, never more of them (WidgetScaleTest); drawn at [size] in [w], smaller only if they must be.
        val dz = if (datesOn) readable(decideSize) else decideSize
        fun fitsBoth(mine: String, theirs: String?) = sheet.width(line(run(mine, dz, Weight.REGULAR, color))) <= decideW && (theirs == null || Formatter2.width(sheet, theirs, dz, rtl) <= decideW)
        fun drawn(t: String) = fit(line(run(t, sz, Weight.REGULAR, color)), w, 11f) ?: line(run(t, sz, Weight.REGULAR, color))
        val p = place(r.f.arabic); val pOther = place(!r.f.arabic)
        // The place and the dates on one line, where both languages' fit.
        if (p != null && datesOn) for (short in listOf(false, true)) {
            val a = (listOf(p) + dateParts(r.f.arabic, short)).joinToString("  ·  ")
            val b = (listOfNotNull(pOther) + dateParts(!r.f.arabic, short)).joinToString("  ·  ")
            if (fitsBoth(a, b)) { sheet.text(drawn(a), x, top + sz * 0.86f, w, align, "place"); return top + sz * 1.05f }
        }
        var y = top
        if (p != null) {
            // The place as it fits in both languages: in full, else the area alone (never a word cut short).
            val text = listOfNotNull(p.takeIf { fitsBoth(it, pOther) }, areaOnly(r.f.arabic)?.takeIf { fitsBoth(it, areaOnly(!r.f.arabic)) }).firstOrNull()
            if (text != null) { sheet.text(drawn(text), x, y + sz * 0.86f, w, align, "place"); y += sz * 1.25f }
        }
        if (datesOn) y = drawLines(dateLines(sz, w, color), x, y, w, align) + sz * 0.2f
        return if (y == top) top else y - sz * 0.2f
    }

    // ---- (0.32) The dates ----

    /** Whether the options ask for a date (the Hijri, the Gregorian or both): every widget of the prayers can show them. */
    val datesOn: Boolean get() = r.kind.prayers && (o.hijri || o.gregorian)

    /** The scale the widget is shown at (its layout's base size to the widget's own). */
    private val shownAt: Float get() = sheet.density / r.density

    /** [size] (dp at the layout's base size), or larger where it would be shown under 11 dp. */
    fun readable(size: Float) = maxOf(size, 11f / shownAt)

    /** The dates the options ask for, in [arabic] or the other language: "6 Jumada al-Akhirah", "27 Nov" ([short]: "6 Jum II"). */
    private fun dateParts(arabic: Boolean, short: Boolean): List<String> {
        val fmt = if (arabic == r.f.arabic) r.f else r.other
        val today = r.today
        val h = HijriDate.of(today, r.s.hijriAdjust)
        val month = if (arabic) h.monthNameAr else fmt.other?.let { fmt.digits(it.hijriMonth(h.month, short)) } ?: if (short) HIJRI_SHORT[h.month - 1] else h.monthNameEn
        return listOfNotNull(if (o.hijri) "${fmt.number(h.day)} $month" else null,
            if (o.gregorian) fmt.shortDate(today) else null)
    }

    /**
     * The dates as lines at [size] (made [readable]) in [w]: on one line ("6 Jumada al-Akhirah  ·  27 Nov"), the Hijri
     * month shortened where that is needed ("6 Jum II  ·  27 Nov"), else (both chosen) the Hijri over the Gregorian.
     * Smaller only as far as 11 dp as shown. Empty when no date is asked for. (Arabic's month names are long and have no
     * short form: an Arabic widget may take two lines where an English one takes one.)
     */
    fun dateLines(size: Float, w: Float, color: Int, maxLines: Int = 2): List<Line> {
        if (!datesOn) return emptyList()
        val sz = readable(size)
        val floor = 11f / shownAt
        fun l(t: String) = line(run(t, sz, Weight.REGULAR, color))
        fun fits(parts: List<String>) = sheet.width(l(parts.joinToString("  ·  "))) <= w
        for (short in listOf(false, true)) dateParts(r.f.arabic, short).let { if (fits(it)) return listOf(l(it.joinToString("  ·  "))) }
        if (maxLines >= 2) for (short in listOf(false, true)) dateParts(r.f.arabic, short).let { ps -> if (ps.size == 2 && ps.all { fits(listOf(it)) }) return ps.map { l(it) } }
        // Only on a widget made much smaller than its layout: one line made smaller, down to 11 dp as shown; where even
        // that is too long, the Hijri date alone, and the page says there is no room for both ([datesCut]).
        val short = dateParts(r.f.arabic, true)
        // (One line only: closer together, then smaller, before giving up the second date.)
        fit(l(short.joinToString(" · ")), w, floor)?.let { return listOf(it) }
        if (maxLines >= 2 && short.size == 2) short.map { fit(l(it), w, floor) }.takeIf { ls -> ls.all { it != null } }?.let { return it.filterNotNull() }
        datesCut = true
        return listOfNotNull(fit(l(short.first()), w, floor))
    }

    /** (0.32) Set when the dates asked for did not all find room (a widget made much smaller than its layout): the page says so. */
    var datesCut = false
        private set

    /** The height (dp) [lines] take, one under the other. */
    fun linesHeight(lines: List<Line>): Float = if (lines.isEmpty()) 0f else lines.sumOf { (above(it) + below(it)).toDouble() }.toFloat() + gapBetween(lines)

    /** (0.32) A line's room over its baseline and under it: its size's, or its ink's where that is taller (Arabic's). */
    fun above(l: Line) = maxOf(l.maxSize * 0.86f, -WidgetInk.ink(sheet.context, l).top + 0.5f)
    private fun below(l: Line) = maxOf(l.maxSize * 0.19f, WidgetInk.ink(sheet.context, l).bottom + 0.5f)
    private fun gapBetween(lines: List<Line>) = lines.drop(1).sumOf { (it.maxSize * 0.2f).toDouble() }.toFloat()

    /** [lines] one under the other from [top] (the top of the first's room: [above]); returns the bottom of the last's. */
    fun drawLines(lines: List<Line>, x: Float, top: Float, w: Float, align: Align, role: String = "date"): Float {
        var y = top
        for ((i, l) in lines.withIndex()) {
            if (i > 0) y += l.maxSize * 0.2f
            sheet.text(l, x, y + above(l), w, align, role); y += above(l) + below(l)
        }
        return y
    }

    // =====================================================================================================
    // TODAY
    // =====================================================================================================

    /**
     * Today 2×2 (176×176): six rows, the next in a capsule, the past at half strength. (0.35) The rows spread over the
     * whole height and their text grows into the room (at most half again, as far as the width allows); made half again
     * wider than tall, the rows stand in two columns, Fajr's half first, so a list on a 4×2 is not a narrow strip in the
     * middle of it.
     */
    fun today2x2(baseH: Float = 176f) {
        val s = minOf(W / 176f, H / baseH); val t = s * k
        val ph = 16f * s
        val inner = W - 2 * ph
        // (0.32) The dates at the top, over the rows (which close up a little to make the room).
        val dates = dateLines(13f * t * minOf(grow(1.3f), 1.3f), inner, sec)
        val pv = if (dates.isEmpty()) 14f * s else 10f * s
        if (dates.isNotEmpty()) sheet.block { drawLines(dates, ph, pv, inner, Align.START) }
        val top0 = if (dates.isEmpty()) pv else pv + linesHeight(dates) + 5f * s
        val list = shown
        val gap = 22f * s
        val nameSize0 = 14.5f * t; val timeSize0 = 15f * t
        val widest = list.maxOf { p -> sheet.width(line(run(name(p, listDate), nameSize0, Weight.SEMIBOLD, ink))) + 8f + sheet.width(line(*time(at(p), timeSize0, Weight.SEMIBOLD, ink).toTypedArray())) }
        // (25 December 2026) Not in two columns where a long name ("Sonnenaufgang") would make them all smaller than 11 dp as shown,
        // and one column would not.
        fun sizeIn(w: Float) = nameSize0 * minOf(1f, w / widest)
        val small = sizeIn((inner - gap) / 2) < readable(11f) && sizeIn(inner) >= readable(11f)
        val cols = if (W >= 1.5f * H && list.size > 2 && !small) 2 else 1
        val perCol = (list.size + cols - 1) / cols
        val colW = (inner - gap * (cols - 1)) / cols
        val area = H - top0 - pv
        // Each row's share of the height, and the text as large as the widest row and that share allow.
        val share = area / perCol
        val f = minOf(1f + (grow(1.5f) - 1f).coerceAtLeast(0f) + (cols - 1) * 0.5f, colW / widest, maxOf(1f, share / 26f)).coerceAtMost(1.6f)
        val rowH = minOf(share, 22f * s * maxOf(1f, f))
        val step = if (perCol > 1) (area - rowH) / (perCol - 1) else 0f
        val suffix = true
        sheet.block {
            list.forEachIndexed { i, p ->
                val col = i / perCol; val row = i % perCol
                val x = ph + col * (colW + gap)
                val top = top0 + step * row
                val on = p == marked
                if (on) sheet.shape(x - 9f * s, top, colW + 18f * s, rowH) { cv, b -> mark(cv, b, minOf(9f * s * maxOf(1f, f), rowH / 2)) }
                val nc0 = if (on) markText else pastColor(ink, p)
                val base = top + rowH / 2 + nameSize0 * f * 0.36f
                fun timeIn(c: Int) = line(*time(at(p), maxOf(timeSize0 * f, if (on) 12f else 11f), Weight.SEMIBOLD, c, suffix).toTypedArray())
                fun nameIn(c: Int) = line(run(name(p, listDate), maxOf(nameSize0 * f, 10f), if (on) Weight.SEMIBOLD else Weight.REGULAR, c))
                // (0.33: where the marked row's words reach its outline, in a colour that reads with the line under them.)
                val nc = if (on) onOutline(onOutline(nc0, nameIn(nc0), base, top, rowH), timeIn(nc0), base, top, rowH) else nc0
                val tl = timeIn(nc)
                val nl = nameIn(nc)
                sheet.text(nl, x, base, colW - sheet.width(tl) - 6f, Align.START, if (on) "row_name_marked" else "row_name")
                sheet.text(tl, x, base, colW, Align.END, if (on) "row_time_marked" else "row_time")
            }
        }
    }

    /**
     * Today 4×2 (360×176): a header (name, time, countdown); (0.35) the progress bar; six columns of sign, name and time,
     * the next in a capsule. A taller widget's room goes to the header and the columns, which grow into it.
     */
    fun today4x2() {
        val s = minOf(W / 360f, H / 176f)
        val p = 16f * s
        val inner = W - 2 * p
        // (0.35) The header grows with the room (at most a quarter), the columns take the height left.
        val gh = minOf(1.25f, maxOf(1f, kotlin.math.sqrt(gy)), maxOf(1f, gx))
        val th = s * k * gh
        val headBottom = header(p, p, inner, 22f * th, 18f * th, 30f * th, s)
        // (0.32) The dates under the header; the columns close up (less padding, smaller signs) if they need the room.
        val dates = dateLines(13f * th, inner, sec)
        var minTop = headBottom + 6f * s
        if (dates.isNotEmpty()) sheet.block { minTop = drawLines(dates, p, headBottom + 3f * s, inner, Align.START) + 5f * s }
        if (o.showBar) { bar(p, minTop + 2f * s, inner, barH * s); minTop += barH * s + 8f * s }
        val gc = minOf(1.5f, maxOf(1f, (H - minTop - p) / (176f - 16f - 66f)), maxOf(1f, gx * 1.2f))
        columns(p - 6f * s, inner + 12f * s, H - p, s, s * k * gc, icons = true, minTop = minTop, fill = true)
    }

    /**
     * The header of Today and the sky: the name and its time at the start, the countdown at the end, on one line.
     * Returns its bottom (dp): the countdown's digits', or the name's line's.
     */
    fun header(x: Float, top: Float, w: Float, nameSize: Float, timeSize: Float, countSize0: Float, s: Float): Float {
        val cs = if (bigShown) countFit(countSize0, w * 0.55f) else 0f
        val cw = if (bigShown) countWidth(cs) + 10f * s else 0f
        val baseline = top + (if (bigShown) countAscent(cs) else nameSize * 0.86f)
        sheet.block {
            val nr = run(countedName, nameSize, Weight.SEMIBOLD, ink)
            val tr = countedTime(timeSize, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 7f * s)) + it.drop(1) }
            val l = fit(Line(listOf(nr) + tr, rtl), w - cw, 11f) ?: fit(line(nr), w - cw, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            sheet.text(l, x, baseline, w - cw, Align.START, "name")
        }
        if (bigShown) countdown(x, baseline - countAscent(cs), cs, w, Align.END)
        return maxOf(baseline + nameSize * 0.25f, if (bigShown) baseline - countAscent(cs) + countBody(cs) else 0f)
    }

    /**
     * Six (or five) columns standing on [bottom], each with its sign (when [icons]), name and time. (0.35) With [fill],
     * they reach up to [minTop] where the room allows, at most half again their own height, the room spread inside them.
     */
    fun columns(x: Float, w: Float, bottom: Float, s: Float, t: Float, icons: Boolean, nameSize0: Float = 12.5f, timeSize0: Float = 17f, padV0: Float = 8f, minTop: Float = 0f, fill: Boolean = false) {
        val list = shown
        val gap = 2f * s
        val cw = (w - gap * (list.size - 1)) / list.size
        // One size for all columns: what the widest name or time allows, never under the floor.
        var ns = nameSize0 * t; var ts = timeSize0 * t
        // (0.34: the short names, the same as the names in English and Arabic: "Sonnenaufgang" does not fit a column.)
        val nf = list.minOf { p -> minOf(1f, (cw - 4f) / sheet.width(line(run(r.f.prayerNameShort(p, listDate), ns, Weight.SEMIBOLD, ink)))) }
        val tf = list.minOf { p -> minOf(1f, (cw - 4f) / sheet.width(line(*time(at(p), ts, Weight.SEMIBOLD, ink, suffix = false).toTypedArray()))) }
        ns = maxOf(11f, ns * nf); ts = maxOf(11f, ts * tf)
        var iconSz = iconSize(26f * t / maxOf(0.01f, k))
        var padV = padV0
        fun cellH() = padV * s * 2 + (if (icons) iconSz + ig(4f * s) else 0f) + ns * 1.1f + 4f * s + ts * 1.05f
        // (0.32) Under something above them ([minTop]): less padding, then smaller signs (to 16 dp), to make the room.
        if (bottom - cellH() < minTop) padV = maxOf(3f, padV - (minTop - (bottom - cellH())) / (2 * s))
        if (bottom - cellH() < minTop && icons && iconSz > 0f) iconSz = maxOf(16f * s, iconSz - (minTop - (bottom - cellH())))
        val natural = cellH()
        val cellH = if (fill) maxOf(natural, minOf(bottom - minTop, natural * 1.5f)) else natural
        val top = bottom - cellH
        val inset = (cellH - natural) / 2
        // (0.33) A row of prayers reads as its language does (Arabic: Fajr first, on the right), always: the 0.24 option
        // to lay an Arabic row out with Fajr on the left is gone (the owner: no such options).
        sheet.block {
            list.forEachIndexed { i, p ->
                val cx = x + i * (cw + gap)
                val on = p == marked
                if (on) sheet.shape(cx, top, cw, cellH) { cv, b -> mark(cv, b, 14f * s) }
                var y = top + inset + padV * s
                val tone = if (on) markText else pastColor(sec, p)
                if (icons) { icon(p, cx + (cw - iconSz) / 2, y, iconSz, iconColor(p, on)); y += iconSz + ig(4f * s) }
                val nl = line(run(r.f.prayerNameShort(p, listDate), ns, if (on) Weight.SEMIBOLD else Weight.REGULAR, tone))
                sheet.text(fit(nl, cw - 2f, 11f) ?: nl, cx, y + ns * 0.86f, cw, Align.CENTER, if (on) "col_name_marked" else "col_name"); y += ns * 1.1f + 4f * s
                val tl = line(*time(at(p), if (on) maxOf(ts, 12f) else ts, Weight.SEMIBOLD, if (on) markInk else pastColor(ink, p), suffix = false).toTypedArray())
                sheet.text(fit(tl, cw - 2f, 11f) ?: tl, cx, y + ts * 0.86f, cw, Align.CENTER, if (on) "col_time_marked" else "col_time")
            }
        }
    }

    /**
     * Today 4×4 (360×372) and 2×4 (176×372): header, countdown, bar, six rows with signs. (0.35) The rows spread over the
     * height and their text grows with their share of it; made a third wider than tall (the full layout chosen for a
     * 4×2 or 4×3), it stands in two panes, the header, countdown and bar at the start and the rows filling the height
     * at the end, so no band of the widget is left empty.
     */
    fun today4x4() {
        if (W >= 1.3f * H) { today4x4Panes(); return }
        val narrow = W < 250f
        val s = minOf(W / (if (narrow) 176f else 360f), H / 372f)
        val p = 20f * s
        val inner = W - 2 * p
        // The header and countdown grow with a wider widget's room (at most a quarter).
        val gh = minOf(1.25f, gx)
        val t = s * k * gh
        var y = p
        sheet.block {
            val nr = run(countedName, (if (narrow) 22f else 28f) * t, Weight.SEMIBOLD, ink)
            val tr = countedTime((if (narrow) 18f else 22f) * t, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 9f * s)) + it.drop(1) }
            val l = fit(Line(listOf(nr) + tr, rtl), inner, 11f) ?: fit(line(nr), inner, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
            sheet.text(l, p, y + l.runs[0].size * 0.86f, inner, Align.START, "name")
            y += l.runs[0].size * 1.05f
        }
        // (0.32) The dates under the name; the rows below close up to make the room.
        val dates = dateLines((if (narrow) 14f else 16f) * t, inner, sec)
        if (dates.isNotEmpty()) sheet.block { y = drawLines(dates, p, y + 3f * s, inner, Align.START) }
        if (bigShown) {
            val size = countFit((if (narrow) 40f else 54f) * t, inner)
            y += 4f * s
            countdown(p, y, size, inner, Align.START); y += countBody(size)
        }
        y += 12f * s
        bar(p, y, inner, 6f * s); y += 6f * s + 8f * s
        fullRows(p, y, inner, H - p, s, narrow, wideRows = maxOf(gx, minOf(1.2f, gy)))
    }

    /** (0.35) Today 4×4 made wide: the header, countdown and bar in the start pane, the rows over the whole height of the end pane. */
    private fun today4x4Panes() {
        val s = minOf(W / 360f, H / 372f)
        val p = 22f * s
        val gap = 28f * s
        val inner = W - 2 * p
        val leftW = (inner - gap) * 0.47f
        val rightW = inner - gap - leftW
        // The start pane's text as large as its width and the height hold (at most 70 % larger than designed).
        fun headLine(tk: Float): Line {
            val nr = run(countedName, 28f * tk, Weight.SEMIBOLD, ink)
            val tr = countedTime(22f * tk, Weight.REGULAR, sec).let { listOf(Run(it[0].text, it[0].size, it[0].weight, it[0].color, 9f * s)) + it.drop(1) }
            return fit(Line(listOf(nr) + tr, rtl), leftW, 11f) ?: fit(line(nr), leftW, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, ink))
        }
        val g = run {
            var g = 1.7f
            fun fits(g: Float): Boolean {
                val tk = s * k * g
                val l = headLine(tk)
                val dl = dateLines(16f * s * k * minOf(g, 1.3f), leftW, sec)
                val h = l.runs[0].size * 1.05f + (if (dl.isEmpty()) 0f else linesHeight(dl) + 6f * s) +
                    (if (bigShown) 14f * s + countBody(54f * tk) else 0f) + 20f * s + 6f * s
                return l.runs[0].size >= 28f * tk * 0.98f && h <= H - 2 * p && (!bigShown || countWidth(54f * tk) <= leftW)
            }
            while (g > 1f && !fits(g)) g -= 0.05f
            maxOf(1f, g)
        }
        val t = s * k * g
        // The start pane: its block in the middle of the height.
        val head = headLine(t)
        val count = if (bigShown) countFit(54f * t, leftW) else 0f
        val dates = dateLines(16f * s * k * minOf(g, 1.3f), leftW, sec)
        val datesH = if (dates.isEmpty()) 0f else linesHeight(dates) + 6f * s
        val blockH = head.runs[0].size * 1.05f + datesH + (if (bigShown) 14f * s + countBody(count) else 0f) + 20f * s + 6f * s
        var y = (H - blockH) / 2
        sheet.block {
            sheet.text(head, p, y + head.runs[0].size * 0.86f, leftW, Align.START, "name"); y += head.runs[0].size * 1.05f
        }
        if (dates.isNotEmpty()) sheet.block { y = drawLines(dates, p, y + 3f * s, leftW, Align.START) + 3f * s }
        if (bigShown) { y += 14f * s; countdown(p, y, count, leftW, Align.START); y += countBody(count) }
        y += 20f * s
        bar(p, y, leftW, 6f * s)
        // The end pane: the rows over the whole height.
        // (The rows' own share of the height holds their air: they start and end nearer the edges than the pane's words.)
        fullRows(p + leftW + gap, p * 0.55f, rightW, H - p * 0.55f, s, narrow = false, wideRows = 1.3f)
    }

    /**
     * (0.35) Today's full rows from [top] to [bottom] in [w] at [x] (from the start): each in an equal share of the height,
     * its text as large as the widest row and that share allow ([wideRows]: how much more width than designed there is,
     * which lets the text grow up to a third). The marked row's capsule never taller than its share (until 0.34 it could
     * reach over its neighbours at the largest text sizes).
     */
    private fun fullRows(x: Float, top: Float, w: Float, bottom: Float, s: Float, narrow: Boolean, wideRows: Float) {
        val list = shown
        val t = s * k
        val share = (bottom - top) / maxOf(1, list.size)
        val iconSz0 = 22f * s
        val ns0 = (if (narrow) 16f else 19f) * t; val ts0 = (if (narrow) 16f else 20f) * t
        val widest = list.maxOf { q -> sheet.width(line(run(name(q, listDate), ns0, Weight.SEMIBOLD, ink))) + 10f + sheet.width(line(*time(at(q), ts0, Weight.SEMIBOLD, ink).toTypedArray())) }
        val cap = minOf(1.4f, maxOf(1f, wideRows), maxOf(1f, share / 36f))
        val f0 = minOf(cap, (w - iconSz0 * cap - 14f * s) / widest)
        val gI = maxOf(1f, minOf(f0, 1.3f))
        val iconSz = iconSize(iconSz0 * gI)
        val textW = w - iconSz - 14f * s
        val f = minOf(f0, textW / widest)
        val rowH = minOf(share, 34f * s * maxOf(1f, f))
        val step = if (list.size > 1) (bottom - top - rowH) / (list.size - 1) else 0f
        sheet.block {
            list.forEachIndexed { i, q ->
                val rt = top + step * i
                val on = q == marked
                if (on) sheet.shape(x - 12f * s, rt, w + 24f * s, rowH) { cv, b -> mark(cv, b, minOf(12f * s * maxOf(1f, f), rowH / 2)) }
                icon(q, x, rt + (rowH - iconSz) / 2, iconSz, iconColor(q, on))
                val base = rt + rowH / 2 + ns0 * f * 0.36f
                fun timeIn(c: Int) = line(*time(at(q), maxOf(ts0 * f, if (on) 12f else 11f), Weight.SEMIBOLD, c).toTypedArray())
                fun nameIn(c: Int) = line(run(name(q, listDate), maxOf(ns0 * f, 10f), if (on) Weight.SEMIBOLD else Weight.REGULAR, c))
                val tc0 = if (on) markInk else pastColor(ink, q); val nc0 = if (on) markText else pastColor(ink, q)
                val tl = timeIn(if (on) onOutline(tc0, timeIn(tc0), base, rt, rowH) else tc0)
                val nl = nameIn(if (on) onOutline(nc0, nameIn(nc0), base, rt, rowH) else nc0)
                sheet.text(nl, x + iconSz + ig(14f * s), base, textW - sheet.width(tl) - 8f, Align.START, if (on) "row_name_marked" else "row_name")
                sheet.text(tl, x, base, w, Align.END, if (on) "row_time_marked" else "row_time")
            }
        }
    }

    // =====================================================================================================
    // STRIP
    // =====================================================================================================

    /**
     * Strip 4×1 (360×84): five columns, the name over a large time, the next in a capsule; (0.35) the progress bar under
     * them. Narrow, Shuruq goes first (five columns); short, the names go (the times alone, larger); tall, each column
     * gets its sign above the name, and (0.35) the times and names grow with the height (at most 60 %), as far as the
     * columns' width allows, so a 4×1 that is taller than its layout is filled, not banded above and below.
     */
    fun strip4x1() {
        val s = minOf(W / 360f, H / 84f)
        // (0.35) The room a taller widget gives, for the text to grow into.
        val gv = minOf(1.6f, maxOf(1f, gy * 0.92f))
        val t = s * k * gv
        // Short strips keep less margin above and below, so the names fit over the times.
        val p = if (H < 64f) minOf(10f * s, 4f) else 10f * s * minOf(1.4f, gv)
        val gap = 4f * s
        val inner = W - 2 * p
        var list = shown
        if (Prayer.SHURUQ in list && shuruqMayGo && (inner - gap * 5) / 6 < 50f) list = list - Prayer.SHURUQ
        val cw = (inner - gap * (list.size - 1)) / list.size
        // (0.32) The dates on a line over the row, centred, the cells a little shorter to make the room.
        val dates = dateLines(12f * s * k * minOf(gv, 1.3f), inner, sec, maxLines = 1)
        val dh = if (dates.isEmpty()) 0f else linesHeight(dates) + 3f * s
        if (dates.isNotEmpty()) sheet.block { drawLines(dates, p, p - 2f * s, inner, Align.CENTER) }
        // (0.35) The bar along the foot, under the cells.
        val bh = if (o.showBar) barH * s else 0f
        val br = if (o.showBar) bh + 6f * s else 0f
        val cellTop = p + dh
        val cellH = H - 2 * p - dh - br
        if (o.showBar) bar(p + 4f * s, H - p - bh, inner - 8f * s, bh)
        // (25 December 2026) The short names, as the other rows of prayers: with sunrise shown, "Sonnenaufgang" ran out of
        // its column into the next, and Urdu's "طلوعِ آفتاب" made all six small.
        fun widest(size: Float, names: Boolean) = list.maxOf { q -> sheet.width(if (names) line(run(r.f.prayerNameShort(q, listDate), size, Weight.SEMIBOLD, ink)) else line(*time(at(q), size, Weight.SEMIBOLD, ink, suffix = false).toTypedArray())) }
        // The columns are equal, a name with 4 of air in its own. (25 December 2026) Only where a name would then be shown under
        // 11 dp (French "Chourouq", a Friday's "Jumu'ah" on a narrow strip) is it written at 11 dp in nearly the whole column (the
        // marked one keeps its air inside its plate), and a column still too narrow gets what it needs, the others sharing the rest.
        val least = readable(11f)
        val cols: List<Float>? = if (least * 1.1f + 2f * s + 13f * 1.05f > cellH - 4f) null else {
            val names = list.map { sheet.width(line(run(r.f.prayerNameShort(it, listDate), least, Weight.SEMIBOLD, ink))) }
            val need = list.mapIndexed { i, q -> names[i] + if (q == marked) 4f else 1.5f }
            val room = cw * list.size
            var wide = emptySet<Int>()
            fun share() = (room - wide.sumOf { need[it].toDouble() }.toFloat()) / maxOf(1, list.size - wide.size)
            while (true) { val more = need.indices.filter { it !in wide && need[it] > share() }; if (more.isEmpty()) break; wide = wide + more }
            // As before where that gives the names their 11 dp (it reckons their width from size 13), and where not even this does.
            if (13f * (cw - 4f) / widest(13f, true) >= least || wide.size == list.size || share() < widest(13f, false) + 4f) null
                else need.indices.map { if (it in wide) need[it] else share() }
        }
        // The times as large as the width allows (up to the design's 20, never under 12).
        var ts = minOf(20f * t, 20f * ((cols?.min() ?: cw) - 6f) / widest(20f, false))
        var ns = if (cols != null) least else minOf(13f * t, 13f * (cw - 4f) / widest(13f, true), ts * 0.72f)
        // The names over the times wherever the height allows them at 11 dp (bare numbers in a right-to-left row read
        // as a puzzling falling sequence): the times come down to 13 dp to make the room.
        if (ns < 11f && 11f * (cw - 4f) / widest(11f, true) >= 1f) ns = 11f
        if (ns >= 11f && ns * 1.1f + 2f * s + ts * 1.05f > cellH - 4f) ts = minOf(ts, maxOf(13f, (cellH - 4f - ns * 1.1f - 2f * s) / 1.05f))
        var namesToo = ns >= 11f && ns * 1.1f + 2f * s + ts * 1.05f <= cellH - 4f
        if (!namesToo) ts = minOf(maxOf(ts, minOf(16f * k, 16f * (cw - 6f) / widest(16f, false))), (cellH - 6f) / 1.05f)
        ts = maxOf(12f, ts)
        if (namesToo) ns = maxOf(11f, ns)
        val iconSz = iconSize(minOf(26f * s * minOf(gv, 1.4f), cw * 0.5f))
        val icons = namesToo && cellH >= ns * 1.1f + 2f * s + ts * 1.05f + iconSz + ig(6f * s) + 16f
        sheet.block {
            list.forEachIndexed { i, q ->
                val cw = cols?.get(i) ?: cw
                val cx = p + (cols?.take(i)?.sum() ?: (i * cw)) + i * gap
                val on = q == marked
                if (on) sheet.shape(cx, cellTop, cw, cellH) { cv, b -> mark(cv, b, 14f * s) }
                val blockH = (if (icons) iconSz + ig(6f * s) else 0f) + (if (namesToo) ns * 1.1f + 2f * s else 0f) + ts * 1.05f
                var y = cellTop + (cellH - blockH) / 2
                if (icons) { icon(q, cx + (cw - iconSz) / 2, y, iconSz, iconColor(q, on)); y += iconSz + ig(6f * s) }
                if (namesToo) {
                    val nl = line(run(r.f.prayerNameShort(q, listDate), ns, if (on) Weight.SEMIBOLD else Weight.REGULAR, if (on) markText else pastColor(sec, q)))
                    sheet.text(nl, cx, y + ns * 0.86f, cw, Align.CENTER, if (on) "col_name_marked" else "col_name"); y += ns * 1.1f + 2f * s
                }
                val tl = line(*time(at(q), if (on) maxOf(ts, 12f) else ts, Weight.SEMIBOLD, if (on) markInk else pastColor(ink, q), suffix = false).toTypedArray())
                sheet.text(tl, cx, y + ts * 0.86f, cw, Align.CENTER, if (on) "col_time_marked" else "col_time")
            }
        }
    }

    // =====================================================================================================
    // RING, SKY, DATE
    // =====================================================================================================

    /**
     * Ring 2×2: the ring from the last prayer to the next; inside, the name in gold, the countdown, the time. (0.35) A
     * ring is round, so a widget made longer than square would leave bands at its sides: made taller (a quarter), the
     * ring stands at the top, as wide as the widget, the countdown larger inside it and the name and time under it; made
     * wider (60 %), the ring stands at the start, the name and time beside it.
     */
    fun ring2x2() {
        val s = minOf(W / 176f, H / 176f); val t = s * k
        val m = 13f * s
        val sw = 9f * s
        val wide = gx >= 1.6f
        val tall = !wide && gy >= 1.12f
        if (wide || tall) { ringOpen(s, m, sw, wide); return }
        // (0.32) The dates under the ring, the ring a little smaller to make the room.
        val dates = dateLines(13f * t, W - 32f * s, sec)
        val dh = if (dates.isEmpty()) 0f else linesHeight(dates) + 5f * s
        val d0 = minOf(W, H) - 2 * m
        val d = if (dates.isEmpty()) d0 else minOf(d0, H - 12f * s - dh)
        val cx = W / 2; val cy = if (dates.isEmpty()) H / 2 else (H - d - dh) / 2 + d / 2
        if (dates.isNotEmpty()) sheet.block { drawLines(dates, 16f * s, cy + d / 2 + 5f * s, W - 32f * s, Align.CENTER) }
        val rad = (d - sw) / 2
        sheet.block { sheet.shape(cx - d / 2, cy - d / 2, d, d, role = "ring") { cv, b -> WidgetInk.ring(cv, b.centerX(), b.centerY(), rad, sw, r.progress, if (light) 0x1A000000 else 0x2BFFFFFF, gold) } }
        val innerW = rad * 2 - sw - 16f * s
        val cs = if (bigShown) countFit(29f * t, innerW) else 0f
        val ch = if (bigShown) countBody(cs) else 0f
        val ns = maxOf(12f, 17f * t); val ts = 14f * t
        val total = ns * 1.05f + 3f * s + ch + 3f * s + ts * 1.05f
        var y = cy - total / 2
        sheet.block {
            // (0.32) The name's colour does not follow the lists' highlight (the ring has no list): as 0.24 drew it.
            // (0.33: the capsule's accent where it also reads on the background, which the name stands on; else the ink.)
            val nameColor = if (clear) ink else looks.markOnBack
            val nl = fit(line(run(countedName, ns, Weight.SEMIBOLD, nameColor)), innerW, 12f) ?: line(run(countedName, 12f, Weight.SEMIBOLD, nameColor))
            sheet.text(nl, (W - innerW) / 2, y + ns * 0.86f, innerW, Align.CENTER, "name")
            val tl = if (ts < 11f) null else fit(line(*countedTime(ts, Weight.REGULAR, sec).toTypedArray()), innerW, 11f)
            if (tl != null) sheet.text(tl, (W - innerW) / 2, y + ns * 1.05f + 3f * s + ch + 3f * s + ts * 0.86f, innerW, Align.CENTER, "time")
        }
        y += ns * 1.05f + 3f * s
        if (bigShown) countdown((W - innerW) / 2, y, cs, innerW, Align.CENTER)
    }

    /** (0.35) The ring made taller or wider than square: the countdown inside it, the name, time and dates beside or under it. */
    private fun ringOpen(s: Float, m: Float, sw: Float, wide: Boolean) {
        val nameColor = if (clear) ink else looks.markOnBack
        // The name and its time (and the dates) beside the ring or under it, as large as the room allows (at most 40 %).
        val tx0 = 16f * s
        val al0 = if (wide) Align.START else Align.CENTER
        fun block(gg: Float, tw: Float): Triple<Line?, Line?, List<Line>> {
            val tk = s * k * gg
            val nl = fit(line(run(countedName, maxOf(12f, 20f * tk), Weight.SEMIBOLD, nameColor)), tw, 12f)
            val tl = fit(line(*countedTime(16f * tk, Weight.REGULAR, sec).toTypedArray()), tw, 11f)?.takeIf { it.text.isNotBlank() }
            return Triple(nl, tl, dateLines(13f * tk, tw, sec))
        }
        fun height(b: Triple<Line?, Line?, List<Line>>) = (b.first?.maxSize?.times(1.1f) ?: 0f) + (b.second?.let { 2f * s + it.maxSize * 1.1f } ?: 0f) +
            (if (b.third.isEmpty()) 0f else 4f * s + linesHeight(b.third))
        // The ring: as large as the narrow direction allows, with the words' room in the other (taller only a little,
        // the ring a little smaller to leave the words theirs).
        val d = if (wide) H - 2 * m else minOf(W - 2 * m, H - 2 * m - 8f * s - height(block(1f, W - 2 * tx0)))
        val cx = if (wide) m + d / 2 else W / 2
        val cy = if (wide) H / 2 else m + d / 2
        val rad = (d - sw) / 2
        sheet.block { sheet.shape(cx - d / 2, cy - d / 2, d, d, role = "ring") { cv, b -> WidgetInk.ring(cv, b.centerX(), b.centerY(), rad, sw, r.progress, if (light) 0x1A000000 else 0x2BFFFFFF, gold) } }
        val innerW = rad * 2 - sw - 18f * s
        val gr = d / 150f
        if (bigShown) {
            val cs = countFit(minOf(34f * s * k * gr, innerW / 2.2f), innerW)
            countdown(cx - innerW / 2, cy - countBody(cs) / 2, cs, innerW, Align.CENTER)
        }
        val tx = if (wide) m + d + 18f * s else tx0
        val tw = if (wide) W - tx - 16f * s else W - 2 * tx0
        val room = if (wide) H - 2 * m else H - (m + d) - m - 8f * s
        var g = 1.4f
        while (g > 1f && height(block(g, tw)) > room) g -= 0.05f
        val b = block(maxOf(1f, g), tw)
        val bh = height(b)
        var y = if (wide) (H - bh) / 2 else m + d + 8f * s + (room - bh) / 2
        sheet.block {
            val nl = b.first ?: line(run(countedName, 12f, Weight.SEMIBOLD, nameColor))
            sheet.text(nl, tx, y + nl.maxSize * 0.86f, tw, al0, "name"); y += nl.maxSize * 1.1f
            b.second?.let { tl -> y += 2f * s; sheet.text(tl, tx, y + tl.maxSize * 0.86f, tw, al0, "time"); y += tl.maxSize * 1.1f }
            if (b.third.isNotEmpty()) drawLines(b.third, tx, y + 4f * s, tw, al0)
        }
    }

    /**
     * Sky 4×2: the sky with the Sun's arc, solid to the Sun, dotted after; (0.35) the place and the dates under the
     * header, Dhuhr and Asr marked on the arc where they fall, and the day's prayers under the horizon, the next in the
     * accent (the owner, 7 December 2026: "for the Minhad Sky, I really like it, but it displays nothing more"). Taller,
     * the arc is taller; wider, it is wider and the prayers spread.
     */
    fun sky4x2() {
        val s = minOf(W / 360f, H / 176f); val t = s * k
        val p = 16f * s
        val gh = minOf(1.25f, maxOf(1f, kotlin.math.sqrt(gy)), maxOf(1f, gx))
        val headBottom = header(p + 2f * s, p, W - 2 * (p + 2f * s), 22f * t * gh, 18f * t * gh, 30f * t * gh, s)
        // The place and the dates the options ask for, under the header (the information line of the others).
        var infoBottom = headBottom
        if (infoOn) sheet.block { infoBottom = placeLines(p + 2f * s, headBottom + 3f * s, W - 2 * (p + 2f * s), maxOf(11f, 13f * t * minOf(gh, 1.15f)), ter,
            decideW = W - 2 * (p + 2f * s) - (W - baseW), decideSize = maxOf(11f, 13f * t)) }
        val ws = ws ?: return
        // By day the Sun's path today, solid gold as far as the Sun has come. Before sunrise today's path, after
        // sunset tomorrow's, dotted and dim, with no Sun on it.
        val todayRise = ws.day.instant(Prayer.SHURUQ); val todaySet = ws.day.instant(Prayer.MAGHRIB)
        val afterSunset = todaySet != null && r.now.isAfter(todaySet)
        val pathDay = if (afterSunset) r.today.plusDays(1) else r.today
        val rise = at(Prayer.SHURUQ, pathDay)
        val set = at(Prayer.MAGHRIB, pathDay)
        val daytime = todayRise != null && todaySet != null && !r.now.isBefore(todayRise) && !afterSunset
        // The day's prayers under the horizon: short names over times, as large as the width and height allow.
        val list = shown
        val rowX = 10f * s; val rowW = W - 2 * rowX
        val cw = rowW / list.size
        val gr = minOf(1.35f, maxOf(1f, kotlin.math.sqrt(gx * gy)))
        var ns = 11.5f * t * gr; var ts = 13.5f * t * gr
        val nf = list.minOf { q -> minOf(1f, (cw - 4f) / sheet.width(line(run(r.f.prayerNameShort(q, listDate), ns, Weight.REGULAR, sec)))) }
        val tf = list.minOf { q -> minOf(1f, (cw - 4f) / sheet.width(line(*time(at(q), ts, Weight.SEMIBOLD, ink, suffix = false).toTypedArray()))) }
        ns = maxOf(11f, ns * nf); ts = maxOf(11.5f, ts * tf)
        val rowBottom = H - 9f * s
        val rowTop = rowBottom - (ns * 1.1f + 2f * s + ts * 1.05f)
        val x0 = 34f * s; val x1 = W - 34f * s; val yH = rowTop - 9f * s
        // Taller, the arc rises higher, but never past a natural arch (its height at most 0.4 of its width): the sky
        // above it is sky.
        val top = maxOf(infoBottom + 14f * s, yH - (yH - 58f * s) * maxOf(1f, gy), yH - 0.4f * (x1 - x0))
        val u = if (daytime) ((r.now.epochSecond - todayRise!!.epochSecond).toFloat() / (todaySet!!.epochSecond - todayRise.epochSecond)).coerceIn(0f, 1f) else -1f
        // (0.32) In the accent chosen (until 0.31 always gold on a dark or sky background: the accent did nothing here).
        val arc = gold
        // The one curve Minhad draws the Sun's path with ([DayCurve]), its day's part, from horizon to horizon.
        fun xy(f: Float): Pair<Float, Float> { val xx = x0 + (x1 - x0) * f; return xx to (yH - (yH - top) * DayCurve.heightAt(DayCurve.CROSSING + (1 - 2 * DayCurve.CROSSING) * f).toFloat()) }
        fun frac(q: Prayer): Float? {
            val a = rise ?: return null; val b = set ?: return null; val tq = at(q, pathDay) ?: return null
            return ((tq.epochSecond - a.epochSecond).toFloat() / (b.epochSecond - a.epochSecond)).takeIf { it in 0f..1f }
        }
        // (0.33) The Sun's glow lights what is under the words near it: they are judged over it ([glowOver]), a quieter
        // one made as strong as it needs, and where even the text's own colour would not read there, the glow gives way.
        val sun = if (daytime) xy(u) else null
        val glowR = 40f * s
        var glowK = 1f
        // ([peak]: the strongest it is anywhere over the box, for words whose colour cannot be changed any more.)
        fun glowOver(box: RectF, k: Float, peak: Boolean = false): Int {
            val (sx, sy) = sun ?: return 0
            if (box.isEmpty || sx + glowR < box.left || sx - glowR > box.right || sy + glowR < box.top || sy - glowR > box.bottom) return 0
            var sum = 0f; var most = 0f
            for (j in 0 until 6) for (i in 0 until 16) {
                val d = kotlin.math.hypot(box.left + box.width() * (i + 0.5f) / 16 - sx, box.top + box.height() * (j + 0.5f) / 6 - sy) / glowR
                val a = if (d <= 0.4f) 0x55 + (0x22 - 0x55) * (d / 0.4f) else if (d < 1f) 0x22 * (1f - (d - 0.4f) / 0.6f) else 0f
                sum += a; most = maxOf(most, a)
            }
            return (((if (peak) most else sum / 96f) * k).toInt().coerceIn(0, 255) shl 24) or 0x00FFD58C
        }
        // The row's words, each where it will stand: in the arc's order, sunrise's side on the left in every language,
        // as the sky above it is never mirrored (0.35 review: mirrored in Arabic, Isha stood under the sunrise and the
        // marked prayer far from the Sun). Each name and time still reads in its own language.
        sheet.mirror = false
        class Cell(val q: Prayer, val name: Line, val time: Line, val x: Float)
        val cells = list.mapIndexed { i, q ->
            val on = q == marked
            val nc = if (on) looks.accentOnBack else pastColor(sec, q)
            val tc = if (on) looks.accentOnBack else pastColor(ink, q)
            val nl = line(run(r.f.prayerNameShort(q, listDate), ns, if (on) Weight.SEMIBOLD else Weight.REGULAR, nc))
            val tl = line(*time(at(q), if (on) maxOf(ts, 12f) else ts, Weight.SEMIBOLD, tc, suffix = false).toTypedArray())
            Cell(q, fit(nl, cw - 2f, 11f) ?: nl, fit(tl, cw - 2f, 11f) ?: tl, rowX + i * cw)
        }
        fun boxOf(l: Line, x: Float, w: Float, base: Float): RectF {
            val lw = sheet.width(l)
            return WidgetInk.ink(sheet.context, l).apply { offset(sheet.absLeft(x + (w - lw) / 2, lw), base) }
        }
        val nameBase = rowTop + ns * 0.86f; val timeBase = rowTop + ns * 1.1f + 2f * s + ts * 0.86f
        // (What is written already, the header and the place line, in its own colour: the quieter place line is judged in
        // its own, since it cannot be made stronger once drawn.)
        val written = sheet.texts.map { RectF(it.ink) to it.color }
        val rowBoxes = cells.flatMap { listOf(boxOf(it.name, it.x, cw, nameBase), boxOf(it.time, it.x, cw, timeBase)) }
        if (sun != null && !clear) {
            fun dims(b: RectF, c: Int, peak: Boolean) = glowOver(b, glowK, peak).let { v -> (v ushr 24) != 0 && !looks.readsUnder(c, v) }
            while (glowK > 0f && (written.any { (b, c) -> dims(b, c, (c ushr 24) != 0xFF) } || rowBoxes.any { b -> dims(b, ink, false) })) glowK = maxOf(0f, glowK - 0.1f)
        }
        fun over(l: Line, b: RectF): Line {
            if (sun == null || clear) return l
            val c0 = l.runs.first().color
            if ((c0 ushr 24) == 0xFF) return l
            val k0 = (c0 ushr 24) / 255f
            val k = looks.strengthUnder(k0, glowOver(b, glowK))
            return if (k == k0) l else Line(l.runs.map { Run(it.text, it.size, it.weight, alpha(it.color, k / k0), it.gapBefore, it.sep) }, l.rtl)
        }
        // The sky is never mirrored in Arabic (the owner, 18 November 2026): sunrise on the left, sunset on the right.
        sheet.mirror = false
        sheet.block {
            sheet.spot("arc", x0, top - 10f * s, x1 - x0, yH - top + 14f * s)
            sheet.shape(0f, 0f, W, yH + 4f * s) { cv, _ ->
                val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
                pt.color = if (light) 0x40000000 else 0x40FFFFFF; pt.strokeWidth = 1f
                cv.drawLine(14f * s, yH, W - 14f * s, yH, pt)
                val solid = android.graphics.Path(); val dotted = android.graphics.Path()
                for (i in 0..60) { val f = i / 60f; val (xx, yy) = xy(f); val path = if (f <= u) solid else dotted
                    if (path.isEmpty || (f > u && i > 0 && (i - 1) / 60f <= u)) path.moveTo(xx, yy) else path.lineTo(xx, yy) }
                pt.color = if (light) 0x59000000 else 0x59FFFFFF; pt.strokeWidth = 2f * s
                pt.pathEffect = android.graphics.DashPathEffect(floatArrayOf(0.1f, 5f * s), 0f)
                cv.drawPath(dotted, pt); pt.pathEffect = null
                pt.color = arc; pt.strokeWidth = 2.4f * s; if (!solid.isEmpty) cv.drawPath(solid, pt)
                // Dhuhr and Asr where they fall on the arc: filled once passed, a ring before.
                val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                for (q in listOf(Prayer.DHUHR, Prayer.ASR)) {
                    val f = frac(q) ?: continue
                    val (qx, qy) = xy(f)
                    val passed = daytime && f <= u
                    dot.style = android.graphics.Paint.Style.FILL; dot.color = if (passed) arc else if (light) 0xFFFFFFFF.toInt() else 0xFF1B2A4A.toInt()
                    cv.drawCircle(qx, qy, 3.6f * s, dot)
                    dot.style = android.graphics.Paint.Style.STROKE; dot.strokeWidth = 1.6f * s; dot.color = if (passed) arc else if (light) 0x8C000000.toInt() else 0xB3FFFFFF.toInt()
                    cv.drawCircle(qx, qy, 3.6f * s, dot)
                }
                if (daytime) {
                    val (sx, sy) = xy(u)
                    val g = glowK
                    val glow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.RadialGradient(sx, sy, 40f * s, if (g >= 1f) intArrayOf(0x55FFD58C, 0x22FFD58C, 0x00FFD58C)
                            else intArrayOf(((0x55 * g).toInt() shl 24) or 0x00FFD58C, ((0x22 * g).toInt() shl 24) or 0x00FFD58C, 0x00FFD58C), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP) }
                    cv.drawCircle(sx, sy, 40f * s, glow)
                    cv.drawCircle(sx, sy, 8f * s, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = if (light) 0xFFE8A93A.toInt() else 0xFFFFF4DC.toInt() })
                }
            }
            // (0.32) The signs of sunrise and sunset at the horizon's ends follow the Show section's "Icon".
            val iconSz = iconSize(14f * s)
            icon(Prayer.SHURUQ, 14f * s, yH - iconSz - 3f * s, iconSz, sec)
            icon(Prayer.MAGHRIB, W - 14f * s - iconSz, yH - iconSz - 3f * s, iconSz, sec)
        }
        sheet.mirror = false
        sheet.block {
            for ((i, c) in cells.withIndex()) {
                val on = c.q == marked
                sheet.text(over(c.name, rowBoxes[2 * i]), c.x, nameBase, cw, Align.CENTER, if (on) "col_name_marked" else "col_name")
                sheet.text(over(c.time, rowBoxes[2 * i + 1]), c.x, timeBase, cw, Align.CENTER, if (on) "col_time_marked" else "col_time")
            }
        }
        sheet.mirror = true
    }

    /** The date's words: the weekday, the Hijri day, month and year, the Gregorian date, the next occasion. */
    private inner class DateWords {
        val f = r.f
        val today = r.today
        val h = HijriDate.of(today, r.s.hijriAdjust)
        val day = f.number(h.day)
        val month = f.hijriMonth(h.month)
        /** The month's short form (English: "Jum I"; Arabic's names are short already). */
        val monthShort = f.other?.let { f.digits(it.hijriMonth(h.month, short = true)) } ?: if (f.arabic) h.monthNameAr else HIJRI_SHORT[h.month - 1]
        val year = f.digits(h.year.toString()) + (if (f.other != null) " " + f.era else if (f.arabic) " هـ" else " AH")
        // (0.34: capitals in the language's own rules, Turkish "İ"; none in a script without them.)
        val weekday = f.weekday(today).let { if (f.arabic) it else if (f.other != null) (if (f.lang.cased) it.uppercase(f.locale) else it) else it.uppercase() }
        /**
         * "1448 AH · 4 Nov" / "١٤٤٨ هـ، ٤ نوفمبر". (Polish hunt, 15 December 2026) The Arabic was "٤ نوفمبر ١٤٤٨ هـ", read
         * as one date, a Gregorian day and month in a Hijri year; now in the English order, the two apart, with the Arabic
         * comma (a middle dot beside Arabic-Indic digits reads as their zero, "٠").
         */
        val sub = if (f.arabic) "$year، ${f.number(today.dayOfMonth)} ${f.monthName(today.month)}" else "$year · ${f.shortDate(today)}"
        val gregorian = f.shortDate(today)
        val next = WidgetRender.nextOccasion(today, r.s.hijriAdjust)
        val occasion = next?.let { e -> f.event(e.event) }
        val days = next?.let { e -> if (e.daysUntil == 0L) r.ctx.getString(R.string.widget_occasion_today)
            else r.ctx.resources.getQuantityString(R.plurals.widget_in_days, e.daysUntil.toInt(), f.number(e.daysUntil.toInt())) }
        /** "Ramadan in 96 days". */
        val occasionLine = if (occasion == null || days == null) null else if (next!!.daysUntil == 0L) "$occasion · $days"
            else r.ctx.getString(R.string.widget_occasion_in, occasion, if (f.arabic) days else days.replaceFirstChar { it.lowercase() })
    }

    /**
     * Date 2×2: the weekday in gold capitals, the day's number large, the month, year and Gregorian date, the occasion.
     * (0.35) A larger widget's room: the text grows into it (at most 40 %), the occasion stays at the foot.
     */
    fun date2x2() {
        val s = minOf(W / 176f, H / 176f)
        val p = 16f * s
        val inner = W - 2 * p
        val d = DateWords()
        val g = fitGrow(1.4f) { g -> val tk = s * k * g
            2 * p + maxOf(11f, 13f * tk) * 1.05f + 2f * s + 64f * tk * 0.92f + 2f * s + maxOf(12f, 18f * tk) * 1.05f + 2f * s + maxOf(11f, 14f * tk) * 1.05f + maxOf(11f, 13f * tk) * 1.3f <= H &&
                sheet.width(line(run(d.day, 64f * tk, Weight.SEMIBOLD, ink))) <= inner }
        val t = s * k * g
        sheet.block {
            var y = p
            val ws = maxOf(11f, 13f * t)
            fit(line(run(d.weekday, ws, Weight.SEMIBOLD, looks.accentOnBack)), inner, 11f)?.let { sheet.text(it, p, y + ws * 0.86f, inner, al, "weekday") }
            y += ws * 1.05f + 2f * s
            val num = line(run(d.day, 64f * t, Weight.SEMIBOLD, ink))
            sheet.text(num, p, y + 64f * t * 0.76f, inner, al, "day"); y += 64f * t * 0.92f + 2f * s
            val ms = maxOf(12f, 18f * t)
            fit(line(run(d.month, ms, Weight.SEMIBOLD, ink)), inner, 12f)?.let { sheet.text(it, p, y + ms * 0.86f, inner, al, "month") }
            y += ms * 1.05f + 2f * s
            val gs = maxOf(11f, 14f * t)
            fit(line(run(d.sub, gs, Weight.REGULAR, sec)), inner, 11f)?.let { sheet.text(it, p, y + gs * 0.86f, inner, al, "gregorian") }
            y += gs * 1.05f
            val os = maxOf(11f, 13f * t)
            // The occasion at the foot, where there is room under the rest.
            if (d.occasionLine != null && H - p - y >= os * 1.3f)
                fit(line(run(d.occasionLine, os, Weight.REGULAR, ter)), inner, 11f)?.let { sheet.text(it, p, H - p - os * 0.2f, inner, al, "occasion") }
        }
    }

    /**
     * Date 4×1 (360×84), and 4×2 the same enlarged: the day's number large at the start, the month and year over the
     * Gregorian date beside it, the occasion at the end; centred in the height. (0.35) Composed at its own 84 dp (until
     * 0.34 at 96, so it was drawn at 87.5 % even at its own size), and growing into a taller widget's room (at most 60 %).
     */
    fun date4x1() {
        val s = minOf(W / 360f, H / 84f)
        val px = 18f * s
        val d = DateWords()
        val weekdayLine = r.f.weekday(r.today) + r.f.listComma + d.gregorian // (22 Dec 2026) The language's comma: Urdu's is «، » too
        /** The lines at the text scale [t] in a widget [w] wide: chosen words, or null where a chosen one does not fit. */
        class Plan(val num: Line, val numW: Float, val ml: Line?, val gl: Line?, val nl: Line?, val dl: Line?, val occW: Float, val midW: Float)
        fun plan(t: Float, w: Float, month: String? = null, greg: String? = null): Plan {
            val inner = w - 2 * px
            val numSize = minOf(50f * t, (H - 16f * s) / 0.95f)
            val num = line(run(d.day, numSize, Weight.SEMIBOLD, ink))
            val numW = sheet.width(num)
            val ms = maxOf(12f, 18f * t); val gs = maxOf(11f, 14f * t)
            val occN = maxOf(11f, 12f * t); val occD = maxOf(12f, 16f * t)
            val occW = if (d.occasion != null) minOf(inner * 0.32f, maxOf(sheet.width(line(run(d.occasion, occN, Weight.REGULAR, ter))), sheet.width(line(run(d.days!!, occD, Weight.SEMIBOLD, looks.accentOnBack))))) else 0f
            val midW = inner - numW - 14f * s - (if (occW > 0f) occW + 14f * s else 0f)
            val ml = if (month != null) fit(line(run(month, ms, Weight.SEMIBOLD, ink)), midW, 12f)
                else fit(line(run("${d.month} ${d.year}", ms, Weight.SEMIBOLD, ink)), midW, 12f) ?: fit(line(run(d.month, ms, Weight.SEMIBOLD, ink)), midW, 12f)
            // (0.35 bug hunt C6) The weekday as the language writes it (until 0.34 its capitals lower-cased by English
            // rules: Turkish "SALI" came out "Sali", "PAZARTESİ" with a stray dot).
            val gl = if (greg != null) fit(line(run(greg, gs, Weight.REGULAR, sec)), midW, 11f)
                else fit(line(run(weekdayLine, gs, Weight.REGULAR, sec)), midW, 11f) ?: fit(line(run(d.gregorian, gs, Weight.REGULAR, sec)), midW, 11f)
            val nl = if (occW > 0f) fit(line(run(d.occasion!!, occN, Weight.REGULAR, ter)), occW, 11f) else null
            val dl = if (occW > 0f) fit(line(run(d.days!!, occD, Weight.SEMIBOLD, looks.accentOnBack)), occW, 12f) else null
            return Plan(num, numW, ml, gl, nl, dl, occW, midW)
        }
        // (0.35) The words as at the layout's own size, so a larger widget shows the same words, larger.
        val base = plan(s * k * 0.94f, baseW)
        val month = base.ml?.text; val greg = base.gl?.text
        val g = fitGrow(2f) { g -> val tk = s * k * g
            val pl = plan(tk * 0.94f, W, month, greg)
            50f * tk * 0.95f + 16f * s <= H && (maxOf(12f, 18f * tk) + maxOf(11f, 14f * tk)) * 1.1f + 16f * s <= H &&
                linesHeight(listOfNotNull(pl.ml, pl.gl)) + 16f * s <= H && (month == null || pl.ml != null) && (greg == null || pl.gl != null) && (base.nl == null || pl.nl != null) && (base.dl == null || pl.dl != null) }
        if (gy >= 1.2f && date4x1Tall(s, px, month, greg, base.nl?.text, base.dl?.text)) return
        val p = plan(s * k * g * 0.94f, W, month, greg)
        sheet.block {
            val numSize = p.num.maxSize
            sheet.text(p.num, px, H / 2 + numSize * 0.36f, p.numW, Align.START, "day")
            val midX = px + p.numW + 14f * s
            // (0.35) Spaced by their ink (Arabic's month reaches lower and its weekday higher than Latin's).
            val mid = listOfNotNull(p.ml, p.gl)
            var y = (H - linesHeight(mid)) / 2
            for ((i, l) in mid.withIndex()) {
                if (i > 0) y += l.maxSize * 0.2f
                sheet.text(l, midX, y + above(l), p.midW, Align.START, if (l === p.ml) "month" else "gregorian"); y += above(l) + below(l)
            }
            if (p.occW > 0f) {
                val inner = W - 2 * px
                val oh = (p.nl?.maxSize?.times(1.1f) ?: 0f) + (p.dl?.maxSize?.times(1.1f) ?: 0f)
                var oy = (H - oh) / 2
                if (p.nl != null) { sheet.text(p.nl, px + inner - p.occW, oy + p.nl.maxSize * 0.86f, p.occW, Align.END, "occasion"); oy += p.nl.maxSize * 1.1f }
                if (p.dl != null) sheet.text(p.dl, px + inner - p.occW, oy + p.dl.maxSize * 0.86f, p.occW, Align.END, "occasion_days")
            }
        }
    }

    /**
     * (0.35) The Date's banner made taller (a fifth or more): the day's number as tall as the widget at the start, and
     * beside it, one under another, the month and year, the Gregorian date, the occasion and the days to it: the same
     * words as at its own size ([month], [greg] chosen there), filling the height instead of a band over and under.
     */
    private fun date4x1Tall(s: Float, px: Float, month: String?, greg: String?, occasion: String?, days: String?): Boolean {
        val d = DateWords()
        val inner = W - 2 * px
        val pad = 14f * s
        // As tall as the widget, at most two fifths of its width.
        val perDp = sheet.width(line(run(d.day, 100f, Weight.SEMIBOLD, ink))) / 100f
        var numSize = minOf((H - 2 * pad) / 0.74f, inner * 0.4f / perDp)
        fun w(n: Float) = inner - perDp * n - 20f * s
        fun lines(g: Float): List<Pair<Line, String>> {
            val t = s * k * g
            val out = ArrayList<Pair<Line, String>>()
            month?.let { out += line(run(it, maxOf(12f, 18f * t), Weight.SEMIBOLD, ink)) to "month" }
            greg?.let { out += line(run(it, maxOf(11f, 14f * t), Weight.REGULAR, sec)) to "gregorian" }
            occasion?.let { out += line(run(it, maxOf(11f, 12f * t), Weight.REGULAR, ter)) to "occasion" }
            days?.let { out += line(run(it, maxOf(12f, 16f * t), Weight.SEMIBOLD, looks.accentOnBack)) to "occasion_days" }
            return out
        }
        fun height(ls: List<Pair<Line, String>>) = ls.sumOf { (it.first.maxSize * 1.15f).toDouble() }.toFloat() + (if (ls.size > 2) 6f * s else 0f)
        // The words at their smallest must fit beside it: else the number gives way.
        while (numSize > 30f * s && lines(1f).any { fit(it.first, w(numSize), 11f) == null }) numSize -= 2f * s
        // (Too narrow for that: the banner as at its own size.)
        if (lines(1f).any { fit(it.first, w(numSize), 11f) == null } || height(lines(1f)) > H - 2 * pad) return false
        val num = line(run(d.day, numSize, Weight.SEMIBOLD, ink))
        val numW = sheet.width(num)
        val x = px + numW + 20f * s
        val w = inner - numW - 20f * s
        var g = 2f
        while (g > 1f && (height(lines(g)) > H - 2 * pad || lines(g).any { sheet.width(it.first) > w })) g -= 0.05f
        val ls = lines(maxOf(1f, g)).map { (l, role) -> (fit(l, w, 11f) ?: l) to role }
        sheet.block {
            sheet.text(num, px, H / 2 + numSize * 0.36f, numW, Align.START, "day")
            // The date's words at the top and the occasion's at the foot where there is room between them; else together.
            val top = ls.filter { it.second == "month" || it.second == "gregorian" }
            val foot = ls - top.toSet()
            fun hOf(g: List<Pair<Line, String>>) = g.sumOf { (it.first.maxSize * 1.15f).toDouble() }.toFloat()
            val apart = top.isNotEmpty() && foot.isNotEmpty() && H - 2 * pad - height(ls) > 20f * s
            var y = if (apart) pad else (H - height(ls)) / 2
            for ((i, lr) in ls.withIndex()) {
                val (l, role) = lr
                if (i == top.size && top.isNotEmpty()) y = if (apart) H - pad - hOf(foot) else y + 6f * s
                sheet.text(l, x, y + l.maxSize * 0.86f, w, Align.START, role); y += l.maxSize * 1.15f
            }
        }
        return true
    }

    /** Date 2×1 (176×84) and smaller: the day's number beside the month over the year; under 60 dp, one line. (0.35) Growing into a taller widget's room. */
    fun date2x1() {
        val s = minOf(W / 176f, H / 84f)
        val px = 16f * s
        val inner = W - 2 * px
        val d = DateWords()
        // (0.35) The words chosen as at the layout's own size (the full month or its short form, the year with the
        // Gregorian date or alone), so a larger widget shows the same words, larger.
        val num0 = sheet.width(line(run(d.day, minOf(34f * s * k, (baseH - 14f * s) / 0.95f), Weight.SEMIBOLD, ink)))
        val midW0 = baseW - 32f * s - num0 - 12f * s
        val month = if (fit(line(run(d.month, maxOf(13f, 17f * s * k), Weight.SEMIBOLD, ink)), midW0, 13f) != null) d.month else d.monthShort
        val sub = if (fit(line(run(d.sub, maxOf(13f, 13.5f * s * k), Weight.REGULAR, sec)), midW0, 13f) != null) d.sub else d.year
        val g = fitGrow(2f) { g -> val tk = s * k * g; 34f * tk * 0.95f + 14f * s <= H && (maxOf(13f, 17f * tk) + maxOf(13f, 13.5f * tk)) * 1.1f + 14f * s <= H &&
            sheet.width(line(run(d.day, 34f * tk, Weight.SEMIBOLD, ink))) + 12f * s + maxOf(sheet.width(line(run(month, maxOf(13f, 17f * tk), Weight.SEMIBOLD, ink))),
                sheet.width(line(run(sub, maxOf(13f, 13.5f * tk), Weight.REGULAR, sec)))) <= inner }
        val t = s * k * g
        sheet.block {
            if (H < 60f) {
                // The smallest date: the day and the month at 11 dp or more, the short month only where that does not fit.
                val size = minOf(17f, (H - 10f) / 1.2f)
                val room = W - 20f
                val l = fit(line(run("${d.day} ${d.month}", size, Weight.MEDIUM, ink)), room, 11f)
                    ?: fit(line(run("${d.day} ${d.monthShort}", size, Weight.MEDIUM, ink)), room, 11f)
                    ?: line(run(d.day, 14f, Weight.MEDIUM, ink))
                sheet.text(l, 10f, H / 2 + l.maxSize * 0.36f, room, Align.START, "month")
                return@block
            }
            // (0.35) Made taller (a tenth or more): the day's number large at the top, the month and the year at the foot,
            // where that is no smaller than the layout's own.
            val t2 = minOf(s * k * 1.9f, (H - 32f * s) / (40f * 0.95f + 17f * 1.1f + 13.5f * 1.1f + 4f))
            if (gy >= 1.1f && t2 >= s * k * 0.8f) {
                val numSize = 40f * t2
                val num = line(run(d.day, numSize, Weight.SEMIBOLD, ink))
                sheet.text(num, px, 14f * s + numSize * 0.76f, inner, Align.START, "day")
                val ml = fit(line(run(month, maxOf(13f, 17f * t2), Weight.SEMIBOLD, ink)), inner, 13f) ?: line(run(month, 13f, Weight.SEMIBOLD, ink))
                val gl = fit(line(run(sub, maxOf(13f, 13.5f * t2), Weight.REGULAR, sec)), inner, 11f) ?: line(run(sub, 11f, Weight.REGULAR, sec))
                val gy0 = H - 14f * s - gl.maxSize * 0.24f
                sheet.text(gl, px, gy0, inner, Align.START, "gregorian")
                sheet.text(ml, px, gy0 - gl.maxSize * 0.86f - 4f * s - ml.maxSize * 0.24f, inner, Align.START, "month")
                return@block
            }
            // (0.27) The day's number a little smaller than 0.24's 40, so the words beside it keep 13 dp (the widget may
            // be shown somewhat smaller than this, and stays legible: WidgetRender.legibleFrom).
            val numSize = minOf(34f * t, (H - 14f * s) / 0.95f)
            val num = line(run(d.day, numSize, Weight.SEMIBOLD, ink))
            val numW = sheet.width(num)
            val midW = inner - numW - 12f * s
            sheet.text(num, px, H / 2 + numSize * 0.36f, numW, Align.START, "day")
            val ml = fit(line(run(month, maxOf(13f, 17f * t), Weight.SEMIBOLD, ink)), midW, 13f)
            val gl = fit(line(run(sub, maxOf(13f, 13.5f * t), Weight.REGULAR, sec)), midW, 11f)
            val blockH = (ml?.maxSize?.times(1.1f) ?: 0f) + (gl?.maxSize?.times(1.1f) ?: 0f)
            var y = (H - blockH) / 2
            if (ml != null) { sheet.text(ml, px + numW + 12f * s, y + ml.maxSize * 0.86f, midW, Align.START, "month"); y += ml.maxSize * 1.1f }
            if (gl != null) sheet.text(gl, px + numW + 12f * s, y + gl.maxSize * 0.86f, midW, Align.START, "gregorian")
        }
    }

    // =====================================================================================================
    // QIBLA (0.35)
    // =====================================================================================================

    /** The Qibla from the widget's place ([com.noor.prayer.qibla.Qibla]), or null before a place is chosen. */
    private val qibla: com.noor.prayer.qibla.QiblaResult? by lazy { r.ws?.place?.point?.let { com.noor.prayer.qibla.Qibla.from(it) } }

    /**
     * The dial: a ring with a mark every 30° (longer at the four quarters), North at its top marked by a small triangle
     * (never mirrored: North is up in every language), the arc from North clockwise to the Kaaba's direction in the
     * accent, and the Kaaba at its end on the ring. [cx], [cy], [d] in dp, absolute.
     */
    private fun dial(cx: Float, cy: Float, d: Float, q: com.noor.prayer.qibla.QiblaResult?) {
        val accent = looks.accentOnBack
        val trackC = if (light) 0x26000000 else 0x33FFFFFF
        val tickC = if (light) 0x66000000 else 0x80FFFFFF.toInt()
        val was = sheet.mirror
        sheet.mirror = false
        sheet.shape(cx - d / 2, cy - d / 2, d, d, role = "dial") { cv, b ->
            val sw = maxOf(1.5f, d * 0.03f)
            val rad = d / 2 - sw - d * 0.06f
            val ccx = b.centerX(); val ccy = b.centerY()
            val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
            pt.strokeWidth = sw; pt.color = trackC
            cv.drawCircle(ccx, ccy, rad, pt)
            // The marks, inside the ring.
            for (i in 0 until 12) {
                if (i == 0) continue
                val a = Math.toRadians(i * 30.0)
                val major = i % 3 == 0
                val r0 = rad - sw * 1.4f; val r1 = r0 - (if (major) d * 0.075f else d * 0.04f)
                pt.strokeWidth = if (major) maxOf(1.2f, d * 0.016f) else maxOf(1f, d * 0.011f); pt.color = tickC
                cv.drawLine(ccx + r0 * kotlin.math.sin(a).toFloat(), ccy - r0 * kotlin.math.cos(a).toFloat(), ccx + r1 * kotlin.math.sin(a).toFloat(), ccy - r1 * kotlin.math.cos(a).toFloat(), pt)
            }
            // North: a small triangle at the top, pointing up.
            val tri = android.graphics.Path()
            val th = d * 0.085f; val tw = d * 0.075f; val ty = ccy - rad + sw * 1.2f
            tri.moveTo(ccx, ty); tri.lineTo(ccx + tw / 2, ty + th); tri.lineTo(ccx - tw / 2, ty + th); tri.close()
            cv.drawPath(tri, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = accent })
            if (q == null || q.veryClose) return@shape
            // The arc from North to the Kaaba's direction, clockwise.
            val oval = RectF(ccx - rad, ccy - rad, ccx + rad, ccy + rad)
            pt.strokeWidth = sw * 1.25f; pt.color = (accent and 0x00FFFFFF) or 0x8C000000.toInt()
            cv.drawArc(oval, -90f, q.bearingDeg.toFloat(), false, pt)
            // The Kaaba on the ring where the arc ends: a small black cube with its gold band.
            val a = Math.toRadians(q.bearingDeg)
            val kx = ccx + rad * kotlin.math.sin(a).toFloat(); val ky = ccy - rad * kotlin.math.cos(a).toFloat()
            val ks = d * 0.15f
            val box = RectF(kx - ks / 2, ky - ks / 2, kx + ks / 2, ky + ks / 2)
            val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            fill.color = if (light) 0x33000000 else 0x59000000; cv.drawRoundRect(RectF(box).apply { offset(0f, ks * 0.06f); inset(-ks * 0.08f, -ks * 0.08f) }, ks * 0.22f, ks * 0.22f, fill)
            fill.color = 0xFF16161A.toInt(); cv.drawRoundRect(box, ks * 0.16f, ks * 0.16f, fill)
            fill.color = 0xFFD9B45A.toInt(); cv.drawRect(box.left, box.top + ks * 0.24f, box.right, box.top + ks * 0.36f, fill)
            pt.strokeWidth = maxOf(1f, ks * 0.07f); pt.color = if (light) 0x40000000 else 0x8CFFFFFF.toInt()
            cv.drawRoundRect(box, ks * 0.16f, ks * 0.16f, pt)
        }
        sheet.mirror = was
    }

    /** The bearing's words: "258°" and "from North" (in Makkah itself, nothing: the line under the dial says to face the Masjid al-Haram). */
    private fun qiblaWords(q: com.noor.prayer.qibla.QiblaResult): Pair<String, String> =
        if (q.veryClose) "" to "" else r.f.wholeDegrees(q.bearingDeg) to r.ctx.getString(R.string.widget_qibla_from_north)

    /** The line under (or beside) the dial: the distance to the Kaaba, or in Makkah itself, to face the Masjid al-Haram. */
    private fun qiblaFoot(q: com.noor.prayer.qibla.QiblaResult): String =
        if (q.veryClose) r.ctx.getString(R.string.widget_qibla_close) else r.ctx.getString(R.string.qibla_distance, r.f.kilometres(q.distanceKm))

    /**
     * (0.35) Qibla, the dial (176×176): the dial, with the bearing from true North in its middle ("258°", "from North"),
     * and the distance to the Kaaba under it. A home-screen widget has no compass: it says the direction as a bearing
     * from North, which the dial draws, and a tap opens the Qibla page's live compass. Wider than its height's share,
     * the distance stands beside the dial; taller, the dial is as large as the width.
     */
    fun qiblaDial() {
        val q = qibla ?: return
        val s = minOf(W / 176f, H / 176f); val t = s * k
        val p = 12f * s
        val (deg, caption) = qiblaWords(q)
        val dist = qiblaFoot(q)
        val ds0 = maxOf(11f, 13f * t)
        val distH = ds0 * 1.25f + 4f * s
        // Wider than tall: the distance beside the dial where it fits there with the dial at least 70 % of the height.
        val needW = sheet.width(line(run(dist, 14f * t, Weight.MEDIUM, sec)))
        val beside = W - 3 * p - needW >= 0.7f * (H - 2 * p)
        val d = if (beside) minOf(H - 2 * p, W - 3 * p - needW) else minOf(W - 2 * p, H - 2 * p - distH)
        // (Beside: the dial and the distance together in the middle of the width, the room left shared at both ends.)
        // (Beside it, as large as the room beside the dial holds, at most 24 dp: a shorter distance, as Arabic's, larger.)
        val distSize = if (!beside || needW <= 0f) 14f * t else minOf(24f * t, 14f * t * (W - 3 * p - d) / needW * 0.98f)
        val lead = if (beside) maxOf(p, (W - d - p - minOf(W - 3 * p - d, sheet.width(line(run(dist, distSize, Weight.MEDIUM, sec))))) / 2) else p
        val cx = if (beside) lead + d / 2 else W / 2
        val cy = if (beside) H / 2 else p + (H - 2 * p - distH - d) / 2 + d / 2
        val dcx = sheet.absLeft(cx - d / 2, d) + d / 2
        sheet.block { dial(dcx, cy, d, q) }
        // In the dial's middle: the bearing large, "from North" under it.
        val innerW = d * 0.6f
        if (deg.isNotEmpty()) sheet.block {
            val bs = maxOf(12f, d * 0.19f * k)
            val cs = maxOf(11f, d * 0.105f * k)
            val bl = fit(line(run(deg, bs, Weight.SEMIBOLD, ink)), innerW, 12f) ?: line(run(deg, 12f, Weight.SEMIBOLD, ink))
            val cl = fit(line(run(caption, cs, Weight.REGULAR, sec)), innerW, 11f)
            val h = bl.maxSize * 0.76f + (if (cl != null) d * 0.04f + cl.maxSize * 0.76f else 0f)
            var y = cy - h / 2
            sheet.text(bl, cx - innerW / 2, y + bl.maxSize * 0.76f, innerW, Align.CENTER, "qibla_bearing"); y += bl.maxSize * 0.76f + d * 0.04f
            if (cl != null) sheet.text(cl, cx - innerW / 2, y + cl.maxSize * 0.76f, innerW, Align.CENTER, "qibla_caption")
        }
        // The distance under the dial, or beside it.
        sheet.block {
            if (beside) {
                val x = lead + d + p
                val w = W - x - p
                val dl = fit(line(run(dist, distSize, Weight.MEDIUM, sec)), w, 11f) ?: line(run(dist, 11f, Weight.MEDIUM, sec))
                sheet.text(dl, x, H / 2 + dl.maxSize * 0.36f, w, Align.START, "qibla_distance")
            } else {
                val dl = fit(line(run(dist, ds0, Weight.MEDIUM, sec)), W - 2 * p, 11f) ?: line(run(dist, 11f, Weight.MEDIUM, sec))
                sheet.text(dl, p, H - p - ds0 * 0.25f, W - 2 * p, Align.CENTER, "qibla_distance")
            }
        }
    }

    /**
     * (0.35) Qibla, the banner (360×84): the dial at the start, the bearing large and "from North" beside it, the distance
     * under them; taller, all of it grows into the room.
     */
    fun qiblaBanner() {
        val q = qibla ?: return
        val s = minOf(W / 360f, H / 84f)
        val p = 10f * s
        val (deg, caption) = qiblaWords(q)
        val dist = qiblaFoot(q)
        val d = H - 2 * p
        val dcx = sheet.absLeft(14f * s, d) + d / 2
        sheet.block { dial(dcx, H / 2, d, q) }
        val x = 14f * s + d + 16f * s
        val w = W - x - 18f * s
        // (Taller, the words grow with the dial, as far as the height holds them and the line beside the dial its width.)
        val g = fitGrow(2.2f) { g -> (30f * g + 14f * g * 1.1f) * s * k + 4f * s <= H - 2 * p &&
            (deg.isEmpty() || sheet.width(Line(listOf(run(deg, 30f * s * k * g, Weight.SEMIBOLD, ink), Run(caption, 14f * s * k * g, Weight.REGULAR, sec, 8f * s)), rtl)) <= w) &&
            sheet.width(line(run(dist, 14f * s * k * g, Weight.MEDIUM, sec))) <= w }
        val t = s * k * g
        sheet.block {
            val first = if (deg.isEmpty()) null else fit(Line(listOf(run(deg, 30f * t, Weight.SEMIBOLD, ink), Run(caption, 14f * t, Weight.REGULAR, sec, 8f * s)), rtl), w, 11f)
                ?: fit(line(run(deg, 30f * t, Weight.SEMIBOLD, ink)), w, 12f)
            val dl = fit(line(run(dist, maxOf(11f, 14f * t), Weight.MEDIUM, sec)), w, 11f) ?: line(run(dist, 11f, Weight.MEDIUM, sec))
            val fh = first?.let { it.maxSize * 0.95f + 4f * s } ?: 0f
            val y = (H - fh - dl.maxSize * 1.05f) / 2
            if (first != null) sheet.text(first, x, y + first.maxSize * 0.86f, w, Align.START, "qibla_bearing")
            sheet.text(dl, x, y + fh + dl.maxSize * 0.86f, w, Align.START, "qibla_distance")
        }
    }
}

/** Measuring text in the other language, to choose the same lines in both. */
internal object Formatter2 {
    fun width(sheet: Sheet, text: String?, size: Float, rtl: Boolean): Float =
        if (text == null) 0f else sheet.width(Line(listOf(Run(text, size, Weight.REGULAR, 0)), rtl))
}
