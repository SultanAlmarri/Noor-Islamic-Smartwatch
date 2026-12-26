package com.noor.app.adhan

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.noor.app.R
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.Haptics
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * (25 December 2026) Stop, from the ringing window's first frame. The window opens on its scene (or the colour of the
 * moment) before the screen is composed over it; until then there was no Stop to see or to touch, a second or more on a
 * phone just restarted, and the Adhan sounding. This is that button drawn by hand, light enough for the first frame:
 * [RingScreen]'s own gold Stop at its own place (`EarlyStopMatchesTest` holds the two to each other in every language and
 * at the largest text). It stands over the screen while that is composed and comes in under it, and goes ([giveWay]) once
 * the real one is whole and takes touches, so nothing is seen to change.
 *
 * It keeps the real one's rules: it acts when the finger lifts on it, once; a touch that began in its first moments
 * ([TAP_GUARD_MS]: the hand that was on the glass as it lit, a pocket) does nothing; and a touch beside it is not its own.
 * On a phone lying down, where Stop stands elsewhere, there is none.
 */
@RequiresApi(30)
@SuppressLint("ViewConstructor")
internal class EarlyStop(context: Context, private val onStop: () -> Unit) : ViewGroup(context) {
    private val d = Density(context)
    private val stop = Button(context)
    private var bars = android.graphics.Insets.NONE
    private var going = false

    init { tag = TAG; clipChildren = false; addView(stop) }

    /** Where the real Stop stands in a window [width] by [height], left, top, right, bottom (px); null: lying down. */
    private fun place(width: Int, height: Int): IntArray? = with(d) {
        val h = height.toDp()
        if (width > height && h < 520.dp) return null
        val short = h < 620.dp
        val across = minOf(width - bars.left - bars.right - 48.dp.roundToPx(), 440.dp.roundToPx())
        val tall = (if (short) STOP_HEIGHT_SHORT else STOP_HEIGHT).roundToPx()
        val foot = height - bars.bottom - (if (short) 14.dp else 28.dp).roundToPx() - 6.dp.roundToPx()
        val left = (width - (across + bars.left + bars.right + 48.dp.roundToPx())) / 2 + bars.left + 24.dp.roundToPx()
        intArrayOf(left, foot - tall, left + across, foot)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        // (As the screen's own [ringBars]: a bar Android hides over the lock screen keeps its place, so Stop stands still as it comes.)
        bars = android.graphics.Insets.max(insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()),
            insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()))
        requestLayout()
        return insets
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val at = place(r - l, b - t)
        if (at == null) { stop.layout(0, 0, 0, 0); return }
        stop.measure(MeasureSpec.makeMeasureSpec(at[2] - at[0], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(at[3] - at[1], MeasureSpec.EXACTLY))
        stop.layout(at[0], at[1], at[2], at[3])
    }

    /** The real Stop is there: this one goes, once no finger is on it. */
    fun giveWay() {
        going = true
        if (!stop.held) post { (parent as? ViewGroup)?.removeView(this) }
    }

    private inner class Button(context: Context) : View(context) {
        private val label = context.getString(R.string.adhan_screen_stop)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = RingInk.TrackEdge.toArgb(); strokeWidth = with(d) { 1.dp.toPx() } }
        private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(56, 255, 255, 255) }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RingInk.OnGold.toArgb() }
        private val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RingInk.OnGold.toArgb()
            typeface = runCatching { ResourcesCompat.getFont(context, R.font.plex_arabic_semibold) }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
        }
        /** When it was first drawn (uptime, ms); 0: not yet. */
        private var seenAt = 0L
        var held = false
            private set
        private var done = false

        init {
            contentDescription = label
            // (A screen reader's double tap comes here; so does [onTouchEvent]'s.)
            setOnClickListener { if (!done) { done = true; Haptics.play(this, Feel.CONFIRM); onStop() } }
        }

        override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            val (top, foot) = goldFor(1f)
            fill.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top.toArgb(), foot.toArgb(), Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            if (width == 0 || height == 0) return
            if (seenAt == 0L) seenAt = SystemClock.uptimeMillis()
            val w = width.toFloat(); val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, fill)
            if (held) canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, light)
            with(d) {
                val sign = 22.dp.roundToPx(); val gap = 8.dp.roundToPx()
                val room = width - 2 * 24.dp.roundToPx() - sign - gap
                val most = grownDp(19f).dp.toPx()
                words.textSize = fitting(most, room)
                val rtl = resources.configuration.layoutDirection == LAYOUT_DIRECTION_RTL
                // (Not measureText: it rounds up.)
                val wide = words.getRunAdvance(label, 0, label.length, 0, label.length, rtl, label.length)
                val text = ceil(wide).toInt()
                // (Android centres a line by its width in whole pixels, made even: in its own box it may stand one to the right.)
                val inBox = (text - (wide.toInt() and 1.inv())) shr 1
                val x = ((width - (sign + gap + text)) / 2f).roundToInt()
                // Its sign: Material's rounded square, 6 to 18 of its 24, in the reading's direction before the word.
                val sx = if (rtl) x + text + gap else x
                // (One line of Compose is as high as its letters' own rise and fall; the row is as high as the higher of the two.)
                val f = words.fontMetricsInt
                val line = f.descent - f.ascent
                val row = maxOf(line, sign)
                val top = ((height - row) / 2f).roundToInt()
                val sy = top + ((row - sign) / 2f).roundToInt()
                val k = sign / 24f
                canvas.drawRoundRect(sx + 6 * k, sy + 6 * k, sx + 18 * k, sy + 18 * k, 2 * k, 2 * k, ink)
                canvas.drawText(label, ((if (rtl) x else x + sign + gap) + inBox).toFloat(), (top + ((row - line) / 2f).roundToInt() - f.ascent).toFloat(), words)
            }
            val e = edge.strokeWidth / 2f
            canvas.drawRoundRect(e, e, w - e, h - e, h / 2f - e, h / 2f - e, edge)
        }

        /**
         * The largest size of the word that fits, in the real button's steps: 15 sp and up by 1 sp, [most] px at the most
         * (at the largest text sizes 15 sp are more than that: then [most]).
         */
        private fun fitting(most: Float, room: Int): Float = with(d) {
            val least = minOf(15.sp.toPx(), most); val step = 1.sp.toPx()
            var i = floor((most - least) / step + 0.001f).toInt().coerceAtLeast(0)
            while (i > 0) { words.textSize = least + i * step; if (words.measureText(label) <= room) break; i-- }
            least + i * step
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> hold(seenAt != 0L && ev.eventTime - seenAt >= TAP_GUARD_MS)
                MotionEvent.ACTION_MOVE -> if (held && !inside(ev)) hold(false)
                MotionEvent.ACTION_UP -> { val tapped = held && inside(ev); hold(false); if (tapped) performClick(); if (going) giveWay() }
                MotionEvent.ACTION_CANCEL -> { hold(false); if (going) giveWay() }
            }
            return true
        }

        private fun inside(ev: MotionEvent) = ev.x >= 0 && ev.y >= 0 && ev.x < width && ev.y < height

        /** Pressed, it gives a little and brightens, as the real one. */
        private fun hold(on: Boolean) {
            if (held == on) return
            held = on; invalidate()
            val to = if (on) 0.96f else 1f
            animate().scaleX(to).scaleY(to).setDuration(if (on) 90 else 200).start()
        }
    }

    /** [grown], outside a composition: dp. */
    private fun grownDp(base: Float) = base * d.fontScale.coerceAtMost(1.3f)

    companion object { const val TAG = "early_stop" }
}
