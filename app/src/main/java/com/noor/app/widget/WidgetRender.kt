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
import com.noor.app.ui.qibla.wholeDegrees
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.geo.dayIn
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
    val today: LocalDate get() = now.dayIn(zone)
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
        return other.prayerName(p, c.eventDate ?: today)
    }

    /** The prayer counted to or from, named with Jumu'ah on Fridays, as the app names it (0.33: always; no longer an option). */
    val prayer: String get() {
        val c = c ?: return ""
        val p = c.event ?: return c.prayer
        return f.prayerName(p, c.eventDate ?: today)
    }

    /** The prayer counted to or from, when it is one of today's (its mark in rows and grids). */
    val marked: Prayer? get() = c?.takeIf { it.countAt.dayIn(zone) == today }?.event

    /** 0..1 from the last prayer to the next. */
    val progress: Float get() = ws?.state?.progress ?: 0f

    fun name(p: Prayer): String = f.prayerName(p, today)
}

/**
 * (0.33) A fingerprint of everything a widget's views are given: each picture's pixels and where it is placed, the
 * countdown's picture, wheel and sizes, what a tap opens, what a screen reader says. Two widgets with the same
 * fingerprint are handed the same views, so the second need not be handed to the home screen at all ([Widgets.push]).
 * (Two checksums of the same bytes, 64 bits together: a chance match is one in millions of millions.)
 */
internal class Fingerprint {
    private val crc = java.util.zip.CRC32()
    private val adler = java.util.zip.Adler32()
    private var buffer = ByteArray(0)
    private val four = ByteArray(4)

    fun add(v: Int): Fingerprint {
        four[0] = (v ushr 24).toByte(); four[1] = (v ushr 16).toByte(); four[2] = (v ushr 8).toByte(); four[3] = v.toByte()
        crc.update(four, 0, 4); adler.update(four, 0, 4)
        return this
    }
    fun add(v: Float): Fingerprint = add(v.toRawBits())
    fun add(v: Boolean): Fingerprint = add(if (v) 1 else 0)
    fun add(s: CharSequence?): Fingerprint {
        if (s == null) return add(-1)
        val b = s.toString().toByteArray(Charsets.UTF_8)
        add(b.size); crc.update(b, 0, b.size); adler.update(b, 0, b.size)
        return this
    }
    /** A picture: its size and every pixel. */
    fun add(b: android.graphics.Bitmap?): Fingerprint {
        if (b == null) return add(-2)
        add(b.width); add(b.height)
        val n = b.byteCount
        if (buffer.size < n) buffer = ByteArray(n)
        b.copyPixelsToBuffer(java.nio.ByteBuffer.wrap(buffer, 0, n))
        crc.update(buffer, 0, n); adler.update(buffer, 0, n)
        return this
    }
    val value: Long get() = (crc.value shl 32) xor adler.value
}

