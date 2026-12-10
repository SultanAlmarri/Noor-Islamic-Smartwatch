package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import com.noor.app.R
import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WeatherGrid.Field
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.tan

/**
 * (0.36) The weather map's layers: what each draws, from which of the grid's values, and in which colours. The scales
 * are the ones weather maps share (Windy's, the national services'): rain from pale blue to magenta, temperature from
 * violet through blue, green and yellow to deep red, wind by its strength, dust in the desert's own ochres.
 */
enum class MapLayer(val label: Int, val field: Field, val stops: List<Pair<Float, Int>>, val air: Boolean = false) {
    RAIN(R.string.wx_layer_rain, Field.RAIN, listOf(
        0.05f to 0x00A0D8FF, 0.15f to 0x8CA0D8FF.toInt(), 0.6f to 0xB34FA8FF.toInt(), 2f to 0xCC2E6BFF.toInt(),
        5f to 0xD98E44FF.toInt(), 10f to 0xE6E040C8.toInt(), 25f to 0xF2FF4060.toInt(),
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
        5f to 0x00DDE6F2, 30f to 0x4DDDE6F2, 60f to 0x99E6ECF5.toInt(), 90f to 0xD9F2F5FA.toInt(), 100f to 0xE6FFFFFF.toInt(),
    )),
    DUST(R.string.wx_ins_dust, Field.DUST, listOf(
        // (Round 10) Continuous from clean air up: with clean air drawn clear, a clean patch among dusty air showed the dark
        // map through it as a black hole (the emulator, 9 December, west of Abu Dhabi).
        0f to 0x1FE8D9A0, 30f to 0x38E8D9A0, 80f to 0x5CE6D29A, 150f to 0x80E7B860.toInt(), 400f to 0xA6D27E3A.toInt(), 1000f to 0xC48F4A2A.toInt(),
    ), air = true),
    AIR(R.string.wx_layer_air, Field.AQI, listOf(
        0f to 0x665BD06A, 50f to 0x805BD06A.toInt(), 51f to 0x8CF2D64B.toInt(), 100f to 0x8CF2D64B.toInt(), 101f to 0x99F29A3C.toInt(),
        150f to 0x99F29A3C.toInt(), 151f to 0xA6E5484D.toInt(), 200f to 0xA6E5484D.toInt(), 201f to 0xB39B59D0.toInt(), 300f to 0xB38E2346.toInt(),
    ), air = true);

    /** The colour (ARGB) of [v] on this layer's scale; clear for NaN. */
    fun color(v: Float): Int {
        if (v.isNaN()) return 0
        if (v <= stops.first().first) return stops.first().second
        for (i in 1 until stops.size) {
            val (b, cb) = stops[i]
            if (v <= b) {
                val (a, ca) = stops[i - 1]
                return mix(ca, cb, (v - a) / (b - a))
            }
        }
        return stops.last().second
    }

    /** The value this layer shows at a place and hour. */
    fun value(g: WeatherGrid, lat: Double, lon: Double, hour: Float): Float =
        if (this == WIND) g.windSpeed(lat, lon, hour) else g.sample(field, lat, lon, hour)

