package com.noor.app.ui.today

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * (0.27) The Moon's real face: NASA's map of it from the Lunar Reconnaissance Orbiter (public domain, the same picture the
 * real sky draws: assets/sky2/night/moon.jpg, an equal-angle map, longitude 0 in the middle), read once, in grey.
 */
internal object MoonFace {
    @Volatile var map: Map? = null
        private set
    /** Bumped when the map has been read: what draws the Moon reads it, so it draws again with the face. */
    val version = mutableIntStateOf(0)

    /** [mean]: the map's mean linear grey over the near side (the relative values are against it; 0.29: High's albedo is absolute). */
    class Map(val w: Int, val h: Int, val grey: FloatArray, val mean: Float = 0.25f) {
        /** The relative albedo (1 on average) at selenographic longitude [lon] and latitude [lat] (radians). */
        fun at(lon: Double, lat: Double): Float {
            val u = (0.5 + lon / (2 * PI)) * w - 0.5
            val v = (0.5 - lat / PI) * h - 0.5
            val x0 = floor(u).toInt(); val y0 = floor(v).toInt()
            val fx = (u - x0).toFloat(); val fy = (v - y0).toFloat()
            fun g(x: Int, y: Int): Float = grey[((y.coerceIn(0, h - 1)) * w) + Math.floorMod(x, w)]
            val a = g(x0, y0) + (g(x0 + 1, y0) - g(x0, y0)) * fx
            val b = g(x0, y0 + 1) + (g(x0 + 1, y0 + 1) - g(x0, y0 + 1)) * fx
            return a + (b - a) * fy
        }
    }

    /**
     * (0.29 review) The map averaged down by [SMALL] each way, for the sky's Moon (a disc some 40 px across): sampled at
     * full size it showed the seas speckled, like a print, not as smooth patches.
     */
    @Volatile private var smallMap: Map? = null
    private const val SMALL = 8
    fun small(m: Map): Map {
        smallMap?.let { if (it.w == m.w / SMALL) return it }
        val w = m.w / SMALL; val h = m.h / SMALL
        val g = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0f
            for (yy in 0 until SMALL) for (xx in 0 until SMALL) sum += m.grey[(y * SMALL + yy) * m.w + x * SMALL + xx]
            g[y * w + x] = sum / (SMALL * SMALL)
        }
        return Map(w, h, g, m.mean).also { smallMap = it }
    }

    /** Reads the map (once; off the main thread: about a tenth of a second on a slow phone). */
    fun load(assets: AssetManager): Map? {
        map?.let { return it }
        val bmp = runCatching { assets.open("sky2/night/moon.jpg").use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        // In linear light, as albedo; relative to the near side's mean (the middle half of the map), so 1 is average.
        val lin = FloatArray(w * h)
        var sum = 0.0; var n = 0
        for (i in px.indices) {
            val c = px[i]
            val l = (0.2126f * ((c shr 16) and 255) + 0.7152f * ((c shr 8) and 255) + 0.0722f * (c and 255)) / 255f
            val v = l.toDouble().pow(2.2).toFloat()
            lin[i] = v
            val x = i % w
            if (x in w / 4 until 3 * w / 4) { sum += v; n++ }
        }
        val mean = (sum / max(n, 1)).toFloat().coerceAtLeast(1e-4f)
        for (i in lin.indices) lin[i] /= mean
        return Map(w, h, lin, mean).also { map = it; version.intValue++ }
    }
}

/**
 * (0.27) Draws the Moon's disc as it is seen: lit by the Sun from the true direction ([MoonLook.light]: the phase angle and
 * the bright limb's angle from the zenith), its face turned by its axis and libration ([MoonLook.face]), shaded as the
 * Moon's soil is (Lommel–Seeliger: a full Moon is evenly bright to its edge, a half Moon darkens towards the terminator),
 * the dark part in earthshine at night. Pure arithmetic into pixels (the same at Low and Medium, on the Moon page, and in
 * tests, which measure it).
 */
internal object MoonDisc {
    /** The colour of moonlight on the page (sRGB, 0..1) and towards the horizon (the air's red). */
    internal val HIGH = floatArrayOf(0.953f, 0.933f, 0.875f)
    private val LOW = floatArrayOf(1.0f, 0.72f, 0.50f)

