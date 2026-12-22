package com.noor.app.ui.today

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

/**
 * (22 December 2026, the lead: on the medium graphics the line ended in nothing at Dubai's June noon, the Sun behind the
 * day's baked cloud; the owner's oldest complaint is that the Sun disappears.) The Sun seen through the cloud in front of
 * it, as real cloud shows it: through thin cloud a faint disc in a soft bright spot, through thick cloud no disc but a
 * clearly brighter patch centred on its place (the light scattered forward through the cloud). Drawn over the clouds
 * (screen blend: it only adds light), as the Moon is ([drawMoonOverClouds]), in proportion to the cloud there, so
 * nothing changes where the Sun is clear and nothing steps as a cloud's edge crosses it.
 *
 * [cover] is how much of what is behind the clouds they hide at the Sun's place ([SetCloudPainter.coverNear], 0..1); the
 * cloud's optical depth is -ln(1 - cover): the share of the disc's own light that comes straight through is what the
 * cloud lets by (1 - cover, the disc in the sky behind the cloud), and the disc is so much brighter than the cloud that a
 * share of a hundredth still shows; the scattered light spreads wider the deeper the cloud.
 */
internal object SunThroughCloud {
    /** Below this cover the Sun is clear: nothing is added. */
    const val CLEAR = 0.02f
    /** The patch's reach (in disc radii, its 1/e radius) through thin and through the deepest cloud. */
    const val REACH_THIN = 1.6f
    const val REACH_DEEP = 3.2f
    /** How far round the disc the patch is drawn (disc radii). */
    const val DRAWN = 8f

    /** The cloud's optical depth for [cover] (0..1). */
    fun depth(cover: Float): Float = -ln(1f - cover.coerceIn(0f, 0.995f))

    /** The patch's 1/e reach for [cover], disc radii. */
    fun reach(cover: Float): Float = min(REACH_DEEP, REACH_THIN + 0.45f * depth(cover))

    /**
     * The light added at [r] disc radii from the Sun's centre (0..1, to be screen-blended in the Sun's colour) behind
     * cloud of [cover]: the faint disc plus the patch. 0 where the Sun is clear.
     */
    fun at(r: Float, cover: Float): Float {
        if (cover < CLEAR) return 0f
        val ramp = ((cover - CLEAR) / 0.10f).coerceIn(0f, 1f)        // comes in with the cloud, never at a stroke
        val tau = depth(cover)
        // The disc: its light through the cloud, its edge blurred by the scattering.
        val edge = 0.12f + 0.22f * tau
        val inDisc = smooth(1f + edge, 1f - edge, r)
        val disc = 0.85f * cover * exp(-tau / 2.4f) * inDisc
        // The patch: brightest on the Sun's place, the brighter and wider the more of the Sun's light the cloud spreads.
        val strength = cover.pow(0.8f) * (0.40f + 0.24f * (1f - exp(-tau)))
        val patch = strength * exp(-(r / reach(cover)).pow(1.4f))
        return ramp * (1f - (1f - disc) * (1f - patch))
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** Cover read over the disc and round it: the middle counts most (its place), the ring for the patch round it. */
    fun coverOver(x: Float, y: Float, rd: Float, read: (Float, Float) -> Float): Float {
        val h = 0.7f * rd; val o = 2f * rd
        val inner = (2f * read(x, y) + read(x - h, y) + read(x + h, y) + read(x, y - h) + read(x, y + h)) / 6f
        val outer = (read(x - o, y) + read(x + o, y) + read(x, y - o) + read(x, y + o)) / 4f
        return (0.75f * inner + 0.25f * outer).coerceIn(0f, 1f)
    }

    /**
     * Draws it: the Sun at [sun] (px), its disc [rd] px, its colour [color], [shown] 0..1 (the disc's own visibility at
     * this height), clipped above the horizon [horizonY]. [read] gives the clouds' cover at a point.
     */
    fun DrawScope.drawSunThroughCloud(sun: Offset, rd: Float, color: Color, shown: Float, horizonY: Float, read: (Float, Float) -> Float) {
        if (shown <= 0f || rd <= 0f) return
        val c = coverOver(sun.x, sun.y, rd, read)
        lastCoverForTests = c
        if (c < CLEAR) return
        val n = 24
        val stops = Array(n + 1) { k ->
            val f = k / n.toFloat()
            val r = f * DRAWN
            f to color.copy(alpha = (at(r, c) * shown).coerceIn(0f, 1f))
        }
        val radius = DRAWN * rd
        clipRect(0f, 0f, size.width, horizonY) {
            drawCircle(Brush.radialGradient(*stops, center = sun, radius = radius), radius, sun, blendMode = BlendMode.Screen)
        }
    }

    /** Tests only: the cover read at the Sun when last drawn. */
    @Volatile var lastCoverForTests = 0f
}

/** The Sun's colour as the GPU sky draws its disc (sky_layer.agsl: tone(uSunDisc)), for what of it comes through cloud. */
internal fun sunThroughColor(light: Atmosphere.Light): Color {
    val c = DoubleArray(3); Atmosphere.tone(light.sunDisc.copyOf(), c)
    return Color(c[0].toFloat().coerceIn(0f, 1f), c[1].toFloat().coerceIn(0f, 1f), c[2].toFloat().coerceIn(0f, 1f))
}

/** How much of the disc there is to see at the Sun's true elevation [el] (as the GPU sky's: whole until sunset). */
internal fun sunThroughShown(el: Double, night: Float): Float {
    val t = ((el + 1.10) / 0.30).coerceIn(0.0, 1.0).toFloat()
    return t * t * (3 - 2 * t) * (1f - night)
}

/** (22 December 2026) The GPU sky's Sun through the medium clouds, drawn over them ([SunThroughCloud]). */
internal fun DrawScope.drawSunThroughClouds(i: GpuSkyInputs, painter: SetCloudPainter) {
    val look = i.look; val v = i.view
    val rd = SunSink.GPU_DISC_DP * v.density
    val sun = Offset(look.sunDiscX(rd), look.sunDiscY(rd))
    with(SunThroughCloud) {
        drawSunThroughCloud(sun, rd, sunThroughColor(i.light.light), sunThroughShown(look.elevation, look.night), v.horizonY) { x, y -> painter.coverNear(x, y) }
    }
}
