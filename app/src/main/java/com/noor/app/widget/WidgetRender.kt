package com.noor.app.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.Numerals
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicCalendar
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Everything one widget is built from at one moment (0.23): the app's settings, language and digits, what the home
 * screen says now ([c]), the day's times ([ws]), the widget's size in dp and its options and colours.
 */
internal class WidgetCtx(
    val kind: WidgetKind,
    val ctx: Context,
    val app: Context,
    val s: AppSettings,
    val f: Formatter,
    val rtl: Boolean,
    val c: StatusNotification.Content?,
    val now: Instant,
    val mode: Widgets.CountMode,
    val ws: WidgetScene?,
    val zone: ZoneId,
    val wDp: Int,
    val hDp: Int,
    val o: WidgetOptions,
    val pal: WidgetPalette,
    /** (0.32) The app's own "time since the Adhan" (Settings), whatever this widget chose. */
    val appElapsed: Boolean = s.elapsedAfterPrayer,
) {
    /** (0.32) The same widget with other options (to know what they would draw). */
    fun with(o: WidgetOptions) = WidgetCtx(kind, ctx, app, s, f, rtl, c, now, mode, ws, zone, wDp, hDp, o, WidgetPalette.of(ctx, o), appElapsed)

    val density: Float = app.resources.displayMetrics.density
    /** The text's scale: the widget's text size over the system's font size (up to 1.3; the layouts fit at 1.3). */
    val k: Float = o.textScaleFactor * ctx.resources.configuration.fontScale.coerceIn(0.85f, 1.3f)
    val today: LocalDate get() = now.atZone(zone).toLocalDate()
    /** A line's height over its text size: Arabic's system font stands taller than Latin's. */
    /**
     * A line's height over its text size, for deciding what fits: the taller script's (Arabic's), in both languages, so
     * an English and an Arabic widget of one size show the same lines (the owner: the same content in both).
     */
    val lineK: Float get() = if (s.numerals == com.noor.app.data.Numerals.ARABIC_INDIC) 1.65f else 1.5f

    /** The same words in the app's other language (to size and choose text alike in both). */
    val other: Formatter get() = Formatter(!f.arabic, s.numerals, s.timeFormat)

    /** The prayer counted to or from, in the app's language (as [prayer]). */
    fun name0(): String = prayer

    /** The prayer counted to or from, named in the other language. */
    val otherPrayer: String get() {
        val c = c ?: return ""
        val p = c.event ?: return c.prayer
        return if (o.jumuah) other.prayerName(p, c.eventDate ?: today) else other.prayerName(p)
    }

    /** The prayer counted to or from, named with Jumu'ah on Fridays when the widget's option says so. */
    val prayer: String get() {
        val c = c ?: return ""
        val p = c.event ?: return c.prayer
        return if (o.jumuah) f.prayerName(p, c.eventDate ?: today) else f.prayerName(p)
    }

    /** The prayer counted to or from, when it is one of today's (its mark in rows and grids). */
    val marked: Prayer? get() = c?.takeIf { it.countAt.atZone(zone).toLocalDate() == today }?.event

    /** 0..1 from the last prayer to the next. */
    val progress: Float get() = ws?.state?.progress ?: 0f

    fun name(p: Prayer): String = if (o.jumuah) f.prayerName(p, today) else f.prayerName(p)
}

/** What a full update built for one widget (0.24: the countdown's scale, for the tests and the seconds wheel). */
internal class Built(val countScale: Float, val design: Design) {
    /** The seconds wheel's scale (of its 40 dp). */
    val secondsScale: Float get() = countScale * (design.count?.secondsScale ?: 1f)
    /** The countdown picture handed over with it (Android 12 and later), or null. */
    var countSpec: CountPicture.Spec? = null
}

/**
 * The widgets' builders (0.24): each widget is composed for its size ([WidgetDesigns]), drawn as pictures in IBM Plex
 * ([Sheet]) over a full-bleed background ([WidgetBack]), and handed to the home screen in one layout
 * (res/layout/widget_v3.xml): each picture placed by its padding, the live countdown (its picture and the seconds
 * wheel) by its slot's.
 */
internal object WidgetRender {
    val BLOCKS = intArrayOf(R.id.widget_block_0, R.id.widget_block_1, R.id.widget_block_2, R.id.widget_block_3, R.id.widget_block_4,
        R.id.widget_block_5, R.id.widget_block_6, R.id.widget_block_7, R.id.widget_block_8, R.id.widget_block_9, R.id.widget_block_10,
        R.id.widget_block_11, R.id.widget_block_12, R.id.widget_block_13)