    /**
     * Fills [out] (ARGB, not premultiplied, [size] × [size]) with the Moon of radius [r] px centred in it. [night] 0..1
     * shows the dark part in earthshine; [low] 0..1 reddens it near the horizon; [map] null draws an even grey face.
     * [exposure] scales the lit soil's light (1 on the sky; less on a light page, where the Moon is shown as a
     * photograph of it is printed, in its own greys, so that it does not vanish into the page).
     *
     * [ground] (linear RGB) draws the Moon as a photograph of it, not as it stands in a sky: the whole disc opaque, its
     * dark part the night in front of it lit by earthshine, the Moon's face showing in it (round 10, the owner: "the
     * unlit part of the moon is just gone. it should be like real life"). In a sky ([ground] null) the dark part is the
     * sky's own colour by day, as the eye sees it, and earthshine only at night.
     */
    fun render(out: IntArray, size: Int, r: Float, light: FloatArray, face: Array<FloatArray>, night: Float, low: Float, illuminated: Float, map: MoonFace.Map?, exposure: Float = 1f,
               ground: FloatArray? = null) {
        val c = size / 2f
        val ln = sqrt(light[0] * light[0] + light[1] * light[1] + light[2] * light[2]).coerceAtLeast(1e-6f)
        val lx = light[0] / ln; val ly = light[1] / ln; val lz = light[2] / ln
        val soft = (1.6f / r).coerceIn(0.004f, 0.08f)
        val tint = FloatArray(3) { HIGH[it] + (LOW[it] - HIGH[it]) * low.coerceIn(0f, 1f) * 0.85f }
        // Earthshine: the sunlight the Earth sends back onto the Moon. The Earth seen from the Moon is in the opposite phase
        // (full when the Moon is new), and a lit globe gives back far less light at half than half of its full light
        // (Lambert's phase law): bright on a thin crescent, faint by the quarter, nothing on a gibbous Moon. Only at night.
        val earthPhase = earthPhase(illuminated)
        val earth = 0.12f * earthPhase * night
        // (In a photograph: the ashen light of the Earth on the soil, linear, against the lit soil's 0.74.)
        val ash = 0.013f * earthPhase
        for (j in 0 until size) for (i in 0 until size) {
            val dx = (i + 0.5f - c) / r; val dy = (j + 0.5f - c) / r
            val d2 = dx * dx + dy * dy
            val d = sqrt(d2)
            val cover = ((1f - d) * r + 0.5f).coerceIn(0f, 1f)
            if (cover <= 0f) { out[j * size + i] = 0; continue }
            val nz = sqrt(max(0f, 1f - min(d2, 1f)))
            val mu0 = dx * lx + dy * ly + nz * lz
            val mu = max(nz, 0.02f)
            // Lommel–Seeliger, normalised to 1 where the Sun is behind the person (full Moon).
            val ls = if (mu0 > 0f) 2f * mu0 / (mu0 + mu) else 0f
            val edge = smooth(-soft, soft, mu0)
            var alb = 1f
            if (map != null) {
                val bx = face[0][0] * dx + face[0][1] * dy + face[0][2] * nz
                val by = face[1][0] * dx + face[1][1] * dy + face[1][2] * nz
                val bz = face[2][0] * dx + face[2][1] * dy + face[2][2] * nz
                alb = map.at(atan2(by, bx).toDouble(), asin(bz.coerceIn(-1f, 1f)).toDouble())
            }
            // The lit soil (linear light, at most a little over white), opaque over the sky. The dark part is not drawn
            // as dark: the air in front of it is as bright as the sky around it; only earthshine adds a faint ashen light
            // (at night), and the stars behind it are a few points the size of the disc hides at most.
            val lit = (0.74f * exposure * alb * ls.coerceAtMost(1.6f)).coerceIn(0f, 1f)
            if (ground != null) {
                // The photograph: the night in front of the disc, the Earth's light on the soil (a little blue), the Sun's.
                fun ch(k: Int, blue: Float) = (ground[k] + ash * alb * blue + edge * lit * tint[k] * tint[k]).coerceIn(0f, 1f).pow(1f / 2.2f)
                val rr = (ch(0, 0.86f) * 255f).roundToInt(); val gg = (ch(1, 0.93f) * 255f).roundToInt(); val bb = (ch(2, 1.0f) * 255f).roundToInt()
                out[j * size + i] = ((cover * 255f).roundToInt().coerceIn(0, 255) shl 24) or (rr shl 16) or (gg shl 8) or bb
                continue
            }
            val dk = (earth * alb).coerceIn(0f, 0.4f)
            val a = cover * (edge + (1f - edge) * dk)
            if (a <= 0.002f) { out[j * size + i] = 0; continue }
            // Colour: the lit part's brightness and earthshine's (an ashen half-light), mixed by their shares (sRGB).
            val litS = lit.pow(1f / 2.2f)
            val lum = ((edge * litS + (1f - edge) * dk * 0.55f) / (edge + (1f - edge) * dk)).coerceIn(0f, 1f)
            val rr = (tint[0] * lum * 255f).roundToInt().coerceIn(0, 255)
            val gg = (tint[1] * lum * 255f).roundToInt().coerceIn(0, 255)
            val bb = (tint[2] * lum * 255f).roundToInt().coerceIn(0, 255)
            out[j * size + i] = ((a * 255f).roundToInt().coerceIn(0, 255) shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
    }

    /** How much of its full light the Earth sends the Moon when the Moon is [illuminated] lit (Lambert's sphere: 1 at new Moon, about 0.32 at the quarters, 0 at full). */
    fun earthPhase(illuminated: Float): Float {
        val beta = kotlin.math.acos((1f - 2f * illuminated.coerceIn(0f, 1f)).toDouble())
        return ((kotlin.math.sin(beta) + (Math.PI - beta) * kotlin.math.cos(beta)) / Math.PI).toFloat().coerceIn(0f, 1f)
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
}

/**
 * (0.27) Keeps the last Moon drawn as a picture, made again only when it would look different (its light, its face, its
 * size, the night): dragging the sky re-makes a picture of a few thousand pixels now and then.
 */
internal class MoonPainter {
    private var key = ""
    private var bitmap: Bitmap? = null
    private var image: ImageBitmap? = null
    private var pixels = IntArray(0)

    fun image(look: MoonLook, rPx: Float, night: Float, mapVersion: Int): ImageBitmap {
        val r = rPx * look.sizeScale
        val size = (ceil(r * 2f).toInt() + 3).coerceAtLeast(4)
        val l = look.light; val f = look.face
        fun q(x: Float) = (x * 400f).roundToInt()
        val k = "$size ${(r * 8).roundToInt()} ${q(l[0])} ${q(l[1])} ${q(l[2])} ${q(f[0][0])} ${q(f[0][1])} ${q(f[0][2])} ${q(f[1][0])} ${q(f[1][1])} " +
            "${q(f[2][0])} ${q(f[2][1])} ${(night * 40).roundToInt()} ${(look.low * 40).roundToInt()} $mapVersion"
        image?.let { if (k == key) return it }
        if (pixels.size != size * size) pixels = IntArray(size * size)
        MoonDisc.render(pixels, size, r, l, f, night, look.low, look.illumination, MoonFace.map)
        val b = bitmap?.takeIf { it.width == size && !it.isRecycled } ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap = it; image = null }
        b.setPixels(pixels, 0, size, 0, 0, size, size)
        val img = image ?: b.asImageBitmap()
        b.prepareToDraw()
        image = img; key = k
        return img
    }
}

/**
 * (0.27 review) The Moon at the medium graphics, drawn over their clouds as it is seen through them. Until then it was
 * drawn under them, as a picture under a picture: a cloud that hid nine tenths of it hid nine tenths of its light, and
 * the full Moon rising over London behind a thin twilight veil was not seen at all, where the Low graphics (no clouds)
 * drew it.
 *
 * In the sky the Moon is far brighter than a cloud in front of it at night (a full Moon is tens to hundreds of times
 * the luminance of a cloud lit by twilight or by itself), so it shows through a cloud that lets a fifth of its light by
 * as a whole, if dimmer, disc; by day a sunlit cloud outshines it, and it is gone behind one sooner than the cloud's
 * opacity says. [cover] (0..1, [SetCloudPainter.coverAt]) is read over the disc. Earthshine, the faintest light, does
 * not show through cloud. The cloud round it is lit by it (its aureole), as much as the Moon is full and the night dark.
 * Its place, phase, tilt and face are untouched.
 */
internal fun DrawScope.drawMoonOverClouds(look: MoonLook, painter: SkyMoonPainter, rPx: Float, night: Float, sky: Float, cover: (Float, Float) -> Float) {
    if (look.visibility <= 0f || MoonLook.hiddenForTests) return
    val r = rPx * look.sizeScale
    val x = look.x; val y = look.y; val h = 0.5f * r
    val c = ((2f * cover(x, y) + cover(x - h, y) + cover(x + h, y) + cover(x, y - h) + cover(x, y + h)) / 6f).coerceIn(0f, 1f)
    val t = 1f - c
    // How dark the sky is for the Moon (as its visibility, MoonLook.of): whole from the end of civil twilight.
    val n = (night / 0.35f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val through = if (c < 0.004f) 1f else ((t * (1f + 5f * n)).coerceAtMost(1f) * (t + (1f - t) * n)).coerceIn(0f, 1f)
    MoonLook.coverForTests = c
    // (0.29) The cloud's aureole: High's halo, stronger where the cloud catches the light (and twilight's too).
    if (c > 0.004f) drawMoonGlow(look, painter, rPx, maxOf(night, 0.3f), sky, strength = 2.0f * c * (0.3f + 0.7f * n))
    drawContext.transform.translate(0f, -3f) // PROOF: 3 px up, over the clouds only
    drawMoonDisc(look, painter, rPx, night * t, sky, through)
    drawContext.transform.translate(0f, 3f)
}

/** (0.27) Reads the Moon's face once, off the main thread, for whatever draws the Moon on this screen. */
@androidx.compose.runtime.Composable
internal fun LoadMoonFace() {
    val assets = androidx.compose.ui.platform.LocalContext.current.assets
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (MoonFace.map == null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MoonFace.load(assets) }
    }
}
