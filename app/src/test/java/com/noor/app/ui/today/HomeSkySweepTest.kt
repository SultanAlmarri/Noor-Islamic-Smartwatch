package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * (0.33, the bug hunt) The home sky's geometry holds everywhere and every day: the polar days and nights and the days
 * between them, the date line, half-hour and three-quarter-hour zones, the days the clocks change. For every place and
 * day, through the whole day: the Sun's path, its disc and the Moon are finite and on the header, the finger's axis and
 * the path's x undo each other, and the moment the sky shows is never outside the day.
 */
class HomeSkySweepTest {
    private class Place(val name: String, val point: GeoPoint, val zone: String)

    private val places = listOf(
        Place("tromso", GeoPoint(69.6492, 18.9553), "Europe/Oslo"),
        Place("longyearbyen", GeoPoint(78.2232, 15.6267), "Arctic/Longyearbyen"),
        Place("reykjavik", GeoPoint(64.1466, -21.9426), "Atlantic/Reykjavik"),
        Place("murmansk", GeoPoint(68.9585, 33.0827), "Europe/Moscow"),
        Place("mcmurdo", GeoPoint(-77.846, 166.676), "Antarctica/McMurdo"),
        Place("ushuaia", GeoPoint(-54.8019, -68.303), "America/Argentina/Ushuaia"),
        Place("kiritimati", GeoPoint(1.8721, -157.4278), "Pacific/Kiritimati"),
        Place("apia", GeoPoint(-13.8333, -171.7667), "Pacific/Apia"),
        Place("chatham", GeoPoint(-43.95, -176.55), "Pacific/Chatham"),
        Place("lordhowe", GeoPoint(-31.55, 159.08), "Australia/Lord_Howe"),
        Place("kathmandu", GeoPoint(27.7172, 85.324), "Asia/Kathmandu"),
        Place("mecca", GeoPoint(21.4225, 39.8262), "Asia/Riyadh"),
        Place("quito", GeoPoint(-0.1807, -78.4678), "America/Guayaquil"),
        Place("london", GeoPoint(51.5072, -0.1276), "Europe/London"),
        Place("santiago", GeoPoint(-33.4489, -70.6693), "America/Santiago"),
        Place("newyork", GeoPoint(40.7128, -74.006), "America/New_York"),
    )

    private fun days(zone: ZoneId): List<LocalDate> {
        val out = sortedSetOf<LocalDate>()
        var d = LocalDate.of(2026, 1, 1)
        while (d.year == 2026) { out += d; d = d.plusDays(5) }
        // The days the clocks change, and the days either side.
        var t = LocalDate.of(2026, 1, 1).atStartOfDay(zone).toInstant()
        repeat(6) {
            val tr = zone.rules.nextTransition(t) ?: return@repeat
            val day = tr.instant.atZone(zone).toLocalDate()
            if (day.year == 2026) for (k in -1L..1L) out += day.plusDays(k)
            t = tr.instant.plusSeconds(1)
        }
        return out.toList()
    }

    private fun header(height: Float): SceneLayout {
        val h = androidx.compose.ui.unit.Dp(height); val hero = HeroGeometry(androidx.compose.ui.unit.Dp(24f), h)
        val horizon = hero.horizonFor(hero.textBottom); val top = hero.arcTop(hero.textBottom, horizon)
        return SceneLayout(cloudTop = (top - androidx.compose.ui.unit.Dp(8f)) / h, arcTop = top / h, horizon = horizon / h, ground = hero.ground / h)
    }