    /**
     * (0.27) The layout a widget of [kind] takes when none was chosen, from the size it was placed at ([wDp]×[hDp]): the
     * one 0.24 drew at that size (the size class whose composition comes out largest, a taller one when it is nearly as
     * large). Saved with the widget's options at its first update ([Widgets]), so it never changes when it is resized.
     */
    fun autoLayout(kind: WidgetKind, wDp: Int, hDp: Int): WidgetLayout {
        val wide = wDp >= 250
        val baseW = if (wide) 360f else 176f
        fun scale(baseH: Float) = minOf(wDp / baseW, hDp / baseH)
        val rows = when {
            scale(176f) < 0.9f * scale(84f) -> 1
            scale(372f) < 0.9f * scale(176f) -> 2
            else -> 4
        }
        val usual = when (kind) {
            // A 1-row widget under 300 dp wide reads best as the 2×1 than as a squeezed 4×1.
            WidgetKind.NEXT -> when (rows) { 1 -> if (wDp >= 300) WidgetLayout.BANNER else WidgetLayout.COMPACT; 2 -> if (wide) WidgetLayout.WIDE else WidgetLayout.SQUARE
                else -> if (wide) WidgetLayout.TALL else WidgetLayout.SQUARE }
            WidgetKind.TODAY -> when (rows) { 1 -> if (wide) WidgetLayout.ROW else WidgetLayout.COMPACT; 2 -> if (wide) WidgetLayout.COLUMNS else WidgetLayout.LIST
                else -> if (wide) WidgetLayout.FULL else WidgetLayout.LIST }
            WidgetKind.STRIP -> if (rows == 1 || wide) WidgetLayout.ROW else WidgetLayout.LIST
            WidgetKind.RING -> WidgetLayout.RING
            WidgetKind.SKY -> if (wide && rows >= 2) WidgetLayout.ARC else if (rows == 1) (if (wide) WidgetLayout.BANNER else WidgetLayout.COMPACT) else WidgetLayout.SQUARE
            WidgetKind.DATE -> when { rows == 1 -> if (wide) WidgetLayout.BANNER else WidgetLayout.COMPACT; wide && rows == 2 -> WidgetLayout.BANNER; else -> WidgetLayout.SQUARE }
        }
        // Where that one would be scaled so small that its text would not read, the one that reads largest.
        fun s(l: WidgetLayout) = minOf(wDp.toFloat() / l.baseW, hDp.toFloat() / l.baseH)
        if (s(usual) >= legibleFrom(kind, usual)) return usual
        return kind.layouts.filter { s(it) >= legibleFrom(kind, it) }.maxByOrNull { s(it) }
            ?: kind.layouts.maxByOrNull { s(it) / legibleFrom(kind, it) }!!
    }

    /**
     * (0.27) The smallest scale at which [layout] of [kind] reads: its smallest text (at its base size, in English and
     * Arabic, as WidgetScaleTest reports it) no smaller than 11 dp. The kinds' smallest sizes (res/xml) keep to it.
     */
    fun legibleFrom(kind: WidgetKind, layout: WidgetLayout): Float = 11f / when (layout) {
        WidgetLayout.COMPACT -> if (kind == WidgetKind.DATE) 13f else 17f
        WidgetLayout.SQUARE -> if (kind == WidgetKind.DATE) 11.8f else 22f
        WidgetLayout.BANNER -> if (kind == WidgetKind.DATE) 11f else 17f
        WidgetLayout.WIDE -> 12f
        WidgetLayout.TALL -> 15f
        WidgetLayout.LIST -> 14.5f
        WidgetLayout.ROW -> 12.8f
        WidgetLayout.COLUMNS -> 12.5f
        WidgetLayout.FULL -> 19f
        WidgetLayout.RING -> 14f
        WidgetLayout.ARC -> 13f
        WidgetLayout.AUTO -> 17f
    }

    /** The layout [r] is drawn in: its own, or (none chosen yet, or one its kind does not have) the one for its size. */
    fun layoutOf(r: WidgetCtx): WidgetLayout = r.o.layout.takeIf { it != WidgetLayout.AUTO && it in r.kind.layouts } ?: autoLayout(r.kind, r.wDp, r.hDp)

