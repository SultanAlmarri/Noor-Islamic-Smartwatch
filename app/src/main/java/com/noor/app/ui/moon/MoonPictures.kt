package com.noor.app.ui.moon

import android.content.res.AssetManager
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.noor.app.ui.today.MoonDisc
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.prayer.astro.MoonState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * (0.29) The Moon page's pictures of the Moon, made off the main thread and kept, so that travelling through the month
 * by touch is smooth: a picture is made only once for a given look of the Moon ([key]: its lit side, phase, axis and
 * libration in small steps, and the page's theme), at two sizes: [Res.LOW], half the resolution (a quarter of the work),
 * shown while a finger moves and made ahead for every day of the window; and [Res.FULL], made once the finger rests.
 *
 * One picture is the Moon as [MoonDisc] draws it (the home sky's own disc, untouched), on the dark page as at night (its
 * dark part in earthshine), on the light page as by day: the lit soil in its own greys, over a soft shade of the page's
 * ink round its lit edge (0.27 review), the two put together into one picture here.
 *
 * [renderer] runs one picture at a time: a request a newer one made stale is dropped before it starts.
 */
internal class MoonPictures(private val assets: AssetManager, private val sizePx: Int) {
    enum class Res { LOW, FULL }
    class Picture(val image: ImageBitmap, val res: Res, val key: String)

    private val low = lru(44)
    private val full = lru(4)

    /** The look of the Moon a picture shows, in steps finer than a pixel at the page's size. */
    fun key(s: MoonState, dark: Boolean): String =
        "${(s.brightLimb * 4).roundToInt()} ${(s.phaseAngle * 8).roundToInt()} ${(s.axis * 4).roundToInt()} " +
            "${(s.librationLon * 8).roundToInt()} ${(s.librationLat * 8).roundToInt()} $dark"

    /** The best picture already made for [key]: the full one, else the small one, else null. */
    fun cached(key: String): Picture? = synchronized(this) { full[key] ?: low[key] }

    fun has(key: String, res: Res): Boolean = synchronized(this) { (if (res == Res.FULL) full else low).containsKey(key) }

    /** Makes (or returns) the picture of [s] at [res]: arithmetic over every pixel, so never on the main thread (except in tests). */
    fun make(s: MoonState, dark: Boolean, res: Res): Picture {
        val key = key(s, dark)
        synchronized(this) { (if (res == Res.FULL) full else low)[key]?.let { return it } }
        val map = MoonFace.map ?: MoonFace.load(assets)
        val scale = if (res == Res.FULL) 1f else 0.5f
        val moonR = sizePx * MOON_SHARE * scale
        val pad = if (dark) 0 else (SHADE_PAD * scale).roundToInt()
        val n = (moonR * 2).toInt() + 4 + 2 * pad
        val px = IntArray(n * n)
        // (Round 10) Always the Moon as photographed at night, its dark part in earthshine, on either page: a picture of
        // the Moon never cuts its dark part away. The light page keeps only what makes it legible there: the lit soil
        // in its printed greys and the soft shade round the lit edge.
        MoonDisc.render(px, n, moonR, MoonLook.lightOf(s), MoonLook.faceOf(s), night = 1f, low = 0f,
            illuminated = s.illuminated.toFloat(), map = map, exposure = if (dark) 1f else LIGHT_PAGE_EXPOSURE, ground = NIGHT)
        if (!dark) overShade(px, n, moonR, if (res == Res.FULL) SHADE_SPREAD else (SHADE_SPREAD + 1) / 2)
        val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        bmp.prepareToDraw()
        val p = Picture(bmp.asImageBitmap(), res, key)
        synchronized(this) { (if (res == Res.FULL) full else low)[key] = p }
        return p
    }

    /** (December 2026) The light page's shade round the GPU Moon (as a full picture has it), made once: [shade]. Read while drawing: it draws again once made. */
    private val shadePicture = androidx.compose.runtime.mutableStateOf<ImageBitmap?>(null)

    /** The shade for the light page under the GPU Moon ([MoonShader]), centred as a full picture is; arithmetic: off the main thread. */
    fun shade(): ImageBitmap {
        shadePicture.value?.let { return it }
        val r = sizePx * MOON_SHARE
        val n = (r * 2).toInt() + 4 + 2 * SHADE_PAD
        val bmp = Bitmap.createBitmap(shadeAlone(n, r), n, n, Bitmap.Config.ARGB_8888)
        bmp.prepareToDraw()
        return bmp.asImageBitmap().also { shadePicture.value = it }
    }

    fun shadeReady(): ImageBitmap? = shadePicture.value

    companion object {
        /** The disc's radius as a share of the picture's box. */
        const val MOON_SHARE = 0.37f
        /** One picture at a time, off the main thread. */
        val renderer: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)

        private fun lru(max: Int) = object : LinkedHashMap<String, Picture>(max + 4, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Picture>?) = size > max
        }

        /** The night in front of the Moon in its pictures (linear RGB: a deep blue-black, as the sky beside a Moon at night). */
        internal val NIGHT = floatArrayOf(0.0028f, 0.0036f, 0.0072f)
        /** The lit soil's light on the light page (on the sky it is 1): the Moon in its own greys, not white on a pale page. */
        internal const val LIGHT_PAGE_EXPOSURE = 0.62f
        /** Room round the disc for the light page's shade (px at full size), and how far it spreads. */
        internal const val SHADE_PAD = 16
        private const val SHADE_SPREAD = 5
        private const val INK_R = 0x1C; private const val INK_G = 0x20; private const val INK_B = 0x33

        /**
         * The light page's shade round the Moon's lit edge (0.27 review), put under the Moon in [px] itself: the lit
         * part's opacity, blurred (three box passes, nearly a Gaussian), in the page's ink, faint, and kept outside the
         * disc, round the lit edge only.
         */
        private fun overShade(px: IntArray, n: Int, r: Float, spread: Int) {
            val a = blurred(FloatArray(n * n) { (px[it] ushr 24) / 255f }, n, spread)
            val c = n / 2f
            for (j in 0 until n) for (i in 0 until n) {
                val idx = j * n + i
                val d = hypot(i + 0.5f - c, j + 0.5f - c)
                val outside = ((d - r) / 1.5f).coerceIn(0f, 1f)
                val sa = 0.34f * a[idx] * outside
                if (sa <= 0.002f) continue
                // The Moon over its shade (both not premultiplied).
                val m = px[idx]
                val ma = (m ushr 24) / 255f
                val oa = ma + sa * (1f - ma)
                fun mix(mc: Int, ink: Int) = ((mc * ma + ink * sa * (1f - ma)) / oa).roundToInt().coerceIn(0, 255)
                px[idx] = ((oa * 255f).roundToInt().coerceIn(0, 255) shl 24) or (mix((m shr 16) and 255, INK_R) shl 16) or
                    (mix((m shr 8) and 255, INK_G) shl 8) or mix(m and 255, INK_B)
            }
        }

        /**
         * (December 2026) The light page's shade alone, for the GPU Moon ([MoonShader]) to be drawn over (as [overShade]
         * puts it under a picture: the disc's opacity, as [MoonDisc] covers its pixels, blurred, in the page's ink, outside
         * the disc): a picture of [n] px a side for a Moon of radius [r] in its middle. The Moon over it is the same as
         * [overShade]'s mix (that is the Moon drawn over its shade).
         */
        fun shadeAlone(n: Int, r: Float, spread: Int = SHADE_SPREAD): IntArray {
            val c = n / 2f
            val cover = FloatArray(n * n) { k ->
                val dx = (k % n + 0.5f - c) / r; val dy = (k / n + 0.5f - c) / r
                ((1f - kotlin.math.sqrt(dx * dx + dy * dy)) * r + 0.5f).coerceIn(0f, 1f)
            }
            val a = blurred(cover, n, spread)
            return IntArray(n * n) { idx ->
                val i = idx % n; val j = idx / n
                val d = hypot(i + 0.5f - c, j + 0.5f - c)
                val sa = 0.34f * a[idx] * ((d - r) / 1.5f).coerceIn(0f, 1f)
                if (sa <= 0.002f) 0 else ((sa * 255f).roundToInt().coerceIn(0, 255) shl 24) or (INK_R shl 16) or (INK_G shl 8) or INK_B
            }
        }


        /** [a] blurred by three box passes each way of half-width [spread] (nearly a Gaussian). */
        private fun blurred(a0: FloatArray, n: Int, spread: Int): FloatArray {
            var a = a0
            var b = FloatArray(n * n)
            repeat(3) {
                for (pass in 0..1) {
                    for (j in 0 until n) for (i in 0 until n) {
                        var sum = 0f; var cnt = 0
                        for (k in -spread..spread) {
                            val x = if (pass == 0) i + k else i; val y = if (pass == 0) j else j + k
                            if (x in 0 until n && y in 0 until n) { sum += a[y * n + x]; cnt++ }
                        }
                        b[j * n + i] = sum / cnt
                    }
                    val t = a; a = b; b = t
                }
            }
            return a
        }
    }
}
