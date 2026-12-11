package com.noor.app.ui.weather.map

import kotlin.math.floor

/**
 * (Map round 17, the owner's review of the previews, 11 December 2026: the forecast's clouds "still big soft blobs".)
 * Clouds drawn as the best weather maps draw them (Windy, Zoom Earth): the forecast's cloud cover, a value every 2° or
 * so, says how much of the sky is covered; how that cover looks is drawn here, from a texture fixed to the Earth:
 * gradient noise in longitude and latitude, up to five octaves (the finer ones only where the picture's pixels are small
 * enough to show them), its places pushed about by a second, slower noise (domain warping), so that the shapes are
 * ragged and wispy and never follow a grid.
 *
 * A place's density is how far the texture, made even (each value as likely as any other: [Cdf]), lies below the cover,
 * over a soft band: at 0 % nothing, at 100 % overcast, in between broken decks whose cores are thick and whose edges thin
 * out so the land shows through. The share of a region at least half dense, and its mean density, are the forecast's
 * cover: the texture adds the look and never changes the amount. Inside the decks a finer octave thins the cloud a
 * little in its troughs, so that a deck has structure; the colour is white throughout, lit a little from the north-west,
 * and at most 0.88 opaque, so the deck lies on the map rather than hiding it. The texture drifts with the forecast's mean
 * wind, hour by hour, so that Play's clouds move.
 */
internal object CloudLook {
    /** The largest cells' size (degrees): the first octave's wavelength. 360 / BASE_DEG cells go round the Earth. */
    const val BASE_DEG = 1.6
    const val OCTAVES = 5
    /** The warp's wavelength (degrees: 100 round the Earth) and how far it pushes (degrees). */
    private const val WARP_DEG = 3.6
    private const val WARP_REACH = 0.85
    /** Half the width of the band over which a cloud thins to nothing, in the even texture's units. */
    const val BAND = 0.12f
    /** The thickest a cloud is drawn. */
    const val PEAK = 0.88f
    /** How much a finer octave's troughs thin a deck. */
    private const val GRAIN = 0.2f

    /**
     * The picture's pixels from [cover] (0 to 100 per pixel, [w] × [h], rows from the north), each column's longitude
     * [lons] and each row's latitude [lats] (degrees), the texture moved by [driftLon], [driftLat] degrees.
     */
    fun paint(cover: FloatArray, w: Int, h: Int, lons: DoubleArray, lats: DoubleArray, driftLon: Double, driftLat: Double): IntArray {
        val oct = octaves(lons, w)
        val u = even(w, h, lons, lats, driftLon, driftLat, oct)
        val pxDeg = pixelDeg(lons, w)
        // (The grain: an octave four times finer than the largest cells, where it is at least 3 pixels across.)
        val grain = BASE_DEG / 4 >= 3 * pxDeg
        val out = IntArray(w * h)
        val d = 2
        for (j in 0 until h) {
            val lat = lats[j] - driftLat
            for (i in 0 until w) {
                val k = j * w + i
                val c = (cover[k] / 100f).coerceIn(0f, 1f)
                if (c <= 0f) continue
                val dense = density(c, u[k])
                var a = dense * PEAK
                if (grain && a > 0f) {
                    val g = gradient((lons[i] - driftLon) * 4 / BASE_DEG, lat * 4 / BASE_DEG, Math.round(360 * 4 / BASE_DEG).toInt(), 77)
                    a *= 1f - GRAIN * (-g / 0.45f).coerceIn(0f, 1f)
                }
                a = maxOf(a, veil(c))
                val alpha = (a * 255f).toInt().coerceIn(0, 255)
                if (alpha == 0) continue
                // (The light from the north-west: the side of a deck facing it a little brighter, the far side a little
                // cooler; white throughout, never a grey that would darken the map.)
                val lit = u[(j - d).coerceAtLeast(0) * w + (i - d).coerceAtLeast(0)] - u[k]
                val shade = (0.5f + lit * 2.5f).coerceIn(0f, 1f)
                val r = (0xF0 + 0x0F * shade).toInt(); val gg = (0xF3 + 0x0C * shade).toInt(); val b = (0xF8 + 0x07 * shade).toInt()
                out[k] = (alpha shl 24) or (r shl 16) or (gg shl 8) or b
            }
        }
        return out
    }

    /** Each pixel's density (0 to 1) from [cover] (0 to 100): what [paint] draws, before its grain and veil. */
    fun densities(cover: FloatArray, w: Int, h: Int, lons: DoubleArray, lats: DoubleArray, driftLon: Double, driftLat: Double): FloatArray {
        val u = even(w, h, lons, lats, driftLon, driftLat, octaves(lons, w))
        return FloatArray(w * h) { density((cover[it] / 100f).coerceIn(0f, 1f), u[it]) }
    }

