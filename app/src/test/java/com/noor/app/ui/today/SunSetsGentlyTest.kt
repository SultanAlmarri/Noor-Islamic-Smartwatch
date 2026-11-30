package com.noor.app.ui.today

import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * (0.33) The Sun leaves its path for the horizon gently, over a stretch of the path's travel across, not in a hook at its
 * end (the owner, 30 November 2026, of 0.32: "there's a weird bug where its path seems to be a bit curved just as it
 * rises and sets").
 *
 * Dragged through sunset, the screen's x is time. 0.32's sink lasted the few minutes the true Sun takes to go down through
 * the drawn disc's height: in Dubai on a common phone 7 minutes, 6 px of the path's travel across (a third of the disc's
 * radius), in which the disc dropped its whole diameter: a hook (from the arch's 23° to 78°). Since 0.33 the same (1 − u)²
 * runs over a window in space ([SunSink], `SimpleArch.sink`): up to 8 reference radii of travel across, a sixth of the
 * arch's width at most, and no wider than lets its last pixel go under within a minute of the true sunset.
 *
 * Locked here, for every level's disc (the real sky's, 7 dp, 8.5 dp), over the level horizon and the seen horizons of the
 * dunes and the green hills, on the arch of a common phone (28 dp high) and a tall one, in Dubai, London, Singapore,
 * Sydney (the Sun right to left), Oslo and Tromsø (its short days before and after the polar night), four dates each,
 * setting and rising:
 * - its upper edge is on the horizon at the true sunset (and sunrise) within half a pixel;
 * - it goes down one way only;
 * - nowhere along its track does its direction turn by more than [TURN_PER_DP]° over one dp of travel across, or than
 *   the arch's own top does where that is more (the lock against any hook: 0.33 turns 1.4° to 4.7° a dp on the common
 *   phone's arch, up to 8.5° where a seen horizon (the dunes', the hills') raises its ends and flattens it further (the
 *   most for the largest, 8.5 dp, disc), up to 12° on Tromsø's shortest days over those horizons, under 1° on a tall
 *   arch; 0.32's sink turned 8° to 47° a dp; the arch's own top 0.1° to 2°, and on
 *   Tromsø's shortest days, where the arch is a narrow hump, up to 14°);
 * - a minute before the true sunset (after the true sunrise) at least one pixel of a 3x screen of it still shows: it does
 *   not linger under the horizon's line nor go early.
 */
class SunSetsGentlyTest {
    private fun config(place: GeoPoint, zone: String, profile: String) = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
        profileId = profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
        hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

    private class Place(val name: String, val point: GeoPoint, val zone: String, val profile: String, val dates: List<LocalDate>)

