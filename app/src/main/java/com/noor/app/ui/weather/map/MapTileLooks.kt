package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.pow

/**
 * (Map round 13, the owner, 10 December 2026: clouds should "look like clouds", rain "like radar".) Satellite pictures
 * made to sit on Minhad's dark map, on the phone, as MapLibre loads them: their tiles' addresses carry a mark ([MARK]),
 * which is taken off before the request leaves the phone, and the picture that comes back is redrawn:
 *
 * - **Clouds** ([Look.CLOUDS]): an infrared picture (grey, the colder the whiter) becomes white cloud, as opaque as it is
 *   cold and clear where the ground shows: the map is never darkened, there are no holes, as Zoom Earth's and Windy's
 *   satellite layers look. Where two satellites' pictures meet, each fades out across a band ([footprint]).
 * - **Satellite rain** ([Look.HSAF_RAIN]): EUMETSAT H SAF's rain rate (drawn by EUMETView in a pale yellow-green to blue
 *   ramp, the "lime-green blobs") is read back to mm/h and drawn in the map's own rain colours ([MapLayer.RAIN]), so the
 *   rain seen and the rain forecast share one look and one key.
 */
object MapTileLooks {
    const val MARK = "minhad"

    /** What a tile becomes. The code is part of the tile's address, so MapLibre's cache keeps each look apart. */
    enum class Look(val code: String) { CLOUDS("c1"), CLOUDS_IODC("ci1"), CLOUDS_AROUND_IODC("co1"), HSAF_RAIN("r1") }

    /** [url] marked to be drawn as [look]. */
    fun mark(url: String, look: Look) = "$url&$MARK=${look.code}"

    @Volatile private var installed = false

    /** Gives MapLibre an HTTP client that redraws the marked tiles (once, before the first map). */
    fun install() {
        if (installed) return
        synchronized(this) {
            if (installed) return
            // (MapLibre's own client asks up to 20 tiles of one host at once.)
            val d = Dispatcher().apply { maxRequestsPerHost = 20 }
            HttpRequestUtil.setOkHttpClient(OkHttpClient.Builder().dispatcher(d).addInterceptor(Redraw).build())
            installed = true
        }
    }