    @Test fun theSkyHoldsEverywhereEveryDay() {
        var checked = 0
        val problems = ArrayList<String>()
        for (p in places) {
            val zone = ZoneId.of(p.zone)
            val cfg = WatchConfig(point = p.point, zoneId = p.zone, placeEn = "x", placeAr = null, fromGps = false,
                profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
                hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
            for (date in days(zone)) {
                val day = cfg.day(date)
                val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
                val path = SunPath.of(date, p.point, zone)
                for ((w, h, layout) in listOf(
                    Triple(1080f, 1055f, SceneLayout(cloudTop = 746f / 1055f, arcTop = 766.5f / 1055f, horizon = 840f / 1055f, ground = 1039f / 1055f)),
                    // (26 December 2026) As the app lays a 343 dp header out, its night's room too ([HeroGeometry.horizonFor]); until then made-up shares.
                    Triple(945f, 900f, header(900f / 2.625f)),
                )) {
                    val scene = SkyScene(path, events, path.start.plusSeconds(10 * 3600), Prayer.ASR, 14, p.point.latitude < 0, Terrain.SEA, 3L, 5L,
                        latitude = p.point.latitude, longitude = p.point.longitude)
                    val view = SkyView(scene, w, h, 2.625f, layout, false)
                    val g = view.geometry
                    val where = "${p.name} $date ${w.toInt()}"
                    fun bad(s: String) { if (problems.size < 40) problems += "$where: $s" }
                    val top = h * layout.arcTop; val ground = h * layout.ground
                    // (Round 12b, the owner's wave, 9 December 2026) The path's height where the disc is drawn across: the
                    // path's point nearest the disc's x among those drawn every quarter minute. (26 December 2026: on a day of
                    // the curve too, whose x is no longer time, evenly.)
                    val fs = DoubleArray(4 * 1440 + 1) { g.edgeStart + it * (g.edgeEnd - g.edgeStart) / (4 * 1440) }
                    val xs by lazy { FloatArray(fs.size) { g.x(fs[it]) } }; val ys by lazy { FloatArray(fs.size) { g.y(0.0, fs[it]) } }
                    fun pathUnder(dx: Float, dy: Float): Float {
                        // (The segment across dx whose height is nearest the disc's: it may be on the path at any moment.)
                        var best = Float.NaN
                        for (j in 0 until fs.size - 1) {
                            val a = xs[j]; val b = xs[j + 1]
                            if (dx < minOf(a, b) - 1e-3f || dx > maxOf(a, b) + 1e-3f) continue
                            val yy = if (abs(b - a) < 1e-6f) minOf(ys[j], ys[j + 1]) else ys[j] + (ys[j + 1] - ys[j]) * (dx - a) / (b - a)
                            if (best.isNaN() || abs(dy - yy) < abs(best)) best = dy - yy
                        }
                        return best
                    }
                    var i = -10
                    while (i <= 1450) {
                        val f = i / 1440.0
                        val x = g.x(f); val y = g.y(0.0, f); val disc = g.discY(f, 20f); val discX = g.discX(f, 20f)
                        if (!x.isFinite() || !y.isFinite() || !disc.isFinite() || !discX.isFinite()) bad("not finite at $f: $x $y $disc $discX")
                        else {
                            if (x < -0.05f * w || x > 1.05f * w) bad("x off the screen at $f: $x")
                            if (discX < -0.05f * w || discX > 1.05f * w) bad("the disc off the screen at $f: $discX")
                            if (y < top - 1f || y > ground + 1f) bad("y off the header at $f: $y (top $top, ground $ground)")
                            if (disc < top - 1f || disc > ground + 20f + 1f) bad("the disc off the header at $f: $disc (top $top, ground $ground)")
                            // (Round 12b) The disc keeps to its path's own line, but not at the same moment (until then this
                            // compared it with the path's point at the same moment): over the last minutes before the true
                            // sunset (after the true sunrise) it moves on ahead (stays behind) along the path, so that its
                            // upper edge meets the horizon at the true moment, and keeps that lead through the night. So,
                            // where it is drawn across: on the path; or, where the night is too shallow for it to set along
                            // the path, at most its radius straight under it; never over it.
                            val under = if (abs(discX - x) < 1e-3f) disc - y else pathUnder(discX, disc)
                            if (under.isNaN()) bad("no path where the disc is at $f: $discX")
                            else if (under < -0.05f) bad("the disc ${-under} px over its path at $f")
                            else if (under > 20f + 1f) bad("the disc $under px under its path at $f (more than its radius)")
                        }
                        val k = g.sinkAt(f)
                        if (!(k in 0f..1f)) bad("sink $k at $f")
                        if (i % 10 == 0) {
                            val look = SkyLook.at(scene, view, f)
                            if (!look.sunX.isFinite() || !look.sunY.isFinite() || !look.drawAltitude.isFinite() || !look.sunDiscY(20f).isFinite()) bad("look not finite at $f")
                            if (!look.moonX.isFinite() || !look.moonY.isFinite() || !look.moonVisibility.isFinite()) bad("moon not finite at $f")
                        }
                        i++
                    }
                    // The finger's axis: the path's x the whole day, one way; and the fraction found back from it.
                    var last = Double.NaN
                    var px = 0f
                    while (px <= w) {
                        val f = g.fractionAt(px)
                        if (!f.isFinite() || f < -1e-9 || f > 1 + 1e-9) bad("fractionAt($px) = $f")
                        if (!last.isNaN() && f < last - 1e-12 && g.travel > 0) bad("fractionAt turns back at $px")
                        if (!last.isNaN() && f > last + 1e-12 && g.travel < 0) bad("fractionAt turns back at $px")
                        last = f
                        val back = g.dragX(f)
                        val lo = g.dragX(0.0); val hi = g.dragX(1.0)
                        if (px >= minOf(lo, hi) + 1f && px <= maxOf(lo, hi) - 1f && abs(back - px) > 1f) bad("dragX(fractionAt($px)) = $back")
                        px += 7f
                    }
                    // Each prayer's mark lies where the finger catches it.
                    for ((_, t) in events) {
                        val f = path.fraction(t)
                        if (!g.dragX(f).isFinite()) bad("a mark's x at $f")
                    }
                    checked++
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        assertTrue("$checked days", checked > 1000)
    }
}
