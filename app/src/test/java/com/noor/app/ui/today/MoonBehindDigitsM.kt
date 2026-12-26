package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Measurement only: how often in 2027 the Moon's disc stands behind the head's words in the dark (a 411 x 914 dp phone, places read off its screenshot). */
class MoonBehindDigitsM {
    private class Box(val name: String, val x0: Float, val x1: Float, val y0: Float, val y1: Float)
    private val boxes = listOf(Box("digits", 59f, 352f, 160f, 214f), Box("name", 137f, 275f, 101f, 128f), Box("until", 177f, 234f, 242f, 256f))
    private fun scene(p: GeoPoint, zone: String, date: LocalDate): SkyScene {
        val config = WatchConfig(point = p, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(date)
        val events = Prayer.entries.mapNotNull { q -> day.instant(q)?.let { q to it } }
        val path = SunPath.of(date, p, ZoneId.of(zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.latitude < 0, Terrain.DUNES, 1L, 7L, latitude = p.latitude, longitude = p.longitude)
    }

    @Test fun measure() {
        val d = 2.625f; val w = 411.4f * d; val hy = 352f * d; val arc = 279f * d; val ground = 420f * d
        for ((name, p, zone) in listOf(Triple("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"), Triple("London", GeoPoint(51.5074, -0.1278), "Europe/London"), Triple("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh"), Triple("Jakarta", GeoPoint(-6.2088, 106.8456), "Asia/Jakarta")))
            for (top in listOf(0f, 226f)) {
                val min = IntArray(3); val nights = Array(3) { HashSet<LocalDate>() }; var up = 0; val run = IntArray(3); val longest = IntArray(3); val when_ = Array(3) { "" }
                for (n in 0 until 365) {
                    val date = LocalDate.of(2027, 1, 1).plusDays(n.toLong()); val s = scene(p, zone, date)
                    val g = SkyGeometry(s, w, hy, arc, ground)
                    val low = MoonMap(s, SimpleArch(s, w, hy, arc, ground), w, hy, if (top > 0f) top * d / 0.30f else arc)
                    for (m in 0 until 1440 step 3) {
                        val f = m / 1440.0
                        if (s.elevationAt(f) > -6) { run.fill(0); continue }
                        val look = MoonLook.at(s, g, f, 1f)
                        if (look.visibility <= 0f) { run.fill(0); continue }
                        up += 3
                        val x = look.x / d; val a = look.state.apparentAltitude + look.state.semidiameter; val y = low.y(look.x, a) / d; val r = look.radius / d
                        for ((k, b) in boxes.withIndex()) if (x + r > b.x0 && x - r < b.x1 && y + r > b.y0 && y - r < b.y1) {
                            min[k] += 3; nights[k] += date; run[k] += 3; if (run[k] > longest[k]) { longest[k] = run[k]; when_[k] = "$date %d:%02d".format(Locale.ROOT, m / 60, m % 60) }
                        } else run[k] = 0
                        if ((name == "Dubai" && date == LocalDate.of(2027, 1, 19) || name == "Dubai" && date == LocalDate.of(2027, 2, 19) || name == "London" && date == LocalDate.of(2027, 12, 13)) && m % 30 == 0)
                            println("WAY $name $date ${if (top > 0f) "LOW" else "AS"} %02d:%02d x %.1f y %.1f r %.1f alt %.1f".format(Locale.ROOT, m / 60, m % 60, x, y, r, a))
                    }
                }
                println("BEHIND $name ${if (top > 0f) "with the zenith under the digits" else "as it is"}: the Moon is up in the dark for ${up / 60} h of the year; behind " + boxes.indices.joinToString("; ") {
                    "${boxes[it].name} ${min[it] / 60} h on ${nights[it].size} dates (longest ${longest[it]} min, ${when_[it]})" })
            }
    }
}