    private object Redraw : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val code = req.url.queryParameter(MARK) ?: return chain.proceed(req)
            val look = Look.entries.firstOrNull { it.code == code }
            val clean = req.url.newBuilder().removeAllQueryParameters(MARK).build()
            val resp = chain.proceed(req.newBuilder().url(clean).build())
            if (look == null || !resp.isSuccessful) return resp
            val body = resp.body ?: return resp
            val type = body.contentType()
            val bytes = body.bytes()
            val bbox = clean.queryParameter("bbox") ?: clean.queryParameter("BBOX")
            val out = runCatching { redraw(bytes, look, bbox) }.onFailure { Log.i("NoorMap", "tile: ${it.message}") }.getOrNull()
            return resp.newBuilder().removeHeader("Content-Length")
                .body(if (out != null) out.toResponseBody("image/png".toMediaType()) else bytes.toResponseBody(type)).build()
        }
    }

    /** A tile's picture redrawn as [look]; null if it is not a picture. [bbox]: its corners, EPSG:3857 metres. */
    private fun redraw(bytes: ByteArray, look: Look, bbox: String?): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inPremultiplied = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: return null
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        val box = bbox?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == 4 }
        redrawPixels(px, w, h, look, box?.let { doubleArrayOf(it[0], it[1], it[2], it[3]) })
        val out = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { s -> out.compress(Bitmap.CompressFormat.PNG, 100, s); out.recycle(); s.toByteArray() }
    }

    /** [px] (ARGB, not pre-blended, [w] × [h], rows from the north) redrawn as [look] in place. */
    fun redrawPixels(px: IntArray, w: Int, h: Int, look: Look, box: DoubleArray?) {
        when (look) {
            Look.HSAF_RAIN -> for (i in px.indices) px[i] = rain(px[i])
            Look.CLOUDS, Look.CLOUDS_IODC, Look.CLOUDS_AROUND_IODC -> {
                for (j in 0 until h) {
                    val lat = if (box == null) 0.0 else latOf(box[3] - (box[3] - box[1]) * (j + 0.5) / h)
                    for (i in 0 until w) {
                        val lon = if (box == null) 0.0 else Math.toDegrees((box[0] + (box[2] - box[0]) * (i + 0.5) / w) / EARTH)
                        val k = when (look) {
                            Look.CLOUDS_IODC -> iodcShare(lon, lat)
                            Look.CLOUDS_AROUND_IODC -> (1f - iodcShare(lon, lat)) * worldSeen(lon, lat)
                            else -> worldSeen(lon, lat)
                        }
                        px[j * w + i] = fade(cloud(px[j * w + i]), k)
                    }
                }
            }
        }
    }

    // ---- Clouds.

    /** The infrared picture's grey where cloud begins to show, and where it is thick (EUMETView's IR 10.8 enhancement). */
    const val CLOUD_FROM = 96
    const val CLOUD_FULL = 205

    /**
     * One infrared pixel (grey: the colder, the whiter) as cloud: white, as opaque as it is cold, clear on the warm
     * ground and sea; a pixel the source left clear stays clear. Cold ground (ice, a winter's night) shows as thin cloud,
     * as it does in every infrared picture.
     */
    fun cloud(argb: Int): Int {
        val a0 = (argb ushr 24) and 0xFF
        if (a0 == 0) return 0
        val g = ((argb shr 16 and 0xFF) + (argb shr 8 and 0xFF) + (argb and 0xFF)) / 3f
        val t = ((g - CLOUD_FROM) / (CLOUD_FULL - CLOUD_FROM)).coerceIn(0f, 1f)
        val s = t * t * (3f - 2f * t)
        val alpha = (a0 * 0.94f * s.toDouble().pow(0.85).toFloat()).toInt().coerceIn(0, 255)
        if (alpha == 0) return 0
        // (Thin cloud a cool grey-white, thick cloud white.)
        val rgb = MapLayer.mix(0xFFC9D3E2.toInt(), 0xFFFFFFFF.toInt(), s) and 0xFFFFFF
        return (alpha shl 24) or rgb
    }

    private fun fade(argb: Int, k: Float): Int {
        if (k >= 1f) return argb
        val a = (((argb ushr 24) and 0xFF) * k.coerceIn(0f, 1f)).toInt()
        return if (a == 0) 0 else (a shl 24) or (argb and 0xFFFFFF)
    }

    /**
     * Meteosat over the Indian Ocean (above 0° N 45.5° E) sees a round disc, not a box: its pictures are used where it
     * looks down steeply enough (within [IODC_NEAR] degrees of arc of the point below it), fading into the world's
     * picture by [IODC_FAR]. (A box left gaps at its corners, where the disc had ended and the world's had faded out.)
     */
    private const val IODC_LON = 45.5
    private const val IODC_NEAR = 55.0
    private const val IODC_FAR = 66.0
    /** The box around the disc where [iodcShare] is above 0, for asking for its tiles. */
    const val IODC_LAT = IODC_FAR
    const val IODC_WEST = IODC_LON - IODC_FAR
    const val IODC_EAST = IODC_LON + IODC_FAR

    /**
     * The world's picture is put together from the ring of weather satellites over the equator (GOES West and East,
     * Meteosat at 0° and 45.5° E, Himawari), and ends where the last of them stops seeing, some 73-75 degrees of arc from
     * the point below it: beyond, toward the poles, it has nothing, and its edge was a hard line across the Arctic, with
     * the cold ground near it drawn as a grey film. It fades out from [WORLD_NEAR] to [WORLD_FAR] degrees from the nearest.
     */
    private val GEO_LONS = doubleArrayOf(-137.2, -75.2, 0.0, 45.5, 140.7)
    private const val WORLD_NEAR = 60.0
    private const val WORLD_FAR = 71.0

    /** How much of the world's picture is shown at a place (1 well within a satellite's sight, 0 near its edge). */
    fun worldSeen(lon: Double, lat: Double): Float {
        val c = kotlin.math.cos(Math.toRadians(lat))
        var best = -1.0
        for (g in GEO_LONS) best = maxOf(best, c * kotlin.math.cos(Math.toRadians(lon - g)))
        val arc = Math.toDegrees(kotlin.math.acos(best.coerceIn(-1.0, 1.0)))
        val x = ((WORLD_FAR - arc) / (WORLD_FAR - WORLD_NEAR)).coerceIn(0.0, 1.0)
        return (x * x * (3 - 2 * x)).toFloat()
    }

    /** The share of a place's cloud taken from Meteosat over the Indian Ocean (the rest from the world's picture). */
    fun iodcShare(lon: Double, lat: Double): Float {
        val arc = Math.toDegrees(kotlin.math.acos((kotlin.math.cos(Math.toRadians(lat)) * kotlin.math.cos(Math.toRadians(lon - IODC_LON))).coerceIn(-1.0, 1.0)))
        val x = ((IODC_FAR - arc) / (IODC_FAR - IODC_NEAR)).coerceIn(0.0, 1.0)
        return (x * x * (3 - 2 * x)).toFloat()
    }

    private const val EARTH = 6378137.0
    private fun latOf(yMetres: Double) = Math.toDegrees(2 * atan(exp(yMetres / EARTH)) - PI / 2)

    // ---- Rain seen by satellite.

    /** H SAF's ramp as EUMETView draws it (read from its pictures, 10 December 2026), with the rain (mm/h) at each colour. */
    internal val HSAF_RAMP = listOf(
        0.2f to 0xFFFFCC, 0.5f to 0xE3F4C0, 1f to 0xC6E8B3, 2f to 0xA2DAB7, 3f to 0x7ECCBA, 5f to 0x60C2BF, 7f to 0x41B7C4,
        10f to 0x2FA4C2, 15f to 0x1D91BF, 20f to 0x2078B4, 30f to 0x225EA8, 50f to 0x0C2C85,
    )

    /** The rain (mm/h) at every colour of a 32-level cube, read back along [HSAF_RAMP] (the nearest point on it). */
    private val hsafCube: FloatArray by lazy {
        val r = HSAF_RAMP.map { floatArrayOf(((it.second shr 16) and 0xFF).toFloat(), ((it.second shr 8) and 0xFF).toFloat(), (it.second and 0xFF).toFloat()) }
        FloatArray(32 * 32 * 32) { idx ->
            val p = floatArrayOf(((idx shr 10) and 31) * 8f + 4f, ((idx shr 5) and 31) * 8f + 4f, (idx and 31) * 8f + 4f)
            var best = Float.MAX_VALUE; var at = 0f
            for (k in 0 until r.size - 1) {
                val a = r[k]; val b = r[k + 1]
                var ab2 = 0f; var dot = 0f
                for (c in 0 until 3) { val ab = b[c] - a[c]; ab2 += ab * ab; dot += ab * (p[c] - a[c]) }
                val t = (dot / ab2).coerceIn(0f, 1f)
                var d = 0f
                for (c in 0 until 3) { val q = p[c] - (a[c] + (b[c] - a[c]) * t); d += q * q }
                if (d < best) { best = d; at = HSAF_RAMP[k].first + (HSAF_RAMP[k + 1].first - HSAF_RAMP[k].first) * t }
            }
            at
        }
    }

    /** The rain (mm/h) a pixel of H SAF's picture shows; NaN where it shows none. */
    fun hsafRain(argb: Int): Float {
        if ((argb ushr 24) == 0) return Float.NaN
        val i = (((argb shr 19) and 31) shl 10) or (((argb shr 11) and 31) shl 5) or ((argb shr 3) and 31)
        return hsafCube[i]
    }

    /** One pixel of H SAF's picture in the map's own rain colours, its edge as soft as the source drew it. */
    fun rain(argb: Int): Int {
        val v = hsafRain(argb)
        if (v.isNaN()) return 0
        val c = MapLayer.RAIN.color(v.coerceAtLeast(RAIN_FROM + 0.1f))
        val a = (((c ushr 24) and 0xFF) * ((argb ushr 24) and 0xFF) / 255f).toInt()
        return if (a == 0) 0 else (a shl 24) or (c and 0xFFFFFF)
    }
}
