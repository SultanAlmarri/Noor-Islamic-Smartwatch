package com.noor.app.ui.today

import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * (0.33) The Sun goes down into the horizon along a straight line at the real Sun's angle, and comes up out of it the same
 * way (the owner, 30 November 2026, of 0.32: "when the sun is rising and setting, there has been an improvement, it is
 * visible, but there's a weird bug where its path seems to be a bit curved just as it rises and sets").
 *
 * 0.32 took the disc straight down from the path ([SunSink.k], (1 − u)²) while it kept moving across at the path's even
 * pace: on a common phone the arch comes down at 23° (Dubai) to 29° (London), and the disc turned from that to a dive of
 * 76° to 82°, a hook at the end of the path. A real Sun goes down along a straight line at about 90° less the latitude
 * (65° in Dubai, 38.5° in London; steeper still near the equator). Since 0.33 the disc leaves the path smoothly, turns in
 * the first part of its sink ([SunSink.TURN]) and goes down into the horizon along one straight line at the real Sun's
 * angle, moving a few pixels across as well as down ([SimpleArch.discX]), to its upper edge on the horizon at the true
 * sunset as before ([SunSinksTest]). The turn is what the stylised arch makes unavoidable (it is far flatter at its ends
 * than the sky), and it is now the real Sun's angle less the path's: in London in December 10° where it was 40°.
 *
 * For every level's disc, over the level horizon and the seen horizons of the dunes and the green hills, on the arch of a
 * common phone (28 dp high) and a tall one, in Dubai, London, Singapore, Sydney (the Sun moving right to left) and Oslo,
 * four dates, setting and rising: from where its turn is done to the moment it is under, the disc's centre stays within
 * half a pixel of one straight line, at the real Sun's angle within a degree (where that is not shallower than the cap,
 * [SunSink.MAX_ACROSS], lets it go: far north in summer it is steeper than the Sun's, never shallower); through the whole
 * sink its direction turns one way only, a little at a time (no corner); it ends under the horizon within two radii of
 * the path's end; and the turn is never larger than 0.32's but where the real Sun is steeper than 0.32's dive.
 */
class SunSetsStraightTest {
    private fun config(place: GeoPoint, zone: String, profile: String) = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
        profileId = profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
        hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

    private class Place(val name: String, val point: GeoPoint, val zone: String, val profile: String)

    private val places = listOf(
        Place("dxb", GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id),
        Place("lon", GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id),
        Place("sin", GeoPoint(1.3521, 103.8198), "Asia/Singapore", Profiles.MWL.id),
        Place("syd", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id),
        Place("osl", GeoPoint(59.9139, 10.7522), "Europe/Oslo", Profiles.MWL.id),
    )

    private fun scene(p: Place, date: LocalDate, rim: FloatArray?): SkyScene {
        val day = config(p.point, p.zone, p.profile).day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, p.point, ZoneId.of(p.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = p.point.latitude, longitude = p.point.longitude, rim = rim)
    }

    /** The sky header (px): width, horizon, arch's top, foot. A 411 dp phone (the arch 28 dp high) and a tall arch. */
    private val screens = listOf(
        floatArrayOf(1080f, 840f, 766.5f, 1039f),
        floatArrayOf(1080f, 888f, 528f, 1128f),
    )

    /**
     * Where 0.32 drew the disc at [f] (for the "before" in the pictures and the check that it was curved): the same sink in
     * time, along (1 − u)² instead of [SunSink.k], worked back from what is drawn now (the share of the sink gone, from
     * [SunSink.k]'s inverse, and the full depth, radius and lead, from the drawn depth over [SunSink.k]).
     */
    private fun oldDiscY(g: SkyGeometry, f: Double, r: Float): Float {
        val y = g.y(0.0, f); val now = g.discY(f, r); val k = g.sinkAt(f)
        if (k <= 0f || k >= 1f) return now
        var lo = 0.0; var hi = 1.0
        repeat(60) { val m = (lo + hi) / 2; if (SunSink.k(1 - m) < k) lo = m else hi = m }
        val v = (lo + hi) / 2
        return y + (now - y) / k * (v * v).toFloat()
    }

    /** The greatest distance (px) of [pts] (x, y) from the line through the first and the last. */
    private fun offLine(pts: List<DoubleArray>): Double {
        val a = pts.first(); val b = pts.last()
        val len = hypot(b[0] - a[0], b[1] - a[1])
        var off = 0.0
        for (q in pts) off = maxOf(off, abs((b[0] - a[0]) * (q[1] - a[1]) - (b[1] - a[1]) * (q[0] - a[0])) / len)
        return off
    }

    /** The real Sun's angle to the horizon (degrees) as it crosses it at [f], from the engine's exact positions. */
    private fun realAngle(sc: SkyScene, f: Double): Double {
        val t0 = sc.instantAt(f - 1.0 / 1440); val t1 = sc.instantAt(f + 1.0 / 1440)
        val dEl = sc.path.elevationAt(t1) - sc.path.elevationAt(t0)
        var dAz = sc.path.azimuthAt(t1) - sc.path.azimuthAt(t0)
        if (dAz > 180) dAz -= 360.0; if (dAz < -180) dAz += 360.0
        return Math.toDegrees(kotlin.math.atan2(abs(dEl), abs(dAz) * kotlin.math.cos(Math.toRadians(sc.path.elevationAt(sc.instantAt(f))))))
    }

    /** The direction (degrees from the horizontal, 0..90) of the step from [a] to [b] (x, y). */
    private fun angleOf(a: DoubleArray, b: DoubleArray) = atan2(abs(b[1] - a[1]), abs(b[0] - a[0])) * 180 / PI

    @Test fun theSunGoesDownAlongAStraightLine() {
        val d = 2.625f
        var cases = 0; var atAngle = 0
        var worst = 0.0
        val report = StringBuilder()
        for (s in screens)
        for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH, HorizonRim.MEADOW_HIGH))
        for (p in places)
        for (date in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 21))) {
            val sc = scene(p, date, rim)
            val g = SkyGeometry(sc, s[0], s[1], s[2], s[3])
            for (r in listOf(0.0135f * SunLift.FOCAL * s[0], 7f * d, 8.5f * d)) for (evening in listOf(true, false)) {
                val at = sc.events.firstOrNull { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }?.second ?: continue
                val f0 = sc.path.fraction(at)
                if (g.horizonUnder(f0) == null) continue
                val where = "${p.name} $date arch ${((s[1] - s[2]) / d).toInt()} dp rim=${rim != null} r=$r ${if (evening) "setting" else "rising"}"
                // The whole sink, every second, from where the disc is on the path towards the horizon (towards Maghrib in
                // the evening; in the morning back in time from an hour after Shuruq: the same line, followed downwards).
                val step = 1.0 / 86400
                val pts = ArrayList<DoubleArray>()      // x, y, sink, 0.32's x and y, the fraction of the day
                var k = -60 * 60
                while (k <= 0) {
                    val f = if (evening) f0 + k * step else f0 - k * step
                    val sink = g.sinkAt(f)
                    if (sink > 0f && sink < 1f) pts += doubleArrayOf(g.discX(f, r).toDouble(), g.discY(f, r).toDouble(), sink.toDouble(),
                        g.x(f).toDouble(), oldDiscY(g, f, r).toDouble(), f)
                    k++
                }
                assertTrue("$where: the sink is sampled (${pts.size})", pts.size >= 40)
                // 1. From the end of its turn to the moment it is under: one straight line.
                val line = pts.filter { it[2] >= SunSink.STRAIGHT_FROM }
                assertTrue("$where: a straight part (${line.size})", line.size >= 20)
                val a = line.first(); val b = line.last()
                val len = hypot(b[0] - a[0], b[1] - a[1])
                val off = offLine(line)
                worst = maxOf(worst, off)
                assertTrue("$where: within half a pixel of one line ($off px off it, over ${"%.1f".format(len)} px)", off <= 0.5)
                // Down into the horizon along it (rising: up out of it, followed back in time), the way the Sun goes across.
                assertTrue("$where: into the horizon", b[1] > a[1])
                // 2. At the real Sun's angle (within a degree), or where the cap holds it, steeper (never shallower).
                val real = realAngle(sc, b[5])
                val drawn = angleOf(a, b)
                val pathAngle = angleOf(doubleArrayOf(pts.first()[3], g.y(0.0, pts.first()[5]).toDouble()), doubleArrayOf(pts.last()[3], g.y(0.0, pts.last()[5]).toDouble()))
                val old = angleOf(doubleArrayOf(line.first()[3], line.first()[4]), doubleArrayOf(line.last()[3], line.last()[4]))
                if (abs(drawn - real) <= 1.0) atAngle++
                else assertTrue("$where: at ${"%.1f".format(drawn)}°, the real Sun's ${"%.1f".format(real)}°", drawn > real && drawn <= old + 0.5)
                // The turn from the path's direction is never larger than 0.32's (but in the tropics, where the real Sun
                // goes down steeper than 0.32's dive: there it follows the Sun).
                if (real <= old) assertTrue("$where: a turn of ${"%.1f".format(drawn - pathAngle)}° (0.32: ${"%.1f".format(old - pathAngle)}°)", abs(drawn - pathAngle) <= abs(old - pathAngle) + 0.5)
                // It goes under close to the path's end: within two radii across of where the path is then.
                assertTrue("$where: ${b[0] - b[3]} px across from the path", abs(b[0] - b[3]) <= 2 * r)
                if (r == 7f * d && rim == null) report.append("$where: path ${"%.1f".format(pathAngle)}°, 0.32 ${"%.1f".format(old)}°, now ${"%.1f".format(drawn)}°, real ${"%.1f".format(real)}°, across ${"%.1f".format(b[0] - b[3])} px\n")
                // 3. Through the whole sink its direction turns one way only, never more than 5° between samples a
                // hundredth of the sink apart (its turn is spread over 40 hundredths: a corner would take it at once).
                val n = pts.size
                val pick = (0..100).map { pts[(it * (n - 1)) / 100] }.distinct()
                val angles = ArrayList<Pair<Double, Double>>()   // (share of the sink, direction in degrees)
                for (i in 1 until pick.size) {
                    val dx = pick[i][0] - pick[i - 1][0]; val dy = pick[i][1] - pick[i - 1][1]
                    if (hypot(dx, dy) < 1e-6) continue
                    angles += pick[i][2] to atan2(dy, abs(dx)) * 180 / PI
                }
                val way = kotlin.math.sign(angles.last().second - angles.first().second)
                for (i in 1 until angles.size) {
                    val dA = angles[i].second - angles[i - 1].second
                    assertTrue("$where: a corner of ${"%.2f".format(dA)}° at ${"%.2f".format(angles[i].first)}", abs(dA) <= 5.0)
                    // (A tenth of a degree for the float rounding of steps a fraction of a pixel long.)
                    assertTrue("$where: it turns back (${"%.3f".format(dA)}° at ${"%.2f".format(angles[i].first)})", dA * way >= -0.1)
                }
                cases++
            }
        }
        val out = listOf(File("build"), File("app/build")).first { it.isDirectory }
        File(out, "sun_straight.txt").writeText(report.toString())
        println("SunSetsStraightTest: $cases cases, $atAngle at the real Sun's angle, the worst ${"%.3f".format(worst)} px off the line")
        assertTrue("$cases cases", cases >= 600)
        assertTrue("most at the real Sun's angle ($atAngle of $cases)", atAngle >= cases * 3 / 4)
    }

    /**
     * Pictures of it (build/design/sun_straight_*.png; software drawings of the geometry, not of a screen): the horizon,
     * the path, and the disc every half minute from 25 minutes before the true sunset to 3 after (in the morning the other
     * way), four times larger, in Dubai and London, on the 28 dp arch, the medium graphics' disc.
     */
    @Test fun pictures() {
        val out = listOf(File("build/design"), File("app/build/design")).first { it.parentFile.isDirectory }.also { it.mkdirs() }
        val d = 2.625f
        val s = screens[0]
        for (p in places.take(2)) for (evening in listOf(true, false)) {
            val date = LocalDate.of(2026, if (p.name == "dxb") 11 else 12, if (p.name == "dxb") 29 else 21)
            val sc = scene(p, date, null)
            val g = SkyGeometry(sc, s[0], s[1], s[2], s[3])
            val r = 7.5f * d
            val f0 = sc.path.fraction(sc.events.first { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }.second)
            val minute = 1.0 / 1440
            val cx = g.x(f0); val cy = s[1]
            val scale = 4f; val wImg = 720; val hImg = 480
            fun px(x: Float) = (wImg / 2 + (x - cx) * scale).toDouble()
            fun py(y: Float) = (hImg * 0.55 + (y - cy) * scale)
            val img = BufferedImage(wImg, hImg, BufferedImage.TYPE_INT_RGB)
            val gr = img.createGraphics()
            gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            gr.color = Color(18, 30, 52); gr.fillRect(0, 0, wImg, hImg)
            gr.color = Color(40, 46, 40); gr.fillRect(0, py(cy).toInt(), wImg, hImg)
            gr.color = Color(200, 200, 200); gr.stroke = BasicStroke(1.5f)
            gr.draw(Line2D.Double(0.0, py(cy), wImg.toDouble(), py(cy)))
            // The path, dashed white.
            gr.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, floatArrayOf(6f, 6f), 0f)
            var f = f0 - 90 * minute
            while (f < f0 + 30 * minute) { val f2 = f + minute / 4
                gr.draw(Line2D.Double(px(g.x(f)), py(g.y(0.0, f)), px(g.x(f2)), py(g.y(0.0, f2)))); f = f2 }
            // The disc every half minute; its centre's track in gold.
            gr.stroke = BasicStroke(1f)
            for (i in -50..6) {
                val t = f0 + (if (evening) i else -i) * minute / 2
                val x = px(g.discX(t, r)); val y = py(g.discY(t, r)); val rr = (r * scale).toDouble()
                gr.color = Color(255, 210, 120, 70)
                gr.draw(Ellipse2D.Double(x - rr, y - rr, 2 * rr, 2 * rr))
            }
            // 0.32's centre in red, this one's in gold.
            gr.color = Color(235, 80, 80)
            for (i in -500..60) {
                val t = f0 + (if (evening) i else -i) * minute / 20; val t2 = f0 + (if (evening) i + 1 else -i - 1) * minute / 20
                gr.draw(Line2D.Double(px(g.x(t)), py(oldDiscY(g, t, r)), px(g.x(t2)), py(oldDiscY(g, t2, r))))
            }
            gr.color = Color(255, 196, 64)
            for (i in -500..60) {
                val t = f0 + (if (evening) i else -i) * minute / 20; val t2 = f0 + (if (evening) i + 1 else -i - 1) * minute / 20
                gr.draw(Line2D.Double(px(g.discX(t, r)), py(g.discY(t, r)), px(g.discX(t2, r)), py(g.discY(t2, r))))
            }
            gr.dispose()
            ImageIO.write(img, "png", File(out, "sun_straight_${p.name}_${if (evening) "set" else "rise"}.png"))
        }
        assertEquals(true, File(out, "sun_straight_dxb_set.png").isFile)
    }
}
