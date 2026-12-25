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
    /** The expanded first row: the countdown's height, beside the prayer and its time. */
    const val BIG_ROW_DP = 48f
    const val EXPANDED_MAX_DP = 44f
    /**
     * (0.33) The least planned sizes expanded: the collapsed view's ([COLLAPSED_MIN_DP], [PRAYER_MIN_SP]), now that the
     * prayer and its time stand on one line here too (until 0.32 the name over its time: 20 dp and 13 sp), so that the
     * expanded row holds them wherever the collapsed one does (the same room on One UI, more on Android's own shade).
     */
    const val EXPANDED_MIN_DP = COLLAPSED_MIN_DP
    const val EXPANDED_PRAYER_SP = 18f
    const val EXPANDED_PRAYER_MIN_SP = PRAYER_MIN_SP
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

    private class Paints(val count: TextPaint, val prayer: TextPaint, val bigCount: TextPaint, val bigPrayer: TextPaint, val line: TextPaint,
                         val detail: TextPaint)
    @Volatile private var cached: Pair<String, Paints>? = null

    /**
     * (0.33, tests) The phone's font, standing for a maker's font whose digits are not all one width: the typeface of
     * every paint measured here and of the Live Update's lines ([StatusNotification.titleFits]). Null: as inflated.
     */
    @Volatile internal var font: android.graphics.Typeface? = null

    /**
     * The paints of the layouts' own text views (font, `tnum`, style), as the shade will draw them (cached per
     * configuration; the ticker's thread and a rebuild may ask at once, so the measuring functions are synchronized).
     */
    private fun paints(ctx: Context): Paints {
        val c = ctx.resources.configuration
        val key = "${c.fontScale}|${c.densityDpi}|${c.locales.toLanguageTags()}|${font?.let { System.identityHashCode(it) }}"
        cached?.let { if (it.first == key) return it.second }
        val inflater = LayoutInflater.from(ctx)
        val small = runCatching { inflater.inflate(R.layout.notification_status, null) }.getOrNull()
        val big = runCatching { inflater.inflate(R.layout.notification_status_big, null) }.getOrNull()
        fun paint(v: android.view.View?, id: Int): TextPaint =
            TextPaint((v?.findViewById<TextView>(id) ?: TextView(ctx).apply { fontFeatureSettings = "tnum" }).paint).also { p -> font?.let { p.typeface = it } }
        val p = Paints(paint(small, R.id.status_countdown_text), paint(small, R.id.status_prayer), paint(big, R.id.status_countdown_text),
            paint(big, R.id.status_prayer), paint(small, R.id.status_line), paint(big, R.id.status_place))
        cached = key to p
        return p
    }

    /**
     * [text] with each digit made the widest digit of its own set (Western or Arabic-Indic) in this paint's font. (0.33)
     * Measured unrounded at one size, whatever size the paint was last used at, and of digits as wide as the widest the
     * first: the same digit every time (with digits all of one width, 0 as before), so the same plan every second.
     */
    internal fun widest(text: String, paint: TextPaint): String {
        val p = TextPaint(paint).apply { textSize = STEADY_PX }
        fun widestOf(zero: Char): Char {
            val w = (0..9).map { Layout.getDesiredWidth((zero + it).toString(), p) }
            val most = w.max()
            return zero + w.indexOfFirst { it >= most - 0.01f }
        }
        val western by lazy { widestOf('0') }
        val arabic by lazy { widestOf('٠') }
        // (Round 11) The sign too: the wider of "+" and "−" in this font, so that a countdown after a prayer ("+") is never
        // wider than the one it was planned for.
        val sign by lazy { if (Layout.getDesiredWidth("+", p) > Layout.getDesiredWidth("−", p)) '+' else '−' }
        return buildString { for (ch in text) append(when (ch) { in '0'..'9' -> western; in '٠'..'٩' -> arabic; '+', '−' -> sign; else -> ch }) }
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
    private inline fun shrink(room: Float, cMax: Float, cMin: Float, pMax: Float, pMin: Float, cw: (Float) -> Float, pw: (Float) -> Float,
                              pFloor: Float = pMin): Pair<Float, Float> {
        var k = 1f
        while (true) {
            val c = maxOf(cMin, cMax * k)
            val p = maxOf(pMin, pMax * k)
            if (cw(c) + pw(p) <= room) return c to p
            if (c <= cMin && p <= pMin) {
                // (Round 11) Where even the least sizes do not fit (One UI's narrow row of a 360 dp phone, now that the row
                // is planned all day for the longest countdown and prayer line), the prayer gives way first, to the size of
                // the line under it, so that the countdown keeps its least size.
                var q = p
                while (q > pFloor && cw(c) + pw(q) > room) q = maxOf(pFloor, q - room / 1000f)
                return c to q
            }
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
        val cp = measuring(p.count, text)
        val gap = COLLAPSED_GAP_DP * d
        var max = tallest(text, p.count, COLLAPSED_MAX_DP * d, COLLAPSED_MIN_DP * d, ROW_DP * d, d)
        max = capped(roomPx, max, COLLAPSED_MIN_DP * d, d) { width(text, cp, it) + gap }
        val pMax = tallest(prayer, p.prayer, PRAYER_SP * sd, PRAYER_MIN_SP * sd, ROW_DP * d, d)
        val (c, pr) = shrink(roomPx, max, COLLAPSED_MIN_DP * d, pMax, minOf(pMax, PRAYER_MIN_SP * sd),
            { width(text, cp, it) + gap }, { width(prayer, p.prayer, it) }, minOf(pMax, LINE_MIN_SP * sd))
        return plan(roomPx, gap, c, pr, width(text, cp, c), width(prayer, p.prayer, pr))
    }

    /**
     * The expanded row's plan: the countdown beside [prayer] (its name and time on one line; 0.33: until 0.32 the name over
     * its time), in [roomPx].
     */
    @Synchronized fun expanded(ctx: Context, countdown: String, prayer: String, roomPx: Float): Plan {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val sd = ctx.resources.displayMetrics.scaledDensity
        val text = widest(countdown, p.bigCount)
        return memo("e|${cached?.first}|$text|$prayer|$roomPx") { expanded(p, d, sd, text, prayer, roomPx) } as Plan
    }

    private fun expanded(p: Paints, d: Float, sd: Float, text: String, prayer: String, roomPx: Float): Plan {
        val cp = measuring(p.bigCount, text)
        val gap = EXPANDED_GAP_DP * d
        var max = tallest(text, p.bigCount, EXPANDED_MAX_DP * d, EXPANDED_MIN_DP * d, BIG_ROW_DP * d, d)
        max = capped(roomPx, max, EXPANDED_MIN_DP * d, d) { width(text, cp, it) + gap }
        val pMax = tallest(prayer, p.bigPrayer, EXPANDED_PRAYER_SP * sd, EXPANDED_PRAYER_MIN_SP * sd, BIG_ROW_DP * d, d)
        val (c, pr) = shrink(roomPx, max, EXPANDED_MIN_DP * d, pMax, minOf(pMax, EXPANDED_PRAYER_MIN_SP * sd),
            { width(text, cp, it) + gap }, { width(prayer, p.bigPrayer, it) })
        return plan(roomPx, gap, c, pr, width(text, cp, c), width(prayer, p.bigPrayer, pr))
    }

    /** The collapsed second line: its text, and its share of the row (0..1). */
    data class Line(val text: String, val share: Float)

    /**
     * The collapsed second line: the place, then the Hijri date (0.33 design review: the owner's order, as his Live Update
     * and the expanded view write them; until 0.33 the date came first, and where the two did not fit the place was left
     * out). Chosen for a cautious room ([LINE_CAUTION] of the estimate), so that a narrower shade still draws it readable:
     * the place whole and the date ("Zaa’beel First, Dubai · 19 Jumada al-Akhirah 1448") where they fit at the line's
     * size; else at [LINE_MIN_SP], the place by its own name ("Zaa’beel First"), with the date, then with the date without
     * its year ("19 Jumada al-Akhirah"); then the place's own name alone; and only where even that does not fit (a place too
     * long for this row, "Mohammed Bin Rashid Al Maktoum City" on a narrow Galaxy), the date alone, without its year where
     * it must be. The expanded view has both whole. Whichever it is, it is whole in a shade a fifth narrower than estimated.
     *
     * The line's size is a step under the prayer's above it ([LINE_SP] at most, [LINE_STEP] of the prayer's planned size):
     * its share of the row is its width at that size, so a short line (the date alone) is not drawn larger than the
     * prayer (0.28 review); in that share it sizes itself to the width it really gets.
     */
    @Synchronized fun line(ctx: Context, hijri: String, place: String?, short: String?, roomPx: Float, prayerPx: Float): Line {
        val sd = ctx.resources.displayMetrics.scaledDensity
        val paint = paints(ctx).line
        val size = minOf(LINE_SP * sd, prayerPx * LINE_STEP)
        val small = minOf(size, LINE_MIN_SP * sd)
        val room = roomPx * LINE_CAUTION
        // (25 December 2026) Whole in the narrower shade too, at the view's least size. That size is in dp: in sp it grew with
        // the text, the line was planned near it already, and nothing was left to shrink ("Zaa’beel First · 24 Jumada al-Ula"
        // ended in dots on a Galaxy of 360 dp at 1.3x, its shade a fifth narrower than estimated).
        val floor = LINE_FLOOR_DP * ctx.resources.displayMetrics.density
        fun fits(t: String, px: Float) = width(t, paint, px) <= room && width(t, paint, floor) * LINE_EASE <= roomPx * LINE_NARROWER
        val name = short ?: place
        val day = withoutYear(hijri)
        val date = if (fits(hijri, small)) hijri else day
        val rtl = rightToLeft(hijri)
        fun two(a: String, b: String) = joined(listOf(a, b), " · ", rtl)
        val text = when {
            place == null || name == null -> date
            fits(two(place, hijri), size) -> two(place, hijri)
            fits(two(name, hijri), small) -> two(name, hijri)
            day != hijri && fits(two(name, day), small) -> two(name, day)
            fits(name, small) -> name
            else -> date
        }
        // (Never so narrow a share that a shade a fifth narrower than estimated would need less than 7 sp, while the row has
        // the room; where it has not, the letters give way there down to the line's least size, 7 dp.)
        val need = maxOf(width(text, paint, size), width(text, paint, maxOf(floor, LINE_SMALL_SP * sd)) / LINE_NARROWER)
        return Line(text, (need / roomPx * LINE_EASE).coerceAtMost(1f))
    }

    /**
     * (Polish hunt, 15 December 2026) The parts of a second line joined with [sep]. In a right-to-left language ([rtl]:
     * the Hijri date is in Arabic or Urdu) the line is marked right to left and each part kept in its own direction (an
     * isolate), so a place named only in Latin letters beside "٦ رجب ١٤٤٨" no longer turns the date round ("6 1448 رجب",
     * seen in the shade; util.bidiJoined). Left-to-right lines are as before.
     */
    fun joined(parts: List<String>, sep: String, rtl: Boolean): String =
        if (!rtl || parts.size < 2) parts.joinToString(sep) else com.noor.app.util.bidiJoined(parts, sep, rtl = true)

    /** Whether [text]'s first letter is written right to left (Arabic, Urdu). */
    fun rightToLeft(text: String): Boolean = com.noor.app.util.startsRightToLeft(text)

    /** (0.33) A Hijri date without its year ("19 Jumada al-Akhirah" of "19 Jumada al-Akhirah 1448"), in either digits. */
    internal fun withoutYear(hijri: String): String {
        val i = hijri.lastIndexOf(' ')
        return if (i > 0 && hijri.substring(i + 1).let { y -> y.isNotEmpty() && y.all { it.isDigit() } }) hijri.substring(0, i).trimEnd() else hijri
    }

    /**
     * (0.33 design review: the place and the date nearly as large as the prayer above them.) The size of the expanded
     * view's place and date lines: [DETAIL_STEP] of the prayer's planned size, at most their own text appearance's
     * (Android's secondary notification text, in its secondary colour), at least [LINE_MIN_SP].
     */
    @Synchronized fun detailPx(ctx: Context, prayerPx: Float): Float {
        val sd = ctx.resources.displayMetrics.scaledDensity
        return minOf(paints(ctx).detail.textSize, maxOf(LINE_MIN_SP * sd, prayerPx * DETAIL_STEP))
    }

    /** (0.33) Whether [text] fits one line of the expanded view's place and date lines ([detailPx]) in [roomPx]. */
    @Synchronized fun fitsDetail(ctx: Context, text: String, px: Float, roomPx: Float): Boolean =
        width(text, TextPaint(paints(ctx).detail), px) <= roomPx

    /** The expanded view's place and date against the prayer's planned size (about 85 %, the 0.33 review). */
    const val DETAIL_STEP = 0.85f

    /** The size the second line keeps in a shade narrower than estimated, as long as its row has the room. */
    private const val LINE_SMALL_SP = 7f
    /** The second line's least size (its layout's autosizing floor), as large at every text size. */
    const val LINE_FLOOR_DP = 7f
    /** How much narrower than estimated a shade may be and still draw the second line whole (at [LINE_FLOOR_DP]). */
    private const val LINE_NARROWER = 0.8f
    /** A hair more than the second line's measured width. */
    private const val LINE_EASE = 1.01f
    /** The second line's size against the prayer's planned size above it. */
    const val LINE_STEP = 0.85f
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

    /**
     * (0.33) Whether the countdown's font (the shade's, as the layout inflates it here) draws every digit of the set whose
     * zero is [zero] at one width (with the layout's `tnum`). Most phones' fonts do (Roboto); where one does not, Android's
     * Chronometer, autosized in its share of the row, would be drawn at another size as its digits change.
     */
    @Synchronized fun tabular(ctx: Context, zero: Char): Boolean = even(linear(paints(ctx).count), zero)

    /** [paint] at [STEADY_PX] with its advances unhinted and unrounded (so that they scale exactly with the size). */
    private fun linear(paint: TextPaint) = TextPaint(paint).apply { textSize = STEADY_PX; flags = flags or LINEAR }

    /**
     * (0.33) The paint the countdown's width is planned with: as [steady] has the view lay it out (linear text, in every
     * font since the second session), so that the plan is made for the width drawn.
     */
    private fun measuring(paint: TextPaint, @Suppress("UNUSED_PARAMETER") text: String): TextPaint = TextPaint(paint).apply { flags = flags or LINEAR }

    /** [text]'s advance in [paint], unrounded (Paint.measureText rounds up to the whole pixel). */
    private fun adv(text: CharSequence, paint: TextPaint): Float = Layout.getDesiredWidth(text, paint)

    /** Whether every digit of the set whose zero is [zero] has one width in [paint]. */
    private fun even(paint: TextPaint, zero: Char): Boolean {
        val w = (0..9).map { adv((zero + it).toString(), paint) }
        return w.max() - w.min() < 0.01f * STEADY_PX / 100f
    }

    /**
     * How Minhad's own notification writes its countdown ([steady]): the text, and the paint flags to set on its view
     * (null: the view's own).
     */
    class Steady(val text: CharSequence, val paintFlags: Int?, val uneven: Boolean = false)

    /**
     * (0.33) The countdown as Minhad's own notification draws it, made as wide every second as the longest it reads in its
     * period ([longest], its digits the widest of their set): the owner, 30 November 2026, "the notification layout is still
     * changing". The shade sizes the countdown to its share of the row (autosizing); until 0.32 its width, and so its size,
     * stayed the same only with a font whose digits are all one width (Roboto's, Robolectric's) and only while the
     * countdown kept its length. Now:
     *
     * - **A font whose digits are all one width** (most phones'): the text as before, and where it has fewer characters
     *   than the period's longest (−59:59 where it began at −1:00:00), the missing digits and colons written beside it
     *   transparent, on the side towards the prayer ([rtl]: the shade lays the row out right to left, the prayer on the
     *   countdown's right). The same glyphs as the longest form, so exactly its width at any size.
     * - **A font whose digits differ in width**: each digit narrower than the widest of its set stands in the middle of a
     *   slot of that width (half the difference before it and half after: a transparent zero stretched with a
     *   [android.text.style.ScaleXSpan], spans a notification's text keeps), and what is left of the longest form's width
     *   (with a hair for kerning) on the side towards the prayer. Exactly, because the view then lays its text out with
     *   unrounded advances ([Steady.paintFlags]: linear text with subpixel positions), which scale with its size.
     *
     * Measured in the countdown view's own paint ([expanded]: the expanded view's), the shade's font as this process sees
     * it. The text plain where nothing needs doing (a font with digits of one width, the countdown at its longest), laid out
     * linear (second session: hinted, Roboto's "−7:47:59" and "−7:48:06" differed by a pixel at 80 px).
     */
    @Synchronized fun steady(ctx: Context, text: String, longest: String, expanded: Boolean, rtl: Boolean): Steady {
        val p = paints(ctx)
        val base = if (expanded) p.bigCount else p.count
        val paint = linear(base)
        val sets = (text + longest).mapNotNull { ch -> when (ch) { in '0'..'9' -> '0'; in '\u0660'..'\u0669' -> '\u0660'; else -> null } }.toSet()
        // (0.33, second session) Laid out linear even here: with hinted advances the shade's text engine nudges glyph pairs by
        // whole pixels (device kerning from the hinted outlines), so "−7:47:59" in Roboto at 80 px was 312 px wide and
        // "−7:48:06" 313 px (StatusSteadyTest, the expanded row): the countdown's edge moved by a pixel from second to second,
        // and in a share of the row at the edge of a size step its autosized size could too. Unhinted, the digits of such a
        // font are one width whatever their neighbours.
        if (sets.all { even(paint, it) }) {
            // (Round 11) And what is still left of the longest form's width (a "+" narrower than the "−" it is planned for,
            // with Arabic-Indic digits: StatusDayTest), as a transparent zero stretched to it, on the same side.
            val f = filled(text, longest, rtl)
            val zero = if (text.any { it in '٠'..'٩' }) '٠' else '0'
            val unit = adv(zero.toString(), paint)
            val rest = adv(widest(longest, paint), paint) - adv(f, paint)
            if (rest <= 0.01f || unit <= 0.01f) return Steady(f, base.flags or LINEAR)
            val sp = android.text.SpannableString(if (rtl) zero.toString() else "$zero$LRM").apply {
                setSpan(android.text.style.ScaleXSpan(rest / unit), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(android.text.style.ForegroundColorSpan(0), 0, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return Steady(if (rtl) android.text.SpannableStringBuilder(f).append(sp) else android.text.SpannableStringBuilder(sp).append(f), base.flags or LINEAR)
        }
        // The padding: a zero of the countdown's own digits, transparent and stretched to the width wanted (a glyph of the
        // font the digits are drawn in: a space may come from another font, at another width, depending on its neighbours).
        val zero = if (text.any { it in '\u0660'..'\u0669' }) '\u0660' else '0'
        val unit = adv(zero.toString(), paint).takeIf { it > 0.01f } ?: return Steady(text, null)
        val slots = sets.associateWith { z -> (0..9).maxOf { adv((z + it).toString(), paint) } }
        val sb = android.text.SpannableStringBuilder()
        fun pad(px: Float, mark: String = ""): CharSequence {
            val sp = android.text.SpannableString("$zero$mark")
            sp.setSpan(android.text.style.ScaleXSpan(px / unit), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(android.text.style.ForegroundColorSpan(0), 0, sp.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return sp
        }
        for (ch in text) {
            val slot = when (ch) { in '0'..'9' -> slots['0']; in '\u0660'..'\u0669' -> slots['\u0660']; else -> null }
            val extra = if (slot != null) slot - adv(ch.toString(), paint) else 0f
            if (extra > 0.001f) { sb.append(pad(extra / 2f)); sb.append(ch); sb.append(pad(extra / 2f)) } else sb.append(ch)
        }
        // (A font whose digits differ in width may kern them: a hair more is kept, so that what is left is never less than
        // nothing.)
        val target = Layout.getDesiredWidth(widest(longest, paint), paint) + KERN_EM * STEADY_PX
        val rest = target - Layout.getDesiredWidth(sb, paint)
        if (rest > 0.001f) { if (rtl) sb.append(pad(rest)) else sb.insert(0, pad(rest, LRM)) }
        return Steady(sb, base.flags or LINEAR, uneven = true)
    }

    /**
     * (25 December 2026) Between transparent digits and the countdown's sign after them (a shade laid out left to right),
     * transparent with them: between two Arabic-Indic numbers a sign is read right to left, and it stood on the figure's
     * right, "٢٠:٤٢−". With the mark it stands on its left, as in the Live Update ([StatusNotification.ltr]) and on Home.
     */
    private const val LRM = "\u200E"

    /**
     * [text] with what it lacks of [longest] (its digits and colons, as zeros of its own set and colons) written beside it
     * transparent, on the side towards the prayer ([rtl]: on its right); [text] itself where it lacks nothing.
     */
    private fun filled(text: String, longest: String, rtl: Boolean): CharSequence {
        val zero = if (text.any { it in '\u0660'..'\u0669' }) '\u0660' else '0'
        val digits = longest.count { it.isDigit() } - text.count { it.isDigit() }
        val colons = longest.count { it == ':' } - text.count { it == ':' }
        if (digits < 0 || colons < 0 || digits + colons == 0) return text
        // (Round 11) Each colon between two digits ("0:0", not "00:"): a colon with no digit after it is taken from another
        // font where the digits are Arabic-Indic (in Robolectric's fonts 53 px at 200 px against 41 between them), and the
        // countdown padded so was wider than its longest form, and drawn a step smaller (StatusDayTest).
        val fill = android.text.SpannableString((if (digits >= colons) zero.toString().repeat(digits - colons) + (":" + zero).repeat(colons)
            else zero.toString().repeat(digits) + ":".repeat(colons)) + if (rtl) "" else LRM)
        fill.setSpan(android.text.style.ForegroundColorSpan(0), 0, fill.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return if (rtl) android.text.SpannableStringBuilder(text).append(fill) else android.text.SpannableStringBuilder(fill).append(text)
    }

    /**
     * (Round 11) Of [titles] (prayer lines: name and time), the widest in the prayer's paint ([expanded]: the expanded
     * view's), its digits made the widest of their set: what the row is planned for, whichever prayer is shown.
     */
    @Synchronized fun widestTitle(ctx: Context, titles: List<String>, expanded: Boolean): String {
        val p = paints(ctx)
        val paint = linear(if (expanded) p.bigPrayer else p.prayer)
        return titles.map { widest(it, paint) }.maxBy { adv(it, paint) }
    }

    /**
     * (Round 11) [title] made exactly as wide as [longest] (the widest prayer line, [widestTitle]): a transparent zero of
     * its font, stretched ([android.text.style.ScaleXSpan]), on the side towards the countdown ([padEnd]: at the text's
     * end), and the text laid out linear, so that the shade's autosizing gives every prayer the same size. The prayer
     * line itself where it is the longest.
     */
    @Synchronized fun titleSteady(ctx: Context, title: String, longest: String, expanded: Boolean, padEnd: Boolean): Steady {
        val p = paints(ctx)
        val base = if (expanded) p.bigPrayer else p.prayer
        val paint = linear(base)
        val unit = adv("0", paint).takeIf { it > 0.01f } ?: return Steady(title, null)
        val rest = adv(longest, paint) - adv(title, paint)
        if (rest <= 0.001f) return Steady(title, base.flags or LINEAR)
        val pad = android.text.SpannableString("0").apply {
            setSpan(android.text.style.ScaleXSpan(rest / unit), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.ForegroundColorSpan(0), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val text = if (padEnd) android.text.SpannableStringBuilder(title).append(pad) else android.text.SpannableStringBuilder(pad).append(title)
        return Steady(text, base.flags or LINEAR)
    }

    /**
     * (0.33) The padding above the countdown that holds its autosized size to [HEIGHT_CAP] of the size planned for it
     * ([plan]), for a font whose digits differ in width ([steady]): the row's height less the countdown's line at that size.
     */
    @Synchronized fun heightCap(ctx: Context, plan: Plan, expanded: Boolean): Int {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val row = (if (expanded) BIG_ROW_DP else ROW_DP) * d
        val line = height("0", TextPaint(if (expanded) p.bigCount else p.count), plan.countPx * HEIGHT_CAP)
        return maxOf(0, (row - line).toInt())
    }

    /** [heightCap]'s share of the planned size: under it by more than the widths' rounding and a kerning hair. */
    const val HEIGHT_CAP = 0.97f

    /** The size [steady] measures at (the advances scale with the size). */
    private const val STEADY_PX = 200f
    /** Linear text with subpixel positions: advances neither hinted nor rounded. */
    private const val LINEAR = android.graphics.Paint.LINEAR_TEXT_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG
    /** The hair kept for kerning, of the text's size. */
    private const val KERN_EM = 0.01f

    /** The width [countdown] takes at [px] (for tests). */
    @Synchronized internal fun countWidth(ctx: Context, countdown: String, px: Float, expanded: Boolean = false): Float {
        val p = paints(ctx)
        val paint = if (expanded) p.bigCount else p.count
        return width(widest(countdown, paint), paint, px)
    }
}
