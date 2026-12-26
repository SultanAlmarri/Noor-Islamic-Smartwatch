package com.noor.face

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader

import android.graphics.Typeface
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Background
import com.noor.prayer.face.ColorRole
import com.noor.prayer.face.Edge
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceFont
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Marks
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** (0.32) Text under this share of the radius is filled, not outlined, on always-on. */
private const val SMALL_OUTLINE = 0.2f

/** The typefaces a face may use; each app loads them from its own bundled fonts (the same files in both). */
class FaceFonts(val light: Typeface, val regular: Typeface, val medium: Typeface, val kufi: Typeface) {
    fun main(f: FaceFont): Typeface = when (f) { FaceFont.LIGHT -> light; FaceFont.REGULAR -> regular; FaceFont.MEDIUM -> medium; FaceFont.KUFI -> kufi }
    fun body(f: FaceFont): Typeface = when (f) { FaceFont.KUFI -> kufi; FaceFont.MEDIUM -> medium; else -> regular }
    fun strong(f: FaceFont): Typeface = when (f) { FaceFont.KUFI -> kufi; else -> medium }

    companion object {
        /** The platform's sans-serif, for tests and as a last resort. */
        val SYSTEM = FaceFonts(Typeface.create("sans-serif-light", Typeface.NORMAL), Typeface.DEFAULT, Typeface.create("sans-serif-medium", Typeface.NORMAL), Typeface.DEFAULT_BOLD)
    }
}

/**
 * The moment being drawn. Mutable and reused, so a frame allocates nothing: the watch fills it from its clock, the
 * phone's preview from its own.
 */
class FaceFrame {
    var hour = 10; var minute = 9; var second = 30
    var ambient = false
    /** Pixel shift on always-on (burn-in protection), in pixels. */
    var shiftX = 0f; var shiftY = 0f

    fun set(hour: Int, minute: Int, second: Int, ambient: Boolean): FaceFrame { this.hour = hour; this.minute = minute; this.second = second; this.ambient = ambient; return this }

    companion object {
        /** The pixel shift for [minute]: a slow walk round a small square, at most [max] px from the centre. */
        fun shiftFor(minute: Int, max: Float): Pair<Float, Float> {
            val step = minute % 8
            val xs = floatArrayOf(0f, 1f, 1f, 0f, -1f, -1f, -1f, 0f); val ys = floatArrayOf(-1f, -1f, 0f, 1f, 1f, 0f, -1f, 0f)
            return xs[step] * max to ys[step] * max
        }
    }
}

/**
 * Draws a Minhad Studio face ([FaceDesign]) with its data ([FaceData]) on any Canvas: the watch's face service and the
 * phone's editor call the same code, so the preview is the face. Paints, paths and shaders are made once and reused.
 */
class FaceRenderer(context: Context, private val fonts: FaceFonts) {
    private val dunes: Bitmap? = runCatching {
        BitmapFactory.decodeResource(context.resources, R.drawable.face_dunes, BitmapFactory.Options().apply { inScaled = false })
    }.getOrNull()

    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fm = Paint.FontMetrics()
    private val oval = RectF()
    private val src = Rect()
    private val ink = Rect()
    private val dst = RectF()
    private val hourHand = Path(); private val minuteHand = Path(); private val qiblaArrow = Path(); private val moon = Path()
    private val heart = Path(); private val feet = Path()
    private var builtFor = -1f
    private val metricParts = FloatArray(5); private val metricCentres = FloatArray(5)
    private var bgShader: Shader? = null
    private var bgFor: Background? = null
    private var bgFor1 = 0; private var bgFor2 = 0; private var bgForR = 0f; private var bgForX = 0f; private var bgForY = 0f

    // Per frame (set in draw).
    private var cx = 0f; private var cy = 0f; private var r = 1f
    private var ambient = false
    private var outline = false
    /** The place being drawn is one of the two small ones beside the middle. */
    private var side = false
    private lateinit var design: FaceDesign
    private lateinit var data: FaceData

    fun draw(canvas: Canvas, bounds: Rect, design: FaceDesign, data: FaceData, frame: FaceFrame) {
        this.design = design; this.data = data
        cx = bounds.exactCenterX(); cy = bounds.exactCenterY(); r = min(bounds.width(), bounds.height()) / 2f
        ambient = frame.ambient
        outline = ambient && (design.ambientOutline || design.ambient == Ambient.MINIMAL)
        if (builtFor != r) buildPaths()

        canvas.drawColor(Color.BLACK)
        if (!ambient) background(canvas, bounds)
        canvas.save()
        if (ambient && design.pixelShift) canvas.translate(frame.shiftX, frame.shiftY)
        if (!ambient || design.ambient == Ambient.DIMMED) edge(canvas)
        if (!ambient || design.ambient == Ambient.DIMMED) marks(canvas)
        var hasTime = false
        for (s in SLOTS) {
            val p = design.at(s) ?: continue
            if (p.element == Element.TIME) hasTime = true
            if (ambient && !keptOnAmbient(s, p)) continue
            element(canvas, s, p, frame)
        }
        // Always-on keeps the time, even when the design has none of its own.
        if (ambient && design.hands == Hands.NONE && !hasTime) {
            element(canvas, Slot.CENTER, AMBIENT_TIME, frame)
        }
        if (ambient && design.hands != Hands.NONE && design.ambient != Ambient.DIMMED) ambientTicks(canvas)
        if (design.hands != Hands.NONE) hands(canvas, frame)
        canvas.restore()
    }

    /** What stays on always-on, per the design's choice. */
    fun keptOnAmbient(s: Slot, p: Placement): Boolean = when (design.ambient) {
        Ambient.DIMMED -> true
        Ambient.MINIMAL -> p.element == Element.TIME || p.element == Element.NEXT_PRAYER
        Ambient.TIME_ONLY -> p.element == Element.TIME
        Ambient.CUSTOM -> p.element == Element.TIME || s in design.ambientSlots
    }

    // ---- colours ----

    private fun colorOf(p: Placement): Int = when (p.color) {
        ColorRole.ACCENT -> design.theme.accent
        ColorRole.TEXT -> design.theme.text
        ColorRole.SOFT -> design.theme.soft
        ColorRole.CUSTOM -> p.custom ?: design.theme.accent
    }

