package com.noor.app.ui.today

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * (0.27) The medium graphics' Ocean: its waves, moving (the owner, 28 November 2026: "in the medium setting, the ocean
 * scenery, the waves don't work. I want the waves to work").
 *
 * The painting (re-packed by `tools/medium/ocean.py`: the owner's painting seen in a mirror, so that it looks out to sea
 * as the high graphics do) holds a calm sea and the beach; the waves are drawn over it here, in its manner: flat colours
 * taken from the painting in each light ([Sea.colors]: its foam, the turquoise face of a breaking wave, the shade under a
 * crest, the wet sand), sharp shapes, no gradients. Every line of the sea runs to one point on the horizon ([Sea.vp]); a
 * line [D] / (D + s) of the water's edge's depth under the horizon lies s metres out. A wave comes in from where the far
 * band of the painting ends ([Sea.far]) as a swell line with a few flecks of foam, steepens (a turquoise face under a
 * white crest, taller as it nears), breaks into a band of white water that thins out, and runs up the wet sand as a thin
 * sheet with a foam edge, then slides back. One every [PERIOD] seconds; no two alike, none the same all along the beach.
 *
 * As the high graphics' sea (scene.frag: 13 m from one wave to the next, 7 s), in the painting's own scale.
 */
internal class PaintedSea(val sea: Sea) {
    /** The sea's geometry in the painting (fractions of its width, and rows under the horizon per px towards [vp]). */
    class Sea(val vp: Float, val edge: Float, val far: Float, val colors: Map<String, Colors>)
    /** One light's colours (0..1 RGB). */
    class Colors(val foam: FloatArray, val face: FloatArray, val shade: FloatArray, val wet: FloatArray)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val front = Path()
    private var dashes = FloatArray(0)

