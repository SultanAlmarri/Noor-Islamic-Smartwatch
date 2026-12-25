package com.noor.app.ui.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates

/**
 * (25 December 2026) Where the home sky's Sun and Moon stand on the screen, to be read by what is written over them (the
 * weather's words lay a soft shade under themselves, which turned a low Sun grey: it leaves the discs out; the discs are never
 * moved). Read it while drawing: it changes with every step of a drag and with the weather's opening, and only the drawing is
 * done again then.
 */
internal class SkyDiscs {
    /**
     * A disc as it is drawn: its centre, its [radius] and how far from the centre its near glow reaches ([glow]: where the light
     * close round it has fallen to about an eighth), all px. [visibility]: how much of it there is, 0 (under the horizon) to 1;
     * it goes and comes smoothly. Clouds before it are not counted.
     */
    data class Disc(val x: Float, val y: Float, val radius: Float, val visibility: Float, val glow: Float)

    /** As the sky draws them, in the header's pixels before the weather moves the sky ([LivingSky] sets both). */
    var sun by mutableStateOf<Disc?>(null)
    var moon by mutableStateOf<Disc?>(null)
    /** The header, and how the weather's opening and the scroll move the sky in it ([TodayScreen] sets both). */
    var header: LayoutCoordinates? = null
    var placed: (Disc) -> Disc = { it }

    /** The Sun's disc in the pixels of [mine] (Modifier.onPlaced), the sky's movements and [mine]'s own scale in it; null: not to be seen. */
    fun sunIn(mine: LayoutCoordinates): Disc? = into(sun, mine)
    /** The Moon's, likewise. */
    fun moonIn(mine: LayoutCoordinates): Disc? = into(moon, mine)

    private fun into(d: Disc?, mine: LayoutCoordinates): Disc? {
        if (d == null || d.visibility <= 0f) return null
        val at = header?.takeIf { it.isAttached && mine.isAttached } ?: return null
        val p = placed(d)
        val c = mine.localPositionOf(at, Offset(p.x, p.y))
        val scale = (mine.localPositionOf(at, Offset(p.x, p.y + 100f)) - c).getDistance() / 100f
        return Disc(c.x, c.y, p.radius * scale, p.visibility, p.glow * scale)
    }

    companion object {
        /**
         * The Sun as a level draws it at the moment of [look]: the real sky's (scene.frag, sunLight), the GPU sky's
         * (sky_layer.agsl), the low graphics' ([simple], SimpleSun) or the drawn fallback's (LivingSky's own layer). Its point is
         * worked out for the radius that sinks at each ([SunDisc.radius]); the last two show a pale disc wider than that.
         * [golden]: the light's, by which those two grow as the Sun comes down.
         */
        fun sun(look: SkyLook, real: Boolean, simple: Boolean, gpu: Boolean, w: Float, density: Float, golden: Float): Disc {
            val r = SunDisc.radius(real, simple, gpu, w, density)
            val pale = (7f + 1.5f * golden) * SunDisc.SCALE * density
            val y = look.sunDiscY(r)
            return Disc(look.sunDiscX(r), y,
                radius = if (real || !simple && gpu) r else pale,
                // Whole until the moment of sunset, and gone with the disc under the horizon, as its glow at every level.
                visibility = sunDiscShown(look.elevation) * (look.sunHorizon?.let { SunSink.glow(SunSink.seen(y, it, r)) } ?: 1f),
                // (Two falls of the glare: 0.8 × 0.030 rad each at the real sky, 7.2 dp each at the GPU's; the drawn halos have
                // fallen as far at 0.7 of their reach.)
                glow = when {
                    real -> r + 2 * 0.8f * 0.030f * SunLift.FOCAL * w
                    simple -> 0.7f * 54f * SunDisc.GLOW * density
                    gpu -> r + 2 * 7.2f * density
                    else -> 0.7f * (52f + 18f * golden) * SunDisc.GLOW * density
                })
        }

        /** The Moon, the same at every level ([MoonLook], [SkyMoon]: its halo's first fall is e^(−θ/0.022)). */
        fun moon(look: SkyLook, w: Float): Disc? = look.moon?.let { Disc(it.x, it.y, it.radius, it.visibility, it.radius + 2 * 0.022f * SunLift.FOCAL * w) }

        /** The real sky's scene is enlarged by [k] from the middle of the screen's foot ([w] x [h]), and stands still while the page scrolls. */
        fun enlarged(d: Disc, k: Float, w: Float, h: Float, scrolled: Float) = Disc(w / 2 + (d.x - w / 2) * k, h + (d.y - h) * k + scrolled, d.radius * k, d.visibility, d.glow * k)
        /** The medium and low skies are raised by [lift], and stand still while the page scrolls. */
        fun raised(d: Disc, lift: Float, scrolled: Float) = d.copy(y = d.y - lift + scrolled)
    }
}

/** The home header's [SkyDiscs]; null anywhere else. */
internal val LocalSkyDiscs = staticCompositionLocalOf<SkyDiscs?> { null }
