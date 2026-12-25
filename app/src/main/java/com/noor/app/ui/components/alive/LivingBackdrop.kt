package com.noor.app.ui.components.alive

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.PowerManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.PageBars
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.LocalBackdrop
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.today.NightSky
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.SunPath
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ShortBuffer
import java.time.Instant
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the light of the moment stands, for the sky behind the pages (25 December 2026, "alive"): the same moment as Home's.
 * [sunX]: across the page, 0.08 at sunrise in the east, 0.5 at noon, 0.92 at sunset, as on Home's path (never mirrored).
 */
@Immutable
internal class PageLight(val sunX: Float, val sunUpDeg: Float, val stars: List<Star>) {
    /** A star of the catalogue at its true place, over the page's head: [x], [y] in parts of the page's width, [b] its brightness, 0..1. */
    class Star(val x: Float, val y: Float, val b: Float, val color: Color)

    companion object {
        /** How much of the sky the page's head shows: 100 degrees across, from [HIGH] degrees up down to [LOW], undistorted. */
        private const val ACROSS = 100.0
        private const val LOW = 36.0
        private const val HIGH = 78.0

        fun of(at: Instant, place: GeoPoint, catalogue: List<NightSky.Star>): PageLight {
            val (up, az) = SunPath.horizontal(at, place)
            // (Facing the noon Sun, as Home does: south, or north under a southern sky. East lies left on Home's path either way.)
            val a0 = if (place.latitude < 0) 0.0 else 180.0
            val lst = NightSky.gmst(at) + place.longitude
            val stars = if (up > 0) emptyList() else catalogue.filter { it.mag < 4.3f }.mapNotNull { s ->
                val v = NightSky.view(s.ra, s.dec, place.latitude, lst, a0)
                val alt = Math.toDegrees(asin(v[1].coerceIn(-1.0, 1.0))); val off = Math.toDegrees(atan2(v[0], v[2]))
                if (alt !in LOW..HIGH || kotlin.math.abs(off) > ACROSS / 2) null
                else Star((0.5 + off / ACROSS).toFloat(), ((HIGH - alt) / ACROSS).toFloat(), (0.16 + 0.62 * 10.0.pow(-0.2 * (s.mag + 0.5))).toFloat().coerceAtMost(1f), Color(NightSky.colour(s.kelvin)))
            }
            return PageLight((0.5 - 0.42 * sin(Math.toRadians(az))).toFloat(), up.toFloat(), stars)
        }
    }
}

/** The light for the pages' sky; null (tests, before the place is known): the still sky. */
internal val LocalPageLight = compositionLocalOf<PageLight?> { null }

/**
 * The pages' sky as a small picture, which the graphics chip draws out over the page: the still sky's own colours
 * ([Backdrop]) in large soft masses that drift very slowly, lighter where the Sun stands. The masses go towards two ends
 * ([ends]): the horizon's colour of the hour and the depth overhead, each only as far as the text over it allows
 * (LivingBackdropTest). (The still sky's own three colours would not do: at night they lie 2 to 6 steps of 255 apart.) Round
 * sunrise and sunset the masses of the light colour keep to the Sun's side, as that light does.
 */
internal class BackdropField(val w: Int = 27, val h: Int = 60) {
    val rgb = FloatArray(w * h * 3)
    private val gx = FloatArray(w * MASSES.size); private val gy = FloatArray(h * MASSES.size)
    private val sx = FloatArray(w); private val sy = FloatArray(h)
    private val before = FloatArray(w * h * 3); private var beforeAt = Float.NaN

    /**
     * How many pictures a second the sky needs just now: as few as keep every place of it within [STEP] of 255 from one picture
     * to the next, by how fast its fastest place changed since the last one. (26 December 2026: six at every hour cost 85 ms of
     * the processor a second, though only a low Sun over the light page needs so many.)
     */
    var pace = PACE.toFloat(); private set

