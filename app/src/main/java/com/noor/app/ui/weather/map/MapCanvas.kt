package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.ImageSource

/**
 * (Map round 15, the owner, 11 December 2026: "make it run very fast and very smooth".) The weather's own layers on the
 * map, and how one gives way to another: never a blank map between two pictures. A new picture comes in over the one shown
 * and the two cross-fade ([FADE_MS], on MapLibre's render thread: nothing of it runs on the main thread), so another layer,
 * another hour or a finer grid flows in over the last (the world forecast's tiles, since round 16, are one such picture,
 * [TileStitch]; the pictures seen load unseen at [PRELOAD]: at none MapLibre loads nothing). With the phone's animations off ([motion] false) every
 * change is at once. Every call is made on the main thread (the style's own rule).
 */
internal class MapCanvas(private val style: org.maplibre.android.maps.Style, private val motion: Boolean) {
    private val fadeMs get() = if (motion) FADE_MS else 0L

    private fun layer(id: String) = style.getLayer(id) as? RasterLayer
    // (Map round 16, 11 December 2026: panning close in was slower than before round 15. A layer at no opacity is still
    // "visible" to MapLibre, which loads, and has redrawn, its tiles wherever the map moves: the ten frames of the rain
    // seen by satellite did so under every layer, and halved the frames drawn while panning. A layer faded out is now
    // turned off once its fade is over, and on again before it fades in.)
    private val target = HashMap<String, Float>()
    private val later = android.os.Handler(android.os.Looper.getMainLooper())
    private fun RasterLayer.fadeTo(o: Float, ms: Long = fadeMs) {
        val lid = id
        target[lid] = o
        if (o > 0f && visibility.value != Property.VISIBLE) setProperties(PropertyFactory.visibility(Property.VISIBLE))
        rasterOpacityTransition = TransitionOptions(ms, 0)
        setProperties(PropertyFactory.rasterOpacity(o))
        if (o <= 0f) later.postDelayed({
            if ((target[lid] ?: 0f) <= 0f) runCatching { style.getLayer(lid)?.setProperties(PropertyFactory.visibility(Property.NONE)) }
        }, ms + 50)
    }

    // ---- Pictures of a grid (ImageSource): two tiers, the world's and the view's, each two slots that take turns.

    private class Tier(val ids: Array<String>) { var active = -1; var bitmap: Bitmap? = null }
    private val tiers = mapOf(WORLD to Tier(arrayOf("wx-world-a", "wx-world-b")), FINE to Tier(arrayOf("wx-fine-a", "wx-fine-b")),
        TILES to Tier(arrayOf("wx-tiles-a", "wx-tiles-b")))

    /** Shows [bmp] between [quad]'s corners on [tier] ([WORLD] or [FINE]), cross-faded over the last; null: none. */
    fun picture(tier: String, bmp: Bitmap?, quad: LatLngQuad?, opacity: Float) {
        val t = tiers.getValue(tier)
        if (bmp == null || quad == null) {
            t.ids.forEach { layer(it)?.fadeTo(0f) }; t.active = -1; t.bitmap = null; return
        }
        // (The same picture, moved by a turn of the Earth: moved, not faded.)
        if (bmp === t.bitmap && t.active >= 0) {
            style.getSourceAs<ImageSource>(t.ids[t.active])?.setCoordinates(quad); layer(t.ids[t.active])?.fadeTo(opacity); return
        }
        val next = if (t.active == 0) 1 else 0
        val id = t.ids[next]
        val src = style.getSourceAs<ImageSource>(id)
        if (src == null) {
            style.addSource(ImageSource(id, quad, bmp))
            style.addLayerBelow(RasterLayer(id, id).withProperties(PropertyFactory.rasterOpacity(0f), PropertyFactory.rasterResampling("linear"),
                PropertyFactory.rasterFadeDuration(0f)), MapStyle.BELOW)
        } else { src.setCoordinates(quad); src.setImage(bmp) }
        layer(id)?.fadeTo(opacity)
        if (t.active >= 0) layer(t.ids[t.active])?.fadeTo(0f)
        t.active = next; t.bitmap = bmp
    }

    /** Fades [id] (any layer, e.g. a picture seen) to [o]. */
    fun fade(id: String, o: Float, ms: Long = fadeMs) { layer(id)?.fadeTo(o, ms) }

    companion object {
        const val WORLD = "world"
        const val FINE = "fine"
        /** (Map round 16) The world forecast's tiles, put together into one picture ([TileStitch]). */
        const val TILES = "tiles"
        /** How long one picture takes to give way to the next. */
        const val FADE_MS = 320L
        /** A picture loading unseen: drawn at a thousandth, so that MapLibre loads its tiles before it is shown. */
        const val PRELOAD = 0.001f
    }
}