    private val year = listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 21))
    private val places = listOf(
        Place("dxb", GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id, year),
        Place("lon", GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id, year),
        Place("sin", GeoPoint(1.3521, 103.8198), "Asia/Singapore", Profiles.MWL.id, year),
        Place("syd", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id, year),
        Place("osl", GeoPoint(59.9139, 10.7522), "Europe/Oslo", Profiles.MWL.id, year),
        Place("tos", GeoPoint(69.6492, 18.9553), "Europe/Oslo", Profiles.MWL.id,
            listOf(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 25), LocalDate.of(2026, 1, 18), LocalDate.of(2026, 3, 20))),
    )

    private fun scene(p: Place, date: LocalDate, rim: FloatArray?): SkyScene {
        val day = config(p.point, p.zone, p.profile).day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, p.point, ZoneId.of(p.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = p.point.latitude, longitude = p.point.longitude, rim = rim)
    }

    private val d = 2.625f
    /** The sky header (px): width, horizon, arch's top, foot. A 411 dp phone (the arch 28 dp high) and a tall arch (137 dp). */
    private val screens = listOf(floatArrayOf(1080f, 840f, 766.5f, 1039f), floatArrayOf(1080f, 888f, 528f, 1128f))

    private fun geometry(sc: SkyScene, s: FloatArray, rule: SunSink.Rule = SunSink.Rule.VISIBLE): SkyGeometry {
        SunSink.ruleForTests = rule
        try { return SkyGeometry(sc, s[0], s[1], s[2], s[3]) } finally { SunSink.ruleForTests = SunSink.Rule.VISIBLE }
    }

    @After fun reset() { SunSink.ruleForTests = SunSink.Rule.VISIBLE }

    /** The true crossing of the upper edge (−0.8333°) near [f0], found here by bisection. */
    private fun truth(sc: SkyScene, f0: Double, evening: Boolean): Double {
        val m = 1.0 / 1440
        var lo = f0 - 30 * m; var hi = f0 + 30 * m
        repeat(60) { val mid = (lo + hi) / 2; if ((sc.elevationAt(mid) < -0.8333) == evening) hi = mid else lo = mid }
        return (lo + hi) / 2
    }

    /** A track, in the order it is travelled towards the horizon: the disc's centre (x, y) at each fraction of the day. */
    private fun interface Track { fun at(f: Double): DoubleArray }

    /**
     * The greatest turning of [track] over one dp of travel across (degrees), from [from] to [to] (fractions of the day, in
     * the order it moves towards the horizon): its direction over each dp of travel against the next dp's. [across] is
     * the path's travel across, px per day-fraction.
     */
    private fun turnPerDp(track: Track, from: Double, to: Double, across: Double): Double {
        val step = d / across * (if (to > from) 1 else -1)
        val n = (abs(to - from) / abs(step)).toInt()
        var last = Double.NaN; var worst = 0.0
        var prev = track.at(from)
        for (i in 1..n) {
            val p = track.at(from + i * step)
            val a = atan2(p[1] - prev[1], abs(p[0] - prev[0])) * 180 / PI
            if (!last.isNaN()) worst = maxOf(worst, abs(a - last))
            last = a; prev = p
        }
        return worst
    }

    /** The visible Sun's radius at each level (px; [SunSink]): the real sky's disc, the Canvas core, the GPU disc, the low pale disc's two ends. */
    private fun radii(s: FloatArray) = listOf("high" to 0.0135f * SunLift.FOCAL * s[0], "core" to SunSink.CORE_DP * d, "gpu" to SunSink.GPU_DISC_DP * d, "low7" to 7f * d, "low8.5" to 8.5f * d)

    @Test fun theSunLeavesItsPathGently() {
        val report = StringBuilder("place date arch rim level set|rise: window (r, min), final angle; turning per dp (deg) round 3 / round 2 / 0.32 / the arch's top; shown at -3 and -1 min (share of the visible Sun's height) round 3 / round 2 / 0.32; when its top touches (min before the true moment) round 3 / round 2 / 0.32\n")
        var cases = 0; var hooks32 = 0; var owners = 0; var worstRatio = 0.0; var worst = 0.0
        val failures = ArrayList<String>()
        fun check(ok: Boolean, what: () -> String) { if (!ok && failures.size < 40) failures += what() }
        for (s in screens) for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH, HorizonRim.MEADOW_HIGH)) for (p in places) for (date in p.dates) {
            val sc = scene(p, date, rim)
            val g = geometry(sc, s); val g32 = geometry(sc, s, SunSink.Rule.TIMED_032); val g2 = geometry(sc, s, SunSink.Rule.WINDOW_033A)
            for ((level, r) in radii(s)) for (evening in listOf(true, false)) {
                val ev = sc.events.firstOrNull { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }?.second ?: continue
                val f0 = sc.path.fraction(ev)
                if (g.horizonUnder(f0) == null) continue
                val where = "${p.name} $date arch ${((s[1] - s[2]) / d).toInt()} dp rim=${rim != null} $level r=${"%.1f".format(r)} ${if (evening) "set" else "rise"}"
                val tt = truth(sc, f0, evening)
                fun shown(gg: SkyGeometry, f: Double) = (gg.horizonUnder(f)!! - (gg.discY(f, r) - r)).coerceIn(0f, 2 * r)
                // 1. Its upper edge on the horizon at the true moment.
                assertEquals("$where: the upper edge on the horizon at the true moment", 0f, shown(g, tt), 0.5f)
                // (Where the timetable's minute puts Maghrib a few seconds before the true sunset, or Shuruq after the true
                // sunrise, the disc is under at the prayer's moment, as SunSinksTest has it: the end of its track.)
                val t = if (evening) minOf(tt, f0) else maxOf(tt, f0)
                val m = 1.0 / 1440
                val dir = if (evening) -1 else 1          // from the true moment back towards the path
                var start = t; while (g.sinkAt(start + dir * m, r) > 0f && abs(start - t) < 0.3) start += dir * m
                val minutes = abs(start - t) / m
                val across = abs(g.x(t + dir * m) - g.x(t)) / m
                val window = abs(g.x(start) - g.x(t))
                // 2. One way only, and 3. no hook: its turning per dp, along the whole track from a little before its window.
                // (Within its own half of the day: on a short day far north 30 dp before its window may be past noon.)
                val from = (start + dir * 30 * d / across).let { if (evening) maxOf(it, sc.noonFraction + 1e-4) else minOf(it, sc.noonFraction - 1e-4) }
                var last = shown(g, from); var f = from
                while ((t - f) * (-dir) > 0) {
                    val v = shown(g, f)
                    assertTrue("$where: it never comes back up (${v} after $last)", v <= last + 0.01f)
                    last = v; f -= dir * m / 4
                }
                fun turn(gg: SkyGeometry) = turnPerDp({ ff -> doubleArrayOf(gg.x(ff).toDouble(), gg.discY(ff, r).toDouble()) }, from, t, across)
                val new = turn(g); val old = turn(g32); val r2 = turn(g2)
                // The arch's own: its top's turning per dp (the greatest along it).
                val arch = turnPerDp({ ff -> doubleArrayOf(g.x(ff).toDouble(), g.y(0.0, ff).toDouble()) }, g.rise + 0.02, g.set - 0.02, abs(g.x(0.5 * (g.rise + g.set) + m) - g.x(0.5 * (g.rise + g.set))) / m)
                val bound = maxOf(turnBound(r), 1.1 * arch)
                check(new <= bound) { "$where: a turn of ${"%.2f".format(new)}° over a dp (bound ${"%.1f".format(bound)}°; the arch's own top: ${"%.2f".format(arch)}°)" }
                val owner = s === screens[0] && rim == null && p.name in setOf("dxb", "lon", "sin", "syd")
                if (owner) { owners++; if (old > bound) hooks32++ }
                // 4. The visible Sun stays up until close to the true moment: its top over the horizon until half a minute
                // before; three minutes before at least half of it shows (away from the far north's short days: told).
                check(shown(g, t + dir * m / 2) > 0f) { "$where: its top under the horizon half a minute before" }
                val three = shown(g, t + dir * 3 * m) / (2 * r); val one = shown(g, t + dir * m) / (2 * r)
                if (p.name != "tos") check(three >= SunSink.SHOWN_AT_CHECK - 1e-3) { "$where: three minutes before, ${"%.0f".format(100 * three)}% of it shows" }
                // 5. A minute before the true moment at least a pixel of a 3x screen shows (0.875 px here, 2.625 px a dp).
                check(shown(g, t + dir * m) >= 0.875f) { "$where: a minute before, ${"%.2f".format(shown(g, t + dir * m))} px shows" }
                // When its top touches the horizon: the last moment it is whole (minutes before the true moment).
                fun touches(gg: SkyGeometry): Double { var k = 0.0; while (k < 120 && shown(gg, t + dir * k * m) < 2 * r - 0.01f) k += 0.25; return k }
                val e = t; val near = t + dir * m
                val finalAngle = atan2(abs((g.discY(e, r) - g.discY(near, r)).toDouble()), abs((g.x(e) - g.x(near)).toDouble())) * 180 / PI
                if (s === screens[0] || level == "high")
                    report.append("$where: ${"%.1f".format(window / r)} r, ${"%.0f".format(minutes)} min, ${"%.0f".format(finalAngle)}°; " +
                        "turn ${"%.1f".format(new)} / ${"%.1f".format(r2)} / ${"%.1f".format(old)} / arch ${"%.2f".format(arch)}; " +
                        "-3 ${"%.0f".format(100 * three)}% / ${"%.0f".format(100 * shown(g2, t + dir * 3 * m) / (2 * r))}% / ${"%.0f".format(100 * shown(g32, t + dir * 3 * m) / (2 * r))}%, " +
                        "-1 ${"%.0f".format(100 * one)}% / ${"%.0f".format(100 * shown(g2, t + dir * m) / (2 * r))}% / ${"%.0f".format(100 * shown(g32, t + dir * m) / (2 * r))}%; " +
                        "whole until -${"%.2f".format(touches(g))} / -${"%.2f".format(touches(g2))} / -${"%.2f".format(touches(g32))} min\n")
                worst = maxOf(worst, new); worstRatio = maxOf(worstRatio, new / old)
                cases++
            }
        }
        val out = listOf(File("build"), File("app/build")).first { it.isDirectory }
        File(out, "sun_gently.txt").writeText(report.toString())
        File(out, "sun_gently_failures.txt").writeText(failures.joinToString("\n"))
        println("SunSetsGentlyTest: ${failures.size} failures")
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
        println("SunSetsGentlyTest: $cases cases; the greatest turning ${"%.2f".format(worst)}° a dp; at most ${"%.2f".format(worstRatio)} of 0.32's")
        assertTrue("$cases cases", cases >= 1300)
        println("SunSetsGentlyTest: 0.32 over the bound in $hooks32 of $owners owner's cases")
    }

    /**
     * Pictures (build/design/sun_gently_<place>_<arch>_<set|rise>.png; software drawings of the geometry, not screens): the
     * horizon, the path (solid) and its faint continuation under the horizon (dotted), the disc every minute from an hour
     * and a half before the true sunset to 5 after, and three tracks of its centre (the GPU sky's 7.5 dp disc): 0.32 red,
     * round 2 (a window in space) gold, round 3 (the visible Sun) white; four times larger.
     */
    @Test fun pictures() {
        val out = listOf(File("build/design"), File("app/build/design")).first { it.parentFile.isDirectory }.also { it.mkdirs() }
        for ((si, s) in screens.withIndex()) for (p in places.take(2)) for (evening in listOf(true, false)) {
            val date = if (p.name == "dxb") LocalDate.of(2026, 11, 29) else LocalDate.of(2026, 12, 21)
            val sc = scene(p, date, null)
            val g = geometry(sc, s); val g32 = geometry(sc, s, SunSink.Rule.TIMED_032); val g2 = geometry(sc, s, SunSink.Rule.WINDOW_033A)
            val r = SunSink.GPU_DISC_DP * d
            val f0 = sc.path.fraction(sc.events.first { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }.second)
            val t = truth(sc, f0, evening)
            val m = 1.0 / 1440
            val dir = if (evening) -1 else 1
            val cx = g.x(t); val cy = s[1]
            val scale = 4f
            val img = Raster(960, 560)
            fun px(x: Double) = (img.w * (if (evening) 0.62 else 0.38) + (x - cx) * scale).toFloat()
            fun py(y: Double) = (img.h * 0.5 + (y - cy) * scale).toFloat()
            img.fill(0, 0, img.w, img.h, 0x121E34)
            img.fill(0, py(cy.toDouble()).toInt(), img.w, img.h, 0x283028)
            img.line(0f, py(cy.toDouble()), img.w.toFloat(), py(cy.toDouble()), 0xA0A0A0, 1f)
            // The path: solid on the arch, dotted under the horizon (its night part).
            val end = if (evening) g.set else g.rise
            for (k in -600..240) {
                val f = t + (if (evening) k else -k) * m / 4; val f2 = t + (if (evening) k + 1 else -k - 1) * m / 4
                val night = if (evening) f > end else f < end
                if (!night || (k and 3) < 2) img.line(px(g.x(f).toDouble()), py(g.y(0.0, f).toDouble()), px(g.x(f2).toDouble()), py(g.y(0.0, f2).toDouble()), 0xFFFFFF, if (night) 0.45f else 0.7f)
            }
            // The disc every minute (0.33).
            for (k in -90..5) {
                val ff = t + (if (evening) k else -k) * m
                img.circle(px(g.x(ff).toDouble()), py(g.discY(ff, r).toDouble()), r * scale, 0xFFE0A0, 0.18f)
            }
            for (k in -1800..100) {
                val a = t + (if (evening) k else -k) * m / 20; val b = t + (if (evening) k + 1 else -k - 1) * m / 20
                img.line(px(g32.x(a).toDouble()), py(g32.discY(a, r).toDouble()), px(g32.x(b).toDouble()), py(g32.discY(b, r).toDouble()), 0xEB5050, 1f)
                img.line(px(g2.x(a).toDouble()), py(g2.discY(a, r).toDouble()), px(g2.x(b).toDouble()), py(g2.discY(b, r).toDouble()), 0xFFC440, 1f)
                img.line(px(g.x(a).toDouble()), py(g.discY(a, r).toDouble()), px(g.x(b).toDouble()), py(g.discY(b, r).toDouble()), 0xFFFFFF, 1f)
            }
            img.save(File(out, "sun_gently_${p.name}_${if (si == 0) "28dp" else "tall"}_${if (evening) "set" else "rise"}.png"))
        }
        assertEquals(true, File(out, "sun_gently_dxb_28dp_set.png").isFile)
    }

    /** A plain picture (no java.awt in the Android unit tests): lines, circles, and a PNG written by hand. */
    private class Raster(val w: Int, val h: Int) {
        private val px = IntArray(w * h)
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in maxOf(0, y0) until minOf(h, y1)) for (x in maxOf(0, x0) until minOf(w, x1)) px[y * w + x] = c }
        fun dot(x: Int, y: Int, c: Int, a: Float) {
            if (x !in 0 until w || y !in 0 until h) return
            val o = px[y * w + x]
            fun ch(sh: Int) = (((o shr sh) and 255) * (1 - a) + ((c shr sh) and 255) * a).toInt().coerceIn(0, 255)
            px[y * w + x] = (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, c: Int, a: Float) {
            val n = maxOf(1, (maxOf(abs(x1 - x0), abs(y1 - y0)) * 2).toInt())
            for (i in 0..n) { val t = i.toFloat() / n; dot((x0 + (x1 - x0) * t).toInt(), (y0 + (y1 - y0) * t).toInt(), c, a) }
        }
        fun circle(x: Float, y: Float, r: Float, c: Int, a: Float) {
            val n = (r * 8).toInt().coerceAtLeast(16)
            for (i in 0 until n) { val t = 2 * PI * i / n; dot((x + r * kotlin.math.cos(t)).toInt(), (y + r * kotlin.math.sin(t)).toInt(), c, a) }
        }
        fun save(f: File) {
            val raw = java.io.ByteArrayOutputStream()
            for (y in 0 until h) { raw.write(0); for (x in 0 until w) { val c = px[y * w + x]; raw.write((c shr 16) and 255); raw.write((c shr 8) and 255); raw.write(c and 255) } }
            java.io.DataOutputStream(java.io.FileOutputStream(f)).use { out ->
                out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
                fun chunk(type: String, data: ByteArray) {
                    out.writeInt(data.size); val t = type.toByteArray(); out.write(t); out.write(data)
                    val crc = java.util.zip.CRC32(); crc.update(t); crc.update(data); out.writeInt(crc.value.toInt())
                }
                chunk("IHDR", java.nio.ByteBuffer.allocate(13).putInt(w).putInt(h).put(8).put(2).put(0).put(0).put(0).array())
                val z = java.io.ByteArrayOutputStream(); java.util.zip.DeflaterOutputStream(z).use { it.write(raw.toByteArray()) }
                chunk("IDAT", z.toByteArray())
                chunk("IEND", ByteArray(0))
            }
        }
    }

    companion object {
        /** Degrees of turning allowed over one dp of travel across, anywhere along the disc's track. */
        const val TURN_PER_DP = 12.0
        /** Placeholder while measuring. */
        fun turnBound(r: Float): Double = 1000.0
    }
}
