package com.noor.app.notify

import android.content.Context
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.LayoutInflater
import android.widget.TextView
import com.noor.app.R

/**
 * How Minhad's own notification (its custom views) shares its first row between the prayer and the countdown.
 *
 * The owner, 28 November 2026: the countdown "should be smaller considering the room, and ... larger considering how
 * much space it has"; and on 29 November, for 0.28: "always use the most screen real estate it can ... adaptive, while
 * not having any errors or like dots or missing information ... a normal sized notification".
 *
 * A notification cannot measure the width the shade gives it, and Android's shades differ (One UI's is narrower than
 * Android's own, and each maker's font differs). 0.27 sized the texts for an estimate of that width; where the shade was
 * narrower, the prayer was shortened with dots, and where the estimate said it would not fit, the prayer's time was left
 * out. 0.28 decides **proportions**, not sizes: the countdown's share of the row and the prayer's, worked out here at the
 * sizes wanted for the estimated room ([collapsed], [expanded]). The layouts give each its share (a weight sum on its
 * box, set with RemoteViews) and size each text at drawing time to the width it really gets (TextView autosizing,
 * notification_status.xml). So on the real shade both texts are as large as their shares allow, in the planned balance,
 * and nothing is ever cut or left out: a shade narrower than estimated makes both a little smaller, a wider one larger
 * (up to their ceilings: the countdown's is the row's height).
 *
 * The sizes wanted: the countdown as large as the row's height allows ([COLLAPSED_MAX_DP]); the prayer at a title's
 * size ([PRAYER_SP]); where both do not fit the estimated room, both shrink together, the countdown to [COLLAPSED_MIN_DP]
 * at least and never taking more than [COUNT_SHARE] of the row, the prayer to [PRAYER_MIN_SP]. Every digit is measured
 * as the widest digit of its set, so the shares are the same every second and change only when the countdown gains or
 * loses a character (9:59 to 10:00).
 */
internal object CountdownFit {
    /** The collapsed first row: 30 dp of Android's 48 (the date and place line has the rest). */
    const val ROW_DP = 30f
    /** The countdown's ceiling in the collapsed row (the layout's autosizing ceiling; the row's height limits it first). */
    const val COLLAPSED_MAX_DP = 28f
    /** Below this the prayer gives way first (the planned size; at drawing, a narrower shade may make it smaller). */
    const val COLLAPSED_MIN_DP = 16f
    /** The prayer's planned size in the collapsed row, and the least it is planned at. */
    const val PRAYER_SP = 16f
    const val PRAYER_MIN_SP = 11f
    const val COLLAPSED_GAP_DP = 10f
    /** The expanded first row: the countdown's height, beside the prayer's name over its time. */
    const val BIG_ROW_DP = 48f
    const val EXPANDED_MAX_DP = 44f
    const val EXPANDED_MIN_DP = 20f
    const val EXPANDED_PRAYER_SP = 18f
    const val EXPANDED_PRAYER_MIN_SP = 13f
    const val EXPANDED_GAP_DP = 14f
    /** The date and place line's planned size: the place is written whole when it fits at this size, else by its own name. */
    const val LINE_SP = 12.5f
    /** The least size the line is planned at with the place's own name in it. */
    const val LINE_MIN_SP = 9.5f

    /**
     * The countdown (with its gap) is planned at no more than this share of the estimated room, so that the prayer keeps a
     * quarter of it.
     */
    const val COUNT_SHARE = 0.75f

    /** The room the shade gives the custom views, in px: collapsed and expanded. */
    data class Room(val collapsedPx: Float, val expandedPx: Float)

    /**
     * The first row's plan (collapsed or expanded): the sizes wanted at the estimated room (px), and the shares of the row
     * the countdown and the prayer get (each 0..1; what is left of the row is the gap between them).
     */
    data class Plan(val countPx: Float, val prayerPx: Float, val countShare: Float, val prayerShare: Float)