    /**
     * A place's density at cover [c] (0 to 1) where the even texture is [u]: half at u = c, thinning over a band each
     * side, the band narrowing towards a clear and an overcast sky (so that 0 draws nothing and 1 fills all). The ramp
     * is the same each side of c, so a region's mean density is its cover as well.
     */
    fun density(c: Float, u: Float): Float {
        if (c <= 0f) return 0f
        if (c >= 1f) return 1f
        val band = BAND * minOf(1f, c / BAND, (1f - c) / BAND)
        if (band <= 1e-6f) return if (u < c) 1f else 0f
        val x = ((c - u) / band * 0.5f + 0.5f).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** The veil between the decks: none under 10 % cover, a little more as the sky fills. */
    fun veil(c: Float): Float = if (c <= 0.1f) 0f else 0.12f * ((c - 0.1f) / 0.9f)

    private fun pixelDeg(lons: DoubleArray, w: Int) = if (w > 1) kotlin.math.abs(lons[w - 1] - lons[0]) / (w - 1) else 1.0

    /** Only the octaves whose cells are at least 2.5 pixels across: finer ones would only flicker. */
    private fun octaves(lons: DoubleArray, w: Int): Int {
        val pxDeg = pixelDeg(lons, w)
        var oct = 1
        while (oct < OCTAVES && BASE_DEG / (1 shl oct) >= 2.5 * pxDeg) oct++
        return oct
    }

    /**
     * The even texture at every pixel: worked out at every other pixel each way and filled in between (a quarter of the
     * work; the cells are several pixels across, so nothing is lost).
     */
    private fun even(w: Int, h: Int, lons: DoubleArray, lats: DoubleArray, dLon: Double, dLat: Double, oct: Int): FloatArray {
        val cdf = Cdf.of(oct)
        val cw = (w + 1) / 2 + 1; val ch = (h + 1) / 2 + 1
        val coarse = FloatArray(cw * ch)
        for (cj in 0 until ch) {
            val lat = lats[minOf(cj * 2, h - 1)] - dLat
            for (ci in 0 until cw) coarse[cj * cw + ci] = cdf.even(texture(lons[minOf(ci * 2, w - 1)] - dLon, lat, oct))
        }
        val u = FloatArray(w * h)
        for (j in 0 until h) {
            val cj = j / 2; val fy = (j % 2) * 0.5f
            val cj1 = minOf(cj + 1, ch - 1)
            for (i in 0 until w) {
                val ci = i / 2; val fx = (i % 2) * 0.5f
                val ci1 = minOf(ci + 1, cw - 1)
                val top = coarse[cj * cw + ci] + (coarse[cj * cw + ci1] - coarse[cj * cw + ci]) * fx
                val bottom = coarse[cj1 * cw + ci] + (coarse[cj1 * cw + ci1] - coarse[cj1 * cw + ci]) * fx
                u[j * w + i] = top + (bottom - top) * fy
            }
        }
        return u
    }

    /** The texture at ([lon], [lat]) degrees, [oct] octaves, warped; whole turns of the Earth repeat it. */
    fun texture(lon: Double, lat: Double, oct: Int): Float {
        val wf = 1.0 / WARP_DEG; val wp = Math.round(360.0 * wf).toInt()
        val wx = gradient(lon * wf, lat * wf, wp, 101) + 0.5f * gradient(lon * wf * 2, lat * wf * 2, wp * 2, 102)
        val wy = gradient(lon * wf, lat * wf, wp, 103) + 0.5f * gradient(lon * wf * 2, lat * wf * 2, wp * 2, 104)
        return fbm(lon + WARP_REACH * wx, lat + WARP_REACH * wy, oct)
    }

    /** Fractal gradient noise at ([lon], [lat]) degrees, [oct] octaves; whole turns of the Earth repeat it. */
    fun fbm(lon: Double, lat: Double, oct: Int): Float {
        var sum = 0f; var amp = 1f; var norm = 0f
        var f = 1.0 / BASE_DEG
        for (o in 0 until oct) {
            // (A whole number of cells round the Earth at every octave, so that the texture meets itself at ±180°.)
            val period = Math.round(360.0 * f).toInt()
            sum += amp * gradient(lon * f, lat * f, period, o); norm += amp
            amp *= 0.5f; f *= 2.0
        }
        return sum / norm
    }

    /** Gradient (Perlin) noise, about -0.7 to 0.7, repeating every [period] in x. */
    private fun gradient(x: Double, y: Double, period: Int, seed: Int): Float {
        val x0 = floor(x); val y0 = floor(y)
        val fx = (x - x0).toFloat(); val fy = (y - y0).toFloat()
        val ix = Math.floorMod(x0.toLong(), period.toLong()).toInt(); val iy = y0.toInt()
        val ix1 = (ix + 1) % period
        val sx = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f); val sy = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
        val a = dot(hash(ix, iy, seed), fx, fy); val b = dot(hash(ix1, iy, seed), fx - 1f, fy)
        val c = dot(hash(ix, iy + 1, seed), fx, fy - 1f); val d = dot(hash(ix1, iy + 1, seed), fx - 1f, fy - 1f)
        val top = a + (b - a) * sx; val bottom = c + (d - c) * sx
        return top + (bottom - top) * sy
    }

    private val GX = FloatArray(16) { kotlin.math.cos(2 * Math.PI * (it + 0.5) / 16).toFloat() }
    private val GY = FloatArray(16) { kotlin.math.sin(2 * Math.PI * (it + 0.5) / 16).toFloat() }
    private fun dot(h: Int, x: Float, y: Float) = GX[h] * x + GY[h] * y

    private fun hash(x: Int, y: Int, s: Int): Int {
        var h = x * 374761393 + y * 668265263 + s * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return h and 15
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
                    val v = FloatArray(n) { texture(r.nextDouble() * 360.0 - 180.0, r.nextDouble() * 160.0 - 80.0, oct) }
                    v.sort()
                    Cdf(FloatArray(257) { v[(it * (n - 1)) / 256] }).also { tables[oct] = it }
                }
            }
        }
    }
}
