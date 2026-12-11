package com.noor.app.ui.weather.map

import kotlin.math.floor

/**
 * (Map round 17, the owner's review of the previews, 11 December 2026: the forecast's clouds "still big soft blobs".)
 * Clouds drawn as the best weather maps draw them (Windy, Apple Weather): the forecast's cloud cover, a value every 2° or
 * so, says how much of the sky is covered; how that cover looks is drawn here, from a texture fixed to the Earth (fractal
 * noise in longitude and latitude, five octaves, the finer ones only where the picture's pixels are small enough to show
 * them). A place is cloud where the texture, made even (each value as likely as any other: [Cdf]), is below the cover:
 * at 0 % nothing, at 100 % overcast, in between broken cells with crisp edges, and the share of a region in cloud is the
 * forecast's cover, so the texture adds the look and never changes the amount. Between the cells, a faint veil as thick
 * as the cover. The texture drifts with the forecast's mean wind, hour by hour, so that Play's clouds move.
 */
internal object CloudLook {
    /** The largest cells' size (degrees): the first octave's wavelength. */
    const val BASE_DEG = 1.6
    const val OCTAVES = 5
    /** The width of a cell's edge, as a share of the texture's range: crisp, but not jagged. */
    private const val EDGE = 0.07f

    /**
     * The picture's pixels from [cover] (0 to 100 per pixel, [w] × [h], rows from the north), each column's longitude
     * [lons] and each row's latitude [lats] (degrees), the texture moved by [driftLon], [driftLat] degrees.
     */
    fun paint(cover: FloatArray, w: Int, h: Int, lons: DoubleArray, lats: DoubleArray, driftLon: Double, driftLat: Double): IntArray {
        val pxDeg = if (w > 1) kotlin.math.abs(lons[w - 1] - lons[0]) / (w - 1) else 1.0
        // (Only the octaves whose cells are at least 2.5 pixels across: finer ones would only flicker.)
        var oct = 1
        while (oct < OCTAVES && BASE_DEG / (1 shl oct) >= 2.5 * pxDeg) oct++
        val cdf = Cdf.of(oct)
        val u = FloatArray(w * h)
        for (j in 0 until h) {
            val y = lats[j] - driftLat
            for (i in 0 until w) u[j * w + i] = cdf.even(fbm(lons[i] - driftLon, y, oct))
        }
        val out = IntArray(w * h)
        // (The light from the north-west: a cell's edge facing it a little brighter, the far side a little greyer.)
        val d = 2
        for (j in 0 until h) for (i in 0 until w) {
            val k = j * w + i
            val c = (cover[k] / 100f).coerceIn(0f, 1f)
            if (c <= 0f) continue
            val haze = veil(c)
            // (Stretched so that 0 % draws no cell and 100 % fills all: the mean of the cells' opacity is the cover.)
            val cc = c * (1f + EDGE) - EDGE / 2f
            val o = ((cc - u[k]) / EDGE + 0.5f).coerceIn(0f, 1f)
            val thick = ((cc - u[k]) / 0.3f).coerceIn(0f, 1f)
            val a = maxOf(haze, o * (0.62f + 0.24f * c + 0.12f * thick))
            val alpha = (a * 255f).toInt().coerceIn(0, 255)
            if (alpha == 0) continue
            val lit = u[(j - d).coerceAtLeast(0) * w + (i - d).coerceAtLeast(0)] - u[k]
            val shade = (0.5f + lit * 2.5f).coerceIn(0f, 1f)
            // (White, from a cool grey-white (F0F3F8) on the shaded side to pure white on the lit: never darker.)
            val r = (0xF0 + 0x0F * shade).toInt(); val g = (0xF3 + 0x0C * shade).toInt(); val b = (0xF8 + 0x07 * shade).toInt()
            out[k] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    /** The veil between the cells: none under 10 % cover, a little more as the sky fills. */
    fun veil(c: Float): Float = if (c <= 0.1f) 0f else 0.20f * ((c - 0.1f) / 0.9f)

    /** Fractal value noise at ([lon], [lat]) degrees, [oct] octaves, 0 to 1; whole turns of the Earth repeat it. */
    fun fbm(lon: Double, lat: Double, oct: Int): Float {
        var sum = 0f; var amp = 1f; var norm = 0f
        var f = 1.0 / BASE_DEG
        for (o in 0 until oct) {
            // (A whole number of cells round the Earth at every octave, so that the texture meets itself at ±180°.)
            val period = Math.round(360.0 * f).toInt()
            sum += amp * value(lon * f, lat * f, period, o); norm += amp
            amp *= 0.5f; f *= 2.0
        }
        return sum / norm
    }

    private fun value(x: Double, y: Double, period: Int, seed: Int): Float {
        val x0 = floor(x); val y0 = floor(y)
        val fx = (x - x0).toFloat(); val fy = (y - y0).toFloat()
        val ix = Math.floorMod(x0.toLong(), period.toLong()).toInt(); val iy = y0.toInt()
        val ix1 = (ix + 1) % period
        val sx = fx * fx * (3f - 2f * fx); val sy = fy * fy * (3f - 2f * fy)
        val a = hash(ix, iy, seed); val b = hash(ix1, iy, seed); val c = hash(ix, iy + 1, seed); val d = hash(ix1, iy + 1, seed)
        val top = a + (b - a) * sx; val bottom = c + (d - c) * sx
        return top + (bottom - top) * sy
    }

    private fun hash(x: Int, y: Int, s: Int): Float {
        var h = x * 374761393 + y * 668265263 + s * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    /**
     * The texture's values made even: each texture value's share of all values below it, read from a table of the
     * texture's own values (so that a cover of 40 % puts 40 % of a region in cloud).
     */
    class Cdf private constructor(private val q: FloatArray) {
        fun even(v: Float): Float {
            if (v <= q[0]) return 0f
            if (v >= q[q.size - 1]) return 1f
            var lo = 0; var hi = q.size - 1
            while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (q[m] <= v) lo = m else hi = m }
            val t = if (q[hi] > q[lo]) (v - q[lo]) / (q[hi] - q[lo]) else 0f
            return (lo + t) / (q.size - 1)
        }
        companion object {
            private val tables = arrayOfNulls<Cdf>(OCTAVES + 1)
            fun of(oct: Int): Cdf = tables[oct] ?: synchronized(this) {
                tables[oct] ?: run {
                    val r = java.util.Random(17L * oct + 5)
                    val n = 16_384
                    val v = FloatArray(n) { fbm(r.nextDouble() * 360.0 - 180.0, r.nextDouble() * 160.0 - 80.0, oct) }
                    v.sort()
                    Cdf(FloatArray(257) { v[(it * (n - 1)) / 256] }).also { tables[oct] = it }
                }
            }
        }
    }
}
