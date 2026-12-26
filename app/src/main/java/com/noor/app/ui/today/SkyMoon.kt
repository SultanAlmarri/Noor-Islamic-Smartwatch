package com.noor.app.ui.today

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * (0.29) The Moon on the home sky at the Low and Medium levels, made as the High level makes it (scene.frag's moonDisc and
 * its glow, final.frag's filmic curve), so that the three levels show one Moon.
 *
 * The owner, 29 November 2026: "In the high setting it looks good, but in the medium and low setting it looks out of
 * place and weird." 0.27 drew Low's and Medium's Moon as a picture of it, grey and opaque, pasted on the sky: a
 * photograph's greys (dark seas, a dull grey disc), a hard edge, half as large again as High's, the same by day as by
 * night, and a glow that was one faint disc of colour. High's Moon is *light*: its soil lit by the Sun, many times
 * brighter than the night sky, through the same filmic curve as everything else (so its highlands are near white and its
 * seas a soft grey), *added* to the sky (by day the sky's blue shows through it, as it does in life; at night it hides the
 * stars behind it), with a soft limb and a halo in three falls round it. This is that, in arithmetic:
 *
 * - **Size**: High's disc is 0.0135 rad across its radius in a camera of focal length 1.15 × the view's width:
 *   0.0155 × the width ([radiusPx]); its true size against the mean scales it ([MoonLook.sizeScale]).
 * - **Light** (linear): the soil's albedo from NASA's map, given High's contrast (0.65 towards grey, then
 *   (face − 0.03) × 3.1), times the sunlight on it (High's soft terminator, the full Moon flat-lit), times 1.2 + 4.2 ×
 *   night (High's exposure of it), plus earthshine on the dark part at night (0.03).
 * - **Onto the sky**: what the Moon adds to the screen is the filmic curve of the sky's light plus the Moon's, less that
 *   of the sky alone, worked out on the light of the sky drawn round it ([skyOf]): drawn as added light
 *   ([BlendMode.Plus]). Behind it, at night, the sky (its stars) is darkened by 0.85 × night where the disc stands, as
 *   High does.
 * - **Halo** at night: High's three falls (e^(−θ/0.022), e^(−θ/0.09), e^(−θ/0.30) of the angle from its centre, a cool
 *   white), as a radial gradient of added light.
 */
internal object SkyMoon {
    /** High's radius of the Moon (rad) times its focal length (in view widths): the drawn radius in view widths. */
    const val RADIUS_OF_WIDTH = 0.0135f * 1.15f

    /** The Moon's drawn radius at the mean distance (px) on a view [width] px wide, as High draws it. */
    fun radiusPx(width: Float): Float = RADIUS_OF_WIDTH * width

    /** High's tint of moonlit soil (linear) and, near the horizon, the air's warmth on it. */
    private val TINT = floatArrayOf(1.0f, 0.98f, 0.93f)
    private val WARM = floatArrayOf(1.0f, 0.82f, 0.64f)
    /** High's halo colour (linear). */
    private val HALO = floatArrayOf(0.62f, 0.72f, 0.95f)

    /**
     * The sky's light (linear, before the filmic curve) behind the Moon, from the colours the sky is drawn in round it
     * ([zenith], [mid]: on screen): what the Moon's light is added to. (A guess from the hour alone made the twilight sky
     * far too bright, and the Moon in it too faint.)
     */
    fun skyOf(zenith: Color, mid: Color, night: Float): Float {
        fun lin(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        val r = lin((zenith.red + mid.red) / 2f); val g = lin((zenith.green + mid.green) / 2f); val b = lin((zenith.blue + mid.blue) / 2f)
        val shown = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 0.98f)
        // The filmic curve undone (it rises steadily: halved twenty times).
        var lo = 0f; var hi = 8f
        repeat(20) { val m = (lo + hi) / 2f; if (aces(m) < shown) lo = m else hi = m }
        return (lo + hi) / 2f / exposure(night)
    }

    /** High's exposure: a little less by day. */
    private fun exposure(night: Float): Float = 0.8f + 0.2f * night.coerceIn(0f, 1f)

    /** ACES (Narkowicz), as common.glsl's aces1. */
    private fun aces(x: Float): Float { val v = max(x, 0f); return ((v * (2.51f * v + 0.03f)) / (v * (2.43f * v + 0.59f) + 0.14f)).coerceIn(0f, 1f) }
    private fun srgb(x: Float): Float = if (x <= 0.0031308f) 12.92f * x else 1.055f * x.coerceAtMost(1f).pow(1f / 2.4f) - 0.055f

    /** What [add] (linear) adds on the screen (0..1) to a sky of light [sky], at exposure [ex]. */
    fun added(sky: Float, add: Float, ex: Float): Float = (srgb(aces((sky + add) * ex)) - srgb(aces(sky * ex))).coerceIn(0f, 1f)

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /**
     * Fills [light] (ARGB, opaque: what the disc adds to the screen, to be drawn with [BlendMode.Plus]) and [shade]
     * (ARGB: black, its alpha how much the sky behind is darkened, drawn first) for the Moon of radius [r] px centred in a
     * [size] × [size] square. [sun] is sunlight's direction in the disc's frame ([MoonLook.light]), [face] the turn of its
     * face ([MoonLook.face]), [night] 0..1, [low] 0..1 how near the horizon it is.
     */
    fun render(light: IntArray, shade: IntArray, size: Int, r: Float, sun: FloatArray, face: Array<FloatArray>, night: Float, low: Float, map: MoonFace.Map?, sky: Float) {
        val c = size / 2f
        val ln = sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]).coerceAtLeast(1e-6f)
        val lx = sun[0] / ln; val ly = sun[1] / ln; val lz = sun[2] / ln
        val n = night.coerceIn(0f, 1f)
        val ex = exposure(n)
        // (0.29 review) Low in the sky the air warms and dims it, as the rising full Moon over a sunset.
        val lo = low.coerceIn(0f, 1f)
        val tint = FloatArray(3) { (TINT[it] + (WARM[it] - TINT[it]) * lo * 0.85f) * (1f - 0.3f * lo) }
        // High's gain, a little lower (0.29 review: the full Moon was blown out to white, its seas gone).
        val gain = (1.2f + 4.2f * n) * 0.85f
        // Earthshine only once the sky is dark (at bright dusk the faint disc read as a textured outline).
        val earth = 0.03f * n * smooth(0.35f, 0.8f, n)
        // How much of the sky the lit soil hides: some by day (the sky's blue shows through the daytime Moon), all of it
        // once the twilight deepens (the seas are the Moon's grey, never the sky's purple).
        val hide = 0.3f + 0.7f * smooth(0.05f, 0.45f, n)
        val skyShown = disp(sky, ex)
        val mean = map?.mean ?: 0.25f
        for (j in 0 until size) for (i in 0 until size) {
            val k = j * size + i
            val dx = (i + 0.5f - c) / r; val dy = (j + 0.5f - c) / r
            val d2 = dx * dx + dy * dy
            val d = sqrt(d2)
            // High's soft limb (from 93 % of the radius).
            val edge = smooth(1.0f, 0.93f, d)
            if (edge <= 0.001f) { light[k] = 0xFF000000.toInt(); shade[k] = 0; continue }
            val nz = sqrt(max(0f, 1f - min(d2, 1f)))
            val lit = smooth(-0.04f, 0.22f, dx * lx + dy * ly + nz * lz)
            var alb = 0.62f
            if (map != null) {
                val bx = face[0][0] * dx + face[0][1] * dy + face[0][2] * nz
                val by = face[1][0] * dx + face[1][1] * dy + face[1][2] * nz
                val bz = face[2][0] * dx + face[2][1] * dy + face[2][2] * nz
                // The map is grey (its colour already gone): High's 65 % towards grey changes nothing; its contrast does.
                val f = map.at(atan2(by, bx).toDouble(), asin(bz.coerceIn(-1f, 1f)).toDouble()) * mean
                alb = ((f - 0.03f) * 3.1f).coerceIn(0f, 1.6f)
            }
            val e = alb * (lit * gain + earth)
            // How much of the sky behind is hidden here: by the lit soil as above; by the dark part only as High hides it
            // (0.85 × night × its cover, 0.25 × night: a faint ashen disc at night, nothing at dusk; never a dark hole).
            val hidden = (lit * hide + (1f - lit) * 0.2125f * n * n).coerceIn(0f, 1f)
            // On screen: the sky and the Moon through the filmic curve, eased under white (its seas keep their grey), less
            // what of the sky still shows; that is added to the sky as it is drawn.
            fun ch(t: Float) = ((knee(disp(sky + e * t, ex)) - (1f - hidden) * skyShown).coerceIn(0f, 1f) * edge * 255f).roundToInt().coerceIn(0, 255)
            light[k] = (0xFF shl 24) or (ch(tint[0]) shl 16) or (ch(tint[1]) shl 8) or ch(tint[2])
            shade[k] = ((edge * hidden * 255f).roundToInt().coerceIn(0, 255) shl 24)
        }
    }

    /** The sky's or the Moon's linear light as shown on screen (0..1). */
    private fun disp(x: Float, ex: Float): Float = srgb(aces(x * ex))

    /** A soft shoulder under white: up to 0.8 as it is, then eased towards 0.92 (0.29 review: no blown-out disc). */
    private fun knee(t: Float): Float = if (t <= 0.8f) t else 0.8f + 0.12f * (1f - exp(-(t - 0.8f) / 0.12f))

    /**
     * The halo's colour stops (added light, for a radial gradient of radius [HALO_RADII] × the disc's radius): High's three
     * falls times the Moon's lit share, its visibility and the night.
     */
    fun haloStops(strength: Float, night: Float, sky: Float): Array<Pair<Float, Color>> {
        val ex = exposure(night)
        val radPerRadius = 0.0135f
        val steps = 28
        return Array(steps + 1) { s ->
            val t = s / steps.toFloat()
            // Denser near the disc, where the halo changes fastest.
            val f = t * t
            val theta = f * HALO_RADII * radPerRadius
            val g = strength * (0.22f * exp(-theta / 0.022f) + 0.050f * exp(-theta / 0.09f) + 0.012f * exp(-theta / 0.30f)) *
                (if (s == steps) 0f else 1f)
            f to Color(added(sky, g * HALO[0], ex), added(sky, g * HALO[1], ex), added(sky, g * HALO[2], ex), 1f)
        }
    }

    /** How far the halo is drawn, in radii of the disc (beyond, it adds less than a step of the screen's colour). */
    const val HALO_RADII = 34f
}

