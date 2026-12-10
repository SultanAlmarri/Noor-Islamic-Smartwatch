package com.noor.app.ui.moon

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.noor.app.ui.today.MoonDisc
import com.noor.app.ui.today.MoonFace
import kotlin.math.roundToInt

/**
 * (December 2026, the owner: "when I ... play around with the interactive moon, it's not really smooth ... it should be
 * silky smooth") The Moon page's Moon drawn by the GPU, every frame: [MoonDisc.render]'s photograph of the Moon (the
 * `ground` form the page uses: the whole disc, its dark part in earthshine), the same arithmetic for every pixel, as an
 * AGSL program, so that the Moon changes continuously under a finger travelling through the month instead of stepping a
 * day at a time between pictures made on the CPU (each one 30 to 60 ms of arithmetic over every pixel, off the main
 * thread, shown late or, while moving, at half the resolution).
 *
 * The face is NASA's map as [MoonFace] reads it (linear albedo, 1 on average), sent to the GPU in 16 bits a texel (two
 * channels of a plain picture, read exactly, no colour conversion), sampled at the four texels round a point and blended
 * as [MoonFace.Map.at] does (bilinear, wrapping in longitude, clamped at the poles). Android 13 and later only (AGSL);
 * before, or if the program cannot be built, the page keeps its pictures ([MoonPictures]).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class MoonShader private constructor(private val shader: RuntimeShader) {
    private val paint = Paint()
    private val tint2 = tint2()

    /**
     * Draws the Moon of radius [r] centred at ([cx], [cy]) into [canvas]: [look] holds the sunlight's direction in the
     * disc's frame (3), the rows of its face (9) and its lit share (1), as [MoonLooks.fill] writes them; [exposure] the
     * lit soil's light (1 on the dark page), [ground] the night in front of it (linear).
     */
    fun draw(canvas: android.graphics.Canvas, cx: Float, cy: Float, r: Float, look: FloatArray, exposure: Float, ground: FloatArray) {
        val s = shader
        uniforms(cx, cy, r, look, exposure, ground, tint2) { name, n, a, b, c ->
            when (n) { 1 -> s.setFloatUniform(name, a); 2 -> s.setFloatUniform(name, a, b); else -> s.setFloatUniform(name, a, b, c) }
        }
        paint.shader = s
        canvas.drawRect(cx - r - 2f, cy - r - 2f, cx + r + 2f, cy + r + 2f, paint)
    }

    companion object {
        @Volatile private var failed = false
        @Volatile private var made: MoonShader? = null
        @Volatile private var madeFor: MoonFace.Map? = null

        /** Whether this phone can draw the Moon on the GPU (Android 13+, and the program was not refused). */
        fun possible(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !failed

        /** The program already built for the map in memory, else null (never builds: safe on the main thread). */
        fun ready(): MoonShader? { val m = MoonFace.map ?: return null; return made?.takeIf { madeFor === m } }

        /** The program for [map], built once (its texture is made here: call off the main thread the first time). */
        @Synchronized
        fun of(map: MoonFace.Map): MoonShader? {
            if (failed) return null
            made?.let { if (madeFor === map) return it }
            return try {
                create(map).also { made = it; madeFor = map; Log.i("NoorMoon", "GPU Moon built") }
            } catch (e: Throwable) {
                Log.w("NoorMoon", "GPU Moon unavailable; the page keeps its pictures", e)
                failed = true
                null
            }
        }

        /** The program from [source] for [map], not kept (MoonShaderTest builds it in Robolectric's dialect of SkSL). */
        internal fun create(map: MoonFace.Map, source: String = SOURCE): MoonShader {
            val sh = RuntimeShader(source)
            sh.setInputShader("map", child(map))
            mapUniforms(map) { name, n, a, b -> if (n == 1) sh.setFloatUniform(name, a) else sh.setFloatUniform(name, a, b) }
            return MoonShader(sh)
        }

        /** The face's map as the program reads it: [texture], repeated round, nearest texel (it blends them itself). */
        internal fun child(map: MoonFace.Map): BitmapShader =
            BitmapShader(texture(map), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_NEAREST }

        /** The uniforms that come with the map ([set]: name, how many values, the values). */
        internal inline fun mapUniforms(map: MoonFace.Map, set: (String, Int, Float, Float) -> Unit) {
            set("mapSize", 2, map.w.toFloat(), map.h.toFloat())
            set("mapMax", 1, maxOf(map), 0f)
        }

        /**
         * The uniforms of a Moon drawn at ([cx], [cy]) with radius [r] from [look] ([set]: name, how many values, the
         * values): what [draw] gives the program each frame, without making anything (MoonShaderTest gives the same).
         */
        internal inline fun uniforms(
            cx: Float, cy: Float, r: Float, look: FloatArray, exposure: Float, ground: FloatArray, tint2: FloatArray,
            set: (String, Int, Float, Float, Float) -> Unit,
        ) {
            set("center", 2, cx, cy, 0f)
            set("radius", 1, r, 0f, 0f)
            set("light", 3, look[0], look[1], look[2])
            set("face0", 3, look[3], look[4], look[5])
            set("face1", 3, look[6], look[7], look[8])
            set("face2", 3, look[9], look[10], look[11])
            set("soft", 1, (1.6f / r).coerceIn(0.004f, 0.08f), 0f, 0f)
            set("gain", 1, 0.74f * exposure, 0f, 0f)
            set("ash", 1, 0.013f * MoonDisc.earthPhase(look[12]), 0f, 0f)
            set("ground", 3, ground[0], ground[1], ground[2])
            set("tint2", 3, tint2[0], tint2[1], tint2[2])
        }

        /** The light's colour squared ([MoonDisc]'s), as the program takes it. */
        internal fun tint2() = FloatArray(3) { MoonDisc.HIGH[it] * MoonDisc.HIGH[it] }

        @PublishedApi internal fun maxOf(map: MoonFace.Map): Float = (map.grey.maxOrNull() ?: 1f).coerceAtLeast(1e-6f)

        /** The map in 16 bits a texel: the high byte in red, the low in green (opaque, so nothing is premultiplied). */
        private fun texture(map: MoonFace.Map): Bitmap {
            val mx = maxOf(map)
            val px = IntArray(map.w * map.h) { i ->
                val v = (map.grey[i] / mx * 65535f).roundToInt().coerceIn(0, 65535)
                (0xFF shl 24) or ((v shr 8) shl 16) or ((v and 255) shl 8)
            }
            return Bitmap.createBitmap(px, map.w, map.h, Bitmap.Config.ARGB_8888)
        }

        /**
         * [MoonDisc.render] with a [ground], pixel for pixel (see there for what each step is). No helper functions and
         * one early return in main (CLAUDE.md: Android's Skia once miscompiled a function copied into a return).
         */
        const val SOURCE = """
uniform shader map;
uniform float2 mapSize;
uniform float mapMax;
uniform float2 center;
uniform float radius;
uniform float3 light;
uniform float3 face0;
uniform float3 face1;
uniform float3 face2;
uniform float soft;
uniform float gain;
uniform float ash;
uniform float3 ground;
uniform float3 tint2;

half4 main(float2 p) {
    float dx = (p.x - center.x) / radius;
    float dy = (p.y - center.y) / radius;
    float d2 = dx * dx + dy * dy;
    float d = sqrt(d2);
    float cover = clamp((1.0 - d) * radius + 0.5, 0.0, 1.0);
    if (cover <= 0.0) { return half4(0.0); }
    float nz = sqrt(max(0.0, 1.0 - min(d2, 1.0)));
    float mu0 = dx * light.x + dy * light.y + nz * light.z;
    float mu = max(nz, 0.02);
    float ls = 0.0;
    if (mu0 > 0.0) { ls = 2.0 * mu0 / (mu0 + mu); }
    float edge = smoothstep(-soft, soft, mu0);
    float3 n = float3(dx, dy, nz);
    float bx = dot(face0, n);
    float by = dot(face1, n);
    float bz = dot(face2, n);
    float lon = atan(by, bx);
    float lat = asin(clamp(bz, -1.0, 1.0));
    float u = (0.5 + lon / 6.283185307179586) * mapSize.x - 0.5;
    float v = (0.5 - lat / 3.141592653589793) * mapSize.y - 0.5;
    float x0 = floor(u);
    float y0 = floor(v);
    float fx = u - x0;
    float fy = v - y0;
    half4 c00 = map.eval(float2(x0 + 0.5, y0 + 0.5));
    half4 c10 = map.eval(float2(x0 + 1.5, y0 + 0.5));
    half4 c01 = map.eval(float2(x0 + 0.5, y0 + 1.5));
    half4 c11 = map.eval(float2(x0 + 1.5, y0 + 1.5));
    float g00 = floor(float(c00.r) * 255.0 + 0.5) * 256.0 + floor(float(c00.g) * 255.0 + 0.5);
    float g10 = floor(float(c10.r) * 255.0 + 0.5) * 256.0 + floor(float(c10.g) * 255.0 + 0.5);
    float g01 = floor(float(c01.r) * 255.0 + 0.5) * 256.0 + floor(float(c01.g) * 255.0 + 0.5);
    float g11 = floor(float(c11.r) * 255.0 + 0.5) * 256.0 + floor(float(c11.g) * 255.0 + 0.5);
    float ga = g00 + (g10 - g00) * fx;
    float gb = g01 + (g11 - g01) * fx;
    float alb = (ga + (gb - ga) * fy) * (mapMax / 65535.0);
    float lit = clamp(gain * alb * min(ls, 1.6), 0.0, 1.0);
    float3 c = ground + ash * alb * float3(0.86, 0.93, 1.0) + edge * lit * tint2;
    c = pow(clamp(c, 0.0, 1.0), float3(1.0 / 2.2));
    return half4(half3(c * cover), half(cover));
}
"""
    }
}
