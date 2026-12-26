package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import com.noor.app.R
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrid.Field
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.ln
import kotlin.math.tan

/**
 * (0.36) The weather map's layers: what each draws, from which of the grid's values, and in which colours. The scales
 * are the ones weather maps share (Windy's, the national services'): temperature from violet through blue, green and
 * yellow to deep red, wind by its strength, dust in the desert's own ochres.
 *
 * (Map round 13, the owner, 10 December 2026: the clouds were "blurry grey-white blobs with big dark round holes", the rain
 * "pale lime-green blobs with hard edges".) Rain now in a radar's colours (light blue, blue, green, yellow, orange, red,
 * magenta), clear where it is dry and fading in at its edges; clouds white, as thick as the sky is covered, clear where
 * it is clear, never a colour laid over the map.
 */
enum class MapLayer(val label: Int, val field: Field, val stops: List<Pair<Float, Int>>, val air: Boolean = false) {
    RAIN(R.string.wx_layer_rain, Field.RAIN, listOf(
        RAIN_FROM to 0x0064AAFF, 0.3f to 0x9964AAFF.toInt(), 1f to 0xC23C78F0.toInt(), 2.5f to 0xCC22B4AA.toInt(),
        5f to 0xD9F0DC3C.toInt(), 10f to 0xE6F59A2D.toInt(), 20f to 0xEBE6372D.toInt(), 40f to 0xF0C8288C.toInt(), 80f to 0xF0A050DC.toInt(),
    )),
    TEMP(R.string.wx_layer_temp, Field.TEMP, listOf(
        -40f to 0xC0F0E6FF.toInt(), -25f to 0xC09A6BD8.toInt(), -10f to 0xC04B5FD6.toInt(), 0f to 0xC03D9BE0.toInt(),
        8f to 0xC045C2C9.toInt(), 15f to 0xC05FCB7A.toInt(), 22f to 0xC0D9D45A.toInt(), 28f to 0xC0F2A33A.toInt(),
        34f to 0xC0E8603A.toInt(), 40f to 0xC0C42E4A.toInt(), 48f to 0xC07A1638.toInt(),
    )),
    WIND(R.string.wx_layer_wind, Field.WIND_U, listOf(
        0f to 0x8C2F4C8C.toInt(), 10f to 0x993A6FB0.toInt(), 20f to 0xA63E9E9A.toInt(), 30f to 0xB35DB55A.toInt(),
        40f to 0xB8D2C24A.toInt(), 55f to 0xBFE88A3A.toInt(), 75f to 0xC4D9433E.toInt(), 100f to 0xCC9B3A9E.toInt(),
    )),
    CLOUDS(R.string.wx_clouds, Field.CLOUD, listOf(
        // (Light until the sky is mostly covered: two thirds of the world is under some cloud, and a map drawn
        // nearly white from afar hid the land beneath.)
        10f to 0x00F4F7FB, 30f to 0x30F4F7FB, 60f to 0x6CF7F9FC, 85f to 0xA8FAFBFD.toInt(), 100f to 0xD8FFFFFF.toInt(),
    )),
    DUST(R.string.wx_ins_dust, Field.DUST, listOf(
        // (Round 10) Continuous from clean air up: with clean air drawn clear, a clean patch among dusty air showed the dark
        // map through it as a black hole (the emulator, 9 December, west of Abu Dhabi).
        // (Map round 15: the clean air a little plainer, so the world zoomed out reads as covered, not as empty.)
        0f to 0x30E8D9A0, 30f to 0x47E8D9A0, 80f to 0x66E6D29A, 150f to 0x80E7B860.toInt(), 400f to 0xA6D27E3A.toInt(), 1000f to 0xC48F4A2A.toInt(),
    ), air = true),
    AIR(R.string.wx_layer_air, Field.AQI, listOf(
        0f to 0x665BD06A, 50f to 0x805BD06A.toInt(), 51f to 0x8CF2D64B.toInt(), 100f to 0x8CF2D64B.toInt(), 101f to 0x99F29A3C.toInt(),
        150f to 0x99F29A3C.toInt(), 151f to 0xA6E5484D.toInt(), 200f to 0xA6E5484D.toInt(), 201f to 0xB39B59D0.toInt(), 300f to 0xB38E2346.toInt(),
    ), air = true);