    companion object {
        fun mix(a: Int, b: Int, t: Float): Int {
            val u = t.coerceIn(0f, 1f)
            fun ch(s: Int) = (((a ushr s) and 0xFF) + (((b ushr s) and 0xFF) - ((a ushr s) and 0xFF)) * u).toInt().coerceIn(0, 255)
            return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /**
         * (The owner, 10 December 2026: the map "switches between blue blobs and the real satellite picture ... just put
         * the most accurate one") The forecast rain in the colours of the rain picture seen before it (a satellite's or a
         * radar's own steps, mm/h, [com.noor.app.weather.Radar.scale]), stepped as that picture is, so that the map keeps
         * one look from the last picture seen into the forecast, with one key. Under [RAIN_FROM] mm nothing is drawn.
         */
        fun stepped(scale: List<Pair<Float, Int>>, v: Float): Int {
            if (v.isNaN() || v < RAIN_FROM) return 0
            val c = scale.lastOrNull { v >= it.first }?.second ?: scale.first().second
            return (c and 0x00FFFFFF) or (0xF2 shl 24)
        }

        /** The least rain in an hour (mm) the forecast draws in a rain picture's colours. */
        const val RAIN_FROM = 0.1f

        fun mercY(lat: Double): Double = ln(tan(PI / 4 + Math.toRadians(lat) / 2))
        fun latOfMercY(y: Double): Double = Math.toDegrees(2 * atan(exp(y)) - PI / 2)

        /**
         * The layer at [hour] over the whole grid, as a picture laid on the map between the grid's corners: rows
         * evenly spaced in the map's own (Mercator) projection, so it lies true at every latitude.
         */
        fun paint(g: WeatherGrid, layer: MapLayer, hour: Float, width: Int = 256, rainScale: List<Pair<Float, Int>>? = null): Bitmap {
            val colour: (Float) -> Int = if (layer == RAIN && rainScale != null) { v -> stepped(rainScale, v) } else layer::color
            val y0 = mercY(g.south); val y1 = mercY(g.north)
            val spanX = g.east - g.west
            val height = (width * (y1 - y0) / Math.toRadians(spanX)).toInt().coerceIn(32, 1024)
            val px = IntArray(width * height)
            for (j in 0 until height) {
                // (Rows from the top, north.)
                val lat = latOfMercY(y1 - (y1 - y0) * (j + 0.5) / height)
                for (i in 0 until width) {
                    val lon = g.west + spanX * (i + 0.5) / width
                    px[j * width + i] = colour(layer.value(g, lat, lon, hour))
                }
            }
            // (Android's usual pre-blended pixels are what MapLibre expects: stored plain, faint edges came out hard and jagged.)
            return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
        }
    }
}

/**
 * The map under the weather: OpenFreeMap's vector tiles (OpenMapTiles' schema), drawn dark and quiet so the weather's
 * colours carry the picture: Natural Earth's relief far out, seas, rivers, the main roads close in, borders, and the
 * names in Arabic or English. The weather's own layer goes in under the roads ([BELOW]).
 */
object MapStyle {
    const val BELOW = "roads_major"

    /** A picture of the weather to lay into the style itself (a file on the phone and its corners: west, north, east, south). */
    class Overlay(val fileUrl: String, val west: Double, val north: Double, val east: Double, val south: Double)

    fun json(arabic: Boolean, overlay: Overlay? = null): String {
        val wxSource = overlay?.let { o ->
            String.format(java.util.Locale.ROOT, ""","wx":{"type":"image","url":"%s","coordinates":[[%.5f,%.5f],[%.5f,%.5f],[%.5f,%.5f],[%.5f,%.5f]]}""",
                o.fileUrl, o.west, o.north, o.east, o.north, o.east, o.south, o.west, o.south)
        } ?: ""
        val wxLayer = if (overlay != null) """{"id":"wx-layer","type":"raster","source":"wx","paint":{"raster-opacity":0.9,"raster-resampling":"linear","raster-fade-duration":0}},""" else ""
        val name = if (arabic) """["coalesce",["get","name:ar"],["get","name"]]""" else """["coalesce",["get","name:en"],["get","name:latin"],["get","name"]]"""
        // (The app's display rule, CLAUDE.md rule 9: Israel is shown as Palestine, and Palestine's own label is not
        // repeated beside it.)
        val country = """["case",["==",["get","iso_a2"],"IL"],"${if (arabic) "فلسطين" else "Palestine"}",$name]"""
        val halo = "#0B1322"
        return """
{"version":8,"name":"Minhad weather",
 "glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf",
 "sources":{
  "ne":{"type":"raster","tiles":["https://tiles.openfreemap.org/natural_earth/ne2sr/{z}/{x}/{y}.png"],"tileSize":256,"maxzoom":6,"attribution":"Natural Earth"},
  "omt":{"type":"vector","url":"https://tiles.openfreemap.org/planet","attribution":"<a href=\"https://openfreemap.org\">OpenFreeMap</a> <a href=\"https://www.openmaptiles.org/\">© OpenMapTiles</a> Data from <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a>"}$wxSource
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
  {"id":"countries","type":"symbol","source":"omt","source-layer":"place","maxzoom":7,"filter":["all",["==",["get","class"],"country"],["!=",["get","iso_a2"],"PS"]],"layout":{"text-field":$country,"text-font":["Noto Sans Bold"],"text-size":["interpolate",["linear"],["zoom"],2,10,6,14],"text-max-width":7},"paint":{"text-color":"rgba(255,255,255,0.62)","text-halo-color":"$halo","text-halo-width":1.4}}
 ]}
""".trimIndent()
    }
}