    /** [t] seconds of its own clock, [amp] 0 (the still sky) .. 1, [aspect] the page's height over its width. */
    fun paint(b: Backdrop, light: PageLight, t: Float, amp: Float, aspect: Float) {
        val (hi, lo) = ends(b, light); val dark = lum(b.middle) < 0.5f; val low = lowSun(b)
        // (By night the light theme's page is as deep as its words allow: there the masses are lighter, and a little stronger.
        // Round sunrise and sunset its two ends lie furthest apart: weaker there, or one picture would step.)
        val dim = dimness(light); val depth = if (dark) DEPTH_DARK else DEPTH_LIGHT + 0.06f * dim - 0.06f * low * (1f - dim)
        // (The paths are written for a Sun on the left and mirrored for one on the right, so that the lighter side is always its own.)
        val side = ((0.5f - light.sunX) / 0.35f).coerceIn(-1f, 1f)
        for ((i, m) in MASSES.withIndex()) {
            val x0 = 0.5f + (m.x - 0.5f) * side; val home = if ((m.share > 0f) == dark) x0 + (light.sunX - x0) * (if (dark) 0.5f else 0.8f) * low else x0
            val cx = home + m.dx * sin(TAU * (t / ROUND + m.p)); val cy = (m.y + m.dy * sin(TAU * (t / ROUND + m.q))) * aspect
            for (x in 0 until w) { val d = (x / (w - 1f) - cx) / m.r; gx[i * w + x] = exp(-d * d) }
            for (y in 0 until h) { val d = (y / (h - 1f) * aspect - cy) / m.r; gy[i * h + y] = exp(-d * d) * m.share }
        }
        // The Sun's side: high up by day, at the foot as it goes down, gone when twilight ends. (In the light theme the page
        // there grows lighter by day and takes the horizon's colour as the Sun goes down.)
        val shine = SUN * smooth((light.sunUpDeg + 10f) / 12f) * (if (dark) 1f else 1f - 2f * low)
        // (The dark theme's page is by day as light as its text allows, so there the side away from the Sun grows deeper instead.)
        val away = if (dark) 0.5f * shine else 0f
        val sunY = 1f - 0.92f * smooth((light.sunUpDeg + 2f) / 40f)
        for (x in 0 until w) { val d = (x / (w - 1f) - light.sunX) / 0.62f; sx[x] = exp(-d * d) }
        for (y in 0 until h) { val d = (y / (h - 1f) - sunY) / 0.42f; sy[y] = exp(-d * d) * shine }
        // (The glow round sunrise and sunset, at the foot: from the middle over to the Sun's side. In the dark theme it draws in
        // to the lowest fifth there: over the rows its amber, dimmed as the text needs it, was brown.)
        val glowX = 0.5f + (light.sunX - 0.5f) * amp; val glowY = 1.02f * aspect; val glowR = maxOf(1f, aspect) * 0.62f * (if (dark) 1f - 0.68f * amp else 1f); val ga = b.glow.alpha
        var k = 0
        for (y in 0 until h) {
            val v = y / (h - 1f)
            val under = if (v < 0.55f) v / 0.55f else (v - 0.55f) / 0.45f; val from = if (v < 0.55f) b.top else b.middle; val to = if (v < 0.55f) b.middle else b.bottom
            // (The bars at the page's head and foot are painted in the still sky's colour there: near them nothing drifts.)
            val free = smooth((v - 0.05f) / 0.27f) * smooth((0.99f - v) / 0.24f) * amp
            for (x in 0 until w) {
                var d = 0f
                for (i in MASSES.indices) d += gx[i * w + x] * gy[i * h + y]
                val share = ((d * depth + sx[x] * sy[y] - away * (1f - sx[x])) * free).coerceIn(-0.9f, 0.9f)
                val g = if (ga <= 0f) 0f else { val ex = x / (w - 1f) - glowX; val ey = v * aspect - glowY; ga * (1f - sqrt(ex * ex + ey * ey) / glowR).coerceAtLeast(0f) }
                val end = if (share >= 0f) hi else lo; val s = kotlin.math.abs(share)
                rgb[k++] = one(from.red, to.red, under, end.red, s, b.glow.red, g)
                rgb[k++] = one(from.green, to.green, under, end.green, s, b.glow.green, g)
                rgb[k++] = one(from.blue, to.blue, under, end.blue, s, b.glow.blue, g)
            }
        }
        val since = t - beforeAt; var most = 0f
        for (i in rgb.indices) { val d = kotlin.math.abs(rgb[i] - before[i]); if (d > most) most = d; before[i] = rgb[i] }
        // (Still coming, or after a pause: no measure of the way it goes.)
        pace = if (amp < 1f || !(since > 0.05f && since < 1f)) PACE.toFloat() else (most * 255f / since / STEP).coerceIn(SLOWEST, PACE.toFloat())
        beforeAt = t
    }

