package com.noor.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.noor.prayer.Prayer
import kotlin.math.ceil

/** What one text on a widget is, for the tests: its role, words, size (dp), its ink and the box it was given (dp). */
internal class Drawn(val role: String, val text: String, val size: Float, val ink: RectF, val box: RectF, val color: Int, val block: Int)

/**
 * (0.33) Where a part that is not text stands (a sign, the bar, the ring, the sky's arc), in dp: for the editor, where
 * a touch on the widget's picture chooses the part touched. Never read when a widget is drawn for the home screen.
 */
internal class Spot(val role: String, val box: RectF)

/** One picture of a widget's content, placed at [rect] (dp, from the widget's left and top). */
internal class Block(val rect: RectF, val bitmap: Bitmap)

/**
 * Where the live countdown (its picture and seconds wheel) stands, in dp, and its scale (of the wheel's 40 dp). [anchor]
 * says which of its edges holds when it comes out narrower than its box (0 the left, 0.5 the middle, 1 the right).
 */
internal class CountSpot(val left: Float, val top: Float, val scale: Float, val width: Float, val height: Float, val secondsScale: Float = 1f, val anchor: Float = 0f)

/** A widget as drawn for one size (0.24): its background picture, its blocks, the live countdown, and what it says. */
internal class Design(val wDp: Float, val hDp: Float, val back: Bitmap?, val blocks: List<Block>, val count: CountSpot?, val drawn: List<Drawn>,
                      val spots: List<Spot> = emptyList()) {
    /** The colours it was drawn in (and whether a colour of one's own gave way to a legible one). */
    var looks: WidgetLooks? = null
    /** (0.27) The layout it was composed in, and the scale it is shown at (its base size to the widget's). */
    var layout: WidgetLayout = WidgetLayout.AUTO
    var scale: Float = 1f
    /** (0.32) What the editor needs to know of it ([WidgetOffers]), worked out when asked; null for the invitation to choose a place. */
    var factsOf: (() -> WidgetFacts)? = null
    val facts: WidgetFacts? by lazy { factsOf?.invoke() }

    /**
     * (0.27) This design, composed at its layout's base size, shown in a widget of [w]×[h] dp at [s] times its size from
     * ([ox], [oy]): its pictures (already drawn at that scale), the countdown and what it says, placed there; [back]
     * fills the whole widget. The seconds wheel is never drawn larger than it was made (40 dp): past that the seconds
     * stay at 40 dp, the countdown held at its [CountSpot.anchor] edge.
     */
    fun placed(w: Float, h: Float, s: Float, ox: Float, oy: Float, back: Bitmap?, context: Context, leading: () -> String, seconds: Boolean): Design {
        fun t(r: RectF) = RectF(ox + r.left * s, oy + r.top * s, ox + r.right * s, oy + r.bottom * s)
        val c = count?.let { c ->
            val scale = c.scale * s
            // (0.35) The wheel is made at WidgetDesigns.MAX_WHEEL (64 dp), 1.6 times the 40 dp of [scale] 1.
            val ss = minOf(c.secondsScale, WidgetDesigns.MAX_WHEEL / 40f / scale)
            val w0 = c.width * s
            val w1 = if (ss < c.secondsScale && seconds) CountPicture.widthDp(context, leading(), scale, true, secondsScale = ss) + 1f else w0
            CountSpot(ox + c.left * s + (w0 - w1) * c.anchor, oy + c.top * s, scale, w1, c.height * s, ss, c.anchor)
        }
        return Design(w, h, back, blocks.map { Block(t(it.rect), it.bitmap) }, c,
            drawn.map { Drawn(it.role, it.text, it.size * s, t(it.ink), t(it.box), it.color, it.block) }, spots.map { Spot(it.role, t(it.box)) })
            .also { it.looks = looks; it.layout = layout; it.scale = s; it.factsOf = factsOf }
    }
}

/**
 * A widget's surface while it is composed (0.24), in dp. Compositions place things from the reading edge ([x] from
 * the start, so an Arabic widget is the English one mirrored, its digits and countdown never reversed); each
 * [block] becomes one picture, as small as its ink, drawn at the screen's density.
 */
internal class Sheet(val context: Context, val wDp: Float, val hDp: Float, val rtl: Boolean, val density: Float) {
    private class Op(val bounds: RectF, val draw: (Canvas) -> Unit)

    private val blocks = ArrayList<Block>()
    private val drawn = ArrayList<Drawn>()
    private val spots = ArrayList<Spot>()
    /** What has been written so far (each text's place and colour). */
    val texts: List<Drawn> get() = drawn
    private var ops: ArrayList<Op>? = null
    var count: CountSpot? = null

    /** A start-relative box [x, x + w) in the widget's left-to-right coordinates. */
    fun absLeft(x: Float, w: Float): Float = if (rtl && mirror) wDp - x - w else x

    /** False while drawing what is never mirrored in Arabic (the sky: the Sun rises on the same side in either language). */
    var mirror = true

    enum class Align { START, END, CENTER }