    /** The colour (ARGB, not pre-blended) of [v] on this layer's scale; clear for NaN, and for rain under [RAIN_FROM]. */
    fun color(v: Float): Int {
        if (v.isNaN()) return 0
        if (this == RAIN && v < RAIN_FROM) return 0
        // (Map round 15: plain arrays, not the list's pairs: a world picture asks this half a million times, and the
        // boxed pairs made a picture take five seconds on the emulator.)
        val at = stopAt; val c = stopColor
        if (v <= at[0]) return c[0]
        for (i in 1 until at.size) {
            if (v <= at[i]) return mix(c[i - 1], c[i], (v - at[i - 1]) / (at[i] - at[i - 1]))
        }
        return c[c.size - 1]
    }
    private val stopAt: FloatArray = FloatArray(stops.size) { stops[it].first }
    private val stopColor: IntArray = IntArray(stops.size) { stops[it].second }

    /** The value this layer shows at a place and hour. */
    fun value(g: WeatherGrid, lat: Double, lon: Double, hour: Float): Float =
        if (this == WIND) g.windSpeed(lat, lon, hour) else g.sample(field, lat, lon, hour)

    companion object {
        fun mix(a: Int, b: Int, t: Float): Int {
            val u = t.coerceIn(0f, 1f)
            var out = 0
            var sh = 0
            while (sh <= 24) {
                val x = (a ushr sh) and 0xFF; val y = (b ushr sh) and 0xFF
                out = out or (((x + (y - x) * u).toInt().coerceIn(0, 255)) shl sh)
                sh += 8
            }
            return out
        }

        fun mercY(lat: Double): Double = ln(tan(PI / 4 + Math.toRadians(lat) / 2))
        fun latOfMercY(y: Double): Double = Math.toDegrees(2 * atan(exp(y)) - PI / 2)

        /**
         * The layer at [hour] over the whole grid, as colours (ARGB, not pre-blended) row by row from the north: rows
         * evenly spaced in the map's own (Mercator) projection, so it lies true at every latitude, and a smooth
         * (Catmull-Rom) curve between the grid's points. [width] × the height that keeps the grid's shape on the map
         * (at most [maxHeight]) is returned with the colours.
         */
        fun colours(g: WeatherGrid, layer: MapLayer, hour: Float, width: Int = 640, maxHeight: Int = 1280): Triple<IntArray, Int, Int> {
            // (Map round 15, the owner, 11 December 2026: "It still doesn't load the whole world.") The picture runs from
            // [southOf] to [northOf]: the grid's rows, but never past the map's edge (±85.05°). A world grid's lattice
            // reaches the poles (−90°, 90° at 10° spacing), where the map's projection is infinite: the picture's rows all
            // came out NaN, so it was wholly clear, and the zoomed-out map showed no weather at all on any layer.
            val y0 = mercY(southOf(g)); val y1 = mercY(northOf(g))
            val spanX = g.east - g.west
            val height = (width * (y1 - y0) / Math.toRadians(spanX)).toInt().coerceIn(32, maxHeight)
            val rows = g.rows; val cols = g.cols
            val v: FloatArray = if (layer == WIND) {
                val u = g.pointsAt(Field.WIND_U, hour); val w = g.pointsAt(Field.WIND_V, hour)
                if (u == null || w == null) FloatArray(rows * cols) { Float.NaN } else FloatArray(rows * cols) { hypot(u[it], w[it]) }
            } else g.pointsAt(layer.field, hour) ?: FloatArray(rows * cols) { Float.NaN }
            fillGaps(v, rows, cols)
            val lo = if (layer == TEMP) -90f else 0f; val hi = if (layer == CLOUDS) 100f else Float.MAX_VALUE
            // (Where each column of the picture falls between the grid's columns.)
            val c0 = IntArray(width); val fx = FloatArray(width)
            for (i in 0 until width) {
                val x = ((spanX * (i + 0.5) / width) / g.step).coerceIn(0.0, cols - 1.0)
                c0[i] = floor(x).toInt().coerceAtMost(cols - 2).coerceAtLeast(0); fx[i] = (x - c0[i]).toFloat()
            }
            val f = FloatArray(width * height)
            val lats = DoubleArray(height)
            val across = FloatArray(cols)
            fun at(r: Int, c: Int) = v[r.coerceIn(0, rows - 1) * cols + c.coerceIn(0, cols - 1)]
            for (j in 0 until height) {
                // (Rows from the top, north.)
                val lat = latOfMercY(y1 - (y1 - y0) * (j + 0.5) / height)
                lats[j] = lat
                val y = ((lat - g.south) / g.step).coerceIn(0.0, rows - 1.0)
                val r0 = floor(y).toInt().coerceAtMost(rows - 2).coerceAtLeast(0); val fy = (y - r0).toFloat()
                for (c in 0 until cols) across[c] = cr(at(r0 - 1, c), at(r0, c), at(r0 + 1, c), at(r0 + 2, c), fy)
                val row = j * width
                for (i in 0 until width) {
                    val c = c0[i]
                    val a = across[(c - 1).coerceAtLeast(0)]; val b = across[c]; val cc = across[(c + 1).coerceAtMost(cols - 1)]; val d = across[(c + 2).coerceAtMost(cols - 1)]
                    var value = cr(a, b, cc, d, fx[i])
                    // (Where a neighbour is missing, straight between the two around it.)
                    if (value.isNaN()) value = if (b.isNaN()) cc else if (cc.isNaN()) b else b + (cc - b) * fx[i]
                    // (The curve can overshoot a little: nothing below none, no cloud above a full sky.)
                    f[row + i] = value.coerceIn(lo, hi)
                }
            }
            // (Curves drawn across rows and columns leave one rainy point a rounded square, plain to see when the
            // points are far apart: softened by a third of the points' spacing, it is round, as weather is.)
            soften(f, width, height, (width * g.step / spanX / 3.0).roundToInt().coerceIn(0, 24))
            // (Map round 17) The clouds: the cover says how much, CloudLook draws how it looks.
            if (layer == CLOUDS) {
                val lons = DoubleArray(width) { g.west + spanX * (it + 0.5) / width }
                val (dx, dy) = cloudDrift(g, hour)
                return Triple(CloudLook.paint(f, width, height, lons, lats, dx, dy), width, height)
            }
            return Triple(IntArray(width * height) { layer.color(f[it]) }, width, height)
        }

        /** The map's own edge: Web Mercator stops at this latitude, north and south. */
        const val MAP_EDGE = 85.0511

        /** The south and north edges of [g]'s picture ([colours]): its rows, kept within the map's edge. */
        fun southOf(g: WeatherGrid): Double = g.south.coerceIn(-MAP_EDGE, MAP_EDGE)
        fun northOf(g: WeatherGrid): Double = g.north.coerceIn(-MAP_EDGE, MAP_EDGE)

        /** [colours] as a picture to lay on the map between [southOf], [northOf] and the grid's west and east. */
        fun paint(g: WeatherGrid, layer: MapLayer, hour: Float, width: Int = 640): Bitmap {
            val (px, w, h) = colours(g, layer, hour, width)
            // (Android's usual pre-blended pixels are what MapLibre expects: stored plain, faint edges came out hard and jagged.)
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }

        /**
         * (Map round 17) How far the clouds' texture has moved by [hour] of [g]: with the grid's mean wind (km/h, at 10 m),
         * from the start of the grid's first day (UTC), so that grids fetched at other times agree within a day.
         */
        internal fun cloudDrift(g: WeatherGrid, hour: Float): Pair<Double, Double> {
            val t0 = g.time.firstOrNull() ?: return 0.0 to 0.0
            val hours = (t0 - Math.floorDiv(t0, 86_400L) * 86_400L) / 3600.0 + hour
            val u = g.pointsAt(Field.WIND_U, 0f); val v = g.pointsAt(Field.WIND_V, 0f)
            if (u == null || v == null) return 0.0 to 0.0
            val mu = u.filter { !it.isNaN() }.average().takeIf { !it.isNaN() } ?: 0.0
            val mv = v.filter { !it.isNaN() }.average().takeIf { !it.isNaN() } ?: 0.0
            // (km/h to degrees an hour: a degree of latitude is 111 km.)
            return hours * mu / 111.0 to hours * mv / 111.0
        }

        private fun cr(a: Float, b: Float, c: Float, d: Float, x: Float): Float =
            b + 0.5f * x * (c - a + x * (2f * a - 5f * b + 4f * c - d + x * (3f * (b - c) + d - a)))

        /** Three running means across and three down (nearly a Gaussian blur of about [r] pixels), edges held. */
        internal fun soften(f: FloatArray, w: Int, h: Int, r: Int) {
            if (r < 1) return
            val line = FloatArray(maxOf(w, h)); val n = 2 * r + 1
            // (Map round 15: a pass along a line of [len] from [start], [stride] apart; no lambda per pixel, whose boxed
            // numbers made a world picture take seconds.)
            fun pass(start: Int, stride: Int, len: Int) {
                var p = start
                for (i in 0 until len) { line[i] = f[p]; p += stride }
                var sum = 0f
                for (i in -r..r) sum += line[i.coerceIn(0, len - 1)]
                p = start
                for (i in 0 until len) {
                    f[p] = sum / n; p += stride
                    sum += line[(i + r + 1).coerceAtMost(len - 1)] - line[(i - r).coerceAtLeast(0)]
                }
            }
            repeat(3) {
                for (k in 0 until h) pass(k * w, 1, w)
                for (k in 0 until w) pass(k, w, h)
            }
        }

        /** Points the service gave nothing for take the mean of their neighbours (a few rounds), so leave no hole. */
        internal fun fillGaps(v: FloatArray, rows: Int, cols: Int) {
            repeat(8) {
                var left = false
                val copy = v.copyOf()
                for (r in 0 until rows) for (c in 0 until cols) {
                    val i = r * cols + c
                    if (!copy[i].isNaN()) continue
                    var s = 0f; var n = 0
                    if (r > 0 && !copy[i - cols].isNaN()) { s += copy[i - cols]; n++ }
                    if (r < rows - 1 && !copy[i + cols].isNaN()) { s += copy[i + cols]; n++ }
                    if (c > 0 && !copy[i - 1].isNaN()) { s += copy[i - 1]; n++ }
                    if (c < cols - 1 && !copy[i + 1].isNaN()) { s += copy[i + 1]; n++ }
                    if (n > 0) v[i] = s / n else left = true
                }
                if (!left) return
            }
        }
    }
}