    private fun one(a: Float, b: Float, k: Float, end: Float, share: Float, glow: Float, g: Float): Float {
        val still = a + (b - a) * k; val c = still + (end - still) * share
        return c + (glow - c) * g
    }

    /**
     * One soft mass: the middle of its oval (parts of the page), how far it goes to the sides and up and down, where on it it
     * stands at the beginning ([p] to the side, [q] in height, parts of a round), its radius (page widths), lighter or darker.
     */
    private class Mass(val x: Float, val y: Float, val dx: Float, val dy: Float, val p: Float, val q: Float, val r: Float, val share: Float)

    companion object {
        private const val TAU = (2 * PI).toFloat()
        /** Pictures a second, at the most and at the least ([pace]), and the largest change of any place from one to the next, of 255. */
        const val PACE = 6
        const val SLOWEST = 2.5f
        const val STEP = 0.85f
        /** How far a mass takes the page towards its end, in the dark and in the light theme, and the Sun's side towards the light. */
        const val DEPTH_DARK = 0.9f
        const val DEPTH_LIGHT = 0.6f
        const val SUN = 0.7f
        /**
         * Seconds of one round, the same for all four. (26 December 2026, seen in the first films of the finished piece: they swung
         * to and fro, each in its own time, and for ten seconds together the sky all but stood. Going round, and all in one
         * time, they are never at rest: the paths below were looked for so that every five seconds change as much as any.)
         */
        private const val ROUND = 48f
        private val MASSES = arrayOf(
            Mass(0.57f, 0.34f, 0.38f, 0.14f, 0.34f, 0.11f, 0.44f, 1f),
            Mass(0.37f, 0.73f, 0.22f, 0.16f, 0.87f, 0.07f, 0.46f, -0.9f),
            Mass(0.44f, 0.71f, 0.35f, 0.09f, 0.24f, 0.48f, 0.54f, 0.95f),
            Mass(0.54f, 0.78f, 0.33f, 0.13f, 0.77f, 0.96f, 0.57f, -0.85f),
        )
        /**
         * The colours the masses go to: the light one, the depth. The horizon's own colour is the glow's. In the dark theme
         * the light one is the horizon's hue taken down to what the text allows (38 of 255 at most, 16 over the page), and with
         * the Sun near the horizon the twilight's purple, as the sky over a sunset has it: amber taken down so far is brown, a
         * stain on the page (it glows at the foot, in its own colour, where nothing is read: [horizonGlow]). By day, when the
         * horizon is pale and would only be grey, a part of it.
         * The depth is the sky overhead with some ink. In the light theme the light one is nearly white and the depth the
         * horizon's breath.
         */
        fun ends(b: Backdrop, light: PageLight): Pair<Color, Color> {
            val stops = arrayOf(b.top, b.middle, b.bottom); val horizon = b.glow.copy(alpha = 1f)
            val lightest = stops.maxBy { lum(it) }; val darkest = stops.minBy { lum(it) }
            if (lum(b.middle) < 0.5f) {
                val low = lowSun(b)
                val sky = toward(horizon, if (light.sunX > 0.5f) PlumOfDusk else VioletOfDawn, low)
                val k = (minOf(38f / 255f, lum(lightest) + 16f / 255f) / lum(sky)).coerceAtMost(1f)
                return toward(lightest, Color(sky.red * k, sky.green * k, sky.blue * k), maxOf(0.7f * low, b.night, 0.4f)) to toward(b.top, Ink, 0.8f - 0.45f * maxOf(lowSun(b), b.night))
            }
            val under = lum(darkest) - lum(horizon); val down = (lum(darkest) - 168f / 255f).coerceIn(0f, 18f / 255f)
            val far = maxOf(kotlin.math.abs(darkest.red - horizon.red), kotlin.math.abs(darkest.green - horizon.green), kotlin.math.abs(darkest.blue - horizon.blue))
            val deep = if (under > 0f) toward(darkest, horizon, minOf(down / under, 40f / 255f / far)) else darkest
            // (With the Sun low it is the warm foot of the page itself, a little deeper: mixed from the blue overhead it was a dull pink.)
            val dim = dimness(light); val pale = toward(lightest, Color.White, 0.5f + 0.3f * maxOf(lowSun(b), dim))
            // (No deeper than the words on the bare page allow.)
            return tinted(pale, horizon, 0.35f * dim) to
                Backdrop.lightEnough(tinted(toward(deep, toward(b.bottom, horizon, 0.15f), lowSun(b)), horizon, 0.5f * dim), b.glow, 0.82f)
        }
        /** 0 by day and at sunset .. 1 with the Sun 12 degrees down. */
        private fun dimness(light: PageLight) = smooth((-light.sunUpDeg - 4f) / 8f)
        /**
         * [a] with some of the hue of [of], as light as before (so what is read on it reads as well): in the light theme the
         * page of the night and of Fajr is grey, and what moves over it is the hour's own blue.
         */
        private fun tinted(a: Color, of: Color, share: Float): Color {
            val m = maxOf(of.red, of.green, of.blue); if (share <= 0f || m <= 0f) return a
            val pure = Color(of.red / m, of.green / m, of.blue / m); val s = (1f - lum(a)) / (1f - lum(pure)).coerceAtLeast(0.05f)
            return toward(a, toward(Color.White, pure, s), share)
        }
        /** The twilight's purple: the horizon with the Sun six degrees under it (SkyPalette), after sunset and before sunrise. */
        private val PlumOfDusk = Color(0xFF6E3F6C)
        private val VioletOfDawn = Color(0xFF5E4C82)
        /** 0 .. 1: how near the Sun is to the horizon, as the still sky's glow has it. */
        private fun lowSun(b: Backdrop) = smooth(b.glow.alpha / (if (lum(b.middle) < 0.5f) 0.06f else 0.108f))
        private val Ink = Color(0xFF060A13)
        private fun toward(a: Color, b: Color, k: Float): Color { val q = k.coerceIn(0f, 1f); return Color(a.red + (b.red - a.red) * q, a.green + (b.green - a.green) * q, a.blue + (b.blue - a.blue) * q) }
        fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
        private fun lum(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    }
}

/** The backdrop's own clock: how alive it is and how far its masses have wandered. Read only while drawing. */
@Stable
internal class BackdropLife {
    val frame = mutableIntStateOf(0)
    /** (Begun somewhere in the wander, not where every mass stands at its own beginning.) */
    var seconds = 11f; private set
    var amp = 0f; private set
    private var rise = 0f
    /** Pictures a second the sky needs, as the last one tells ([BackdropField.pace]). */
    @Volatile var pace = BackdropField.PACE.toFloat()
    @Volatile private var scrolledAt = 0L

