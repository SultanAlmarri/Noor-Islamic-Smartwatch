package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import kotlinx.coroutines.flow.update
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.ImageSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

/**
 * (Map round 15, the owner, 11 December 2026: "make it run very fast and very smooth".) The weather's own layers on the
 * map, and how one gives way to another: never a blank map between two pictures. A new picture comes in over the one shown
 * and the two cross-fade ([FADE_MS], on MapLibre's render thread: nothing of it runs on the main thread), so another layer,
 * another hour or a finer grid flows in over the last; a picture of tiles is first loaded unseen (drawn at [PRELOAD]: at
 * none MapLibre loads nothing) and shown once its tiles are in. With the phone's animations off ([motion] false) every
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
    /** (Map round 17) When each layer was last turned on (its tiles start loading then). */
    private val onSince = HashMap<String, Long>()
    /** The layers whose names begin with [prefix] were made anew: what is remembered of the old ones no longer holds. */
    fun forget(prefix: String) { target.keys.removeAll { it.startsWith(prefix) }; onSince.keys.removeAll { it.startsWith(prefix) } }
    private val later = android.os.Handler(android.os.Looper.getMainLooper())
    private fun RasterLayer.fadeTo(o: Float, ms: Long = fadeMs) {
        val lid = id
        // (Map round 17: Play and a finger on the time bar set opacities every frame; a value already set is left.)
        if (ms == 0L && target[lid] == o) return
        target[lid] = o
        if (o > 0f && visibility.value != Property.VISIBLE) { setProperties(PropertyFactory.visibility(Property.VISIBLE)); onSince[lid] = android.os.SystemClock.elapsedRealtime() }
        rasterOpacityTransition = TransitionOptions(ms, 0)
        setProperties(PropertyFactory.rasterOpacity(o))
        if (o <= 0f) later.postDelayed({
            if ((target[lid] ?: 0f) <= 0f) runCatching { style.getLayer(lid)?.setProperties(PropertyFactory.visibility(Property.NONE)) }
        }, ms + 50)
    }

    // ---- Pictures of a grid (ImageSource): two tiers, the world's and the view's, each two slots that take turns.

    private class Tier(val ids: Array<String>) { var active = -1; var bitmap: Bitmap? = null; val slots = arrayOfNulls<Bitmap>(2) }
    private val tiers = mapOf(WORLD to Tier(arrayOf("wx-world-a", "wx-world-b")), FINE to Tier(arrayOf("wx-fine-a", "wx-fine-b")))

    /** Shows [bmp] between [quad]'s corners on [tier] ([WORLD] or [FINE]), cross-faded over the last; null: none. */
    fun picture(tier: String, bmp: Bitmap?, quad: LatLngQuad?, opacity: Float, ms: Long = fadeMs) {
        val t = tiers.getValue(tier)
        if (bmp == null || quad == null) {
            t.ids.forEach { layer(it)?.fadeTo(0f, ms) }; t.active = -1; t.bitmap = null; return
        }
        // (The same picture, moved by a turn of the Earth: moved, not faded.)
        if (bmp === t.bitmap && t.active >= 0) {
            style.getSourceAs<ImageSource>(t.ids[t.active])?.setCoordinates(quad); layer(t.ids[t.active])?.fadeTo(opacity, ms)
            layer(t.ids[1 - t.active])?.fadeTo(0f, ms); return
        }
        val next = if (t.active == 0) 1 else 0
        val id = t.ids[next]
        val src = style.getSourceAs<ImageSource>(id)
        if (src == null) {
            style.addSource(ImageSource(id, quad, bmp))
            style.addLayerBelow(RasterLayer(id, id).withProperties(PropertyFactory.rasterOpacity(0f), PropertyFactory.rasterResampling("linear"),
                PropertyFactory.rasterFadeDuration(0f)), MapStyle.BELOW)
        } else { src.setCoordinates(quad); src.setImage(bmp) }
        t.slots[next] = bmp
        layer(id)?.fadeTo(opacity, ms)
        if (t.active >= 0) layer(t.ids[t.active])?.fadeTo(0f, ms)
        t.active = next; t.bitmap = bmp
    }

    // ---- Pictures of tiles (the world forecast's hours, by id).

    private val tiles = LinkedHashMap<String, Float>()

    /** Adds the tiles [url] as [id] if they are not there, unseen but loading. */
    fun ensureTiles(id: String, url: String, maxZoom: Float) {
        if (tiles.containsKey(id) && style.getLayer(id) != null) {
            if ((tiles[id] ?: 0f) <= 0f) { layer(id)?.fadeTo(PRELOAD, 0); tiles[id] = PRELOAD }
            return
        }
        onSince[id] = android.os.SystemClock.elapsedRealtime(); target[id] = PRELOAD
        loaded.update { it - id }
        style.addSource(RasterSource(id, TileSet("2.2.0", url).apply { this.maxZoom = maxZoom; minZoom = 0f }, 256))
        style.addLayerBelow(RasterLayer(id, id).withProperties(PropertyFactory.rasterOpacity(PRELOAD), PropertyFactory.rasterResampling("linear"),
            // (Tiles that come while the map moves come in softly.)
            PropertyFactory.rasterFadeDuration(if (motion) 180f else 0f)), MapStyle.BELOW)
        tiles[id] = PRELOAD
    }

    /** (Night hunt, 25 December 2026) The tiles MapLibre has had of each layer of tiles, by its id, from the network or from its own store. */
    val loaded = kotlinx.coroutines.flow.MutableStateFlow(emptyMap<String, Set<MapPrefetch.Tile>>())
    fun tileIn(id: String, t: MapPrefetch.Tile) = loaded.update { it + (id to it[id].orEmpty() + t) }

    /** Asks for the tiles [id] anew (all of them failed). */
    fun again(id: String, url: String, maxZoom: Float) { drop(id); ensureTiles(id, url, maxZoom) }

    /** Shows tiles [id] at [opacity] over the others, which fade out ([keep] stay loaded, unseen). */
    fun showTiles(id: String?, opacity: Float, keep: Set<String> = emptySet()) {
        for (other in tiles.keys.toList()) if (other != id) {
            val o = if (other in keep) PRELOAD else 0f
            if (tiles[other] != o) { layer(other)?.fadeTo(o); tiles[other] = o }
        }
        if (id != null && tiles.containsKey(id)) { layer(id)?.fadeTo(opacity); tiles[id] = opacity }
    }

    /** Takes away the tiles faded out (call [FADE_MS] after [showTiles]), and the oldest unseen beyond a few. */
    fun dropFaded(keep: Set<String>) {
        for ((id, o) in tiles.entries.toList()) if (o <= 0f && id !in keep) drop(id)
        val unseen = tiles.filter { it.value == PRELOAD && it.key !in keep }.keys.toList()
        unseen.dropLast(MAX_UNSEEN).forEach { drop(it) }
    }

    private fun drop(id: String) {
        style.getLayer(id)?.let { style.removeLayer(it) }; style.getSource(id)?.let { style.removeSource(it) }
        tiles.remove(id); target.remove(id); onSince.remove(id); loaded.update { it - id }
    }

    /** The tile layers there now (shown, loading or fading). */
    fun tileIds(): Set<String> = tiles.keys.toSet()

    /** Whether tiles [id] are shown now. */
    fun showing(id: String) = (tiles[id] ?: 0f) > PRELOAD

    /** Fades [id] (any layer, e.g. a picture seen) to [o]. */
    fun fade(id: String, o: Float, ms: Long = fadeMs) { layer(id)?.fadeTo(o, ms) }

    /** How long [id] has been on (loading or shown), in ms; -1 if it is off or not there. */
    fun onFor(id: String): Long {
        val l = layer(id) ?: return -1
        if ((target[id] ?: 0f) <= 0f || l.visibility.value != Property.VISIBLE) return -1
        return android.os.SystemClock.elapsedRealtime() - (onSince[id] ?: return -1)
    }

    // ---- (Map round 17) Moving through time: two pictures cross-faded, set every frame (Play, a finger on the time bar).

    /**
     * Shows layer [a] and layer [b] cross-faded ([s] of the way from [a] to [b], [Crossfade]) at [opacity] together, at once;
     * the layers of [deck] in [keep] loading unseen ([PRELOAD]: their pictures ready to come next), the rest of [deck] off.
     */
    fun blend(deck: Collection<String>, a: String?, b: String?, s: Float, opacity: Float, keep: Set<String> = emptySet()) {
        val (wa, wb) = if (a == b || b == null) opacity to 0f else Crossfade.weights(s, opacity)
        for (id in deck) {
            val o = when (id) {
                a -> wa.coerceAtLeast(if (id in keep) PRELOAD else 0f)
                b -> wb.coerceAtLeast(if (id in keep) PRELOAD else 0f)
                in keep -> PRELOAD
                else -> 0f
            }
            if (id in tiles) tiles[id] = o
            layer(id)?.fadeTo(o, 0L)
        }
    }

    /**
     * A grid's pictures [pa] and [pb] (each a picture and its corners) cross-faded on [tier], [s] of the way from [pa] to
     * [pb]: each in a slot of its own (a picture already in a slot stays there), so that a step of Play swaps no picture.
     */
    fun blendPictures(tier: String, pa: Pair<Bitmap, LatLngQuad>?, pb: Pair<Bitmap, LatLngQuad>?, s: Float, opacity: Float) {
        val t = tiers.getValue(tier)
        if (pa == null) { picture(tier, null, null, 0f); return }
        val b = pb?.takeIf { it.first !== pa.first }
        // The slot already holding a, else the one not holding b.
        val ia = t.slots.indexOfFirst { it === pa.first }.takeIf { it >= 0 } ?: if (b != null && t.slots[0] === b.first) 1 else 0
        val ib = 1 - ia
        val (wa, wb) = if (b == null) opacity to 0f else Crossfade.weights(s, opacity)
        place(t, ia, pa.first, pa.second)
        if (b != null) place(t, ib, b.first, b.second)
        layer(t.ids[ia])?.fadeTo(wa, 0L)
        layer(t.ids[ib])?.fadeTo(if (b == null) 0f else wb, 0L)
        // (The slot that shows more is the one [picture] carries on from.)
        val main = if (wb > wa) ib else ia
        t.active = main; t.bitmap = t.slots[main]
    }

    private fun place(t: Tier, slot: Int, bmp: Bitmap, quad: LatLngQuad) {
        val id = t.ids[slot]
        val src = style.getSourceAs<ImageSource>(id)
        if (src == null) {
            style.addSource(ImageSource(id, quad, bmp))
            style.addLayerBelow(RasterLayer(id, id).withProperties(PropertyFactory.rasterOpacity(0f), PropertyFactory.rasterResampling("linear"),
                PropertyFactory.rasterFadeDuration(0f)), MapStyle.BELOW)
        } else if (t.slots[slot] !== bmp) { src.setCoordinates(quad); src.setImage(bmp) }
        t.slots[slot] = bmp
    }

    companion object {
        const val WORLD = "world"
        const val FINE = "fine"
        /** How long one picture takes to give way to the next. */
        const val FADE_MS = 320L
        /** A picture loading unseen: drawn at a thousandth, so that MapLibre loads its tiles before it is shown. */
        const val PRELOAD = 0.001f
        const val MAX_UNSEEN = 3
    }
}
