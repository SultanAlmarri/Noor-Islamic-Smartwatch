package com.noor.app.weather

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * (0.36, fog) Deutscher Wetterdienst's MOSMIX forecast for one station: DWD's statistical correction of its ICON and
 * ECMWF's IFS models against what that station has really measured over the years ("Model Output Statistics"), hour by
 * hour for ten days, issued four times a day (around 03, 09, 15 and 21 UTC). Open data, CC BY 4.0: the credit
 * "Deutscher Wetterdienst" must be shown with what comes from it (docs/FOG_036_NOTES.md).
 *
 * Only the elements Minhad uses are kept (DWD's own names, opendata.dwd.de/weather/lib/MetElementDefinition.xml):
 * - VV: visibility (m);
 * - wwM: the probability of fog within the hour ending at the step (%);
 * - VV10: the probability of visibility below 1000 m (%);
 * - wwT: the probability of a thunderstorm within the hour ending at the step (%; not offered at every station);
 * - E_TTT: the expected (absolute) error of the 2 m temperature (K);
 * - TTT and Td: the temperature and the dew point (K in the file, °C here).
 * A value DWD does not give ("-" in the file, or an element missing) is NaN.
 *
 * [time] holds each step as epoch seconds; a probability "within the last hour" describes the hour before its step.
 */
class Mosmix(
    val station: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** When DWD issued it (epoch seconds). */
    val issued: Long,
    val time: LongArray,
    val visibility: FloatArray,
    val fog: FloatArray,
    val lowVisibility: FloatArray,
    val thunder: FloatArray,
    val tempError: FloatArray,
    val temperature: FloatArray,
    val dewPoint: FloatArray,
) {
    val size get() = time.size

    /** Whether DWD gives this element at this station at all. */
    fun offers(v: FloatArray): Boolean = v.any { !it.isNaN() }

    /** The index of the first step at or after [epochSec], or -1 past the end. */
    fun firstFrom(epochSec: Long): Int = time.indexOfFirst { it >= epochSec }

    /** The step whose hour holds [epochSec] (the step at the end of that hour), or -1 outside the forecast. */
    fun stepOf(epochSec: Long): Int = time.indexOfFirst { it - 3600 < epochSec && epochSec <= it }

    companion object {
        /** The elements read from the file. */
        private val WANTED = setOf("VV", "wwM", "VV10", "wwT", "E_TTT", "TTT", "Td")

        /** Reads a MOSMIX single-station KMZ (a zip holding one KML). Throws on a file that is not one. */
        fun parseKmz(bytes: ByteArray): Mosmix = parseKmz(bytes.inputStream())

        fun parseKmz(stream: InputStream): Mosmix {
            ZipInputStream(stream).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.name.endsWith(".kml", ignoreCase = true)) return parseKml(zip)
                }
            }
            throw IllegalArgumentException("no KML in the KMZ")
        }

        /** Reads the KML itself (ISO-8859-1, as DWD writes it; the parser follows the file's own declaration). */
        fun parseKml(stream: InputStream): Mosmix {
            val h = Handler()
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
            // (The stream is not closed by the parser here: a zip entry's stream belongs to the zip.)
            factory.newSAXParser().parse(object : InputStream() {
                override fun read() = stream.read()
                override fun read(b: ByteArray, off: Int, len: Int) = stream.read(b, off, len)
                override fun close() {}
            }, h)
            val n = h.steps.size
            require(n > 0) { "no time steps" }
            fun el(k: String, map: (Float) -> Float = { it }): FloatArray {
                val v = h.values[k] ?: return FloatArray(n) { Float.NaN }
                return FloatArray(n) { i -> v.getOrNull(i)?.let { if (it.isNaN()) it else map(it) } ?: Float.NaN }
            }
            val (lon, lat) = h.coordinates.split(',').let { p -> (p.getOrNull(0)?.trim()?.toDoubleOrNull() ?: Double.NaN) to (p.getOrNull(1)?.trim()?.toDoubleOrNull() ?: Double.NaN) }
            return Mosmix(
                h.station.trim(), h.description.trim(), lat, lon,
                h.issued.trim().let { if (it.isEmpty()) 0L else Instant.parse(it).epochSecond },
                LongArray(n) { Instant.parse(h.steps[it]).epochSecond },
                el("VV"), el("wwM"), el("VV10"), el("wwT"), el("E_TTT"), el("TTT") { it - 273.15f }, el("Td") { it - 273.15f },
            )
        }

        private class Handler : DefaultHandler() {
            val steps = ArrayList<String>(260)
            val values = HashMap<String, FloatArray>()
            var issued = ""; var station = ""; var description = ""; var coordinates = ""
            private val text = StringBuilder()
            private var collecting: String? = null
            private var element: String? = null
            private var inPlacemark = false

            private fun local(q: String) = q.substringAfter(':')

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                when (val n = local(qName)) {
                    "Placemark" -> inPlacemark = true
                    "IssueTime", "TimeStep", "coordinates" -> start(n)
                    "name", "description" -> if (inPlacemark) start(n)
                    "Forecast" -> {
                        element = null
                        for (i in 0 until attributes.length) if (local(attributes.getQName(i)) == "elementName") element = attributes.getValue(i)
                    }
                    "value" -> if (element in WANTED) start("value")
                }
            }

            private fun start(what: String) { collecting = what; text.setLength(0) }

            override fun characters(ch: CharArray, start: Int, length: Int) { if (collecting != null) text.append(ch, start, length) }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val n = local(qName)
                if (n == "Placemark") inPlacemark = false
                if (n == "Forecast") element = null
                if (collecting != n) return
                val s = text.toString()
                when (n) {
                    "IssueTime" -> issued = s
                    "TimeStep" -> steps += s.trim()
                    "coordinates" -> coordinates = s
                    "name" -> station = s
                    "description" -> description = s
                    "value" -> element?.let { k ->
                        val parts = s.trim().split(Regex("\\s+"))
                        values[k] = FloatArray(parts.size) { i -> parts[i].toFloatOrNull() ?: Float.NaN }
                    }
                }
                collecting = null
            }
        }
    }
}