    /** A list or a page moves under a finger: the masses wait. */
    val scrolls = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { scrolledAt = System.nanoTime(); return Offset.Zero }
    }

    /**
     * A few pictures a second while a page other than Home is in front (no place of it changes by a whole step of 255 from
     * one to the next: more would cost and show nothing); none under a scrolling finger or behind a sheet. With Battery
     * Saver on or Android's animations off it is one finished picture that stands. On [home] the page is the still sky
     * again before it is seen (the land there ends in its colour).
     */
    suspend fun run(home: () -> Boolean, saver: () -> Boolean, inFront: () -> Boolean, moves: () -> Boolean) {
        var last = 0L; var saving = saver(); var asked = 0
        while (true) {
            if (home() && rise <= 0f) { last = 0L; snapshotFlow { home() }.first { !it }; saving = saver(); continue }
            if (saving || !moves()) {
                val to = if (home()) 0f else 1f
                if (rise != to) { rise = to; amp = to; frame.intValue++ }
                last = 0L
                withTimeoutOrNull(2_000) { snapshotFlow { home() }.first { it != (to == 0f) } }
                saving = saver(); continue
            }
            // (No picture is asked for while nothing may move.)
            if (!home() && (!inFront() || System.nanoTime() - scrolledAt < 150_000_000L)) { last = 0L; delay(150); continue }
            var gliding = false
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.5f); last = now
                val still = System.nanoTime() - scrolledAt < 150_000_000L
                val was = rise
                rise = if (home()) (rise - dt / FALLS).coerceAtLeast(0f) else if (still) rise else (rise + dt / COMES).coerceAtMost(1f)
                gliding = home() && rise > 0f
                if (!still) seconds += dt
                if (!still || rise != was) { amp = BackdropField.smooth(rise); frame.intValue++ }
            }
            if (++asked % 32 == 0) saving = saver()
            if (!gliding) delay((1000f / pace).toLong() - 14)
        }
    }

    private companion object { const val COMES = 3f; const val FALLS = 0.22f; }
}