/** The least rain in an hour (mm) the map draws: drier is clear. */
const val RAIN_FROM = 0.1f

/**
 * The map under the weather: OpenFreeMap's vector tiles (OpenMapTiles' schema), drawn dark and quiet so the weather's
 * colours carry the picture: Natural Earth's relief far out, seas, rivers, the main roads close in, borders, and the
 * names in Arabic, Urdu or English. The weather's own layer goes in under the roads ([BELOW]).
 */
object MapStyle {
    const val BELOW = "roads_major"
    const val CLEAR_ID = "wx-place-clear"
    /** How strongly the weather's picture lies over the ground in the card's still map. */
    const val OVERLAY = 0.9f

    /** A picture of the weather to lay into the style itself (a file on the phone and its corners: west, north, east, south). */
    class Overlay(val fileUrl: String, val west: Double, val north: Double, val east: Double, val south: Double)

    /**
     * [clearAt] (longitude, latitude): (Polish hunt, 16 December 2026) the weather card's still picture kept the place's
     * own name under its dot ("D●ai"; in Arabic "دبي" hidden under it). The full map keeps a square clear of names over
     * the dot with an empty picture ([keepPlaceClear]), which the snapshotter cannot take from code; here the same square
     * is an unseen word laid over the place, on top of every name, so the names under it make way as for any other.
     */
    fun json(arabic: Boolean, overlay: Overlay? = null, clearAt: Pair<Double, Double>? = null): String = json(if (arabic) Langs.AR else Langs.EN, overlay, clearAt)

