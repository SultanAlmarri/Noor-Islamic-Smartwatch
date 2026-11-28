package com.noor.app.notify

import android.content.Context
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.LayoutInflater
import android.widget.TextView
import com.noor.app.R

/**
 * (0.27) The size of the countdown in Minhad's own notification (its custom views), fitted to the room the shade gives
 * it (the owner, 28 November 2026: "it should be smaller considering the room, and it should be larger considering how
 * much space it has").
 *
 * A notification's custom view cannot measure itself at draw time and tell Minhad, and Android's own autosizing needs a
 * view of fixed width, which the countdown is not (it stands beside the prayer, which gives way to it). So the size is
 * worked out here, as the view will be laid out: the paints of the layout's own text views (inflated from the same
 * layouts), the countdown's text with every digit made the widest digit of its set (so the size is the same every second
 * and changes only when the text gets a digit more or less: 9:59 to 10:00, seconds shown or not), and the room estimated
 * from the screen ([room]). Both sizes shrink together from their largest (the countdown's, the largest the row's height
 * holds; the prayer's, its title size) until both fit, the countdown never below [COLLAPSED_MIN_DP]; whatever the real
 * room, the countdown is never cut: the layout gives it its width first and the prayer shrinks (and, last of all, is
 * shortened with dots) in what is left.
 */
internal object CountdownFit {
    /** The collapsed row: 30 dp of Android's 48 (the date and place line has the rest). */
    const val ROW_DP = 30f
    const val COLLAPSED_MAX_DP = 26f
    const val COLLAPSED_MIN_DP = 16f
    /** The prayer's own autosizing range in the collapsed row (notification_status.xml). */
    const val PRAYER_MAX_SP = 16f
    const val PRAYER_MIN_SP = 11f
    const val COLLAPSED_GAP_DP = 8f
    const val EXPANDED_MAX_DP = 40f
    const val EXPANDED_MIN_DP = 20f
    const val EXPANDED_GAP_DP = 12f
    /** The prayer beside the expanded countdown is never made smaller than this. */
    const val EXPANDED_PRAYER_MIN_SP = 13f

    /** The room the shade gives the custom views, in px: collapsed and expanded. */
    data class Room(val collapsedPx: Float, val expandedPx: Float)

    /**
     * The collapsed sizes (px): the countdown's, and the prayer's that the layout should reach at the estimated room.
     * [fits] (0.27 review): whether the prayer's text fits whole beside the countdown there, at its smallest at most; where
     * it does not, the notification shows the prayer's name alone (a cut time, "Maghrib · 5:…", is never shown).
     */
    data class Collapsed(val countPx: Float, val prayerPx: Float, val fits: Boolean = true)

    /**
     * The expanded sizes (px). [stacked]: the prayer's name and its time on two lines beside a large countdown (the whole
     * line beside it when the countdown has its largest size with room to spare).
     */
    data class Expanded(val countPx: Float, val prayerPx: Float, val stacked: Boolean, val fits: Boolean = true)

