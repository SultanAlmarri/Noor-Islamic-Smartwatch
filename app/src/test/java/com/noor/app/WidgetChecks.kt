package com.noor.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import com.noor.app.widget.Built

/**
 * What the widgets' tests share (0.33): a widget's views applied and laid out as a home screen does, and the contrast of
 * each of its texts against the pixels drawn under it ([WidgetGalleryTest], [WidgetContrastTest]: one definition of the
 * floor for both).
 */
internal object WidgetChecks {
    /** The gallery's wallpaper: what is under a see-through widget (a middling colour, as `WidgetLooks.WALLPAPER`). */
    const val WALLPAPER = 0xFF7A6A72.toInt()

    /** The views applied and laid out at [pw]×[ph] px (at [size], the layout a home screen picks for it from a map). */
    fun lay(app: Context, views: RemoteViews, pw: Int, ph: Int, size: SizeF? = null): FrameLayout {
        val frame = FrameLayout(app)
        val v = if (size == null) views.apply(app, frame) else applyAt(views, app, frame, size)
        frame.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        frame.layout(0, 0, pw, ph)
        return frame
    }

    /** As AppWidgetHostView applies a map of layouts: the one RemoteViews itself picks for [size] (a hidden method). */
    private fun applyAt(views: RemoteViews, app: Context, parent: ViewGroup, size: SizeF): View {
        val m = RemoteViews::class.java.declaredMethods.first { it.name == "getRemoteViewsToApply" && it.parameterTypes.size == 2 && it.parameterTypes[1] == SizeF::class.java }
        m.isAccessible = true
        return (m.invoke(views, app, size) as RemoteViews).apply(app, parent)
    }

    /** A text under the floor: its role, words and contrast with what is under it. */
    class Low(val role: String, val text: String, val ratio: Double) {
        override fun toString() = "$role \"$text\" %.1f:1".format(ratio)
    }

    /** The floor: 4.5:1 over plain backgrounds, 3:1 over the sky or the wallpaper ([sky]). */
    fun floor(sky: Boolean) = if (sky) 3.0 else 4.5

    /**
     * Texts of [b] whose colour is below the floor against the pixels drawn under them: [bareRoot] is the same widget
     * drawn without its text (`WidgetInk.hideText`, the countdown's row hidden), over the gallery's wallpaper.
     */
    fun lowContrast(b: Built, bareRoot: ViewGroup, w: Int, h: Int, sky: Boolean): List<Low> = examine(b, bareRoot, w, h, sky).first

    /**
     * As [lowContrast], and a signature of everything the widget draws: the pixels under its text (the background, the
     * capsule, the bar, the ring, the arc and its glow) and each text's words, place, size and colour. Two widgets with
     * the same signature are the same picture.
     */
    fun examine(b: Built, bareRoot: ViewGroup, w: Int, h: Int, sky: Boolean): Pair<List<Low>, Int> {
        val out = ArrayList<Low>()
        val bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Over the gallery's wallpaper, as drawn.
        Canvas(bg).apply { drawColor(WALLPAPER); bareRoot.draw(this) }
        val d = bareRoot.resources.displayMetrics.density
        for (t in b.design.drawn) {
            val rr = Rect((t.ink.left * d).toInt(), (t.ink.top * d).toInt(), (t.ink.right * d).toInt(), (t.ink.bottom * d).toInt())
            if (!rr.intersect(0, 0, w, h)) continue
            var rs = 0.0; var gs = 0.0; var bs = 0.0; var n = 0
            for (y in rr.top until rr.bottom step 2) for (x in rr.left until rr.right step 2) {
                val p = bg.getPixel(x, y); rs += (p shr 16 and 255); gs += (p shr 8 and 255); bs += (p and 255); n++
            }
            if (n == 0) continue
            val under = android.graphics.Color.rgb((rs / n).toInt(), (gs / n).toInt(), (bs / n).toInt())
            val color = t.color
            val a = (color ushr 24) / 255f
            fun mix(c: Int, u: Int) = (c * a + u * (1 - a)).toInt()
            val fg = android.graphics.Color.rgb(mix(color shr 16 and 255, under shr 16 and 255), mix(color shr 8 and 255, under shr 8 and 255), mix(color and 255, under and 255))
            val k = ratio(fg, under)
            if (k < floor(sky)) out += Low(t.role, t.text, k)
        }
        val px = IntArray(w * h).also { bg.getPixels(it, 0, w, 0, 0, w, h) }
        val texts = b.design.drawn.map { listOf(it.role, it.text, Math.round(it.size * 20), Math.round(it.ink.left * 4), Math.round(it.ink.top * 4), it.color) }
        bg.recycle()
        return out to listOf(px.contentHashCode(), texts, b.design.count?.let { listOf(Math.round(it.scale * 400), Math.round(it.left * 4), Math.round(it.top * 4)) }).hashCode()
    }

    fun ratio(a: Int, b: Int): Double {
        fun lum(c: Int): Double {
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
        }
        val l1 = lum(a); val l2 = lum(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }
}