    /**
     * The design of [r]: (0.27) its layout composed at the layout's base size and shown at the widget's size, as large
     * as fits (scale min(w / base w, h / base h)) and centred, over a background that fills the whole widget. So a
     * widget is the same at every size (the owner: "No matter how I resize it ... it should remain the same"): the same
     * things in the same places, only larger or smaller; its pictures are drawn at the scale they are shown at.
     */
    fun design(r: WidgetCtx): Design {
        val layout = layoutOf(r)
        val bw = layout.baseW.toFloat(); val bh = layout.baseH.toFloat()
        val w = r.wDp.toFloat(); val h = r.hDp.toFloat()
        val s = minOf(w / bw, h / bh)
        // Centred, on whole pixels.
        fun px(v: Float) = Math.round(v * r.density) / r.density
        val ox = px((w - bw * s) / 2); val oy = px((h - bh * s) / 2)
        val (sheet, d) = compose(r, layout, s)
        val composed = sheet.design(null).also { it.looks = d.looks; it.layout = layout; it.factsOf = { facts(r, layout, d, s) } }
        return composed.placed(w, h, s, ox, oy, WidgetBack.draw(r, w, h, d.looks.opacity), r.app, { leading(r) }, d.secondsShown)
    }

    /** [r]'s composition in [layout] at its base size, to be shown at [s] times it. */
    private fun compose(r: WidgetCtx, layout: WidgetLayout, s: Float): Pair<Sheet, WidgetDesigns> {
        val sheet = Sheet(r.ctx, layout.baseW.toFloat(), layout.baseH.toFloat(), r.rtl, r.density * s)
        val minK = minOf(1f, legibleFrom(r.kind, layout) / s)
        val d = WidgetDesigns(r, sheet, minK = minK)
        when (layout) {
            WidgetLayout.COMPACT -> if (r.kind == WidgetKind.DATE) d.date2x1() else d.next2x1()
            WidgetLayout.SQUARE -> if (r.kind == WidgetKind.DATE) d.date2x2() else d.next2x2()
            WidgetLayout.BANNER -> if (r.kind == WidgetKind.DATE) d.date4x1() else d.next4x1()
            WidgetLayout.WIDE -> d.next4x2()
            WidgetLayout.TALL -> d.nextTall()
            WidgetLayout.LIST -> d.today2x2()
            WidgetLayout.ROW -> d.strip4x1()
            WidgetLayout.COLUMNS -> d.today4x2()
            WidgetLayout.FULL -> d.today4x4()
            WidgetLayout.RING -> d.ring2x2()
            WidgetLayout.ARC -> d.sky4x2()
            WidgetLayout.AUTO -> d.next2x1()
        }
        return sheet to d
    }

    /**
     * (0.32) What the editor needs to know of [r] as drawn in [layout] by [d], shown at [s] ([WidgetOffers]). Worked
     * out only when asked (the editor, the tests), never for the home screen. The text sizes it honours are found by
     * composing it at them: under the smallest the text would go under 11 dp and stays as at it; over the largest it has
     * no room to grow and stays as at it.
     */
    private fun facts(r: WidgetCtx, layout: WidgetLayout, d: WidgetDesigns, s: Float): WidgetFacts {
        val sigs = HashMap<Int, List<Any?>>()
        fun sig(v: Int) = sigs.getOrPut(v) {
            val (sheet, _) = compose(r.with(r.o.copy(textScale = v)), layout, s)
            val c = sheet.design(null)
            c.drawn.map { listOf(it.role, it.text, Math.round(it.size * 20), Math.round(it.ink.left * 4), Math.round(it.ink.top * 4), Math.round(it.ink.right * 4)) } +
                listOf(c.count?.let { listOf(Math.round(it.scale * 400), Math.round(it.left * 4), Math.round(it.top * 4)) }) + c.blocks.map { listOf(it.rect.width(), it.rect.height()) }
        }
        val steps = (80..130 step 5).toList()
        var textMin = 80
        for (v in steps.drop(1)) { if (sig(v) == sig(80)) textMin = v else break }
        var textMax = 130
        for (v in steps.reversed().drop(1)) { if (v <= textMin) break; if (sig(v) == sig(130)) textMax = v else break }
        val accents = listOf(WidgetAccent.GOLD, WidgetAccent.TEAL, WidgetAccent.ROSE, WidgetAccent.BLUE, WidgetAccent.WHITE)
        val all = accents.map { WidgetLooks.of(r.with(r.o.copy(accent = it))) }
        val parts = WidgetOffers.parts(r.kind, layout)
        val l = d.looks
        val shown = (WidgetOffers.Part.BAR in parts && r.o.showBar) || WidgetOffers.Part.RING in parts || WidgetOffers.Part.ARC in parts ||
            (WidgetOffers.Part.ICON in parts && WidgetOffers.iconsShown(r.o) && r.o.icons == IconStyle.MONO) ||
            (WidgetOffers.Part.LIST in parts && r.o.highlight == HighlightStyle.FILLED && l.markOnCapsule == l.accent) ||
            (WidgetOffers.Part.LIST in parts && r.o.highlight == HighlightStyle.COLOR && l.accentOnBack == l.accent) ||
            (WidgetOffers.Part.DATE_ACCENT in parts && l.accentOnBack == l.accent)
        return WidgetFacts(layout, rtl = r.rtl, h12 = r.s.timeFormat == com.noor.app.data.TimeFormat.H12, appElapsed = r.appElapsed,
            wheel = r.mode == Widgets.CountMode.WHEEL, minOpacity = WidgetLooks.of(r.with(r.o.copy(opacity = 20))).opacity,
            textMin = textMin, textMax = textMax, datesCut = d.datesCut,
            markAccent = all.any { it.markOnCapsule == it.accent && it.accent != it.ink }, backAccent = all.any { it.accentOnBack == it.accent && it.accent != it.ink }, accentShown = shown)
    }