/**
 * (0.29) Keeps the last sky Moon made (its added light and the shade behind it), made again only when it would look
 * different: its light, its face, its size, the night, its height.
 */
internal class SkyMoonPainter {
    private var key = ""
    private var lightBmp: Bitmap? = null
    private var shadeBmp: Bitmap? = null
    private var lightImg: ImageBitmap? = null
    private var shadeImg: ImageBitmap? = null
    private var a = IntArray(0)
    private var b = IntArray(0)
    private var haloKey = ""
    private var halo: Array<Pair<Float, Color>>? = null

    /** The two pictures (added light, shade) for [look] at radius [rPx] (mean distance) and [night]. */
    fun images(look: MoonLook, rPx: Float, night: Float, sky: Float, mapVersion: Int): Pair<ImageBitmap, ImageBitmap> {
        val r = rPx * look.sizeScale
        val size = (ceil(r * 2f).toInt() + 3).coerceAtLeast(4)
        val l = look.light; val f = look.face
        fun q(x: Float) = (x * 400f).roundToInt()
        val k = "$size ${(r * 8).roundToInt()} ${q(l[0])} ${q(l[1])} ${q(l[2])} ${q(f[0][0])} ${q(f[0][1])} ${q(f[0][2])} ${q(f[1][0])} ${q(f[1][1])} " +
            "${q(f[2][0])} ${q(f[2][1])} ${(night * 50).roundToInt()} ${(look.low * 40).roundToInt()} ${(sky * 200).roundToInt()} $mapVersion"
        val li = lightImg; val si = shadeImg
        if (li != null && si != null && k == key) return li to si
        if (a.size != size * size) { a = IntArray(size * size); b = IntArray(size * size) }
        SkyMoon.render(a, b, size, r, l, f, night, look.low, MoonFace.map?.let(MoonFace::small), (sky * 200).roundToInt() / 200f)
        fun put(old: Bitmap?, px: IntArray): Bitmap =
            (old?.takeIf { it.width == size && !it.isRecycled } ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)).also { it.setPixels(px, 0, size, 0, 0, size, size); it.prepareToDraw() }
        val lb = put(lightBmp, a); val sb = put(shadeBmp, b)
        if (lb !== lightBmp) lightImg = null
        if (sb !== shadeBmp) shadeImg = null
        lightBmp = lb; shadeBmp = sb
        val lo = lightImg ?: lb.asImageBitmap(); val so = shadeImg ?: sb.asImageBitmap()
        lightImg = lo; shadeImg = so; key = k
        return lo to so
    }

    /** The halo's stops for this strength and night (kept while they stay the same to a fortieth). */
    fun halo(strength: Float, night: Float, sky: Float): Array<Pair<Float, Color>> {
        val k = "${(strength * 40).roundToInt()} ${(night * 40).roundToInt()} ${(sky * 200).roundToInt()}"
        halo?.let { if (k == haloKey) return it }
        return SkyMoon.haloStops((strength * 40).roundToInt() / 40f, (night * 40).roundToInt() / 40f, (sky * 200).roundToInt() / 200f).also { halo = it; haloKey = k }
    }
}