    /**
     * Draws the waves at [t] seconds over the painting drawn [w] px wide with its horizon at [hy] (and [drop] px lower),
     * in the [lights] on show and their shares ([PaintedLand.shares]), muted by [overcast] as the painting is; [dp] px per dp.
     */
    fun draw(c: Canvas, w: Float, hy: Float, t: Float, lights: List<Pair<String, Float>>, overcast: Float, dp: Float) {
        val known = lights.filter { it.first in sea.colors }
        val all = known.fold(0f) { s, l -> s + l.second }
        if (all <= 0f) return
        fun col(f: (Colors) -> FloatArray): FloatArray {
            val o = overcast.coerceIn(0f, 1f)
            val out = FloatArray(3)
            for ((name, share) in known) { val x = f(sea.colors.getValue(name)); for (i in 0..2) out[i] += x[i] * share / all }
            // (As the painting's colour filter under an overcast: less colour, a little darker.)
            val l = 0.2126f * out[0] + 0.7152f * out[1] + 0.0722f * out[2]
            for (i in 0..2) out[i] = (out[i] + (l - out[i]) * 0.5f * o) * (1f - 0.22f * o)
            return out
        }
        val foam = col { it.foam }; val face = col { it.face }; val shade = col { it.shade }; val wet = col { it.wet }
        val xv = sea.vp * w
        // A line s metres out: its rows under the horizon at x.
        fun q(s: Float) = sea.edge * D / (D + s)
        fun y(s: Float, x: Float) = hy + q(s) * (xv - x)
        val sFar = D * (sea.edge / sea.far - 1f)
        val step = max(4f * dp, w / 90f)
        val n0 = floor(t / PERIOD).toInt()
        val cell = 37f * dp
        // The oldest first (nearest the shore), so the nearer ones are drawn over the farther.
        for (n in n0 - LIFE + 1..n0) {
            val life = (t - n * PERIOD) / PERIOD                        // 0 .. LIFE
            // Smooth along the beach: between cells of 37 dp, eased (no steps).
            fun nz(k: Int, x: Float): Float {
                val u = x / cell; val i = floor(u).toInt(); val f = u - i; val e = f * f * (3 - 2 * f)
                return hash(n, i + 1000, k) * (1 - e) + hash(n, i + 1001, k) * e
            }
            fun hs(k: Int, x: Float) = hash(n, floor(x / cell).toInt() + 1000, k)
            fun wob(x: Float) = 0.6f + 0.4f * sin(x / w * 7.1f + n * 1.7f)
            if (life < LIFE - 1) {
                // On its way in: from where the far band ends to the water's edge.
                val s = sFar * (1f - life / (LIFE - 1))
                val near = 1f - s / sFar
                val fade = smooth(0f, 0.12f, near)
                // Its height (m): a swell far out, a breaking wall nearer, white water once it has broken.
                val hm = if (s > BREAK) 0.12f + 0.7f * smooth(sFar, BREAK, s) else 0.82f * smooth(0f, BREAK, s)
                val broken = s < BREAK
                fun lift(x: Float) = (y(s, x) - hy) * hm / EYE * wob(x)
                // The wave's body: the shade of its trough, and over it the turquoise face, lit through, up to the crest.
                fun body(k0: Float, k1: Float) {
                    path.rewind()
                    var x = -step
                    while (x <= w + step) { val yy = y(s, x) - lift(x) * k1; if (x < 0f) path.moveTo(x, yy) else path.lineTo(x, yy); x += step }
                    x -= step
                    while (x >= -step) { val yy = y(s, x); path.lineTo(x, if (k0 < 0f) yy + (yy - hy) * 0.012f else yy - lift(x) * k0); x -= step }
                    path.close()
                }
                body(-1f, 0.45f); fill.color = argb(fade * (if (broken) 0.35f else 0.8f), shade); c.drawPath(path, fill)
                if (hm > 0.2f) {
                    body(0.4f, 1f); fill.color = argb(fade * smooth(0.2f, 0.4f, hm) * (if (broken) 0.55f else 0.92f), face); c.drawPath(path, fill)
                    if (!broken) {
                        val k = (w / (9f * dp)).toInt() + 2
                        if (dashes.size < k * 4) dashes = FloatArray(k * 4)
                        var m = 0
                        var x = 0f
                        while (x <= w && m + 4 <= dashes.size) {
                            val xx = x + 6f * dp * nz(4, x); val yy = y(s, xx)
                            dashes[m++] = xx; dashes[m++] = yy - lift(xx) * 0.45f; dashes[m++] = xx; dashes[m++] = yy - lift(xx) * (0.75f + 0.2f * nz(5, x))
                            x += 9f * dp
                        }
                        stroke.strokeWidth = 1.1f * dp; stroke.color = argb(0.5f * fade * smooth(0.3f, 0.55f, hm), mixC(face, foam, 0.35f))
                        c.drawLines(dashes, 0, m, stroke)
                    }
                }
                // The crest's foam: flecks far out, a ragged band once it breaks.
                val cover = if (broken) 1f else smooth(0.15f, 0.45f, hm)
                fun band(x: Float) = max(1.2f * dp * (0.4f + near), lift(x) * (if (broken) 0.55f + 0.4f * smooth(BREAK, 0f, s) else 0.35f))
                path.rewind()
                var runStart = Float.NaN; var runEnd = Float.NaN
                fun flush() {
                    if (!runStart.isNaN() && runEnd > runStart) {
                        var x = runStart
                        path.moveTo(x, y(s, x) - lift(x) - band(x) * (0.2f + 0.4f * nz(2, x)))
                        x += step
                        while (x <= runEnd + 0.5f) { path.lineTo(x, y(s, x) - lift(x) - band(x) * (0.2f + 0.4f * nz(2, x))); x += step }
                        x = runEnd
                        while (x >= runStart - 0.5f) { path.lineTo(x, y(s, x) - lift(x) + 0.5f * band(x)); x -= step }
                        path.close()
                    }
                    runStart = Float.NaN; runEnd = Float.NaN
                }
                var x = -step
                while (x <= w + step) {
                    if (hs(1, x) < 0.25f + 0.75f * cover) { if (runStart.isNaN()) runStart = x; runEnd = x } else flush()
                    x += step
                }
                flush()
                fill.color = argb(fade * (if (broken) 0.95f * (0.35f + 0.65f * smooth(0f, BREAK * 0.6f, s)) else 0.92f), foam)
                c.drawPath(path, fill)
                // Behind a broken wave, flecks of its foam drift in the shallows.
                if (broken) {
                    if (dashes.size < 26 * 4) dashes = FloatArray(26 * 4)
                    var m = 0
                    for (j in 0 until 26) {
                        val back = s + 0.6f + 2.6f * hash(n, j, 6)
                        val xx = hash(n, j, 5) * (w + 60 * dp) - 30 * dp
                        val len = (6f + 22f * hash(n, j, 7)) * dp * (0.4f + near)
                        dashes[m++] = xx; dashes[m++] = y(back, xx); dashes[m++] = xx + len; dashes[m++] = y(back, xx + len)
                    }
                    stroke.strokeWidth = 1.2f * dp; stroke.color = argb(0.7f * smooth(0f, BREAK, s), foam)
                    c.drawLines(dashes, 0, m, stroke)
                }
            } else {
                // Its last period: the water runs up the wet sand (quickly, slowing) and slides back.
                val p = life - (LIFE - 1)
                val up = if (p < 0.4f) sin(PI.toFloat() / 2 * p / 0.4f) else 1f - smooth(0.4f, 1f, p)
                val reach = -RUNUP * up
                front.rewind(); path.rewind()
                var x = -step
                var first = true
                while (x <= w + step) {
                    val yy = y(reach * (0.7f + 0.6f * nz(3, x)), x)
                    if (first) { front.moveTo(x, yy); path.moveTo(x, yy); first = false } else { front.lineTo(x, yy); path.lineTo(x, yy) }
                    x += step
                }
                x -= step
                while (x >= -step) { path.lineTo(x, y(0.6f, x)); x -= step }
                path.close()
                // The sheet of water over the sand, clear and thin, and its edge of foam.
                fill.color = argb(0.45f * (1f - 0.6f * p), face)
                c.drawPath(path, fill)
                stroke.strokeWidth = (1.4f - 0.6f * p) * dp
                stroke.color = argb(0.9f * (1f - smooth(0.55f, 1f, p)), foam)
                c.drawPath(front, stroke)
                // Where it reached: a faint line of foam left on the sand while it slides back.
                if (p > 0.4f) {
                    path.rewind()
                    x = -step; first = true
                    while (x <= w + step) {
                        val yy = y(-RUNUP * (0.7f + 0.6f * nz(3, x)), x)
                        if (first) { path.moveTo(x, yy); first = false } else path.lineTo(x, yy)
                        x += step
                    }
                    stroke.strokeWidth = 0.9f * dp
                    stroke.color = argb(0.35f * (1f - smooth(0.4f, 1f, p)), mixC(foam, wet, 0.3f))
                    c.drawPath(path, stroke)
                }
            }
        }
    }