/** What a full update built for one widget (0.24: the countdown's scale, for the tests and the seconds wheel). */
internal class Built(val countScale: Float, val design: Design, /** (0.35) What it counts to or from (its own options' content). */ val content: StatusNotification.Content? = null) {
    /** The seconds wheel's scale (of its 40 dp). */
    val secondsScale: Float get() = countScale * (design.count?.secondsScale ?: 1f)
    /** The countdown picture handed over with it (Android 12 and later), or null. */
    var countSpec: CountPicture.Spec? = null
    /** (0.35) Its picture (shared by the sizes that show the same countdown), counted with the others' bytes. */
    var countPicture: android.graphics.Bitmap? = null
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
        val first = largestLayout(kind, wDp, hDp)
        // (25 December 2026) Today's prayers shows the day as long as one of the arrangements that do is legible, the largest of
        // them; Compact, the one that does not, only below that. (At 4×2 on a home screen of five columns, 303×272 dp, the
        // columns do not read, and Compact always read largest: the widget showed the next prayer alone.)
        if (kind != WidgetKind.TODAY || first != WidgetLayout.COMPACT) return first
        fun s(l: WidgetLayout) = minOf(wDp.toFloat() / l.baseW, hDp.toFloat() / l.baseH)
        return kind.layouts.filter { it != WidgetLayout.COMPACT && s(it) >= legibleFrom(kind, it) }.maxByOrNull { s(it) } ?: first
    }

    /** The choice of [autoLayout] until 25 December 2026 (what a widget placed before has): the usual one where it reads, else the largest. */
    fun largestLayout(kind: WidgetKind, wDp: Int, hDp: Int): WidgetLayout {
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
            WidgetKind.QIBLA -> if (rows == 1 && wide) WidgetLayout.BANNER else WidgetLayout.DIAL
            // (0.36 glance) The Weather widget.
            WidgetKind.WEATHER -> if (rows == 1) (if (wDp >= 300) WidgetLayout.BANNER else WidgetLayout.COMPACT) else if (wide) WidgetLayout.WIDE else WidgetLayout.SQUARE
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
    fun legibleFrom(kind: WidgetKind, layout: WidgetLayout): Float = if (kind == WidgetKind.WEATHER) 11f / WeatherWidgets.smallest(layout) /* (0.36 glance) */ else 11f / when (layout) {
        WidgetLayout.COMPACT -> if (kind == WidgetKind.DATE) 13f else 17f
        WidgetLayout.SQUARE -> if (kind == WidgetKind.DATE) 11.8f else 22f
        WidgetLayout.BANNER -> if (kind == WidgetKind.DATE) 11f else if (kind == WidgetKind.QIBLA) 13f else 17f
        WidgetLayout.WIDE -> 12f
        WidgetLayout.TALL -> 15f
        WidgetLayout.LIST -> 14.5f
        WidgetLayout.ROW -> 12.8f
        WidgetLayout.COLUMNS -> 12.5f
        WidgetLayout.FULL -> 19f
        WidgetLayout.RING -> 14f
        WidgetLayout.ARC -> 13f
        WidgetLayout.DIAL -> 13f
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
    fun design(r: WidgetCtx, composed: Composed? = null): Design {
        val layout = layoutOf(r)
        val w = r.wDp.toFloat(); val h = r.hDp.toFloat()
        val (s, sw, sh) = surface(layout, w, h)
        // Centred, on whole pixels (the surface fills the widget, but where it is stretched past [STRETCH]).
        fun px(v: Float) = Math.round(v * r.density) / r.density
        val ox = px((w - sw * s) / 2); val oy = px((h - sh * s) / 2)
        // (0.33) The same layout at the same scale and proportions for another of the widget's sizes: composed once, its
        // pictures the same objects, which the home screen then holds once.
        val key = Key(layout, s.toRawBits(), Math.round(sw * 4), Math.round(sh * 4))
        val (sheet, d) = composed?.let { c -> c.kept.getOrPut(key) { compose(r, layout, s, sw, sh) } } ?: compose(r, layout, s, sw, sh)
        val made = sheet.design(null).also { it.looks = d.looks; it.layout = layout; it.factsOf = { facts(r, layout, d, s, sw, sh) } }
        // (0.35) The background, too, once per size (the sizes a few dp smaller share their size's: [Widgets.viewsFor]).
        val back = composed?.backs?.getOrPut(Triple(r.wDp, r.hDp, d.looks.opacity)) { WidgetBack.draw(r, w, h, d.looks.opacity) } ?: WidgetBack.draw(r, w, h, d.looks.opacity)
        return made.placed(w, h, s, ox, oy, back, r.app, { leading(r) }, d.secondsShown)
    }

    /**
     * (0.35) The surface [layout] is composed on in a widget of [w]×[h] dp: the scale [Triple.first] is the one 0.27 showed
     * it at (as large as its base size fits, min(w / base w, h / base h)), and the surface is the widget's own proportions
     * at that scale ((w / s)×(h / s) dp: its base size in one direction and more in the other), so the layout spreads and
     * grows into the whole widget instead of leaving empty bands at its sides (the owner, 7 December 2026: "so much
     * empty space on the right and left ... use all the screen real estate"). Past [STRETCH] times its base size in a
     * direction it is centred: a layout has a shape, and a list made five times wider than tall is no longer one.
     */
    fun surface(layout: WidgetLayout, w: Float, h: Float): Triple<Float, Float, Float> {
        val bw = layout.baseW.toFloat(); val bh = layout.baseH.toFloat()
        val s = minOf(w / bw, h / bh)
        // In quarter dp (the compositions of nearly equal sizes are shared), never past the widget.
        fun q(v: Float) = kotlin.math.floor(v * 4f) / 4f
        return Triple(s, maxOf(bw, minOf(q(w / s), bw * STRETCH)), maxOf(bh, minOf(q(h / s), bh * STRETCH)))
    }

    /** (0.35) How far a layout follows the widget's proportions: up to this many times its base size in either direction. */
    const val STRETCH = 2.3f

    /** (0.35) A composition's key: its layout, scale and surface (quarter dp). */
    data class Key(val layout: WidgetLayout, val scale: Int, val w4: Int, val h4: Int)

    /**
     * (0.33) The compositions made for one widget in one update, by layout and scale: a composition depends on the
     * widget's size only through those two (its pictures are drawn at the layout's base size times the scale; the
     * widget's own width and height only place them and size the background), so two sizes with the same layout and
     * scale share one, pixel for pixel. One per call of [Widgets.viewsFor]; never kept between updates.
     */
    class Composed {
        val kept = HashMap<Key, Pair<Sheet, WidgetDesigns>>()
        val backs = HashMap<Triple<Int, Int, Int>, android.graphics.Bitmap?>()
        val counts = HashMap<CountPicture.Spec, android.graphics.Bitmap>()
    }

    /** [r]'s composition in [layout] on a surface of [sw]×[sh] dp (its base size or more: [surface]), to be shown at [s] times it. */
    private fun compose(r: WidgetCtx, layout: WidgetLayout, s: Float, sw: Float = layout.baseW.toFloat(), sh: Float = layout.baseH.toFloat()): Pair<Sheet, WidgetDesigns> {
        val sheet = Sheet(r.ctx, sw, sh, r.rtl, r.density * s)
        val minK = minOf(1f, legibleFrom(r.kind, layout) / s)
        val d = WidgetDesigns(r, sheet, minK = minK, baseW = layout.baseW.toFloat(), baseH = layout.baseH.toFloat())
        // (0.36 glance) The Weather widget's own compositions (WeatherWidgets.kt).
        if (r.kind == WidgetKind.WEATHER) { WeatherDesigns(d).draw(layout); return sheet to d }
        when (layout) {
            WidgetLayout.COMPACT -> if (r.kind == WidgetKind.DATE) d.date2x1() else d.next2x1()
            WidgetLayout.SQUARE -> if (r.kind == WidgetKind.DATE) d.date2x2() else d.next2x2()
            WidgetLayout.BANNER -> if (r.kind == WidgetKind.DATE) d.date4x1() else if (r.kind == WidgetKind.QIBLA) d.qiblaBanner() else d.next4x1()
            WidgetLayout.WIDE -> d.next4x2()
            WidgetLayout.TALL -> d.nextTall()
            WidgetLayout.LIST -> d.today2x2()
            WidgetLayout.ROW -> d.strip4x1()
            WidgetLayout.COLUMNS -> d.today4x2()
            WidgetLayout.FULL -> d.today4x4()
            WidgetLayout.RING -> d.ring2x2()
            WidgetLayout.ARC -> d.sky4x2()
            WidgetLayout.DIAL -> d.qiblaDial()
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
    private fun facts(r: WidgetCtx, layout: WidgetLayout, d: WidgetDesigns, s: Float, sw: Float, sh: Float): WidgetFacts {
        val sigs = HashMap<Int, List<Any?>>()
        fun sig(v: Int) = sigs.getOrPut(v) {
            val (sheet, _) = compose(r.with(r.o.copy(textScale = v)), layout, s, sw, sh)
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
        // (0.36 glance) The Weather widget: whether it writes numbers, and the next prayer's name in the accent.
        val wg = if (r.kind == WidgetKind.WEATHER) WeatherWidgets.glance(r) else null
        val wAccent = wg != null && wg.state == WeatherWidgets.State.ON && wg.next != null
        return WidgetFacts(layout, h12 = r.s.timeFormat == com.noor.app.data.TimeFormat.H12, appElapsed = r.appElapsed,
            wheel = r.mode == Widgets.CountMode.WHEEL, minOpacity = WidgetLooks.of(r.with(r.o.copy(opacity = 20))).opacity,
            textMin = textMin, textMax = textMax, datesCut = d.datesCut,
            markAccent = all.any { it.markOnCapsule == it.accent && it.accent != it.ink }, backAccent = all.any { it.accentOnBack == it.accent && it.accent != it.ink }, accentShown = shown || (wAccent && l.accentOnBack == l.accent),
            weatherNumbers = wg?.numbers ?: false, weatherAccent = wAccent)
    }

    /** Builds the widget at its size; [built] receives what was drawn; [print] (0.33) is given all that its views hold. */
    fun build(r: WidgetCtx, built: (Built) -> Unit = {}, print: Fingerprint? = null, composed: Composed? = null): RemoteViews {
        val design = design(r, composed)
        // (0.36 glance) The Weather widget always opens the weather (or its switch), whatever tap is saved.
        val v = views(r, design, print, tap = if (r.kind == WidgetKind.WEATHER) WeatherWidgets.tap(r) else r.o.tap, composed = composed)
        built(Built(design.count?.scale ?: 0f, design, r.c).also { it.countSpec = if (design.count != null) Widgets.lastCount else null; it.countPicture = if (design.count != null) Widgets.lastCountPicture else null })
        return v
    }

    /** (0.33: [tap], where a tap leads; [print] is given everything set here, in the order it is set.) */
    fun views(r: WidgetCtx, design: Design, print: Fingerprint? = null, tap: WidgetTap = r.o.tap, composed: Composed? = null): RemoteViews {
        val v = RemoteViews(r.app.packageName, R.layout.widget_v3)
        Widgets.lastCountPicture = null
        val d = r.density
        if (design.back != null) v.setImageViewBitmap(R.id.widget_bg, design.back) else v.setViewVisibility(R.id.widget_bg, View.GONE)
        print?.add(design.back)
        fun px(dp: Float) = (dp * d + 0.5f).toInt()
        // (0.35 bug hunt C4, suspicion a) The content at the size it was made for, centred in the widget.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            v.setViewLayoutWidth(R.id.widget_content, design.wDp, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(R.id.widget_content, design.hDp, TypedValue.COMPLEX_UNIT_DIP)
        }
        print?.add(px(design.wDp))?.add(px(design.hDp))
        for ((i, id) in BLOCKS.withIndex()) {
            val b = design.blocks.getOrNull(i)
            if (b == null) { v.setViewVisibility(id, View.GONE); print?.add(-3); continue }
            v.setViewVisibility(id, View.VISIBLE)
            v.setImageViewBitmap(id, b.bitmap)
            v.setViewPadding(id, px(b.rect.left), px(b.rect.top), px(design.wDp - b.rect.right), px(design.hDp - b.rect.bottom))
            print?.add(b.bitmap)?.add(px(b.rect.left))?.add(px(b.rect.top))?.add(px(design.wDp - b.rect.right))?.add(px(design.hDp - b.rect.bottom))
        }
        val spot = design.count
        if (spot != null) {
            v.setViewVisibility(R.id.widget_count_slot, View.VISIBLE)
            v.setViewPadding(R.id.widget_count_slot, px(spot.left), px(spot.top), 0, 0)
            print?.add(px(spot.left))?.add(px(spot.top))
            liveCount(v, r, spot.scale, design.looks?.ink ?: WidgetLooks.of(r).ink, spot.secondsScale, print, composed)
        } else { v.setViewVisibility(R.id.widget_count_slot, View.GONE); print?.add(-4) }
        v.setOnClickPendingIntent(android.R.id.background, Widgets.open(r.app, tap))
        print?.add(tap.ordinal)
        // (Said whether or not a fingerprint is taken.)
        val said = describe(v, r)
        print?.add(said)
        return v
    }

    /** Before a place is chosen: an invitation to open Minhad. */
    fun message(r: WidgetCtx, print: Fingerprint? = null, built: (Built) -> Unit = {}): RemoteViews {
        val sheet = Sheet(r.ctx, r.wDp.toFloat(), r.hDp.toFloat(), r.rtl, r.density)
        val d = WidgetDesigns(r, sheet)
        val text = r.ctx.getString(R.string.widget_choose_place)
        val w = r.wDp - 32f
        fun at(words: String, size: Float) = d.line(d.run(words, size, WidgetInk.Weight.MEDIUM, d.ink))
        val one = d.fit(at(text, 15f), w, 10f)
        // (0.33 bug hunt) Where the invitation is too long for one line at 10 dp (a 2×1 widget in English, every widget
        // at its smallest), it was written at 10 dp all the same and cut at both ends by the widget's edges. Now in two
        // lines, or three, split so that the longest is as short as can be, all at one size.
        val lines: List<WidgetInk.Line> = if (one != null) listOf(one) else {
            val words = text.split(' ').filter { it.isNotEmpty() }
            fun ways(n: Int): List<List<String>> = when {
                n <= 1 -> listOf(listOf(words.joinToString(" ")))
                else -> (1 until words.size).flatMap { i -> if (n == 2) listOf(listOf(words.take(i).joinToString(" "), words.drop(i).joinToString(" ")))
                    else (i + 1 until words.size).map { j -> listOf(words.take(i).joinToString(" "), words.subList(i, j).joinToString(" "), words.drop(j).joinToString(" ")) } }
            }
            var found: List<WidgetInk.Line>? = null
            for (n in 2..3) {
                if (found != null || r.hDp < n * 10f * 1.3f + 8f) break
                val best = ways(n).minByOrNull { parts -> parts.maxOf { sheet.width(at(it, 10f)) } } ?: continue
                val size = best.minOf { part -> d.fit(at(part, 13f), w, 10f)?.maxSize ?: 0f }.coerceAtMost((r.hDp - 8f) / (n * 1.3f))
                if (size >= 10f) found = best.map { at(it, size) }
            }
            found ?: listOf(at(text, 10f))
        }
        val step = lines[0].maxSize * 1.3f
        val first = r.hDp / 2f - step * (lines.size - 1) / 2 + lines[0].maxSize * 0.36f
        sheet.block { lines.forEachIndexed { i, l -> sheet.text(l, 16f, first + i * step, w, Sheet.Align.CENTER, "message") } }
        val design = sheet.design(WidgetBack.draw(r, r.wDp.toFloat(), r.hDp.toFloat()))
        built(Built(0f, design))
        val v = views(r, design, print, tap = WidgetTap.HOME)
        // (0.33 bug hunt: the invitation is a picture, so a screen reader had nothing to say of this widget.)
        v.setContentDescription(android.R.id.background, text)
        print?.add(text)
        return v
    }

    /**
     * What a screen reader says for the widget: the prayer, its time and the time left or since. (0.33 bug hunt) The
     * Date widget says the date it shows (the weekday, the Hijri date, the Gregorian): until 0.32 it said the next
     * prayer and its countdown, which it does not show. Returns what was said, or null for nothing.
     */
    private fun describe(v: RemoteViews, r: WidgetCtx): String? {
        // (0.36 glance) The Weather widget says the weather.
        if (r.kind == WidgetKind.WEATHER) return WeatherWidgets.describe(r).also { v.setContentDescription(android.R.id.background, it) }
        // (0.35) The Qibla says its bearing from North and the distance to the Kaaba.
        if (r.kind == WidgetKind.QIBLA) {
            val q = r.ws?.place?.point?.let { com.noor.prayer.qibla.Qibla.from(it) } ?: return null
            val said = if (q.veryClose) r.ctx.getString(R.string.widget_qibla_close)
                else r.ctx.getString(R.string.widget_qibla_cd, r.f.wholeDegrees(q.bearingDeg).filter { it != '\u200E' }, r.f.kilometres(q.distanceKm))
            v.setContentDescription(android.R.id.background, said)
            return said
        }
        if (!r.kind.prayers) {
            val today = r.today
            val h = HijriDate.of(today, r.s.hijriAdjust)
            val said = listOf(r.f.weekday(today), r.f.other?.hijriDate(r.f.number(h.day), r.f.hijriMonth(h.month), r.f.number(h.year), era = false) ?: "${r.f.number(h.day)} ${r.f.hijriMonth(h.month)} ${r.f.digits(h.year.toString())}",
                r.f.gregorianDate(today)).joinToString(r.f.listComma)
            v.setContentDescription(android.R.id.background, said)
            return said
        }
        val c = r.c ?: return null
        val d = if (c.elapsed) Duration.between(c.countAt, r.now) else Duration.between(r.now, c.countAt)
        val (h, m) = (maxOf(0L, d.seconds) / 60).let { it / 60 to it % 60 }
        val span = com.noor.app.util.spanText(r.ctx.resources, r.f, h, m)
        val said = r.ctx.getString(if (c.elapsed) R.string.widget_cd_after else R.string.widget_cd_before, r.prayer, c.time, span)
        v.setContentDescription(android.R.id.background, said)
        return said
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
    fun liveCount(v: RemoteViews, r: WidgetCtx, scale: Float, ink: Int, secondsScale: Float = 1f, print: Fingerprint? = null, composed: Composed? = null) {
        val c = r.c ?: return
        val quiet = (ink and 0x00FFFFFF) or ((((ink ushr 24) * 0.62f).toInt()) shl 24)
        val seconds = r.o.seconds
        val spec = CountPicture.Spec(leading(r), scale, ink, quiet, shadow = false, colon = seconds, secondsScale = secondsScale)
        Widgets.lastCount = spec
        // (0.35) One picture for the sizes that show the same countdown (the sizes a few dp smaller share their size's).
        val picture = composed?.counts?.getOrPut(spec) { CountPicture.draw(r.app, spec) } ?: CountPicture.draw(r.app, spec)
        Widgets.lastCountPicture = picture
        v.setImageViewBitmap(R.id.widget_count_main, picture)
        v.setViewVisibility(R.id.widget_count_window, if (seconds) View.VISIBLE else View.GONE)
        print?.add(picture)?.add(seconds)
        if (!seconds) return
        val res = r.app.resources; val d = r.density
        val w = Widgets.wheelFor(c, r.s.numerals == Numerals.ARABIC_INDIC)
        // (The wheel: which one, the second it is set on, its size and its colour.)
        print?.add(w.drawable)?.add(w.zone)?.add(scale * secondsScale)?.add(r.s.numerals == Numerals.ARABIC_INDIC)?.add(quiet)?.add(scale)
        // (0.33 code review) AnalogClock's setSecondHand, setTimeZone and setSecondHandTintList may be called through
        // RemoteViews only from Android 12 (API 31); the seconds' wheel is offered only there (Widgets.wheelSupported), and
        // these calls are held to it here as well, so that no path could send them to an older launcher ("Can't load widget").
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            v.setIcon(R.id.widget_count_wheel, "setSecondHand", Icon.createWithResource(r.app, w.drawable))
            v.setString(R.id.widget_count_wheel, "setTimeZone", w.zone)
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
     * and the city or region it is in ("Umm Suqeim Second" and "Dubai"), in the app's language only (no English city
     * beside an Arabic area). The country is left out; where the app writes one it is under its rule (Israel as
     * Palestine).
     */
    internal fun placeParts(r: WidgetCtx, arabic: Boolean = r.f.arabic): Pair<String?, String?> {
        if (!r.o.place) return null to null
        val p = r.ws?.place
        val lang = if (arabic == r.f.arabic) r.f.lang else if (arabic) com.noor.prayer.text.Langs.AR else com.noor.prayer.text.Langs.EN
        val area = (if (arabic == r.f.arabic) r.c?.place else p?.name(lang))?.let { StatusNotification.shortPlace(it) }
        // (0.35) The context in the widget's language, the nine included (never an English one beside a name in it).
        val context = p?.context(if (arabic) com.noor.prayer.text.Langs.AR else lang)
        // (0.35) Never two scripts in one line (the owner's rule): a city in another script than the area is left out.
        val city = context?.split(',', '\u060C')?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && it != area }
            ?.takeIf { area == null || com.noor.prayer.geo.PlaceNaming.sameScript(area, it) }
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
