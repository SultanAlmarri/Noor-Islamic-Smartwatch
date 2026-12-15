package com.noor.app.weather

/**
 * (Round 11, the owner, 9 December 2026: "add the live rain radar map ... the best free map available") Rain radar: the
 * pictures a radar network has taken over the last hours, each a set of map tiles, and who made them. The weather map
 * shows them before "now" on its time bar, and the forecast rain after it, so that the map reads as the best radar apps
 * read: what has fallen, then what is expected, each named for what it is.
 *
 * Any source that serves its frames as map tiles fits: XYZ tiles (`{z}/{x}/{y}`) or a WMS (`{bbox-epsg-3857}`), which
 * MapLibre fetches and draws itself; [RadarSources] says which sources may be used, and where.
 */
class Radar(
    /** The frames, oldest first. */
    val frames: List<Frame>,
    /** The deepest zoom the source serves: MapLibre enlarges its tiles beyond it. */
    val maxZoom: Float,
    /** The credit the source asks for, shown on the map. */
    val credit: String,
    /** The tile size in pixels (256 or 512). */
    val tileSize: Int = 256,
    /** What took the pictures: a radar, or a satellite's estimate of the rain (named so on the map). */
    val kind: Kind = Kind.RADAR,
    /**
     * The source's own colour scale, in mm/h (each value the lower edge of a colour), so that the map's key matches the
     * picture; null where it is not known (the key then says the colours are the source's own).
     */
    val scale: List<Pair<Float, Int>>? = null,
    /**
     * (Map round 13) A picture shown under every frame, where the frames' own source does not reach (the clouds: the
     * world's picture around Meteosat's over the Indian Ocean); null for none.
     */
    val backdrop: String? = null,
    /**
     * (Map round 15) How the world forecast's rain is drawn at the moments seen: everywhere but where this source sees
     * (it fades out across the source's edge), so the whole world has rain at every moment; null: not at all.
     */
    val outside: com.noor.app.ui.weather.map.MapTileLooks.Look? = null,
) {
    enum class Kind { RADAR, SATELLITE }

    /** One picture: its time (epoch seconds) and the URL template of its tiles. */
    data class Frame(val time: Long, val tiles: String)

    init { require(frames.isNotEmpty()) }

    val first get() = frames.first().time
    val last get() = frames.last().time

    /** The index of the frame shown at [epochSec]: the latest taken at or before it (the first before them all). */
    fun indexAt(epochSec: Long): Int = frames.indexOfLast { it.time <= epochSec }.coerceAtLeast(0)
}