/** The pages' sky, alive ([BackdropField], [PageLight]). Drawn in one pass: a picture of 27 by 60 points drawn out over the page, and the stars. */
@Composable
internal fun LivingBackdrop(light: PageLight, life: BackdropLife, modifier: Modifier = Modifier) {
    val backdrop = LocalBackdrop.current
    val opening = LocalOpening.current
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // (A sheet is a window of its own: while it is open the page behind it has not the focus, and its sky stands. So it does behind a map or a picture that covers the page.)
    val window = LocalWindowInfo.current
    val moves = rememberUpdatedState(LocalAmbientMotion.current)
    LaunchedEffect(life, owner) {
        val power = ctx.getSystemService(PowerManager::class.java)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { life.run({ opening.onHome }, { power?.isPowerSaveMode == true }, { window.isWindowFocused && PageBars.darkGround == null }, { moves.value }) }
    }
    val now = rememberUpdatedState(backdrop to light)
    val pictures = remember { BackdropPictures() }
    Spacer(modifier.fillMaxSize().drawBehind {
        life.frame.intValue
        val (b, l) = now.value
        life.pace = pictures.draw(this, b, l, life.seconds, life.amp)
        if (b.night > 0.05f) for ((i, s) in l.stars.withIndex()) {
            // (They twinkle low in the sky more than high up, as stars do.)
            val beat = 0.5f + 0.5f * sin(life.seconds * (1.1f + 0.37f * (i % 7)) + i * 2.4f)
            // (Only in the free sky beside the title: under a pane of glass they looked like dust between the small letters.)
            val y = s.y * size.width; val free = 1f - BackdropField.smooth((y / density - 84f) / 48f)
            if (free <= 0f) continue
            val a = b.night * s.b * free * (1f - life.amp * (0.25f + 1.0f * s.y) * beat)
            drawCircle(s.color.copy(alpha = a.coerceIn(0f, 1f)), radius = (0.55f + s.b) * density, center = Offset(s.x * size.width, y))
        }
    })
}

/** The field's pictures for the graphics chip: three in turn, so that none is written while it is drawn. */
private class BackdropPictures {
    private val field = BackdropField()
    private val bitmaps = Array(3) { Bitmap.createBitmap(field.w, field.h, Bitmap.Config.RGBA_F16) }
    private val halves = ShortBuffer.allocate(field.w * field.h * 4)
    private val paint = Paint().apply { isFilterBitmap = true; isDither = true }
    private val matrix = Matrix()
    private var turn = 0