    /**
     * The names in [lang]: Arabic's; in Urdu (26 December 2026: they were English) its own, and Arabic's where a place has none ([PlaceNaming.arabicStandsIn]:
     * of the 293 cities on one tile of Asia and Africa 291 have an Urdu name, all countries and seas); English in every other language.
     */
    fun json(lang: Lang, overlay: Overlay? = null, clearAt: Pair<Double, Double>? = null): String {
        val clearSource = clearAt?.let { (lon, lat) ->
            String.format(java.util.Locale.ROOT, ""","$CLEAR_ID":{"type":"geojson","data":{"type":"Point","coordinates":[%.5f,%.5f]}}""", lon, lat)
        } ?: ""
        val clearLayer = if (clearAt != null) """,
  {"id":"$CLEAR_ID","type":"symbol","source":"$CLEAR_ID","layout":{"text-field":"WW","text-font":["Noto Sans Regular"],"text-size":24,"text-padding":6,"text-allow-overlap":true,"text-ignore-placement":false},"paint":{"text-opacity":0}}""" else ""
        val wxSource = overlay?.let { o ->
            String.format(java.util.Locale.ROOT, ""","wx":{"type":"image","url":"%s","coordinates":[[%.5f,%.5f],[%.5f,%.5f],[%.5f,%.5f],[%.5f,%.5f]]}""",
                o.fileUrl, o.west, o.north, o.east, o.north, o.east, o.south, o.west, o.south)
        } ?: ""
        val wxLayer = if (overlay != null) """{"id":"wx-layer","type":"raster","source":"wx","paint":{"raster-opacity":$OVERLAY,"raster-resampling":"linear","raster-fade-duration":0}},""" else ""
        val name = when {
            lang == Langs.AR -> """["coalesce",["get","name:ar"],["get","name"]]"""
            PlaceNaming.arabicStandsIn(lang) -> """["coalesce",["get","name:${lang.tag}"],["get","name:ar"],["get","name"]]"""
            else -> """["coalesce",["get","name:en"],["get","name:latin"],["get","name"]]"""
        }
        // (The app's display rule, CLAUDE.md rule 9: Israel is shown as Palestine, and Palestine's own label is not
        // repeated beside it.)
        val palestine = when { lang == Langs.AR -> "فلسطين"; PlaceNaming.arabicStandsIn(lang) -> "فلسطین"; else -> "Palestine" }
        val country = """["case",["==",["get","iso_a2"],"IL"],"$palestine",$name]"""
        val halo = "#0B1322"
        return """
{"version":8,"name":"Minhad weather",
 "glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf",
 "sources":{
  "ne":{"type":"raster","tiles":["https://tiles.openfreemap.org/natural_earth/ne2sr/{z}/{x}/{y}.png"],"tileSize":256,"maxzoom":6,"attribution":"Natural Earth"},
  "omt":{"type":"vector","url":"https://tiles.openfreemap.org/planet","attribution":"<a href=\"https://openfreemap.org\">OpenFreeMap</a> <a href=\"https://www.openmaptiles.org/\">© OpenMapTiles</a> Data from <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a>"}$wxSource$clearSource
 },
 "layers":[
  {"id":"bg","type":"background","paint":{"background-color":"#141E30"}},
  {"id":"relief","type":"raster","source":"ne","maxzoom":8,"paint":{"raster-saturation":-0.75,"raster-brightness-max":0.42,"raster-brightness-min":0.06,"raster-contrast":0.15,"raster-opacity":["interpolate",["linear"],["zoom"],5,1,8,0]}},
  {"id":"land_use","type":"fill","source":"omt","source-layer":"landuse","minzoom":9,"filter":["in",["get","class"],["literal",["residential","suburb","neighbourhood","commercial","industrial"]]],"paint":{"fill-color":"#1B2840","fill-opacity":0.7}},
  {"id":"water","type":"fill","source":"omt","source-layer":"water","filter":["!=",["get","brunnel"],"tunnel"],"paint":{"fill-color":"#0A1220"}},
  {"id":"rivers","type":"line","source":"omt","source-layer":"waterway","minzoom":6,"filter":["==",["get","class"],"river"],"paint":{"line-color":"#0E1A2E","line-width":["interpolate",["linear"],["zoom"],6,0.6,12,2.5]}},
  $wxLayer{"id":"$BELOW","type":"line","source":"omt","source-layer":"transportation","minzoom":6,"filter":["in",["get","class"],["literal",["motorway","trunk","primary"]]],"paint":{"line-color":"rgba(200,214,238,0.22)","line-width":["interpolate",["linear"],["zoom"],6,0.4,10,1.2,14,3]}},
  {"id":"roads_minor","type":"line","source":"omt","source-layer":"transportation","minzoom":11,"filter":["in",["get","class"],["literal",["secondary","tertiary","minor"]]],"paint":{"line-color":"rgba(200,214,238,0.12)","line-width":["interpolate",["linear"],["zoom"],11,0.4,15,1.6]}},
  {"id":"borders_states","type":"line","source":"omt","source-layer":"boundary","minzoom":4,"filter":["all",["==",["get","admin_level"],4],["!=",["get","maritime"],1]],"paint":{"line-color":"rgba(255,255,255,0.16)","line-width":0.7,"line-dasharray":[3,2]}},
  {"id":"borders","type":"line","source":"omt","source-layer":"boundary","filter":["all",["==",["get","admin_level"],2],["!=",["get","maritime"],1],["!=",["get","disputed"],1]],"paint":{"line-color":"rgba(255,255,255,0.42)","line-width":["interpolate",["linear"],["zoom"],2,0.6,8,1.4]}},
  {"id":"seas","type":"symbol","source":"omt","source-layer":"water_name","minzoom":3,"layout":{"text-field":$name,"text-font":["Noto Sans Italic"],"text-size":12,"text-max-width":6,"text-letter-spacing":0.05},"paint":{"text-color":"rgba(140,170,210,0.7)","text-halo-color":"$halo","text-halo-width":1}},
  {"id":"villages","type":"symbol","source":"omt","source-layer":"place","minzoom":10,"filter":["in",["get","class"],["literal",["village","suburb"]]],"layout":{"text-field":$name,"text-font":["Noto Sans Regular"],"text-size":11},"paint":{"text-color":"rgba(255,255,255,0.6)","text-halo-color":"$halo","text-halo-width":1.2}},
  {"id":"towns","type":"symbol","source":"omt","source-layer":"place","minzoom":7,"filter":["==",["get","class"],"town"],"layout":{"text-field":$name,"text-font":["Noto Sans Regular"],"text-size":["interpolate",["linear"],["zoom"],7,10.5,12,13]},"paint":{"text-color":"rgba(255,255,255,0.72)","text-halo-color":"$halo","text-halo-width":1.2}},
  {"id":"cities","type":"symbol","source":"omt","source-layer":"place","minzoom":3.5,"filter":["==",["get","class"],"city"],"layout":{"text-field":$name,"text-font":["Noto Sans Regular"],"text-size":["interpolate",["linear"],["zoom"],4,11,10,16],"symbol-sort-key":["get","rank"]},"paint":{"text-color":"rgba(255,255,255,0.88)","text-halo-color":"$halo","text-halo-width":1.4}},
  {"id":"countries","type":"symbol","source":"omt","source-layer":"place","maxzoom":7,"filter":["all",["==",["get","class"],"country"],["!=",["get","iso_a2"],"PS"]],"layout":{"text-field":$country,"text-font":["Noto Sans Bold"],"text-size":["interpolate",["linear"],["zoom"],2,10,6,14],"text-max-width":7},"paint":{"text-color":"rgba(255,255,255,0.62)","text-halo-color":"$halo","text-halo-width":1.4}}$clearLayer
 ]}
""".trimIndent()
    }
}