    /** Whether the phone is a Samsung (One UI's shade gives a custom view less room); replaceable in tests. */
    @Volatile internal var samsung: () -> Boolean = { android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true) }

    /**
     * The room, estimated from the screen: its shorter side (the shade on a phone has about the same width either way
     * round; a notification is built once for both), at most 600 dp, less the shade's margins, the notification's icon and
     * its expand button. On Android's own shade (Android 12 to 16, Pixel): 16 dp each side of the card, the content 52 dp
     * from its start, the expand button 56 dp at its end collapsed (16 dp expanded, where the button is in the header).
     * On One UI: 191 dp in all, measured on the owner's Galaxy (a 411 dp screen gave the collapsed row 220 dp), for both
     * (nothing is known of One UI's expanded custom view, so it is given no more). Then 4 % less, for the maker's font.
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

    private class Paints(val count: TextPaint, val prayer: TextPaint, val bigCount: TextPaint, val bigPrayer: TextPaint) {
        /** The expanded prayer's own size (its text appearance's), read before any measuring changes the paint. */
        val title = bigPrayer.textSize
    }
    @Volatile private var cached: Pair<String, Paints>? = null

    /**
     * The paints of the layouts' own text views, as the shade will draw them (cached per configuration; the ticker's
     * thread and a rebuild may ask at once, so the measuring functions are synchronized).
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
        val p = Paints(paint(small, R.id.status_countdown_text), paint(small, R.id.status_prayer), paint(big, R.id.status_countdown_text), paint(big, R.id.status_prayer))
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
        return Layout.getDesiredWidth(text, paint)
    }

    /**
     * The height of one line of [text] at [px], as the countdown view draws it: without font padding, and with its own
     * font's line height even for Arabic-Indic digits (the layouts set fallbackLineSpacing false: the Arabic font's tall
     * line, made for its marks, left the digits small and high in the row; the digits themselves fit Roboto's line).
     */
    private fun height(text: String, paint: TextPaint, px: Float): Int {
        paint.textSize = px
        val b = StaticLayout.Builder.obtain(text, 0, text.length, paint, 100_000).setIncludePad(false)
        if (android.os.Build.VERSION.SDK_INT >= 28) b.setUseLineSpacingFromFallbacks(false)
        return b.build().height
    }

    /**
     * The countdown (with its gap) never takes more than this share of the estimated room, whatever room the prayer
     * leaves it: so the prayer keeps a quarter, and a shade a fifth narrower than estimated still holds the countdown whole.
     */
    const val COUNT_SHARE = 0.75f

    /** The largest size from [max] down to [min], in half-dp steps, at which [cw] is at most [COUNT_SHARE] of [room]. */
    private inline fun capped(room: Float, max: Float, min: Float, d: Float, cw: (Float) -> Float): Float {
        var c = max
        while (c > min && cw(c) > room * COUNT_SHARE) c -= 0.5f * d
        return maxOf(c, min)
    }

    /**
     * (0.27 review) The size a text view really draws the prayer at: its autosizing works in whole pixels (11 sp at 1.3x
     * on a 3x screen, 42.9 px, is drawn at 43 px), and a font's widths can jump between the two (an Arabic line measured
     * 267 px at 42.9 and 276 px at 43, and was shortened by three letters where it had been measured as fitting). Whether
     * the prayer fits whole (the view makes it as small as its smallest before it shortens it) is decided at this size: a
     * cut time must never be shown.
     */
    private fun drawnPx(px: Float): Float = kotlin.math.ceil(px.toDouble()).toFloat()

    /** Sizes are kept to half-dp steps, so a size is the same from one second to the next. */
    private fun step(px: Float, density: Float): Float = (Math.floor((px / density * 2f).toDouble()).toFloat() / 2f) * density

    /**
     * Shrinks the countdown (from [cMax] to [cMin]) and the prayer (from [pMax] to [pMin]) together until
     * [cw] + [pw] fits [room]; the countdown's size.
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
     * The collapsed countdown's size for [countdown] beside [prayer] in [roomPx]. Its largest is [COLLAPSED_MAX_DP], or
     * less where the row's 30 dp cannot hold the line.
     */
    @Synchronized fun collapsed(ctx: Context, countdown: String, prayer: String, roomPx: Float): Collapsed {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val sd = ctx.resources.displayMetrics.scaledDensity
        val text = widest(countdown, p.count)
        return memo("c|${cached?.first}|$text|$prayer|$roomPx") { collapsed(p, d, sd, text, prayer, roomPx) } as Collapsed
    }

    private fun collapsed(p: Paints, d: Float, sd: Float, text: String, prayer: String, roomPx: Float): Collapsed {
        var max = COLLAPSED_MAX_DP * d
        while (max > COLLAPSED_MIN_DP * d && height(text, p.count, max) > ROW_DP * d) max -= 0.5f * d
        val gap = COLLAPSED_GAP_DP * d
        max = capped(roomPx, max, COLLAPSED_MIN_DP * d, d) { width(text, p.count, it) + gap }
        val (c, pr) = shrink(roomPx, max, COLLAPSED_MIN_DP * d, PRAYER_MAX_SP * sd, PRAYER_MIN_SP * sd,
            { width(text, p.count, it) + gap }, { width(prayer, p.prayer, it) })
        val cs = step(c, d)
        return Collapsed(cs, pr, width(text, p.count, cs) + gap + width(prayer, p.prayer, drawnPx(PRAYER_MIN_SP * sd)) <= roomPx)
    }

    /**
     * The expanded countdown's size: the whole prayer line beside it at the countdown's largest size if it fits so;
     * otherwise the name over the time, and both shrink together as needed (the prayer down to [EXPANDED_PRAYER_MIN_SP]).
     */
    @Synchronized fun expanded(ctx: Context, countdown: String, name: String, time: String, line: String, roomPx: Float): Expanded {
        val p = paints(ctx)
        val d = ctx.resources.displayMetrics.density
        val sd = ctx.resources.displayMetrics.scaledDensity
        val text = widest(countdown, p.bigCount)
        return memo("e|${cached?.first}|$text|$name|$time|$line|$roomPx") { expanded(p, d, sd, text, name, time, line, roomPx) } as Expanded
    }

    private fun expanded(p: Paints, d: Float, sd: Float, text: String, name: String, time: String, line: String, roomPx: Float): Expanded {
        val title = p.title.takeIf { it > 0f } ?: (14f * sd)
        val gap = EXPANDED_GAP_DP * d
        val max = capped(roomPx, EXPANDED_MAX_DP * d, EXPANDED_MIN_DP * d, d) { width(text, p.bigCount, it) + gap }
        if (max >= EXPANDED_MAX_DP * d && width(text, p.bigCount, max) + gap + width(line, p.bigPrayer, title) <= roomPx) return Expanded(step(max, d), title, false)
        val (c, pr) = shrink(roomPx, max, EXPANDED_MIN_DP * d, title, minOf(title, EXPANDED_PRAYER_MIN_SP * sd),
            { width(text, p.bigCount, it) + gap }, { maxOf(width(name, p.bigPrayer, it), width(time, p.bigPrayer, it)) })
        val cs = step(c, d)
        return Expanded(cs, pr, true, width(text, p.bigCount, cs) + gap + maxOf(width(name, p.bigPrayer, pr), width(time, p.bigPrayer, pr)) <= roomPx)
    }

    /**
     * The last sizes worked out (the ticker asks every second with the same texts: the same answer, without measuring).
     */
    private val memos = object : LinkedHashMap<String, Any>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?): Boolean = size > 16
    }
    private inline fun memo(key: String, make: () -> Any): Any = memos[key] ?: make().also { memos[key] = it }

    /** The width [countdown] takes at [px] in the collapsed layout (for tests). */
    @Synchronized internal fun countWidth(ctx: Context, countdown: String, px: Float, expanded: Boolean = false): Float {
        val p = paints(ctx)
        val paint = if (expanded) p.bigCount else p.count
        return width(widest(countdown, paint), paint, px)
    }
}