    /** Builds the widget at its size; [built] receives what was drawn. */
    fun build(r: WidgetCtx, built: (Built) -> Unit = {}): RemoteViews {
        val design = design(r)
        val v = views(r, design)
        built(Built(design.count?.scale ?: 0f, design).also { it.countSpec = if (design.count != null) Widgets.lastCount else null })
        return v
    }

    fun views(r: WidgetCtx, design: Design): RemoteViews {
        val v = RemoteViews(r.app.packageName, R.layout.widget_v3)
        val d = r.density
        if (design.back != null) v.setImageViewBitmap(R.id.widget_bg, design.back) else v.setViewVisibility(R.id.widget_bg, View.GONE)
        fun px(dp: Float) = (dp * d + 0.5f).toInt()
        for ((i, id) in BLOCKS.withIndex()) {
            val b = design.blocks.getOrNull(i)
            if (b == null) { v.setViewVisibility(id, View.GONE); continue }
            v.setViewVisibility(id, View.VISIBLE)
            v.setImageViewBitmap(id, b.bitmap)
            v.setViewPadding(id, px(b.rect.left), px(b.rect.top), px(design.wDp - b.rect.right), px(design.hDp - b.rect.bottom))
        }
        val spot = design.count
        if (spot != null) {
            v.setViewVisibility(R.id.widget_count_slot, View.VISIBLE)
            v.setViewPadding(R.id.widget_count_slot, px(spot.left), px(spot.top), 0, 0)
            liveCount(v, r, spot.scale, design.looks?.ink ?: WidgetLooks.of(r).ink, spot.secondsScale)
        } else v.setViewVisibility(R.id.widget_count_slot, View.GONE)
        v.setOnClickPendingIntent(android.R.id.background, Widgets.open(r.app, r.o.tap))
        describe(v, r)
        return v
    }

    /** Before a place is chosen: an invitation to open Minhad. */
    fun message(r: WidgetCtx): RemoteViews {
        val sheet = Sheet(r.ctx, r.wDp.toFloat(), r.hDp.toFloat(), r.rtl, r.density)
        val d = WidgetDesigns(r, sheet)
        val text = r.ctx.getString(R.string.widget_choose_place)
        val w = r.wDp - 32f
        val l = d.fit(d.line(d.run(text, 15f, WidgetInk.Weight.MEDIUM, d.ink)), w, 10f) ?: d.line(d.run(text, 10f, WidgetInk.Weight.MEDIUM, d.ink))
        sheet.block { sheet.text(l, 16f, r.hDp / 2f + l.maxSize * 0.36f, w, Sheet.Align.CENTER, "message") }
        val v = views(r, sheet.design(WidgetBack.draw(r, r.wDp.toFloat(), r.hDp.toFloat())))
        v.setOnClickPendingIntent(android.R.id.background, Widgets.open(r.app, WidgetTap.HOME))
        return v
    }

    /** What a screen reader says for the widget: the prayer, its time and the time left or since. */
    private fun describe(v: RemoteViews, r: WidgetCtx) {
        val c = r.c ?: return
        val d = if (c.elapsed) Duration.between(c.countAt, r.now) else Duration.between(r.now, c.countAt)
        val (h, m) = (maxOf(0L, d.seconds) / 60).let { it / 60 to it % 60 }
        val span = if (h > 0) r.ctx.getString(R.string.hours_minutes, r.f.number(h.toInt()), r.f.number(m.toInt()))
            else r.ctx.getString(R.string.minutes_only, r.f.number(m.toInt()))
        v.setContentDescription(android.R.id.background, r.ctx.getString(if (c.elapsed) R.string.widget_cd_after else R.string.widget_cd_before, r.prayer, c.time, span))
    }