/** A station of a list (MOSMIX's or the METAR airports'), with its distance from a place once picked. */
data class Station(val id: String, val latitude: Double, val longitude: Double, val name: String, val nameAr: String = "", val icao: String = "") {
    fun km(lat: Double, lon: Double): Double = Stations.km(lat, lon, latitude, longitude)
}

/**
 * The bundled station lists (assets/weather): picked from on the phone, so no position is sent to choose one.
 * - mosmix_stations.txt: DWD's MOSMIX station catalogue (`id;lat;lon;ICAO;name`);
 * - metar_stations.txt: the airports that send METARs, from aviationweather.gov (`ICAO;lat;lon;name;Arabic name`).
 */
object Stations {
    /** How far a station may be and still stand for the place: fog and visibility change over a few tens of km. */
    const val MAX_KM = 50.0

    fun parseMosmix(text: String): List<Station> = lines(text).mapNotNull { p ->
        if (p.size < 5) null else Station(p[0], p[1].toDoubleOrNull() ?: return@mapNotNull null, p[2].toDoubleOrNull() ?: return@mapNotNull null, p[4], icao = p[3])
    }

    fun parseMetar(text: String): List<Station> = lines(text).mapNotNull { p ->
        if (p.size < 4) null else Station(p[0], p[1].toDoubleOrNull() ?: return@mapNotNull null, p[2].toDoubleOrNull() ?: return@mapNotNull null, p[3], p.getOrElse(4) { "" }, icao = p[0])
    }

    private fun lines(text: String) = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(';') }.toList()

    /** The stations within [maxKm] of the place, nearest first, at most [count]. */
    fun nearest(list: List<Station>, lat: Double, lon: Double, count: Int = 3, maxKm: Double = MAX_KM): List<Pair<Station, Double>> {
        // (A quick box first: a degree of latitude is 111 km; of longitude, less away from the equator.)
        val dLat = maxKm / 111.0 + 0.01
        val dLon = maxKm / (111.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01)) + 0.01
        return list.asSequence()
            .filter { kotlin.math.abs(it.latitude - lat) <= dLat && kotlin.math.abs(lonDiff(it.longitude, lon)) <= dLon }
            .map { it to it.km(lat, lon) }.filter { it.second <= maxKm }
            .sortedBy { it.second }.take(count).toList()
    }

    private fun lonDiff(a: Double, b: Double): Double { var d = a - b; while (d > 180) d -= 360; while (d < -180) d += 360; return d }

    /** The great-circle distance in km. */
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