    /** Whether the phone is a Samsung (One UI's shade gives a custom view less room); replaceable in tests. */
    @Volatile internal var samsung: () -> Boolean = { android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true) }

    /**
     * The room, estimated from the screen: its shorter side (at most 600 dp), less the shade's margins, the notification's
     * icon and its expand button. On Android's own shade (Android 12 to 16, Pixel): 16 dp each side of the card, the
     * content 52 dp from its start, the expand button 56 dp at its end collapsed (16 dp expanded, where the button is in
     * the header). On One UI: 191 dp in all, measured on the owner's Galaxy (a 411 dp screen gave the collapsed row 220 dp).
     * Then 4 % less, for the maker's font. (0.28) Only the balance between the prayer and the countdown is planned for this
     * room; their sizes follow the real room at drawing.
     */
    fun room(ctx: Context): Room {
        val dm = ctx.resources.displayMetrics
        val cfg = ctx.resources.configuration
        val screen = (if (cfg.smallestScreenWidthDp > 0) cfg.smallestScreenWidthDp.toFloat() else minOf(dm.widthPixels, dm.heightPixels) / dm.density)
            .coerceAtMost(600f)
        return roomFor(screen, dm.density, samsung())
    }

    fun roomFor(screenDp: Float, density: Float, samsung: Boolean): Room {
        val collapsed = screenDp - if (samsung) 191f else 140f
        val expanded = screenDp - if (samsung) 191f else 100f
        return Room(collapsed * 0.96f * density, expanded * 0.96f * density)
    }

    private class Paints(val count: TextPaint, val prayer: TextPaint, val bigCount: TextPaint, val bigPrayer: TextPaint, val line: TextPaint)
    @Volatile private var cached: Pair<String, Paints>? = null

    /**
     * The paints of the layouts' own text views (font, `tnum`, style), as the shade will draw them (cached per
     * configuration; the ticker's thread and a rebuild may ask at once, so the measuring functions are synchronized).
     */
    private fun paints(ctx: Context): Paints {
        val c = ctx.resources.configuration
        val key = "${c.fontScale}|${c.densityDpi}|${c.locales.toLanguageTags()}"
        cached?.let { if (it.first == key) return it.second }
        val inflater = LayoutInflater.from(ctx)
        val small = runCatching { inflater.inflate(R.layout.notification_status, null) }.getOrNull()
        val big = runCatching { inflater.inflate(R.layout.notification_status_big, null) }.getOrNull()
        fun paint(v: android.view.View?, id: Int): TextPaint =
            TextPaint((v?.findViewById<TextView>(id) ?: TextView(ctx).apply { fontFeatureSettings = "tnum" }).paint)
        val p = Paints(paint(small, R.id.status_countdown_text), paint(small, R.id.status_prayer), paint(big, R.id.status_countdown_text),
            paint(big, R.id.status_prayer), paint(small, R.id.status_line))
        cached = key to p
        return p
    }

    /** [text] with each digit made the widest digit of its own set (Western or Arabic-Indic) at this paint. */
    internal fun widest(text: String, paint: TextPaint): String {
        fun widestOf(zero: Char): Char = (0..9).map { zero + it }.maxByOrNull { paint.measureText(it.toString()) } ?: zero
        val western by lazy { widestOf('0') }
        val arabic by lazy { widestOf('٠') }
        return buildString { for (ch in text) append(when (ch) { in '0'..'9' -> western; in '٠'..'٩' -> arabic; else -> ch }) }
    }

    private fun width(text: String, paint: TextPaint, px: Float): Float {
        paint.textSize = px
        return text.split('\n').maxOf { Layout.getDesiredWidth(it, paint) }
    }

    /**
     * The height of [text] (its lines) at [px], as the views draw it: without font padding, and with its own font's line
     * height even for Arabic-Indic digits (the layouts set fallbackLineSpacing false: the Arabic font's tall line, made for
     * its marks, left the digits small and high in the row).
     */
    private fun height(text: String, paint: TextPaint, px: Float): Int {
        paint.textSize = px
        val b = StaticLayout.Builder.obtain(text, 0, text.length, paint, 100_000).setIncludePad(false)
        if (android.os.Build.VERSION.SDK_INT >= 28) b.setUseLineSpacingFromFallbacks(false)
        return b.build().height
    }

    /** The largest size from [max] down to [min], in half-dp steps, at which [text] is no taller than [rowPx]. */
    private fun tallest(text: String, paint: TextPaint, max: Float, min: Float, rowPx: Float, d: Float): Float {
        var c = max
        while (c > min && height(text, paint, c) > rowPx) c -= 0.5f * d
        return maxOf(c, min)
    }

    /** The largest size from [max] down to [min], in half-dp steps, at which [cw] is at most [COUNT_SHARE] of [room]. */
    private inline fun capped(room: Float, max: Float, min: Float, d: Float, cw: (Float) -> Float): Float {
        var c = max
        while (c > min && cw(c) > room * COUNT_SHARE) c -= 0.5f * d
        return maxOf(c, min)
    }

    /**
     * Shrinks the countdown (from [cMax] to [cMin]) and the prayer (from [pMax] to [pMin]) together until
     * [cw] + [pw] fits [room]; their sizes.
     */
    private inline fun shrink(room: Float, cMax: Float, cMin: Float, pMax: Float, pMin: Float, cw: (Float) -> Float, pw: (Float) -> Float): Pair<Float, Float> {
        var k = 1f
        while (true) {
            val c = maxOf(cMin, cMax * k)
            val p = maxOf(pMin, pMax * k)
            if (cw(c) + pw(p) <= room || (c <= cMin && p <= pMin)) return c to p
            k -= 0.01f
        }
    }

    /**
     * The shares of the row: the countdown's and the prayer's widths at their planned sizes, given the whole row less the
     * gap, in proportion (so where the estimated room is larger than they need, each share has some to spare, and where
     * it is smaller, both are drawn smaller alike). A hair of each is kept for rounding.
     */
    private fun shares(room: Float, gap: Float, cw: Float, pw: Float): Pair<Float, Float> {
        val usable = ((room - gap) / room).coerceIn(0.5f, 1f) * 0.995f
        val c = cw / (cw + pw)
        return c * usable to (1f - c) * usable
    }

    /**
     * The plan, its sizes as they are drawn at the estimated room: where even the least planned sizes do not fit, both
     * texts are drawn smaller than planned, in the same proportion (what the second line and the baseline are worked out
     * from).
     */
    private fun plan(room: Float, gap: Float, c: Float, p: Float, cw: Float, pw: Float): Plan {
        val (cs, ps) = shares(room, gap, cw, pw)
        val k = minOf(1f, (cs + ps) * room / (cw + pw))
        return Plan(c * k, p * k, cs, ps)
    }

    /** The collapsed row's plan for [countdown] beside [prayer] (its name and time) in [roomPx]. */
    @Synchronized fun collapsed(ctx: Context, countdown: String, prayer: String, roomPx: Float): Plan {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val sd = ctx.resources.displayMetrics.scaledDensity
        val text = widest(countdown, p.count)
        return memo("c|${cached?.first}|$text|$prayer|$roomPx") { collapsed(p, d, sd, text, prayer, roomPx) } as Plan
    }

    private fun collapsed(p: Paints, d: Float, sd: Float, text: String, prayer: String, roomPx: Float): Plan {
        val gap = COLLAPSED_GAP_DP * d
        var max = tallest(text, p.count, COLLAPSED_MAX_DP * d, COLLAPSED_MIN_DP * d, ROW_DP * d, d)
        max = capped(roomPx, max, COLLAPSED_MIN_DP * d, d) { width(text, p.count, it) + gap }
        val pMax = tallest(prayer, p.prayer, PRAYER_SP * sd, PRAYER_MIN_SP * sd, ROW_DP * d, d)
        val (c, pr) = shrink(roomPx, max, COLLAPSED_MIN_DP * d, pMax, minOf(pMax, PRAYER_MIN_SP * sd),
            { width(text, p.count, it) + gap }, { width(prayer, p.prayer, it) })
        return plan(roomPx, gap, c, pr, width(text, p.count, c), width(prayer, p.prayer, pr))
    }

    /**
     * The expanded row's plan: the countdown beside the prayer's [name] over its [time] (two lines, the wider of them
     * measured), in [roomPx].
     */
    @Synchronized fun expanded(ctx: Context, countdown: String, name: String, time: String, roomPx: Float): Plan {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val sd = ctx.resources.displayMetrics.scaledDensity
        val text = widest(countdown, p.bigCount)
        return memo("e|${cached?.first}|$text|$name|$time|$roomPx") { expanded(p, d, sd, text, "$name\n$time", roomPx) } as Plan
    }

    private fun expanded(p: Paints, d: Float, sd: Float, text: String, prayer: String, roomPx: Float): Plan {
        val gap = EXPANDED_GAP_DP * d
        var max = tallest(text, p.bigCount, EXPANDED_MAX_DP * d, EXPANDED_MIN_DP * d, BIG_ROW_DP * d, d)
        max = capped(roomPx, max, EXPANDED_MIN_DP * d, d) { width(text, p.bigCount, it) + gap }
        val pMax = tallest(prayer, p.bigPrayer, EXPANDED_PRAYER_SP * sd, EXPANDED_PRAYER_MIN_SP * sd, BIG_ROW_DP * d, d)
        val (c, pr) = shrink(roomPx, max, EXPANDED_MIN_DP * d, pMax, minOf(pMax, EXPANDED_PRAYER_MIN_SP * sd),
            { width(text, p.bigCount, it) + gap }, { width(prayer, p.bigPrayer, it) })
        return plan(roomPx, gap, c, pr, width(text, p.bigCount, c), width(prayer, p.bigPrayer, pr))
    }

    /** The collapsed second line: its text, and its share of the row (0..1). */
    data class Line(val text: String, val share: Float)

    /**
     * The collapsed second line: the Hijri date and the place. Chosen for a cautious room ([LINE_CAUTION] of the
     * estimate), so that a narrower shade still draws it readable: the place whole ("Zaa'beel First, Dubai") where it fits
     * at the line's size; by its own name ("Zaa'beel First") where that fits at [LINE_MIN_SP]; else the date alone (a place
     * too long for this row, "Mohammed Bin Rashid Al Maktoum City" on a narrow Galaxy: the expanded view has it whole).
     *
     * The line's size is a step under the prayer's above it ([LINE_SP] at most, [LINE_STEP] of the prayer's planned size):
     * its share of the row is its width at that size, so a short line (the date alone) is not drawn larger than the
     * prayer (0.28 review); in that share it sizes itself to the width it really gets.
     */
    @Synchronized fun line(ctx: Context, hijri: String, place: String?, short: String?, roomPx: Float, prayerPx: Float): Line {
        val sd = ctx.resources.displayMetrics.scaledDensity
        val paint = paints(ctx).line
        val size = minOf(LINE_SP * sd, prayerPx * LINE_STEP)
        val room = roomPx * LINE_CAUTION
        val text = when {
            place == null -> hijri
            width("$hijri · $place", paint, size) <= room -> "$hijri · $place"
            width("$hijri · ${short ?: place}", paint, minOf(size, LINE_MIN_SP * sd)) <= room -> "$hijri · ${short ?: place}"
            else -> hijri
        }
        // (Never so narrow a share that a shade a fifth narrower than estimated would need less than the line's least
        // size, 7 sp: there the line stands at that size.)
        val need = maxOf(width(text, paint, size), width(text, paint, LINE_FLOOR_SP * sd) / 0.8f)
        return Line(text, (need / roomPx * 1.01f).coerceAtMost(1f))
    }

    /** The second line's least size (its layout's autosizing floor). */
    const val LINE_FLOOR_SP = 7f
    /** The second line's size against the prayer's planned size above it. */
    const val LINE_STEP = 0.86f
    /** The share of the estimated room the second line's form is chosen for (a narrower shade still draws it readable). */
    const val LINE_CAUTION = 0.9f

    /**
     * (0.28 review) The padding under the prayer that puts its (last) baseline on the countdown's, both standing at the
     * row's foot: the difference of their descents at their planned sizes (px; 0 where the prayer's is the larger).
     */
    @Synchronized fun baselineLift(ctx: Context, plan: Plan, expanded: Boolean): Int {
        val p = paints(ctx)
        val cp = if (expanded) p.bigCount else p.count
        val pp = if (expanded) p.bigPrayer else p.prayer
        cp.textSize = plan.countPx; pp.textSize = plan.prayerPx
        return maxOf(0f, cp.fontMetrics.descent - pp.fontMetrics.descent).toInt()
    }

    /**
     * The last plans worked out (the ticker asks every second with the same texts: the same answer, without measuring).
     */
    private val memos = object : LinkedHashMap<String, Any>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?): Boolean = size > 16
    }
    private inline fun memo(key: String, make: () -> Any): Any = memos[key] ?: make().also { memos[key] = it }

    /** The width [countdown] takes at [px] (for tests). */
    @Synchronized internal fun countWidth(ctx: Context, countdown: String, px: Float, expanded: Boolean = false): Float {
        val p = paints(ctx)
        val paint = if (expanded) p.bigCount else p.count
        return width(widest(countdown, paint), paint, px)
    }
}