    private fun hash(n: Int, i: Int, k: Int) = CloudField.hash(n, i, k)

    private fun mixC(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { a[it] + (b[it] - a[it]) * t }
    private fun argb(a: Float, c: FloatArray): Int =
        ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or ((c[0].coerceIn(0f, 1f) * 255).toInt() shl 16) or
            ((c[1].coerceIn(0f, 1f) * 255).toInt() shl 8) or (c[2].coerceIn(0f, 1f) * 255).toInt()
    private fun smooth(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3 - 2 * k) }

    companion object {
        /** Metres from the eye's foot to the water's edge, across the shore (as the high graphics' beach: 22 m ahead, along 1.6). */
        const val D = 11.7f
        /** The eye over the sea (m), as the high graphics'. */
        const val EYE = 2.63f
        /** Seconds from one wave to the next. */
        const val PERIOD = 7f
        /** A wave's life in periods: coming in, and the last one running up the sand. */
        const val LIFE = 4
        /** Where waves break (m out) and how far they run up the sand (m). */
        const val BREAK = 7f
        const val RUNUP = 1.3f

        fun parse(j: org.json.JSONObject?): Sea? = j?.let {
            val cs = it.getJSONObject("colors")
            fun arr(o: org.json.JSONObject, k: String) = o.getJSONArray(k).let { a -> FloatArray(3) { i -> a.getDouble(i).toFloat() } }
            Sea(it.getDouble("vp").toFloat(), it.getDouble("edge").toFloat(), it.getDouble("far").toFloat(),
                cs.keys().asSequence().associateWith { k -> cs.getJSONObject(k).let { o -> Colors(arr(o, "foam"), arr(o, "face"), arr(o, "shade"), arr(o, "wet")) } })
        }
    }
}
