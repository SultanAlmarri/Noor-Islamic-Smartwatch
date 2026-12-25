package com.noor.wear.tile

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 0.37: the sizes at which a tile's texts are whole on this watch. A tile cannot fit a text to its place by itself: its
 * renderer ends a line that is too long with dots, and a column that is too tall slides under the button at the tile's
 * foot. Until 0.36 that cut the next prayer's name and time on the Minhad tile in German and Spanish, and at the largest
 * text hid the next two prayers on the prayer tile and the prayer's line on the weather tile. So the layout is measured
 * first, in the watch's own letters at the user's text size. What fits keeps its size; the rest steps down until it does.
 */
internal class TileFit(context: Context, device: DeviceParameters) {
    private val metrics = context.resources.displayMetrics
    private val screen = device.screenWidthDp.toFloat()
    /** The Material tile layout's own step from small to large round screens. */
    private val large = device.screenHeightDp >= 225

    /** How wide a line may be: the title at the top, the tile's middle, the words of the button at its foot. */
    val title = screen * (1 - 2 * 0.145f) - 2f
    val middle = screen * 0.83f
    val button = screen * (1 - 2 * (if (large) 0.26f else 0.24f)) - 31f

    /** The dp a text of [sp] is drawn at with the user's text size (Android 14's own curve included), and back. */
    fun dp(sp: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics) / metrics.density
    @Suppress("DEPRECATION")
    fun sp(dp: Float): Float = if (Build.VERSION.SDK_INT >= 34) TypedValue.deriveDimension(TypedValue.COMPLEX_UNIT_SP, dp * metrics.density, metrics)
    else dp * metrics.density / metrics.scaledDensity

    private fun paint(dp: Float, weight: Int) = TextPaint().apply { textSize = dp * metrics.density; typeface = Typeface.create(Typeface.DEFAULT, weight, false) }
    fun width(text: String, dp: Float, weight: Int = MEDIUM): Float = paint(dp, weight).measureText(text) / metrics.density
    /** The height of [text] in one line, its script's own letters counted (and no font padding, as the tile's renderer draws it). */
    fun height(text: String, dp: Float, weight: Int = MEDIUM): Float {
        val p = paint(dp, weight)
        return StaticLayout.Builder.obtain(text, 0, text.length, p, ceil(p.measureText(text)).toInt() + 2).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setUseLineSpacingFromFallbacks(true).build().height / metrics.density
    }

    /** [text] broken over as many lines of [room] dp as it takes: how many, and their height. */
    fun block(text: String, dp: Float, room: Float, weight: Int = MEDIUM): Pair<Int, Float> = StaticLayout.Builder
        .obtain(text, 0, text.length, paint(dp, weight), (room * metrics.density).toInt()).setIncludePad(false).setUseLineSpacingFromFallbacks(true).build()
        .let { it.lineCount to it.height / metrics.density }

    /** [text] in one line of [room] dp: the dp of its own size [sp] times [q], or as much less as it takes; not under [least]. */
    fun line(text: String, sp: Float, room: Float, least: Float, weight: Int = MEDIUM, q: Float = 1f): Float {
        val own = dp(sp)
        val want = (own * q).coerceAtLeast(minOf(least, own))
        val w = width(text, want, weight)
        return if (w <= room) want else (want * room / w * 0.985f).coerceAtLeast(minOf(least, own))
    }

    /** The sp to write a text at that was to be [asked] sp and is [drawn] dp tall: [asked] itself when nothing changed. */
    fun size(asked: Float, drawn: Float): Float = if (abs(drawn - dp(asked)) < 0.05f) asked else sp(drawn)

    /** The words of the button at the tile's foot: their sp ([sp] where they fit) and lines (two where one would be too small to read). */
    fun button(text: String, sp: Float): Pair<Float, Int> = line(text, sp, button, 0f, BOLD).let { if (it >= 11.5f) size(sp, it) to 1 else size(sp, 11.5f) to 2 }

    private fun top(titleText: String, titleDp: Float, titleWeight: Int) =
        3f + 24f + (if (large) 4f else 2f) + height(titleText, titleDp, titleWeight) + (if (large) 6f else 4f)

    /** The tile's middle, dp: what the title (in [titleDp]) and the foot (at least [footLeast] high) leave of the screen. [foot]: null = the button. */
    fun room(titleText: String, titleDp: Float, titleWeight: Int, foot: Pair<String, Float>? = null, footLeast: Float = 0f): Float {
        val bottom = if (foot == null) 49f + 4f else 6f + maxOf(footLeast, height(foot.first, foot.second)) + screen * 0.052f
        return screen - top(titleText, titleDp, titleWeight) - bottom - SPARE
    }

    /** The same with nothing at the tile's foot (measured: the renderer cuts at 0.82 of the screen). */
    fun roomAlone(titleText: String, titleDp: Float, titleWeight: Int): Float = screen * 0.80f - top(titleText, titleDp, titleWeight) - SPARE

    /** The largest share (1 = its own size) at which [total] dp of a column fits in [room]; [LEAST] when none does. */
    fun share(room: Float, total: (Float) -> Float): Float {
        var q = 1f
        while (q > LEAST && total(q) > room) q -= 0.03f
        return q.coerceAtLeast(LEAST)
    }

    companion object {
        const val LEAST = 0.55f
        /** Left over in a column, dp: the renderer rounds each of its lines up, and what is too much is cut off the last one's feet (Bengali). */
        private const val SPARE = 1.5f
        const val MEDIUM = LayoutElementBuilders.FONT_WEIGHT_MEDIUM
        const val BOLD = LayoutElementBuilders.FONT_WEIGHT_BOLD
    }
}
