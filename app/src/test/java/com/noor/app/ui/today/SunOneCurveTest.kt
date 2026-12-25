package com.noor.app.ui.today

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (22 December 2026) One curve. The lead, of the design sheet of the wave in time: "the dotted line of the whole day runs
 * beside the solid travelled line, up to several dp inside it on the rising side and again near Fajr, and Fajr's mark sits
 * off the solid line". A geometry read the wave's fullness at each use, and the drawing cache that kept it had drawn its
 * dots with the fullness before ([SimpleArch.waveK] is now taken once). Locked here, at SunRiseSetSmoothTest's places,
 * dates, phones, horizons and levels, every 30 s of the whole wave, day and night (midnight to midnight):
 * 1. the drawn line ([sunPath], the dots and the travelled line alike) is within half a pixel of the path's own point;
 * 2. the disc is on it (its centre within half a pixel of the drawn line);
 * 3. each prayer's mark ([prayerMark]) is on it;
 * 4. dragged, the disc under the finger is on it;
 * 5. the cached geometry ([SkyGeometry.of]) is the same curve as a new one, and one made while a design sheet draws the
 *    old wave of the Sun's height is not handed out for the app's own. (26 December 2026: until then the sheet's other
 *    fullness, which the constant curve has no more.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunOneCurveTest {
    private val d = 2.625f
    private class Place(val name: String, val point: GeoPoint, val zone: String, val profile: String, val dates: List<LocalDate>)
    private val year = listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 9, 23), LocalDate.of(2026, 12, 16))
    private val places = listOf(
        Place("dxb", GeoPoint(25.2116, 55.2797), "Asia/Dubai", Profiles.DUBAI_IACAD.id, year + LocalDate.of(2026, 11, 29)),
        Place("lon", GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id, year),
        Place("sin", GeoPoint(1.3521, 103.8198), "Asia/Singapore", Profiles.MWL.id, year),
        Place("syd", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id, year),
        Place("osl", GeoPoint(59.9139, 10.7522), "Europe/Oslo", Profiles.MWL.id, listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 12, 16))),
    )
    /** SunRiseSetSmoothTest's phones (width, horizon, arch's top, foot) and the new header's on a 411 dp phone (an 82 dp arch). */
    private val screens = listOf(floatArrayOf(1080f, 840f, 766.5f, 1039f), floatArrayOf(1080f, 888f, 528f, 1128f), floatArrayOf(945f, 760f, 686.5f, 950f),
        floatArrayOf(1080f, 887.25f, 672f, 1039f))

    private fun scene(p: Place, date: LocalDate, rim: FloatArray?): SkyScene {
        val cfg = WatchConfig(point = p.point, zoneId = p.zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = p.profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, p.point, ZoneId.of(p.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = p.point.latitude, longitude = p.point.longitude, rim = rim)
    }
    private fun radii(w: Float) = listOf("high" to SunDisc.radius(true, false, false, w, d), "gpu" to SunDisc.radius(false, false, true, w, d),
        "core" to SunDisc.radius(false, false, false, w, d), "low" to SunDisc.radius(false, true, false, w, d))

    @After fun reset() { SimpleArch.timeWaveForTests = true }

    /** The drawn line as a list of points (x increasing along the Sun's way), from [sunPath] itself. */
    private fun drawn(sc: SkyScene, g: SkyGeometry): List<Pair<Float, Float>> {
        val p: Path = sunPath(sc, g, upTo = g.edgeEnd, from = g.edgeStart)
        val m = PathMeasure(); m.setPath(p, false)
        val n = (m.length / 0.25f).toInt().coerceAtLeast(2)
        return List(n + 1) { val o = m.getPosition(m.length * it / n); o.x to o.y }.sortedBy { it.first }
    }
    /** The distance from (x, y) to the drawn line (its points every quarter px, sorted across; any nearer than 1 px). */
    private fun off(line: List<Pair<Float, Float>>, x: Float, y: Float): Float {
        var lo = 0; var hi = line.size
        while (lo < hi) { val m = (lo + hi) / 2; if (line[m].first < x - 1f) lo = m + 1 else hi = m }
        var best = 1f; var i = lo
        while (i < line.size && line[i].first <= x + 1f) { best = minOf(best, hypot(line[i].first - x, line[i].second - y)); i++ }
        return best
    }

    @Test fun theDotsTheLineTheMarksTheDiscAndTheDragAreOneCurve() {
        val failures = ArrayList<String>()
        fun check(ok: Boolean, what: () -> String) { if (!ok && failures.size < 200) failures += what() }
        var cases = 0; var worst = 0f
        val sec = 1.0 / 86400
        for (s in screens) for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH, HorizonRim.MEADOW_HIGH)) for (p in places) for (date in p.dates) {
            val sc = scene(p, date, rim)
            for ((level, r) in radii(s[0])) {
                val g = SkyGeometry(sc, s[0], s[1], s[2], s[3], r)
                if (!g.wave) continue
                cases++
                val where = "${p.name} $date w=${s[0].toInt()} arch=${((s[1] - s[2]) / d).toInt()}dp rim=${rim != null} $level"
                val line = drawn(sc, g)
                val cached = SkyGeometry.of(sc, s[0], s[1], s[2], s[3], r)
                var t = g.edgeStart
                while (t <= g.edgeEnd) {
                    val x = g.x(t); val y = g.y(sc.elevationAt(t), t)
                    val o = off(line, x, y); worst = maxOf(worst, o)
                    check(o <= 0.5f) { "$where: at ${"%.4f".format(t)} the path's point is ${"%.2f".format(o)} px off the drawn line" }
                    val od = off(line, g.discX(t, r), g.discY(t, r))
                    check(od <= 0.5f) { "$where: at ${"%.4f".format(t)} the disc is ${"%.2f".format(od)} px off the drawn line" }
                    check(abs(cached.y(sc.elevationAt(t), t) - y) < 1e-3f) { "$where: the cached geometry differs at ${"%.4f".format(t)}" }
                    // Dragged: the finger at the Sun's x of this moment; the disc where it is then put.
                    val ff = g.fractionAt(g.dragX(t))
                    val og = off(line, g.discX(ff, r), g.discY(ff, r))
                    check(og <= 0.5f) { "$where: dragged at ${"%.4f".format(t)} the disc is ${"%.2f".format(og)} px off the drawn line" }
                    t += 30 * sec
                }
                for ((pr, at) in sc.events) {
                    val f = sc.path.fraction(at)
                    if (f < g.edgeStart || f > g.edgeEnd) continue
                    val mk = prayerMark(sc, g, f)
                    val om = off(line, mk.x, mk.y)
                    check(om <= 0.5f) { "$where: $pr's mark is ${"%.2f".format(om)} px off the drawn line" }
                }
            }
        }
        println("SunOneCurveTest: $cases cases, the path's point at most ${"%.3f".format(worst)} px off the drawn line")
        assertTrue(failures.take(40).joinToString("\n"), failures.isEmpty())
        assertTrue("$cases cases", cases >= 600)
    }

    /** A design sheet's old wave never reaches the app's geometry through the cache, nor the other way. */
    @Test fun theCacheKeepsTheSheetsOldWaveApart() {
        val p = places.first(); val sc = scene(p, LocalDate.of(2026, 6, 21), null)
        val s = screens[3]
        val app = SkyGeometry.of(sc, s[0], s[1], s[2], s[3])
        SimpleArch.timeWaveForTests = false
        val sheet = SkyGeometry.of(sc, s[0], s[1], s[2], s[3])
        assertTrue("the old wave's geometry is not the app's", sheet !== app)
        val f = sc.noonFraction - 0.12
        assertTrue("the old wave and the app's curve differ", abs(sheet.y(0.0, f) - app.y(0.0, f)) > 1f)
        SimpleArch.timeWaveForTests = true
        assertTrue("the app's again", SkyGeometry.of(sc, s[0], s[1], s[2], s[3]).let { abs(it.y(0.0, f) - app.y(0.0, f)) < 1e-4f })
    }
}