/**
 * (0.29) The Moon's halo at night, as High draws it (behind the clouds, which it lights: [drawMoonOverClouds]): added
 * light, as much as the Moon is lit, visible and the night dark.
 */
internal fun DrawScope.drawMoonGlow(look: MoonLook, painter: SkyMoonPainter, rPx: Float, night: Float, sky: Float, strength: Float = 1f) {
    if (look.visibility <= 0f || MoonLook.hiddenForTests) return
    val s = look.illumination * look.visibility * night * strength
    if (s < 0.004f) return
    val c = Offset(look.x, look.y)
    val radius = rPx * look.sizeScale * SkyMoon.HALO_RADII
    drawCircle(Brush.radialGradient(*painter.halo(s, night, sky), center = c, radius = radius), radius, c, blendMode = BlendMode.Plus)
}

/**
 * (0.29) The Moon's disc, as High draws it: the sky behind darkened at night, then its light added. [alpha]: how much of
 * it shows (through clouds); [earthshine] 0..1, the night as the disc's dark part sees it.
 */
internal fun DrawScope.drawMoonDisc(look: MoonLook, painter: SkyMoonPainter, rPx: Float, earthshine: Float, sky: Float, alpha: Float = 1f) {
    if (look.visibility <= 0f || alpha <= 0f || MoonLook.hiddenForTests) return
    val (light, shade) = painter.images(look, rPx, earthshine, sky, MoonFace.version.intValue)
    val s = light.width
    val at = IntOffset((look.x - s / 2f).roundToInt(), (look.y - s / 2f).roundToInt() - 3) // PROOF: 3 px up
    val a = (look.visibility * alpha).coerceIn(0f, 1f)
    drawImage(shade, srcOffset = IntOffset.Zero, srcSize = IntSize(s, s), dstOffset = at, dstSize = IntSize(s, s), alpha = a)
    drawImage(light, srcOffset = IntOffset.Zero, srcSize = IntSize(s, s), dstOffset = at, dstSize = IntSize(s, s), alpha = a, blendMode = BlendMode.Plus)
}

/** (0.29) The Moon at the Low level, and Medium's without clouds: its halo, then its disc. */
internal fun DrawScope.drawMoon(look: MoonLook, painter: SkyMoonPainter, rPx: Float, night: Float, sky: Float) {
    drawMoonGlow(look, painter, rPx, night, sky)
    drawMoonDisc(look, painter, rPx, night, sky)
}