    /** "−1:23" / "+13", the countdown before its seconds; with the seconds off, "−1:23" / "+0:13". */
    internal fun leading(r: WidgetCtx): String {
        val c = r.c ?: return ""
        return if (r.o.seconds && r.mode == Widgets.CountMode.WHEEL) Widgets.leading(c, r.now, r.f) else Widgets.minuteCountdown(c, r.now, r.f)
    }

    /**
     * The live countdown (0.9.14; 0.24 in Plex Medium, the seconds at 62 %): "−1:23" a picture drawn for each minute,
     * the seconds a wheel of Minhad's digits that Android's AnalogClock turns as its second hand, seen through a window
     * ([Widgets.wheelFor]); the clock made smaller or larger to draw the wheel at [scale]. Android 12 and later.
     */
    fun liveCount(v: RemoteViews, r: WidgetCtx, scale: Float, ink: Int, secondsScale: Float = 1f) {
        val c = r.c ?: return
        val quiet = (ink and 0x00FFFFFF) or ((((ink ushr 24) * 0.62f).toInt()) shl 24)
        val seconds = r.o.seconds
        val spec = CountPicture.Spec(leading(r), scale, ink, quiet, shadow = false, colon = seconds, secondsScale = secondsScale)
        Widgets.lastCount = spec
        v.setImageViewBitmap(R.id.widget_count_main, CountPicture.draw(r.app, spec))
        v.setViewVisibility(R.id.widget_count_window, if (seconds) View.VISIBLE else View.GONE)
        if (!seconds) return
        val res = r.app.resources; val d = r.density
        val w = Widgets.wheelFor(c, r.s.numerals == Numerals.ARABIC_INDIC)
        v.setIcon(R.id.widget_count_wheel, "setSecondHand", Icon.createWithResource(r.app, w.drawable))
        v.setString(R.id.widget_count_wheel, "setTimeZone", w.zone)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            // The wheel at its own scale, its window lowered so its digits stand on the minutes' baseline.
            val ws = scale * secondsScale
            v.setViewLayoutWidth(R.id.widget_count_window, res.getDimension(if (r.s.numerals == Numerals.ARABIC_INDIC) R.dimen.noor_count_window_arabic else R.dimen.noor_count_window_latin) * ws / d, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(R.id.widget_count_window, res.getDimension(R.dimen.noor_count_height) * ws / d, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutMargin(R.id.widget_count_window, RemoteViews.MARGIN_TOP, CountPicture.ascentDp(r.app, scale) - CountPicture.ascentDp(r.app, ws), TypedValue.COMPLEX_UNIT_DIP)
            val wheel = res.getDimension(R.dimen.noor_count_wheel) * ws / d
            v.setViewLayoutWidth(R.id.widget_count_wheel, wheel, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(R.id.widget_count_wheel, wheel, TypedValue.COMPLEX_UNIT_DIP)
            v.setColorStateList(R.id.widget_count_wheel, "setSecondHandTintList", ColorStateList.valueOf(quiet))
        }
    }

    /**
     * Where the times are for, as the app names the place: the area (a district or neighbourhood, or the chosen city)
     * and the city or region it is in ("Madinat Al Mataar" and "Dubai"), in the app's language only (no English city
     * beside an Arabic area). The country is left out; where the app writes one it is under its rule (Israel as
     * Palestine).
     */
    internal fun placeParts(r: WidgetCtx, arabic: Boolean = r.f.arabic): Pair<String?, String?> {
        if (!r.o.place) return null to null
        val p = r.ws?.place
        val area = (if (arabic == r.f.arabic) r.c?.place else if (arabic) p?.nameAr ?: p?.nameEn else p?.nameEn)?.let { StatusNotification.shortPlace(it) }
        val context = if (arabic) p?.contextAr else p?.contextEn
        val city = context?.split(',', '\u060C')?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && it != area }
        return area to city
    }

    /**
     * The occasion to count down to: the next of the year's (Ramadan, the Eids, Arafah, Ashura, the new year), or the
     * White Days when they are under way or two days away at most (they come every month, and would otherwise always
     * hide the others).
     */
    internal fun nextOccasion(today: LocalDate, adjust: Int): com.noor.prayer.calendar.UpcomingEvent? {
        val all = IslamicCalendar.upcoming(today, adjust)
        val white = all.firstOrNull { it.event == com.noor.prayer.calendar.IslamicEvent.WHITE_DAYS }?.takeIf { it.daysUntil <= 2 }
        return white ?: all.firstOrNull { it.event != com.noor.prayer.calendar.IslamicEvent.WHITE_DAYS }
    }

}