    fun block(fn: () -> Unit) {
        val mine = ArrayList<Op>()
        ops = mine
        val drawnFrom = drawn.size
        fn()
        ops = null
        if (mine.isEmpty()) return
        val u = RectF(mine[0].bounds)
        for (o in mine) u.union(o.bounds)
        // A little air round the ink (smoothing), and whole pixels.
        u.inset(-2f, -2f)
        u.left = maxOf(0f, kotlin.math.floor(u.left * density) / density); u.top = maxOf(0f, kotlin.math.floor(u.top * density) / density)
        u.right = minOf(wDp, ceil(u.right * density) / density); u.bottom = minOf(hDp, ceil(u.bottom * density) / density)
        if (u.width() <= 0f || u.height() <= 0f) return
        val bmp = Bitmap.createBitmap(maxOf(1, (u.width() * density + 0.5f).toInt()), maxOf(1, (u.height() * density + 0.5f).toInt()), Bitmap.Config.ARGB_8888)
        bmp.density = context.resources.displayMetrics.densityDpi
        val c = Canvas(bmp)
        c.scale(density, density)
        c.translate(-u.left, -u.top)
        for (o in mine) o.draw(c)
        for (i in drawnFrom until drawn.size) drawn[i] = drawn[i].let { Drawn(it.role, it.text, it.size, it.ink, it.box, it.color, blocks.size) }
        blocks += Block(u, bmp)
    }

    private fun op(bounds: RectF, draw: (Canvas) -> Unit) {
        val o = ops
        if (o != null) o += Op(bounds, draw) else block { op(bounds, draw) }
    }

    fun width(line: WidgetInk.Line) = WidgetInk.width(context, line)

    /**
     * [line] in the box [x, x + boxW) (from the start) on [baseline], aligned in it; returns its ink (dp, absolute).
     * The line must already fit ([fit]).
     */
    fun text(line: WidgetInk.Line, x: Float, baseline: Float, boxW: Float, align: Align, role: String): RectF {
        // Nothing to write (a part hidden by the options): nothing drawn, nothing said.
        if (line.runs.isEmpty() || line.text.isBlank()) return RectF()
        val lw = width(line)
        val inBox = when (align) { Align.START -> 0f; Align.END -> boxW - lw; Align.CENTER -> (boxW - lw) / 2 }
        val left = absLeft(x + inBox, lw)
        val ink = WidgetInk.ink(context, line).apply { offset(left, baseline) }
        val boxAbs = RectF(absLeft(x, boxW), baseline - WidgetInk.ascent(line.maxSize) * 1.25f, absLeft(x, boxW) + boxW, baseline + WidgetInk.descent(line.maxSize) * 1.2f)
        drawn += Drawn(role, line.text, line.runs.first().size, RectF(ink), boxAbs, line.runs.first().color, -1)
        op(RectF(ink)) { c -> WidgetInk.draw(context, c, line, left, baseline) }
        return ink
    }

    fun icon(p: Prayer, x: Float, top: Float, size: Float, color: Int) {
        val left = absLeft(x, size)
        spots += Spot("icon", RectF(left, top, left + size, top + size))
        op(RectF(left, top, left + size, top + size)) { c -> WidgetInk.icon(c, p, left, top, size, color) }
    }

    /** A shape in a start-relative box; [draw] gets the absolute box. (0.33) [role]: the part it is, for the editor ([Spot]). */
    fun shape(x: Float, top: Float, w: Float, h: Float, role: String? = null, draw: (Canvas, RectF) -> Unit) {
        val r = RectF(absLeft(x, w), top, absLeft(x, w) + w, top + h)
        if (role != null) spots += Spot(role, RectF(r))
        op(RectF(r)) { c -> draw(c, r) }
    }

    /** A picture (the countdown before Android 12) in a start-relative box. */
    fun picture(bmp: Bitmap, x: Float, top: Float, w: Float, h: Float, role: String, text: String, size: Float, color: Int, inkH: Float = h) {
        val r = RectF(absLeft(x, w), top, absLeft(x, w) + w, top + h)
        drawn += Drawn(role, text, size, RectF(r.left, r.top, r.right, r.top + inkH), RectF(r), color, -1)
        op(RectF(r)) { c -> if (!WidgetInk.hideText) c.drawBitmap(bmp, null, r, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
    }

    /** The live countdown at a start-relative box. */
    fun countAt(x: Float, top: Float, scale: Float, w: Float, h: Float, text: String, size: Float, color: Int, secondsScale: Float = 1f, align: Align = Align.START, inkH: Float = h) {
        val left = absLeft(x, w)
        val anchor = when (align) { Align.CENTER -> 0.5f; Align.START -> if (rtl && mirror) 1f else 0f; Align.END -> if (rtl && mirror) 0f else 1f }
        count = CountSpot(left, top, scale, w, h, secondsScale, anchor)
        // (0.35) Its ink: from its picture's top to the digits' foot (the picture's foot is air under them).
        drawn += Drawn("countdown", text, size, RectF(left, top, left + w, top + inkH), RectF(left, top, left + w, top + h), color, -1)
    }

    /** (0.33) Where a part stands that is drawn inside a larger shape (the sky's arc inside its whole-widget picture). */
    fun spot(role: String, x: Float, top: Float, w: Float, h: Float) { spots += Spot(role, RectF(absLeft(x, w), top, absLeft(x, w) + w, top + h)) }

    fun design(back: Bitmap?) = Design(wDp, hDp, back, blocks.toList(), count, drawn.toList(), spots.toList())
}
