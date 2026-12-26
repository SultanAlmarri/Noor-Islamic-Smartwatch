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
import kotlin.math.abs
import kotlin.math.exp

/** Measurement only (26 December 2026): where the Moon leaves the picture by its side while it is up. */
class MoonAtTheSideM {
    private class G(val name: String, val d: Float, val w: Float, val hy: Float, val arc: Float, val ground: Float)
    private val views = listOf(G("412", 2.625f, 412f, 318f, 237f, 394f), G("360", 3f, 360f, 282f, 210f, 349f))

    private fun scene(p: GeoPoint, zone: String, date: LocalDate): SkyScene {
        val config = WatchConfig(point = p, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(date)
        val events = Prayer.entries.mapNotNull { q -> day.instant(q)?.let { q to it } }
        val path = SunPath.of(date, p, ZoneId.of(zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.latitude < 0, Terrain.DUNES, 1L, 7L, latitude = p.latitude, longitude = p.longitude)
    }

    /** One rise or set: minutes the disc is partly / wholly past the edge while up, its height when it touches the edge, the Sun's height then. */
    private class Ev(val at: String) { var part = 0; var whole = 0; var alt = 0.0; var dp = 0f; var sun = 0.0; var dark = 0 }

    @Test fun measure() {
        for ((name, p, zone) in listOf(Triple("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"), Triple("London", GeoPoint(51.5074, -0.1278), "Europe/London"))) for (v in views) for (cured in listOf(false, true)) {
            var events = 0; val out = ArrayList<Ev>(); var run: Ev? = null; var before: Boolean? = null
            var fastest = 0f; var lx = Float.NaN; var ly = 0f; var edge = 0f; var most = 0.0
            val w = v.w * v.d
            for (n in 0 until 365) {
                val date = LocalDate.of(2027, 1, 1).plusDays(n.toLong()); val s = scene(p, zone, date)
                val g = SkyGeometry(s, w, v.hy * v.d, v.arc * v.d, v.ground * v.d)
                val lowX = minOf(g.x(g.rise), g.x(g.set)); val highX = maxOf(g.x(g.rise), g.x(g.set)); lx = Float.NaN
                for (m in 0 until 1440) {
                    val look = MoonLook.at(s, g, m / 1440.0, 1f)
                    val up = look.state.apparentAltitude + look.state.semidiameter > 0
                    if (before != null && up != before) events++
                    if (!up) { run?.let { out += it }; run = null; before = up; lx = Float.NaN; continue }
                    before = up
                    var x = look.x
                    if (cured) {
                        val room = 0.955f * w - highX; val roomL = lowX - 0.045f * w
                        if (x > highX && room > 0.01f * w) x = highX + room * (1 - exp(-(x - highX) / room))
                        if (x < lowX && roomL > 0.01f * w) x = lowX - roomL * (1 - exp(-(lowX - x) / roomL))
                    }
                    if (!lx.isNaN()) fastest = maxOf(fastest, kotlin.math.hypot(x - lx, look.y - ly) / v.d); lx = x; ly = look.y
                    val over = abs(x - w / 2) + look.radius - w / 2
                    most = maxOf(most, (over / v.d).toDouble()); edge = maxOf(edge, abs(x - w / 2) / w)
                    if (over > 0) {
                        val alt = look.state.apparentAltitude; val sun = s.elevationAt(m / 1440.0); val dp = (v.hy * v.d - look.y) / v.d
                        val e = run ?: Ev("$date ${m / 60}:${"%02d".format(m % 60)}").also { run = it; it.alt = alt; it.dp = dp; it.sun = sun }
                        e.part++; if (over > 2 * look.radius) e.whole++; if (alt > e.alt) { e.alt = alt; e.dp = dp }; if (sun < -3) e.dark++
                    } else { run?.let { out += it }; run = null }
                }
            }
            run?.let { out += it }
            val whole = out.filter { it.whole > 0 }; val dark = out.filter { it.dark > 0 }; val wd = whole.filter { it.dark > 0 }
            println("MOONSIDE $name ${v.name} ${if (cured) "CURE" else "AS IT IS"}: $events rises and sets; disc touches or passes the edge on ${out.size} (${dark.size} with the Sun 3 deg down), wholly outside on ${whole.size} (${wd.size} dark); " +
                "partly up to ${out.maxOfOrNull { it.part }} min (mean %.0f), wholly up to ${out.maxOfOrNull { it.whole }} min (mean %.0f); height at the edge up to %.1f deg = %.0f dp; farthest %.1f dp over; x up to %.3f of w from the middle; fastest %.2f dp a minute"
                    .format(out.map { it.part }.average(), whole.map { it.whole }.average(), out.maxOfOrNull { it.alt } ?: 0.0, out.maxOfOrNull { it.dp } ?: 0f, most, edge, fastest))
            for (e in wd.sortedByDescending { it.whole }.take(4)) println("MOONSIDE    ${e.at}: partly ${e.part} min, wholly ${e.whole} min, %.1f deg = %.0f dp up, Sun %.0f deg".format(e.alt, e.dp, e.sun))
        }
    }
}