    /** Always-on draws darker (fewer lit pixels on an OLED screen, and calmer at night). */
    private fun lit(c: Int, alpha: Float = 1f): Int {
        val k = if (ambient) 0.72f else 1f
        val a = (Color.alpha(c) * alpha).toInt().coerceIn(0, 255)
        return Color.argb(a, (Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
    }

    private fun textPaint(tf: Typeface, color: Int): Paint {
        text.typeface = tf; text.color = lit(color)
        text.style = if (outline) Paint.Style.STROKE else Paint.Style.FILL
        // (0.32) Over the night dunes, a soft shadow under every word: the countdown sat on a ridge, hard to read.
        if (!ambient && design.theme.background == Background.DUNES) text.setShadowLayer(r * 0.03f, 0f, r * 0.004f, 0xE6000000.toInt()) else text.clearShadowLayer()
        // (0.32: a light face's outline thinner: at the size of Minimal's stacked time the usual outline of a light
        // figure lit as much as the figure filled, and always-on must light less than the face.)
        text.strokeWidth = r * (if (design.theme.font == FaceFont.LIGHT) 0.0045f else 0.006f)
        text.textAlign = Paint.Align.CENTER
        return text
    }

    /**
     * (0.32 review) Always-on outlines only the large figures: small words drawn as hollow outlines fell apart on a watch
     * (Arabic's thin strokes became a smudge). Under a fifth of the radius they are filled instead, a little dimmer.
     */
    private fun drawWords(canvas: Canvas, s: String, x: Float, y: Float, p: Paint) {
        if (p.style != Paint.Style.STROKE || p.textSize >= r * SMALL_OUTLINE) { canvas.drawText(s, x, y, p); return }
        val color = p.color
        p.style = Paint.Style.FILL; p.color = Color.argb((Color.alpha(color) * 0.62f).toInt(), Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawText(s, x, y, p)
        p.style = Paint.Style.STROKE; p.color = color
    }

    /** Sets the size so [s] fits [maxW]; returns its width. */
    private fun fit(s: String, size: Float, maxW: Float): Float {
        text.textSize = size
        val w = text.measureText(s)
        if (w <= maxW || w <= 0f) return w
        text.textSize = size * maxW / w
        // (The letters' widths are rounded to whole pixels, so they do not shrink in proportion: once more until they fit.
        // 25 December 2026: two times of Urdu side by side at a face's edge stood in each other.)
        var tries = 0
        while (tries++ < 8) { val wide = text.measureText(s); if (wide <= maxW + 0.5f) break; text.textSize *= maxW / wide }
        return maxW
    }

    /**
     * As [fit], for words that stand alone in their place: beside the middle no wider than [FaceGeometry.SIDE_WORDS] allows,
     * so that they keep clear of the time. A long word that would fall under [READABLE] there may fill its whole place.
     */
    private fun fitWords(s: String, size: Float, maxW: Float) {
        val narrow = 2f * FaceGeometry.SIDE_WORDS * r
        if (!side || narrow >= maxW) { fit(s, size, maxW); return }
        fit(s, size, narrow)
        if (text.textSize < READABLE * r) { fit(s, size, maxW); text.textSize = min(text.textSize, READABLE * r) }
    }

    /** The name to write in [maxW] at [size]: whole, else the language's short one; smaller only where that is too long as well. */
    private fun fitName(l: FaceData.Line, size: Float, maxW: Float): String {
        text.textSize = size
        val name = if (text.measureText(l.name) <= maxW) l.name else l.short
        fit(name, size, maxW)
        return name
    }

    /** [s] at [size], no wider than [maxW], centred on ([x], [y]). */
    private fun centred(canvas: Canvas, s: String, size: Float, maxW: Float, x: Float, y: Float) { fit(s, size, maxW); centred(canvas, s, x, y) }

    /** Draws [s] centred on ([x], [y]), with the current paint. */
    private fun centred(canvas: Canvas, s: String, x: Float, y: Float) {
        text.getFontMetrics(fm)
        drawWords(canvas, s, x, y - (fm.ascent + fm.descent) / 2f, text)
    }

    // ---- background, edge, marks, hands ----

    private fun background(canvas: Canvas, bounds: Rect) {
        val t = design.theme
        when (t.background) {
            Background.BLACK -> Unit
            Background.SOLID -> { fill.shader = null; fill.color = t.bg1; canvas.drawCircle(cx, cy, r, fill) }
            Background.GRADIENT, Background.DUNES, Background.STARS, Background.PATTERN -> {
                if (bgFor != t.background || bgFor1 != t.bg1 || bgFor2 != t.bg2 || bgForR != r || bgForX != cx || bgForY != cy) {
                    bgFor = t.background; bgFor1 = t.bg1; bgFor2 = t.bg2; bgForR = r; bgForX = cx; bgForY = cy
                    bgShader = if (t.background == Background.DUNES)
                        RadialGradient(cx, cy - r * 0.57f, r * 1.78f, intArrayOf(0xFF16294A.toInt(), 0xFF0B1526.toInt(), 0xFF03060C.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                    else RadialGradient(cx, cy - r * 0.55f, r * 1.7f, intArrayOf(t.bg1, t.bg2), null, Shader.TileMode.CLAMP)
                }
                fill.shader = bgShader; fill.color = Color.BLACK
                canvas.drawCircle(cx, cy, r, fill)
                fill.shader = null
                if (t.background == Background.DUNES && dunes != null) {
                    src.set(0, 0, dunes.width, dunes.height)
                    dst.set(cx - r, cy + r * (318f / 225f - 1f), cx + r, cy + r)
                    canvas.drawBitmap(dunes, src, dst, bmp)
                }
                if (t.background == Background.STARS || t.background == Background.PATTERN) {
                    val layer = groundLayer(t.background, t.text, t.accent)
                    canvas.drawBitmap(layer, cx - layer.width / 2f, cy - layer.height / 2f, bmp)
                }
            }
        }
    }

    // ---- 0.35: the starry sky and the geometric pattern, drawn once into a picture and kept ----

    private var ground: Bitmap? = null
    private var groundKey = ""

    /**
     * The stars or the pattern over the gradient, as a transparent picture the size of the face: made once for a size and
     * colours (a frame only draws it), so the watch spends nothing on them per frame.
     */
    private fun groundLayer(b: Background, ink: Int, accent: Int): Bitmap {
        val size = (2 * r).toInt().coerceAtLeast(2)
        val key = "${b.id}/$size/$ink/$accent"
        ground?.let { if (groundKey == key) return it }
        val bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val rr = size / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (b == Background.STARS) {
            // Fixed stars (the same sky every time): a scrambled sequence, denser and brighter towards the rim, so the
            // middle, where the words are, stays quiet. A few tinted with the accent, as real stars have colours.
            var seed = 0x2545F491L
            fun next(): Float { seed = (seed * 6364136223846793005L + 1442695040888963407L); return ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF }
            for (i in 0 until 150) {
                val a = next() * 2f * Math.PI.toFloat()
                val d = kotlin.math.sqrt(next()).coerceAtMost(0.97f)
                val bright = next()
                val edge = ((d - 0.25f) / 0.75f).coerceIn(0f, 1f)
                val alpha = (0.18f + 0.8f * bright * bright) * (0.25f + 0.75f * edge)
                val rad = rr * (0.0035f + 0.009f * bright * bright * bright)
                val col = if (i % 11 == 0) accent else ink
                p.color = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(col), Color.green(col), Color.blue(col))
                c.drawCircle(rr + d * rr * cos(a), rr + d * rr * sin(a), rad, p)
            }
        } else {
            // The khatam: two squares, one turned by 45 degrees, make an eight-pointed star; a lattice of them, joined at
            // their points, in the accent at a whisper, fading out towards the middle.
            p.style = Paint.Style.STROKE; p.strokeWidth = rr * 0.007f; p.strokeJoin = Paint.Join.ROUND
            p.color = Color.argb(70, Color.red(accent), Color.green(accent), Color.blue(accent))
            val step = rr * 0.34f
            val half = step * 0.36f
            val path = Path()
            val n = (rr / step).toInt() + 2
            for (gy in -n..n) for (gx in -n..n) {
                val x = rr + gx * step; val y = rr + gy * step
                path.reset()
                path.addRect(x - half, y - half, x + half, y + half, Path.Direction.CW)
                c.drawPath(path, p)
                c.save(); c.rotate(45f, x, y); c.drawPath(path, p); c.restore()
                // The small square between four stars.
                c.save(); c.rotate(45f, x + step / 2f, y + step / 2f)
                val q = step * 0.12f
                c.drawRect(x + step / 2f - q, y + step / 2f - q, x + step / 2f + q, y + step / 2f + q, p); c.restore()
            }
            // Fade to the middle: keep the pattern where the mask is opaque (the rim).
            val mask = Paint(Paint.ANTI_ALIAS_FLAG)
            mask.shader = RadialGradient(rr, rr, rr, intArrayOf(0x22000000, 0x55000000, 0xFF000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            mask.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), mask)
        }
        // Round, as the face.
        val clip = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        val round = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        Canvas(round).drawCircle(rr, rr, rr, Paint(Paint.ANTI_ALIAS_FLAG))
        c.drawBitmap(round, 0f, 0f, clip)
        round.recycle()
        ground?.recycle()
        ground = bm; groundKey = key
        return bm
    }

    private fun edge(canvas: Canvas) {
        val w = r * 0.028f
        val rr = r - w * 1.1f
        oval.set(cx - rr, cy - rr, cx + rr, cy + rr)
        stroke.strokeWidth = w; stroke.shader = null
        when (design.edge) {
            Edge.NONE -> Unit
            Edge.PRAYER_RING -> {
                val next = data.next
                stroke.color = lit(design.theme.accent, if (ambient) 0.25f else 0.18f)
                if (ambient) stroke.strokeWidth = w * 0.35f
                canvas.drawCircle(cx, cy, rr, stroke)
                if (next != null && !ambient) {
                    stroke.color = design.theme.accent; stroke.strokeWidth = w
                    canvas.drawArc(oval, -90f, (next.progress * 360f).coerceAtLeast(0.5f), false, stroke)
                }
                if (next != null) dot(canvas, -90f + next.progress * 360f, rr, w * 0.75f, design.theme.text)
            }
            Edge.DAY_DIAL -> {
                val sun = data.sun
                stroke.color = lit(design.theme.soft, 0.16f); stroke.strokeWidth = w * 0.45f
                canvas.drawCircle(cx, cy, rr, stroke)
                if (sun == null) return
                // Daylight, Shuruq to Maghrib, as a lighter band (midnight at the bottom, noon at the top).
                val rise = sun.sunrise
                val set = sun.sunset
                if (rise != null && set != null && !ambient) {
                    stroke.color = lit(design.theme.accent, 0.6f); stroke.strokeWidth = w
                    canvas.drawArc(oval, 90f + rise * 360f, (set - rise) * 360f, false, stroke)
                }
                for (i in sun.marks.indices) {
                    val p = sun.marks[i].first; val f = sun.marks[i].second
                    val a = Math.toRadians((90f + f * 360f).toDouble())
                    val isNext = p == sun.nextPrayer
                    stroke.color = lit(if (isNext) design.theme.accent else design.theme.text, if (isNext) 1f else 0.75f)
                    stroke.strokeWidth = if (isNext) w * 0.55f else w * 0.3f
                    val r0 = rr - w * (if (isNext) 1.7f else 1.2f); val r1 = rr + w * 0.5f
                    canvas.drawLine(cx + r0 * cos(a).toFloat(), cy + r0 * sin(a).toFloat(), cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(), stroke)
                }
                dot(canvas, 90f + sun.now * 360f, rr, w * 0.95f, if (sun.dayFraction != null) design.theme.accent else design.theme.soft)
            }
        }
    }

    private fun dot(canvas: Canvas, deg: Float, radius: Float, size: Float, color: Int) {
        val a = Math.toRadians(deg.toDouble())
        fill.shader = null; fill.color = lit(color)
        canvas.drawCircle(cx + radius * cos(a).toFloat(), cy + radius * sin(a).toFloat(), size, fill)
    }

    /** How far in from the edge the dial's marks start: inside the ring when there is one. */
    private val markOuter: Float get() = if (design.edge == Edge.NONE) r * 0.95f else r * 0.89f

    private fun marks(canvas: Canvas) {
        val outer = markOuter
        when (design.marks) {
            Marks.NONE -> Unit
            Marks.DOTS -> for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0 - 90.0)
                fill.shader = null; fill.color = lit(if (i % 3 == 0) design.theme.accent else design.theme.soft, if (i % 3 == 0) 1f else 0.7f)
                canvas.drawCircle(cx + (outer - r * 0.02f) * cos(a).toFloat(), cy + (outer - r * 0.02f) * sin(a).toFloat(), r * (if (i % 3 == 0) 0.02f else 0.012f), fill)
            }
            Marks.MINUTES -> for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0 - 90.0)
                val hour = i % 5 == 0
                stroke.color = lit(if (hour) design.theme.text else design.theme.soft, if (hour) 0.95f else 0.45f)
                stroke.strokeWidth = r * (if (hour) 0.016f else 0.007f)
                val inner = outer - r * (if (hour) 0.075f else 0.035f)
                canvas.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + outer * cos(a).toFloat(), cy + outer * sin(a).toFloat(), stroke)
            }
            // 0.35: batons, the quarters wider and longer, over fine minute ticks.
            Marks.BARS -> {
                for (i in 0 until 60) {
                    if (i % 5 == 0) continue
                    val a = Math.toRadians(i * 6.0 - 90.0)
                    stroke.color = lit(design.theme.soft, 0.4f); stroke.strokeWidth = r * 0.006f
                    val inner = outer - r * 0.03f
                    canvas.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + outer * cos(a).toFloat(), cy + outer * sin(a).toFloat(), stroke)
                }
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0 - 90.0)
                    val quarter = i % 3 == 0
                    stroke.color = lit(if (i == 0) design.theme.accent else design.theme.text, 0.95f)
                    stroke.strokeWidth = r * (if (quarter) 0.05f else 0.032f)
                    val o = outer - r * 0.03f
                    val inner = o - r * (if (quarter) 0.15f else 0.11f)
                    canvas.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + o * cos(a).toFloat(), cy + o * sin(a).toFloat(), stroke)
                }
            }
            // 0.35: 12, 3, 6 and 9 large, a line at the other hours.
            Marks.QUARTERS -> {
                for (i in 0 until 12) {
                    if (i % 3 == 0) continue
                    val a = Math.toRadians(i * 30.0 - 90.0)
                    stroke.color = lit(design.theme.soft, 0.8f); stroke.strokeWidth = r * 0.014f
                    val inner = outer - r * 0.07f
                    canvas.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + outer * cos(a).toFloat(), cy + outer * sin(a).toFloat(), stroke)
                }
                val nr = outer - r * 0.105f
                textPaint(fonts.main(design.theme.font), design.theme.text).textSize = r * 0.17f
                for (q in 0 until 4) {
                    // numerals[i] is the hour i + 1: 12, 3, 6, 9 are 11, 2, 5, 8.
                    val i = (q * 3 + 11) % 12
                    val a = Math.toRadians(q * 90.0 - 90.0)
                    text.color = lit(if (q == 0) design.theme.accent else design.theme.text)
                    centred(canvas, data.text.numerals[i], cx + nr * cos(a).toFloat(), cy + nr * sin(a).toFloat())
                }
            }
            Marks.NUMERALS -> {
                val nr = outer - r * 0.08f
                textPaint(fonts.main(design.theme.font), design.theme.text).textSize = r * 0.11f
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0 - 60.0)
                    text.color = lit(if ((i + 1) % 3 == 0) design.theme.accent else design.theme.text)
                    centred(canvas, data.text.numerals[i], cx + nr * cos(a).toFloat(), cy + nr * sin(a).toFloat())
                }
            }
        }
    }

    private fun buildPaths() {
        builtFor = r
        hourHand.reset()
        hourHand.moveTo(0f, r * 0.08f); hourHand.lineTo(-r * 0.028f, 0f); hourHand.lineTo(-r * 0.016f, -r * 0.48f)
        hourHand.lineTo(0f, -r * 0.52f); hourHand.lineTo(r * 0.016f, -r * 0.48f); hourHand.lineTo(r * 0.028f, 0f); hourHand.close()
        minuteHand.reset()
        minuteHand.moveTo(0f, r * 0.1f); minuteHand.lineTo(-r * 0.02f, 0f); minuteHand.lineTo(-r * 0.01f, -r * 0.76f)
        minuteHand.lineTo(0f, -r * 0.8f); minuteHand.lineTo(r * 0.01f, -r * 0.76f); minuteHand.lineTo(r * 0.02f, 0f); minuteHand.close()
        qiblaArrow.reset()
        qiblaArrow.moveTo(0f, -1f); qiblaArrow.lineTo(0.55f, 0.75f); qiblaArrow.lineTo(0f, 0.4f); qiblaArrow.lineTo(-0.55f, 0.75f); qiblaArrow.close()
        moon.reset()
        moon.addCircle(0f, 0f, 1f, Path.Direction.CW)
        val cut = Path().apply { addCircle(0.45f, -0.25f, 0.85f, Path.Direction.CW) }
        moon.op(cut, Path.Op.DIFFERENCE)
        // 0.32: a heart and a pair of footprints, a unit high, for heart rate and steps.
        heart.reset()
        heart.moveTo(0f, 0.9f)
        heart.cubicTo(-1.25f, 0.05f, -0.8f, -1.0f, 0f, -0.38f)
        heart.cubicTo(0.8f, -1.0f, 1.25f, 0.05f, 0f, 0.9f)
        heart.close()
        feet.reset()
        // Two soles, each a forefoot and a heel, the right a half step ahead.
        feet.addOval(RectF(-0.95f, -0.7f, -0.2f, 0.32f), Path.Direction.CW); feet.addOval(RectF(-0.86f, 0.42f, -0.3f, 0.95f), Path.Direction.CW)
        feet.addOval(RectF(0.2f, -1.0f, 0.95f, 0.02f), Path.Direction.CW); feet.addOval(RectF(0.3f, 0.12f, 0.86f, 0.65f), Path.Direction.CW)
    }

    private fun hands(canvas: Canvas, f: FaceFrame) {
        val hourDeg = (f.hour % 12) * 30f + f.minute * 0.5f
        val minDeg = f.minute * 6f + f.second * 0.1f
        val handColor = design.theme.text
        when (design.hands) {
            Hands.NONE -> return
            Hands.CLASSIC -> {
                fill.shader = null
                fill.style = if (ambient) Paint.Style.STROKE else Paint.Style.FILL; fill.strokeWidth = r * 0.008f
                fill.color = lit(handColor)
                canvas.save(); canvas.rotate(hourDeg, cx, cy); canvas.translate(cx, cy); canvas.drawPath(hourHand, fill); canvas.restore()
                canvas.save(); canvas.rotate(minDeg, cx, cy); canvas.translate(cx, cy); canvas.drawPath(minuteHand, fill); canvas.restore()
                fill.style = Paint.Style.FILL
            }
            Hands.SLIM, Hands.BOLD -> {
                val bold = design.hands == Hands.BOLD
                stroke.shader = null; stroke.color = lit(handColor)
                stroke.strokeWidth = r * (if (bold) 0.05f else 0.018f) * (if (ambient && bold) 0.5f else 1f)
                line(canvas, hourDeg, -r * 0.06f, r * 0.5f)
                stroke.strokeWidth = r * (if (bold) 0.036f else 0.012f) * (if (ambient && bold) 0.5f else 1f)
                line(canvas, minDeg, -r * 0.06f, r * 0.78f)
                if (bold && !ambient) {
                    stroke.color = design.theme.accent; stroke.strokeWidth = r * 0.012f
                    line(canvas, hourDeg, r * 0.12f, r * 0.46f); line(canvas, minDeg, r * 0.12f, r * 0.74f)
                }
            }
        }
        if (design.seconds && !ambient) {
            stroke.color = design.theme.accent; stroke.strokeWidth = r * 0.008f
            line(canvas, f.second * 6f, -r * 0.16f, r * 0.86f)
        }
        fill.shader = null; fill.style = Paint.Style.FILL
        fill.color = lit(if (design.seconds && !ambient) design.theme.accent else handColor)
        canvas.drawCircle(cx, cy, r * 0.032f, fill)
        fill.color = Color.BLACK
        canvas.drawCircle(cx, cy, r * 0.012f, fill)
    }

    private fun line(canvas: Canvas, deg: Float, from: Float, to: Float) {
        val a = Math.toRadians(deg - 90.0)
        val c = cos(a).toFloat(); val s = sin(a).toFloat()
        canvas.drawLine(cx + from * c, cy + from * s, cx + to * c, cy + to * s, stroke)
    }

    // ---- elements ----

    private fun element(canvas: Canvas, slot: Slot, p: Placement, f: FaceFrame) {
        val b = FaceGeometry.box(slot, design)
        side = slot.small
        val x = cx + b.cx * r; val y = cy + b.cy * r
        val w = b.hw * 2f * r; val h = b.hh * 2f * r
        // (Extra large is the stacked time's alone; elsewhere it is drawn large.)
        val k = p.size.scale.coerceAtMost(ElementSize.L.scale)
        val compact = slot.small || (slot == Slot.CENTER && b.hw < 0.5f)
        val color = colorOf(p)
        val rtl = data.text.lang.rtl
        val next = data.next
        when (p.element) {
            Element.NONE -> Unit
            Element.TIME -> if (p.size == ElementSize.XL && slot == Slot.CENTER && !compact) stackedTime(canvas, color) else time(canvas, x, y, w, h, k, color, compact, slot, f)
            Element.DATE -> single(canvas, data.date, x, y, w, h, k, color)
            Element.WEEKDAY -> single(canvas, data.weekday, x, y, w, h, k, color)
            Element.HIJRI -> single(canvas, data.hijri, x, y, w, h, k, color)
            Element.MOON -> moonElement(canvas, x, y, w, h, k, color, compact, slot == Slot.UPPER || slot == Slot.LOWER, rtl)
            Element.LABEL -> single(canvas, p.text.ifEmpty { data.appName }, x, y, w, h, k, color, fonts.strong(design.theme.font))
            Element.NEXT_PRAYER -> when {
                next == null -> single(canvas, data.setupHint, x, y, w, h, k * 0.8f, design.theme.soft)
                compact -> twoLines(canvas, next.name, color, next.time, design.theme.text, x, y, w, h, k)
                slot == Slot.CENTER -> twoLines(canvas, next.name, color, next.detail, design.theme.soft, x, y, w, h, k)
                else -> pair(canvas, next.name, color, next.time, design.theme.text, x, y, w, h, k, rtl)
            }
            Element.COUNTDOWN -> when {
                next == null -> single(canvas, data.setupHint, x, y, w, h, k * 0.8f, design.theme.soft)
                compact -> twoLines(canvas, next.name, design.theme.soft, next.countdownShort, color, x, y, w, h, k)
                else -> single(canvas, next.countdown, x, y, w, h, k, color)
            }
            Element.PRAYER_TIMES -> times(canvas, slot, b, x, y, w, h, k, color, compact)
            Element.PRAYER_GAUGE -> gauge(canvas, x, y, w, h, k, color, compact, rtl)
            Element.SUN_ARC -> sunArc(canvas, x, y, w, h, k, color)
            Element.QIBLA -> qibla(canvas, x, y, w, h, k, color, compact)
            Element.BATTERY -> battery(canvas, x, y, w, h, k, color, compact)
            Element.HEART_RATE -> metric(canvas, heart, data.heartRate, data.heartUnit, x, y, w, h, k, color, compact, rtl)
            Element.STEPS -> metric(canvas, feet, data.steps, data.stepsUnit, x, y, w, h, k, color, compact, rtl)
        }
    }

    private fun single(canvas: Canvas, s: String, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, tf: Typeface = fonts.body(design.theme.font)) {
        textPaint(tf, color)
        fitWords(s, h * 0.62f * k, w)
        centred(canvas, s, x, y)
    }

    /** Two pieces on one line ("Asr  3:14 PM"), the first leading in the reading direction. */
    private fun pair(canvas: Canvas, a: String, ca: Int, b: String, cb: Int, x: Float, y: Float, w: Float, h: Float, k: Float, rtl: Boolean) {
        val size = h * 0.6f * k
        textPaint(fonts.strong(design.theme.font), ca); text.textSize = size
        val wa = text.measureText(a)
        text.typeface = fonts.body(design.theme.font)
        val wb = text.measureText(b)
        val gap = size * 0.45f
        val total = wa + gap + wb
        val s = if (total > w) w / total else 1f
        val left = x - total * s / 2f
        val xa = if (rtl) left + (wb + gap) * s + wa * s / 2f else left + wa * s / 2f
        val xb = if (rtl) left + wb * s / 2f else left + (wa + gap) * s + wb * s / 2f
        text.textSize = size * s; text.typeface = fonts.strong(design.theme.font); text.color = lit(ca)
        centred(canvas, a, xa, y)
        text.typeface = fonts.body(design.theme.font); text.color = lit(cb)
        centred(canvas, b, xb, y)
    }

    private fun twoLines(canvas: Canvas, a: String, ca: Int, b: String, cb: Int, x: Float, y: Float, w: Float, h: Float, k: Float) {
        textPaint(fonts.strong(design.theme.font), ca)
        fitWords(a, h * 0.36f * k, w)
        centred(canvas, a, x, y - h * 0.2f)
        textPaint(fonts.body(design.theme.font), cb)
        fitWords(b, h * 0.3f * k, w)
        centred(canvas, b, x, y + h * 0.22f)
    }

    private fun time(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean, slot: Slot, f: FaceFrame) {
        val main = data.time
        val showSec = design.seconds && !ambient && design.hands == Hands.NONE
        val small = data.ampm
        textPaint(fonts.main(design.theme.font), color)
        val size = h * (if (slot == Slot.CENTER) 0.98f else 0.8f) * k
        text.textSize = size
        val wMain = text.measureText(main)
        val sizeSmall = size * 0.3f
        text.textSize = sizeSmall; text.typeface = fonts.body(design.theme.font)
        val sec = if (showSec) data.text.twoDigits(f.second) else null
        val wSec = if (sec != null) text.measureText(sec) else 0f
        val wAm = if (small != null) text.measureText(small) else 0f
        val rtl = data.text.lang.rtl
        // (0.32) The seconds always follow the minutes, on the line, beside them. AM/PM stands on the other side when
        // the seconds are shown (until 0.31 it stood over them and read "PM 30"), and in Arabic always (before the time).
        val amLeft = small != null && (rtl || sec != null)
        val wLeft = if (amLeft) wAm else 0f
        val wRight = if (sec != null) wSec else if (!amLeft) wAm else 0f
        val gap = size * 0.08f
        val total = wLeft + (if (wLeft > 0f) gap else 0f) + wMain + (if (wRight > 0f) gap else 0f) + wRight
        val room = if (side) min(w, 2f * FaceGeometry.SIDE_WORDS * r) else w
        val s = if (total > room) room / total else 1f
        var at = x - total * s / 2f
        val leftX = at + wLeft * s / 2f
        if (wLeft > 0f) at += (wLeft + gap) * s
        val mainX = at + wMain * s / 2f
        at += wMain * s
        val rightX = at + gap * s + wRight * s / 2f
        text.typeface = fonts.main(design.theme.font); text.textSize = size * s; text.color = lit(color)
        text.getFontMetrics(fm)
        val baseline = y - (fm.ascent + fm.descent) / 2f
        drawWords(canvas, main, mainX, baseline, text)
        text.typeface = fonts.body(design.theme.font); text.textSize = sizeSmall * s
        if (small != null) {
            text.color = lit(design.theme.soft)
            text.getTextBounds(small, 0, small.length, src)
            // With the seconds on the other side: raised to the top of the figures. Otherwise on the line, its own ink
            // resting on it (Kufi's letter hung below the line).
            if (amLeft && sec != null) drawWords(canvas, small, leftX, baseline - size * s * 0.7f - src.top, text)
            else drawWords(canvas, small, if (amLeft) leftX else rightX, baseline - src.bottom.coerceAtLeast(0), text)
        }
        if (sec != null) { text.color = lit(design.theme.accent); drawWords(canvas, sec, rightX, baseline, text) }
    }

    /**
     * 0.32: the time very large, the hours over the minutes (the Minimal preset's own voice), in the centre and the
     * places above and below it when those are free; the minutes in the accent. AM/PM small beside the hours.
     */
    private fun stackedTime(canvas: Canvas, color: Int) {
        val e = FaceGeometry.extent(Slot.CENTER, design)
        val x = cx + e.cx * r; val y = cy + e.cy * r
        val w = e.hw * 2f * r; val h = e.hh * 2f * r
        val parts = data.time.split(':')
        val hours = parts.getOrElse(0) { data.time }; val minutes = parts.getOrElse(1) { "" }
        val lineH = h / 2f
        textPaint(fonts.main(design.theme.font), color)
        text.textSize = lineH * 1.02f
        val widest = maxOf(text.measureText(hours), text.measureText(minutes))
        if (widest > w * 0.8f) text.textSize *= w * 0.8f / widest
        text.getFontMetrics(fm)
        val off = -(fm.ascent + fm.descent) / 2f
        drawWords(canvas, hours, x, y - lineH * 0.5f + off, text)
        val hoursW = text.measureText(hours)
        text.color = lit(design.theme.accent)
        drawWords(canvas, minutes, x, y + lineH * 0.5f + off, text)
        val am = data.ampm ?: return
        val big = text.textSize
        text.typeface = fonts.body(design.theme.font); text.textSize = big * 0.2f; text.color = lit(design.theme.soft)
        val rtl = data.text.lang.rtl
        text.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        val ax = if (rtl) x - hoursW / 2f - big * 0.08f else x + hoursW / 2f + big * 0.08f
        drawWords(canvas, am, ax, y - lineH * 0.5f + off, text)
        text.textAlign = Paint.Align.CENTER
    }

    /** 0.32: always-on keeps the twelve hours of an analogue face, dim (a pair of hands alone said too little). */
    private fun ambientTicks(canvas: Canvas) {
        val outer = markOuter
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0 - 90.0)
            val quarter = i % 3 == 0
            stroke.shader = null; stroke.color = lit(design.theme.soft, if (quarter) 0.75f else 0.45f)
            stroke.strokeWidth = r * (if (quarter) 0.014f else 0.008f)
            val inner = outer - r * (if (quarter) 0.08f else 0.045f)
            canvas.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + outer * cos(a).toFloat(), cy + outer * sin(a).toFloat(), stroke)
        }
    }

    private fun times(canvas: Canvas, slot: Slot, b: FaceGeometry.Box, x: Float, y: Float, w: Float, h0: Float, k: Float, color: Int, compact: Boolean) {
        val lines = data.prayers
        if (lines.isEmpty()) { single(canvas, data.setupHint, x, y, w, h0, k * 0.8f, design.theme.soft); return }
        val rtl = data.text.lang.rtl
        if (slot == Slot.CENTER && !compact) {
            // The whole day: one row per time; it takes the space above and below when those are free (0.32: and the
            // bottom edge too when that is free, for larger rows).
            val e = FaceGeometry.extent(slot, design)
            val h = e.hh * 2f * r
            val y = cy + e.cy * r
            // (0.38: from Isha on, tomorrow's times, and the word that says so under them: in the free place below, or as the
            // list's own last row where that place is taken.)
            val word = data.tomorrowWord
            val lines = if (word != null) data.tomorrow else lines
            val below = word != null && design.at(Slot.LOWER) == null && design.at(Slot.BOTTOM) == null
            // (25 December 2026: a usual day's six rows at least. In the far north a day has four times or two: shared among
            // those the rows grew until the names ran into the times, and two stood out of the screen.)
            val rows = if (word != null && !below) 1 else 0
            val rowH = h / (lines.size.coerceAtLeast(ROWS) + rows)
            val top = y - rowH * (lines.size + rows) / 2f
            if (word != null) {
                textPaint(fonts.strong(design.theme.font), design.theme.accent)
                centred(canvas, word, rowH * (if (below) 0.54f else 0.62f) * k.coerceAtMost(1.1f), w * 0.5f, x, top + rowH * (lines.size + if (below) 0.40f else 0.5f))
            }
            val nameX = if (rtl) x + w * 0.36f else x - w * 0.36f
            val timeX = if (rtl) x - w * 0.36f else x + w * 0.36f
            for (i in lines.indices) {
                val l = lines[i]
                val ry = top + rowH * (i + 0.5f)
                val hl = l.isNext
                if (hl && !ambient) {
                    fill.shader = null; fill.color = lit(design.theme.accent, 0.16f)
                    // (Never wider than the round screen at that row.)
                    val dy = abs(ry - cy) + rowH * 0.46f
                    val room = if (dy < r) kotlin.math.sqrt(r * r - dy * dy) - r * 0.04f else 0f
                    val half = minOf(w * 0.48f, room)
                    oval.set(x - half, ry - rowH * 0.46f, x + half, ry + rowH * 0.46f)
                    canvas.drawRoundRect(oval, rowH * 0.46f, rowH * 0.46f, fill)
                }
                textPaint(if (hl) fonts.strong(design.theme.font) else fonts.body(design.theme.font), if (hl) design.theme.accent else design.theme.text)
                text.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
                text.textSize = rowH * 0.62f * k.coerceAtMost(1.1f)
                text.getFontMetrics(fm)
                val base = ry - (fm.ascent + fm.descent) / 2f
                if (!hl) text.color = lit(color)
                // (25 December 2026: what the time leaves it, and a little between them. "Sonnenaufgang" and "Salida del sol" ran
                // into their times on every day at the template's own size.)
                val size = text.textSize
                val name = fitName(l, size, w * 0.72f - text.measureText(l.time) - size * 0.4f)
                drawWords(canvas, name, nameX, base, text)
                text.textSize = size
                text.textAlign = if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
                if (!hl) text.color = lit(design.theme.text)
                drawWords(canvas, l.time, timeX, base, text)
                text.textAlign = Paint.Align.CENTER
            }
            return
        }
        // Elsewhere: the next one, two or three, side by side (in reading order).
        val count = when { compact -> 1; slot == Slot.UPPER || slot == Slot.LOWER -> 2; else -> 3 }
        // (0.37: the coming times, over midnight. Until 0.36 the day's own list, begun again after its last time: after
        // Isha the strip showed that day's Fajr, already past, where the next prayer beside it was tomorrow's.)
        val coming = data.coming
        val colW = w / count
        // (25 December 2026: the two lines as far apart as their size asks, and a hair more: at the largest a tail of the name
        // stood in the time under it.)
        val apart = h0 * k.coerceAtLeast(1f)
        for (i in 0 until count) {
            val l = coming.getOrNull(i) ?: break
            val col = if (rtl) count - 1 - i else i
            val lx = x - w / 2f + colW * (col + 0.5f)
            textPaint(fonts.body(design.theme.font), if (i == 0) design.theme.accent else color)
            // (The short name where the whole one has no room: no wider than its column, and no tail in the time under it, as the
            // kasra of Urdu's "طلوعِ آفتاب" stood.)
            text.textSize = h0 * 0.34f * k
            text.getFontMetrics(fm); text.getTextBounds(l.name, 0, l.name.length, ink)
            val foot = -apart * 0.215f - (fm.ascent + fm.descent) / 2f + ink.bottom
            val name = if (text.measureText(l.name) <= colW * 0.94f && foot <= apart * 0.03f) l.name else l.short
            fitWords(name, h0 * 0.34f * k, colW * 0.94f)
            centred(canvas, name, lx, y - apart * 0.215f)
            textPaint(fonts.strong(design.theme.font), if (i == 0) design.theme.text else design.theme.soft)
            fitWords(l.time, h0 * 0.36f * k, colW * 0.94f)
            centred(canvas, l.time, lx, y + apart * 0.235f)
        }
    }

    private fun gauge(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean, rtl: Boolean) {
        val next = data.next
        if (compact) {
            val rr = min(w, h) / 2f * 0.86f * k.coerceAtMost(1.1f)
            oval.set(x - rr, y - rr, x + rr, y + rr)
            stroke.shader = null; stroke.strokeWidth = rr * 0.12f
            stroke.color = lit(color, 0.22f); canvas.drawCircle(x, y, rr, stroke)
            if (next != null && !ambient) { stroke.color = lit(color); canvas.drawArc(oval, -90f, (next.progress * 360f).coerceAtLeast(1f), false, stroke) }
            if (next == null) return
            textPaint(fonts.strong(design.theme.font), design.theme.text)
            fit(next.name, rr * 0.5f, rr * 1.5f); centred(canvas, next.name, x, y - rr * 0.2f)
            textPaint(fonts.body(design.theme.font), design.theme.soft)
            fit(next.countdownShort, rr * 0.42f, rr * 1.45f); centred(canvas, next.countdownShort, x, y + rr * 0.3f)
            return
        }
        if (next == null) { single(canvas, data.setupHint, x, y, w, h, k * 0.8f, design.theme.soft); return }
        // A bar from the last time to the next, with both names at its ends.
        val barY = y + h * 0.18f
        val half = w * 0.42f
        stroke.shader = null; stroke.strokeWidth = h * 0.12f * k
        stroke.color = lit(color, 0.22f); canvas.drawLine(x - half, barY, x + half, barY, stroke)
        val p = if (ambient) 0f else next.progress
        stroke.color = lit(color)
        if (p > 0f) { if (rtl) canvas.drawLine(x + half, barY, x + half - 2 * half * p, barY, stroke) else canvas.drawLine(x - half, barY, x - half + 2 * half * p, barY, stroke) }
        textPaint(fonts.body(design.theme.font), design.theme.soft)
        val cur = next.currentName ?: ""
        text.textSize = h * 0.32f * k
        text.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        text.getFontMetrics(fm)
        val base = y - h * 0.2f - (fm.ascent + fm.descent) / 2f
        drawWords(canvas, cur, if (rtl) x + half else x - half, base, text)
        text.textAlign = if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
        text.color = lit(design.theme.text); text.typeface = fonts.strong(design.theme.font)
        drawWords(canvas, next.nameAndShort, if (rtl) x - half else x + half, base, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun sunArc(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int) {
        if (ArcDraft.kind > 0) return sunArcDraft(canvas, x, y, w, h, k, color)
        val sun = data.sun
        val half = min(w * 0.42f, h * 1.1f) * k.coerceAtMost(1.15f)
        val horizon = y + h * 0.36f
        val rise = sun?.sunriseTime
        val set = sun?.sunsetTime
        // The Sun's path: half an ellipse from sunrise (left) to sunset (right), above the horizon line.
        val arcH = h * 0.78f
        oval.set(x - half, horizon - arcH, x + half, horizon + arcH)
        stroke.shader = null; stroke.strokeWidth = r * 0.008f
        stroke.color = lit(design.theme.soft, 0.4f)
        canvas.drawLine(x - half * 1.15f, horizon, x + half * 1.15f, horizon, stroke)
        stroke.color = lit(color, 0.45f)
        canvas.drawArc(oval, 180f, 180f, false, stroke)
        if (sun?.dayFraction != null) {
            val a = Math.toRadians(180.0 + sun.dayFraction!! * 180.0)
            fill.shader = null; fill.color = lit(color)
            canvas.drawCircle(x + half * cos(a).toFloat(), horizon + arcH * sin(a).toFloat(), r * 0.032f, fill)
        } else if (sun?.nightFraction != null) {
            val a = Math.toRadians(180.0 + sun.nightFraction!! * 180.0)
            fill.shader = null; fill.color = lit(design.theme.text, 0.9f)
            canvas.save(); canvas.translate(x + half * cos(a).toFloat(), horizon + arcH * sin(a).toFloat()); canvas.scale(r * 0.03f, r * 0.03f)
            canvas.drawPath(moon, fill); canvas.restore()
        }
        if (rise != null && set != null && !ambient) {
            textPaint(fonts.body(design.theme.font), design.theme.soft)
            text.textSize = h * 0.24f * k.coerceAtMost(1.1f)
            text.getFontMetrics(fm)
            val base = horizon + h * 0.08f - fm.ascent
            drawWords(canvas, rise, x - half * 0.75f, base, text)
            drawWords(canvas, set, x + half * 0.75f, base, text)
        }
    }

    private fun sunArcDraft(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int) {
        val sun = data.sun; val whole = ArcDraft.kind == 2
        val half = min(w * 0.42f, h * 1.1f) * k.coerceAtMost(1.15f)
        val cross = com.noor.prayer.sky.DayCurve.CROSSING
        val horizon = y + h * (if (whole) 0.2f else 0.36f)
        val arcH = h * (if (whole) 0.62f else 0.78f)
        val reach = half * (if (whole) 1.15f else 1f)
        // [a]: the share of the whole curve's width; the day alone runs from horizon to horizon.
        fun px(a: Double) = if (whole) x - reach + 2 * reach * a.toFloat() else x - reach + 2 * reach * ((a - cross) / (1 - 2 * cross)).toFloat()
        fun py(a: Double) = horizon - arcH * com.noor.prayer.sky.DayCurve.heightAt(a).toFloat()
        stroke.shader = null; stroke.strokeWidth = r * 0.008f
        stroke.color = lit(design.theme.soft, 0.4f)
        canvas.drawLine(x - half * 1.15f, horizon, x + half * 1.15f, horizon, stroke)
        stroke.color = lit(color, 0.45f)
        val from = if (whole) 0.0 else cross; val to = 1 - from
        val path = Path(); for (i in 0..60) { val a = from + (to - from) * i / 60; if (i == 0) path.moveTo(px(a), py(a)) else path.lineTo(px(a), py(a)) }
        canvas.drawPath(path, stroke)
        val day = sun?.dayFraction?.toDouble(); val night = sun?.nightFraction?.toDouble()
        if (day != null) {
            val a = cross + (1 - 2 * cross) * day
            fill.shader = null; fill.color = lit(color); canvas.drawCircle(px(a), py(a), r * 0.032f, fill)
        } else if (night != null) {
            val a = if (!whole) cross + (1 - 2 * cross) * night else if (night <= 0.5) 1 - cross + 2 * cross * night else cross * (2 * night - 1)
            fill.shader = null; fill.color = lit(design.theme.text, 0.9f)
            canvas.save(); canvas.translate(px(a), py(a)); canvas.scale(r * 0.03f, r * 0.03f); canvas.drawPath(moon, fill); canvas.restore()
        }
        val rise = sun?.sunriseTime; val set = sun?.sunsetTime
        if (rise != null && set != null && !ambient) {
            textPaint(fonts.body(design.theme.font), design.theme.soft)
            text.textSize = h * 0.24f * k.coerceAtMost(1.1f)
            text.getFontMetrics(fm)
            val base = horizon + h * 0.08f - fm.ascent
            val at = half * (if (whole) 0.34f else 0.75f)
            drawWords(canvas, rise, x - at, base, text); drawWords(canvas, set, x + at, base, text)
        }
    }

    private fun qibla(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean) {
        val deg = data.qiblaDeg
        if (deg == null) { single(canvas, data.text.words.qibla, x, y, w, h, k, color); return }
        if (compact) {
            val a = min(w, h) * 0.2f * k
            fill.shader = null; fill.color = lit(color)
            canvas.save(); canvas.translate(x, y - h * 0.16f); canvas.rotate(deg); canvas.scale(a, a); canvas.drawPath(qiblaArrow, fill); canvas.restore()
            stroke.shader = null; stroke.strokeWidth = r * 0.006f; stroke.color = lit(design.theme.soft, 0.45f)
            canvas.drawCircle(x, y - h * 0.16f, a * 1.35f, stroke)
            textPaint(fonts.body(design.theme.font), design.theme.text)
            val s = data.text.qiblaShort(deg)
            fit(s, h * 0.24f * k, w * 0.9f); centred(canvas, s, x, y + h * 0.3f)
            return
        }
        val s = data.qibla ?: return
        textPaint(fonts.body(design.theme.font), color)
        val tw = fit(s, h * 0.58f * k, w * 0.82f)
        val a = text.textSize * 0.42f
        val rtl = data.text.lang.rtl
        val ax = if (rtl) x + tw / 2f + a * 1.6f else x - tw / 2f - a * 1.6f
        centred(canvas, s, x + (if (rtl) -a * 0.8f else a * 0.8f), y)
        fill.shader = null; fill.color = lit(design.theme.accent)
        canvas.save(); canvas.translate(ax + (if (rtl) -a * 0.8f else a * 0.8f), y); canvas.rotate(deg); canvas.scale(a, a); canvas.drawPath(qiblaArrow, fill); canvas.restore()
    }

    /**
     * 0.35: the Moon. In a small place, its disc over the day of the Hijri month; elsewhere the disc beside the Hijri date
     * (leading in the reading direction). The disc is the Moon as it is seen from the place: lit as much as it is, its
     * bright side turned as it is on the sky now.
     */
    private fun moonElement(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean, narrow: Boolean, rtl: Boolean) {
        val m = data.moon
        if (compact) {
            val rr = min(w, h) * 0.24f * k.coerceAtMost(1.15f)
            moonDisc(canvas, x, y - h * 0.16f, rr, m, color)
            if (m != null) {
                textPaint(fonts.strong(design.theme.font), design.theme.text)
                fit(m.day, h * 0.26f * k, w * 0.9f); centred(canvas, m.day, x, y + h * 0.3f)
            }
            return
        }
        // (At the narrow Top and Bottom of the round face the whole Hijri date would be tiny: the day alone beside the disc.)
        val s = if (narrow) m?.day ?: "" else data.hijri
        textPaint(fonts.body(design.theme.font), design.theme.text)
        val tw = fit(s, h * (if (narrow) 0.7f else 0.56f) * k, w * 0.78f)
        val rr = text.textSize * 0.5f
        val gap = rr * 0.9f
        val total = rr * 2f + gap + tw
        val left = x - total / 2f
        val discX = if (rtl) left + total - rr else left + rr
        val textX = if (rtl) left + tw / 2f else left + rr * 2f + gap + tw / 2f
        moonDisc(canvas, discX, y, rr, m, color)
        textPaint(fonts.body(design.theme.font), design.theme.text)
        fit(s, h * (if (narrow) 0.7f else 0.56f) * k, w * 0.78f)
        centred(canvas, s, textX, y)
    }

    /** The Moon's disc: its dark part faint, its lit part in [color], the terminator an ellipse. */
    private fun moonDisc(canvas: Canvas, x: Float, y: Float, rr: Float, m: FaceData.Lunar?, color: Int) {
        fill.shader = null; fill.style = Paint.Style.FILL
        fill.color = lit(design.theme.soft, if (ambient) 0.12f else 0.2f)
        canvas.drawCircle(x, y, rr, fill)
        if (m == null) return
        val f = m.lit.coerceIn(0f, 1f)
        fill.style = if (outline) Paint.Style.STROKE else Paint.Style.FILL; fill.strokeWidth = r * 0.006f
        fill.color = lit(color)
        if (f > 0.985f) { canvas.drawCircle(x, y, rr, fill); fill.style = Paint.Style.FILL; return }
        if (f > 0.015f) {
            // Drawn lit on the right, then turned so that the lit side faces where it does on the sky.
            val t = Math.toRadians(m.limbDeg.toDouble())
            val turn = Math.toDegrees(kotlin.math.atan2(-cos(t), -sin(t))).toFloat()
            val a = rr * abs(1f - 2f * f)
            moonPath.reset()
            oval.set(-rr, -rr, rr, rr)
            moonPath.arcTo(oval, -90f, 180f, true)
            oval.set(-a, -rr, a, rr)
            // Back from the foot to the top: through the right for a crescent, through the left past half.
            moonPath.arcTo(oval, 90f, if (f < 0.5f) -180f else 180f, false)
            moonPath.close()
            canvas.save(); canvas.translate(x, y); canvas.rotate(turn); canvas.drawPath(moonPath, fill); canvas.restore()
        }
        stroke.shader = null; stroke.strokeWidth = r * 0.004f; stroke.color = lit(design.theme.soft, 0.35f)
        canvas.drawCircle(x, y, rr, stroke)
        fill.style = Paint.Style.FILL
    }

    private val moonPath = Path()

    private fun battery(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean) {
        val level = data.batteryLevel
        val s = data.battery ?: "—"
        if (compact) {
            val rr = min(w, h) / 2f * 0.86f * k.coerceAtMost(1.1f)
            oval.set(x - rr, y - rr, x + rr, y + rr)
            stroke.shader = null; stroke.strokeWidth = rr * 0.12f
            stroke.color = lit(color, 0.22f); canvas.drawCircle(x, y, rr, stroke)
            if (level != null && !ambient) { stroke.color = lit(if (level < 0.15f) 0xFFFF6B6B.toInt() else color); canvas.drawArc(oval, -90f, level * 360f, false, stroke) }
            textPaint(fonts.strong(design.theme.font), design.theme.text)
            fit(s, rr * 0.55f, rr * 1.5f); centred(canvas, s, x, y)
            return
        }
        // A small battery and the level.
        textPaint(fonts.body(design.theme.font), color)
        val tw = fit(s, h * 0.58f * k, w * 0.7f)
        val bh = text.textSize * 0.55f; val bw = bh * 1.9f
        val bx = x - (tw + bw * 1.3f) / 2f
        stroke.shader = null; stroke.strokeWidth = r * 0.006f; stroke.color = lit(color, 0.8f)
        oval.set(bx, y - bh / 2f, bx + bw, y + bh / 2f)
        canvas.drawRoundRect(oval, bh * 0.2f, bh * 0.2f, stroke)
        if (level != null) {
            fill.shader = null; fill.color = lit(color)
            oval.set(bx + bh * 0.15f, y - bh * 0.32f, bx + bh * 0.15f + (bw - bh * 0.3f) * level, y + bh * 0.32f)
            canvas.drawRect(oval, fill)
        }
        centred(canvas, s, bx + bw * 1.3f + tw / 2f, y)
    }

    /**
     * 0.32: heart rate or steps: its sign in the element's colour, the number, and its unit. In a small place, stacked
     * (sign, number, unit); elsewhere, one line in reading order. A number not known is "--", in the quiet colour.
     */
    private fun metric(canvas: Canvas, icon: Path, value: String, unit: String, x: Float, y: Float, w: Float, h: Float, k: Float, color: Int, compact: Boolean, rtl: Boolean) {
        val known = value != FaceHealth.UNKNOWN
        val vc = if (known) design.theme.text else design.theme.soft
        fill.shader = null; fill.style = if (outline) Paint.Style.STROKE else Paint.Style.FILL; fill.strokeWidth = r * 0.006f
        if (compact) {
            val a = min(w, h) * 0.12f * k.coerceAtMost(1.15f)
            fill.color = lit(color)
            canvas.save(); canvas.translate(x, y - h * 0.25f); canvas.scale(a, a); canvas.drawPath(icon, fill); canvas.restore()
            textPaint(fonts.strong(design.theme.font), vc)
            fitWords(value, h * 0.3f * k, w * 0.94f); centred(canvas, value, x, y + h * 0.05f)
            textPaint(fonts.body(design.theme.font), design.theme.soft)
            fitWords(unit, h * 0.16f * k, w * 0.9f); centred(canvas, unit, x, y + h * 0.31f)
            fill.style = Paint.Style.FILL
            return
        }
        val size = h * 0.58f * k
        textPaint(fonts.strong(design.theme.font), vc); text.textSize = size
        val wv = text.measureText(value)
        text.typeface = fonts.body(design.theme.font); text.textSize = size * 0.55f
        val wu = text.measureText(unit)
        val wi = size * 0.78f; val gap = size * 0.22f
        val total = wi + gap + wv + gap * 0.7f + wu
        val sc = if (total > w * 0.94f) w * 0.94f / total else 1f
        // Left to right: sign, number, unit (mirrored in Arabic).
        // (0.33: into arrays kept by the renderer: this runs on every frame of a face with heart rate or steps.)
        val parts = metricParts; parts[0] = wi; parts[1] = gap; parts[2] = wv; parts[3] = gap * 0.7f; parts[4] = wu
        val centres = metricCentres
        var at = x - total * sc / 2f
        for (i in 0 until 5) { centres[i] = at + parts[i] * sc / 2f; at += parts[i] * sc }
        fun cx(i: Int) = if (rtl) 2 * x - centres[i] else centres[i]
        val a = size * sc * 0.36f
        fill.color = lit(color)
        canvas.save(); canvas.translate(cx(0), y); canvas.scale(a, a); canvas.drawPath(icon, fill); canvas.restore()
        fill.style = Paint.Style.FILL
        text.typeface = fonts.strong(design.theme.font); text.textSize = size * sc; text.color = lit(vc)
        centred(canvas, value, cx(2), y)
        text.typeface = fonts.body(design.theme.font); text.textSize = size * 0.55f * sc; text.color = lit(design.theme.soft)
        centred(canvas, unit, cx(4), y + size * sc * 0.06f)
    }

    private companion object {
        val SLOTS = Slot.entries.toTypedArray()
        /** The least size of words beside the middle, in the radius: 10 dp on the smallest round watch (192 dp). */
        const val READABLE = 0.104f

        /** The rows of a usual day's times: Fajr, Shuruq, Dhuhr, Asr, Maghrib, Isha. */
        const val ROWS = 6
        val AMBIENT_TIME = Placement(Element.TIME, color = ColorRole.TEXT)
    }
}

/** DRAFT, never to be committed: 0 as it is, 1 the day part of the constant curve, 2 the whole curve. */
object ArcDraft { @JvmField var kind = 0 }