    /** Draws the sky of [t]; back comes how many pictures a second it needs now. */
    fun draw(s: DrawScope, b: Backdrop, light: PageLight, t: Float, amp: Float): Float {
        if (s.size.width < 1f || s.size.height < 1f) return field.pace
        field.paint(b, light, t, amp, s.size.height / s.size.width)
        halves.clear()
        var k = 0
        for (i in 0 until field.w * field.h) { repeat(3) { halves.put(android.util.Half.toHalf(field.rgb[k++])) }; halves.put(ONE) }
        halves.flip()
        turn = (turn + 1) % bitmaps.size
        val bmp = bitmaps[turn]
        bmp.copyPixelsFromBuffer(halves)
        val kx = s.size.width / (field.w - 1); val ky = s.size.height / (field.h - 1)
        matrix.setScale(kx, ky); matrix.postTranslate(-kx / 2, -ky / 2)
        paint.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        s.drawContext.canvas.nativeCanvas.drawRect(0f, 0f, s.size.width, s.size.height, paint)
        return field.pace
    }

    private companion object { val ONE: Short = android.util.Half.toHalf(1f) }
}

/** The light at [at] over [place], with the app's own star catalogue. */
internal fun pageLight(at: Instant, place: GeoPoint, res: Resources): PageLight = PageLight.of(at, place, NightSky.stars(res))

/** The one [BackdropLife] of the window, for what glows with the pages' sky outside of it; null: the sky is still. */
internal val LocalBackdropLife = compositionLocalOf<BackdropLife?> { null }

/**
 * The horizon's own light at the very foot of the page, round the tab bar, where nothing is read: small, low and in its full
 * colour, on the Sun's side. From the first light of Fajr until the last of Isha, strongest as the Sun touches the horizon;
 * none by day and by night. Drawn between the fade over the page's foot and the bar (whose glass lets 3 % of it through).
 */
internal fun Modifier.horizonGlow(): Modifier = composed {
    val light = LocalPageLight.current; val life = LocalBackdropLife.current; val b = LocalBackdrop.current
    val strength = if (light == null) 0f else HorizonGlow.strength(light.sunUpDeg)
    if (light == null || life == null || strength <= 0f) return@composed this
    val dark = b.middle.luminance() < 0.3f
    val colour = remember(light) { HorizonGlow.colour(light.sunUpDeg, light.sunX > 0.5f) }
    drawBehind {
        life.frame.intValue
        val a = strength * life.amp * (0.92f + 0.08f * sin(life.seconds * 0.21f)) * (if (dark) HorizonGlow.DARK else HorizonGlow.LIGHT)
        if (a <= 0f) return@drawBehind
        // An oval of light, its middle just under the foot of the screen: as wide as the page, some 110 dp high.
        val high = HorizonGlow.HIGH_DP * density; val wide = size.width * 0.85f
        val stops = Array(HorizonGlow.STEPS + 1) { i -> val f = i / HorizonGlow.STEPS.toFloat(); f to colour.copy(alpha = a * HorizonGlow.fall(f)) }
        val centre = Offset(light.sunX * size.width, size.height + 6f * density)
        scale(scaleX = wide / high, scaleY = 1f, pivot = centre) { drawCircle(Brush.radialGradient(*stops, center = centre, radius = high), radius = high, center = centre) }
    }
}

internal object HorizonGlow {
    const val HIGH_DP = 118f
    const val DARK = 0.5f
    const val LIGHT = 0.42f
    const val STEPS = 12
    fun fall(f: Float): Float { val k = 1f - f; return k * k * (3f - 2f * k) * k }
    /** By the Sun's height: from 18 degrees under the horizon, half at 13, all from 7 under it to 2 over it, none from 9 up. */
    fun strength(up: Float): Float = if (up > -2f) 1f - BackdropField.smooth((up - 2f) / 7f) else 0.5f * BackdropField.smooth((up + 18f) / 4f) + 0.5f * BackdropField.smooth((up + 13f) / 6f)
    /**
     * The horizon's colour in the palette ([Sky.colors]), four degrees behind the Sun while it is under the horizon: close to
     * the land the light stays warmer than in the band above it (ten minutes after sunset still orange, as on the home screen).
     */
    fun colour(up: Float, evening: Boolean): Color = Sky.colors(maxOf(up, minOf(up + 4f, 0.5f)).toDouble(), evening).horizon
}
