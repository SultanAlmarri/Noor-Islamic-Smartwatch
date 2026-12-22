package com.noor.app.ui.today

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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (16 December 2026) The home screen's Sun at sunrise and sunset, on a day of the wave. The owner, that morning, watching
 * the sunrise in the app: "the sun is just very fast and it sets extremely quickly and it doesn't follow the correct
 * path. It looks horrible. It looks like it disappears immediately."
 *
 * 0.36 drew the point Sun's path (its centre on the horizon at the true sunset) and, so that the disc's upper edge would
 * meet the horizon then, ran the disc on ahead along that path by as long as the path takes to go a radius under the
 * horizon, all in the last 4 minutes: in Dubai on a common phone 45 minutes of path in 4 (up to 19 times its pace, 37 px
 * off its own trail; at sunrise the same backwards). Since 16 December each level's path is its own disc's centre's
 * ([SimpleArch.waveY]); locked here, for every level's disc, on three phones' arches, over the level horizon and the
 * seen horizons of the dunes and the green hills, in Dubai (today and through the year), London, Singapore, Sydney (the
 * Sun right to left) and Oslo:
 * 1. the disc is the path's own point at every moment of the day (the trail's head, the marks' geometry, the drag's axis);
 * 2. its upper edge is on the horizon at the true sunrise and sunset (half a pixel), shows from 20 s after the true
 *    sunrise and until 20 s before the true sunset, and is under 20 s outside them;
 * 3. the horizon covers it gradually: what shows only grows from the true sunrise to noon and only shrinks from noon to
 *    the true sunset;
 * 4. no backward motion: across always the way the Sun goes, and up all morning, down all afternoon;
 * 5. its speed on screen is the path's own formula's (across: the day evenly over the width; up: the wave in time,
 *    worked out on its own from the true sunrise and sunset, [TimeWaveSpec]; until 22 December 2026 its apparent height
 *    at [SkyGeometry.kSun] px a degree, bent at its foot), within 10 % from the horizon to 10° over it (the Sun's height
 *    from the prayer engine's exact elevations, not the drawn samples), never more than that anywhere in the day, and
 *    smooth (one 10 s step's speed within 10 % of the next's);
 * 6. dragged, the disc stays under the finger's axis and on the path, with no jump;
 * and that 0.36's rule breaks 5 by more than five times in Dubai today (the lock bites).
 */
class SunRiseSetSmoothTest {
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
    /**
     * Width, horizon, arch's top, foot (px): a 411 dp phone's 82 dp arch, a tall 137 dp arch, a 360 dp phone's 68 dp arch.
     * (Until 22 December 2026 both phones' arches were 28 dp, the header of then: room C raised its words 16 dp and lowered
     * its horizon 18, TodayScreen's HeroTuning; the design sheets measured 82 and 67.7 dp with a 48 dp status bar.)
     */
    private val screens = listOf(floatArrayOf(1080f, 887.25f, 672f, 1039f), floatArrayOf(1080f, 888f, 528f, 1128f), floatArrayOf(945f, 807.25f, 629.5f, 950f))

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

    @After fun reset() { SunSink.ruleForTests = SunSink.Rule.CENTRE }

    /** The true crossing of the upper edge (−0.8333°) on [evening]'s half of the day, by bisection on the drawn samples. */
    private fun truth(sc: SkyScene, evening: Boolean): Double {
        var lo = if (evening) sc.noonFraction else 0.0; var hi = if (evening) 1.0 else sc.noonFraction
        repeat(60) { val mid = (lo + hi) / 2; if ((sc.elevationAt(mid) < -0.8333) == evening) hi = mid else lo = mid }
        return (lo + hi) / 2
    }

    /** The Sun's apparent height from the prayer engine itself (exact, not the drawn samples) at [f] of the day. */
    private fun trueApp(sc: SkyScene, f: Double): Double = SkyGeometry.apparent(sc.path.elevationAt(sc.instantAt(f)))

    /**
     * The path's own height at [t] for a disc of radius [r] (the y of its centre), by the formula ([TimeWaveSpec]; until
     * 22 December 2026 the disc's height over its place for the Sun's apparent height, `g.sunLiftPx(a)`, and under the
     * horizon its slope there, `g.kSun · a`).
     */
    private fun lift(g: SkyGeometry, sc: SkyScene, t: Double, r: Float, arcTop: Float): Double = TimeWaveSpec.y(g, sc, t, r, arcTop).toDouble()
    private fun shown(g: SkyGeometry, f: Double, r: Float): Float = SunSink.seen(g.discY(f, r), g.horizonUnder(f)!!, r)

    @Test fun theSunRisesAndSetsAtTheRealSunsPace() {
        val failures = ArrayList<String>()
        fun check(ok: Boolean, what: () -> String) { if (!ok && failures.size < 300) failures += what() }
        val report = StringBuilder("case: k (px/deg); worst speed ratio near the horizon (drawn/true); worst step ratio; minutes from the disc touching the horizon to under (set)\n")
        var cases = 0
        val sec = 1.0 / 86400
        for (s in screens) for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH, HorizonRim.MEADOW_HIGH)) for (p in places) for (date in p.dates) {
            val sc = scene(p, date, rim)
            for ((level, r) in radii(s[0])) {
                val g = SkyGeometry(sc, s[0], s[1], s[2], s[3], r)
                if (!g.wave) continue
                cases++
                val where = "${p.name} $date w=${s[0].toInt()} arch=${((s[1] - s[2]) / d).toInt()}dp rim=${rim != null} $level r=${"%.1f".format(r)}"
                val k = g.kSun
                // 1. On its path at every moment, the whole day (every 30 s).
                var f = g.edgeStart
                while (f <= g.edgeEnd) {
                    check(abs(g.discX(f, r) - g.x(f)) < 1e-3f && abs(g.discY(f, r) - g.y(0.0, f)) < 1e-3f) {
                        "$where: off its path at ${"%.4f".format(f)} by (${g.discX(f, r) - g.x(f)}, ${g.discY(f, r) - g.y(0.0, f)})" }
                    f += 30 * sec
                }
                val tr = truth(sc, false); val ts = truth(sc, true)
                // 2. The upper edge on the horizon at the true moments; seen from 20 s after the rise and until 20 s before the set.
                for ((t, name) in listOf(tr to "rise", ts to "set")) {
                    val top = g.discY(t, r) - r
                    check(abs(top - g.horizonUnder(t)!!) <= 0.5f) { "$where: at the true $name its top is ${"%.2f".format(g.horizonUnder(t)!! - top)} px over the horizon" }
                }
                check(shown(g, ts - 20 * sec, r) > 0f) { "$where: gone 20 s before the true sunset" }
                check(shown(g, ts + 20 * sec, r) == 0f) { "$where: still showing 20 s after the true sunset" }
                check(shown(g, tr + 20 * sec, r) > 0f) { "$where: not yet up 20 s after the true sunrise" }
                check(shown(g, tr - 20 * sec, r) == 0f) { "$where: showing 20 s before the true sunrise" }
                // 3. Covered gradually, one way only (every 10 s): growing from the rise to noon, shrinking from noon to the set.
                run {
                    var last = -1f; var t = tr
                    while (t <= sc.noonFraction) { val v = shown(g, t, r); check(v >= last - 1e-4f) { "$where: what shows shrinks after the rise at ${"%.4f".format(t)}" }; last = v; t += 10 * sec }
                    last = 2f; t = sc.noonFraction
                    while (t <= ts) { val v = shown(g, t, r); check(v <= last + 1e-4f) { "$where: what shows grows before the set at ${"%.4f".format(t)}" }; last = v; t += 10 * sec }
                }
                // 4. No backward motion (every 30 s): across the way the Sun goes; up all morning, down all afternoon. (The
                // horizon's height under the path goes from the sunrise's to the sunset's through the day; on a rim's
                // uneven skyline, with the crown's slope gone by noon, the top can come some minutes early: by a tenth of a
                // px on a 28 dp arch (the bent foot, 16 December 2026), 0.22 px on Sydney's 137 dp arch in June, where its ends'
                // horizons differ most (21 December). On the screen never more than 0.25 px under its highest, nor in the
                // afternoon over its lowest; over the horizon under it, exactly one way.)
                run {
                    var t = g.edgeStart; var px = g.x(t); var py = g.y(0.0, t); var topY = py; var lowY = py
                    while (t + 30 * sec <= g.edgeEnd) {
                        t += 30 * sec
                        val x = g.x(t); val y = g.y(0.0, t)
                        check((x - px) * g.travel > 0f) { "$where: goes back across at ${"%.4f".format(t)}" }
                        if (t < sc.noonFraction - 30 * sec) check(y <= topY + 0.25f) { "$where: comes down in the morning at ${"%.4f".format(t)} (${topY} -> $y)" }
                        topY = minOf(topY, y)
                        if (t <= sc.noonFraction + 30 * sec) lowY = y
                        if (t > sc.noonFraction + 30 * sec) check(y >= lowY - 0.25f) { "$where: goes up in the afternoon at ${"%.4f".format(t)} (${lowY} -> $y)" }
                        // Over the horizon under it, exactly: up all morning, down all afternoon.
                        val hu0 = g.horizonUnder(t - 30 * sec); val hu1 = g.horizonUnder(t)
                        if (hu0 != null && hu1 != null) {
                            val h0 = hu0 - py; val h1 = hu1 - y
                            if (t < sc.noonFraction - 30 * sec) check(h1 >= h0 - 1e-3f) { "$where: comes down over its horizon in the morning at ${"%.4f".format(t)} ($h0 -> $h1)" }
                            if (t > sc.noonFraction + 30 * sec) check(h1 <= h0 + 1e-3f) { "$where: goes up over its horizon in the afternoon at ${"%.4f".format(t)} ($h0 -> $h1)" }
                        }
                        lowY = maxOf(lowY, y)
                        px = x; py = y
                    }
                }
                // 5. The real Sun's pace on the path's own scale (10 s steps), from 5° under to 10° over the horizon, and
                // never faster anywhere in the day; smooth.
                var worstNear = 1.0; var worstStep = 1.0; var worstDay = 0.0
                run {
                    val step = 10 * sec
                    var t = g.edgeStart + step; var lastV = Double.NaN
                    while (t + step <= g.edgeEnd) {
                        val v = hypot((g.discX(t + step, r) - g.discX(t, r)).toDouble(), (g.discY(t + step, r) - g.discY(t, r)).toDouble())
                        val a0 = trueApp(sc, t); val a1 = trueApp(sc, t + step)
                        val vTrue = hypot((g.x(t + step) - g.x(t)).toDouble(), lift(g, sc, t + step, r, s[2]) - lift(g, sc, t, r, s[2]))
                        val ratio = v / vTrue
                        val near = minOf(a0, a1) > -5.0 && maxOf(a0, a1) < 10.0
                        // (Over the horizon on the scale exactly; under it the path is held to the room under the horizon, slower.
                        // The seen horizon passes from one end's height to the other's through the day: a hundredth of a px a step.)
                        if (near && minOf(a0, a1) >= 0.0) {
                            check(abs(ratio - 1.0) <= 0.10) { "$where: near the horizon (${"%.2f".format(a0)}°) its speed is ${"%.3f".format(ratio)} of the real Sun's" }
                            worstNear = if (abs(ratio - 1) > abs(worstNear - 1)) ratio else worstNear
                        }
                        check(v <= 1.10 * vTrue + 0.02) { "$where: at ${"%.4f".format(t)} (${"%.2f".format(a0)}°) it moves ${"%.3f".format(v)} px in 10 s, the real Sun ${"%.3f".format(vTrue)}" }
                        worstDay = maxOf(worstDay, v / vTrue)
                        if (!lastV.isNaN() && near) {
                            val q = v / lastV
                            // (Where the disc shows, within 10 %. Under the horizon, where only the path's dots are, the air's
                            // lift (horizonLift) turns over at the true sunset itself (-0.83°: up to 18 % of the climb at once),
                            // as it always has: within a quarter there. (16 December 2026, the foot rule, steeper there) A step
                            // is unseen only while at most 5 % of the disc shows at both its ends: the 10 s after the true
                            // moment still meet the turnover, and no step while a visible part of the disc moves is let off.)
                            val seen = shown(g, t, r) > 0.05f || shown(g, t + step, r) > 0.05f
                            check(if (seen) q in 0.90..1.11 else q in 0.80..1.25) { "$where: its speed jumps by ${"%.3f".format(q)} in 10 s at ${"%.2f".format(a0)}°" }
                            if (seen) worstStep = if (abs(q - 1) > abs(worstStep - 1)) q else worstStep
                        }
                        lastV = v; t += step
                    }
                }
                // 6. Dragged across the sunrise and the sunset: under the finger's axis, on the path, no jump.
                for (t0 in listOf(tr, ts)) {
                    val a = g.dragX(t0 - 45 * 60 * sec); val b = g.dragX(t0 + 45 * 60 * sec)
                    val n = (abs(b - a) / 0.5f).toInt()
                    var last: Pair<Float, Float>? = null; var lastStep = Float.NaN
                    for (i in 0..n) {
                        val fx = a + (b - a) * i / n
                        val ff = g.fractionAt(fx)
                        val dx = g.discX(ff, r); val dy = g.discY(ff, r)
                        check(abs(dx - fx) < 0.05f) { "$where: dragged, the disc is ${dx - fx} px from the finger's axis" }
                        check(abs(dy - g.y(0.0, ff)) < 1e-3f) { "$where: dragged, off its path" }
                        // (A step of half a px across moves it along its path: by the land, where the bent foot is steep (some
                        // 6 px of height a px across for the low graphics' 22 px disc on a 28 dp arch), up to some 3 px; never
                        // over 3.5, and never a jump: each step within a quarter (and a tenth of a px) of the one before.)
                        last?.let { (lx, ly) ->
                            val st = hypot(dx - lx, dy - ly)
                            check(st < 3.5f) { "$where: dragged half a px, the disc jumps $st px" }
                            if (!lastStep.isNaN()) check(st <= 1.25f * lastStep + 0.1f && st >= 0.8f * lastStep - 0.1f) { "$where: dragged half a px, the disc's step goes from $lastStep to $st px" }
                            lastStep = st
                        }
                        last = dx to dy
                    }
                }
                // (Told: how long the horizon takes to cover it, from its lower edge touching to its top under.)
                val touch = run { var t = ts; while (t > sc.noonFraction && shown(g, t, r) < 1f) t -= 10 * sec; (ts - t) * 1440 }
                var paceReport = ""
                val clear = run { var t = tr; while (t < sc.noonFraction && shown(g, t, r) < 1f) t += 10 * sec; (t - tr) * 1440 }
                // 7. Not buried for an hour: where the noon Sun stands 20° or more, the whole disc is over the land within
                // 40 minutes of the true sunrise and until 40 minutes before the true sunset (the real Sun's whole disc is
                // up some 3 minutes after the sunrise; on the even scale a 28 dp arch kept a sliver of it for over an hour).
                // (The lead, 16 December 2026) 55 minutes at 45° of latitude or more: there the Sun meets the land at a slant
                // (London's June, some 38°), so a disc that stands for the same degrees takes longer in the land (bench: 33 min).
                val coverMax = if (abs(sc.latitude) >= 45.0) 55.0 else 40.0
                if (SkyGeometry.apparent(sc.path.maxElevation) >= 20.0) {
                    check(touch <= coverMax) { "$where: the land covers it over ${"%.0f".format(touch)} minutes before the sunset" }
                    check(clear <= coverMax) { "$where: it takes ${"%.0f".format(clear)} minutes to clear the land after the sunrise" }
                }
                // 9. (The lead, 16 December 2026) Near the land the pace builds up, smoothly, and never to a sprint: minute by
                // minute from where the Sun stands 10° high to the true sunset (from the true sunrise to 10°, the other way)
                // while any of the disc shows, it grows towards the horizon, by at most 1.15 times a minute, to at most
                // 4.5 px a minute on a screen 1080 px wide. (0.36's rule: 19 times in 4 minutes, 15.7 px a minute,
                // theOldRuleBreaksIt. A cap of 5 times its pace at 10° was dropped the same day, by the lead: with "a sixth
                // three minutes before" (SunSinksTest) it forced an 18° foot, a top hat on a 28 dp arch; what the eye sees
                // is the glide by the land, which the px cap holds, not the ratio to a pace too slow to see.) Where the arch is tall enough to keep the even scale the air's bending slows
                // the Sun a little as it nears the horizon, as it does the real one (up to 1.6 % a minute, Oslo at
                // midsummer on the bench): there the pace may ease by up to 3 % a minute, never jump.
                if (SkyGeometry.apparent(sc.path.maxElevation) > 10.5) for (evening in listOf(true, false)) {
                    val minute = 60 * sec
                    fun pace(t: Double) = hypot((g.discX(t + minute / 2, r) - g.discX(t - minute / 2, r)).toDouble(), (g.discY(t + minute / 2, r) - g.discY(t - minute / 2, r)).toDouble())
                    var t10 = sc.noonFraction
                    run { var lo = if (evening) sc.noonFraction else tr; var hi = if (evening) ts else sc.noonFraction
                        repeat(50) { val m = (lo + hi) / 2; if ((trueApp(sc, m) > 10.0) == evening) lo = m else hi = m }; t10 = (lo + hi) / 2 }
                    val p10 = pace(t10)
                    val dir = if (evening) 1.0 else -1.0
                    var t = t10; var last = p10; var top = p10
                    while (true) {
                        val n = t + dir * minute
                        if (shown(g, n + dir * minute / 2, r) <= 0f) break
                        val p = pace(n)
                        check(p >= last * 0.97) { "$where: ${if (evening) "setting" else "rising"}, its pace falls towards the horizon at ${"%.2f".format(trueApp(sc, n))}° (${"%.3f".format(last)} -> ${"%.3f".format(p)} px a minute)" }
                        check(p <= last * 1.15) { "$where: its pace jumps ${"%.3f".format(p / last)} times in a minute at ${"%.2f".format(trueApp(sc, n))}°" }
                        last = p; top = maxOf(top, p); t = n
                    }
                    check(top <= 4.5 * s[0] / 1080.0) { "$where: by the horizon ${"%.2f".format(top)} px a minute (at most ${"%.2f".format(4.5 * s[0] / 1080.0)})" }
                    if (evening) paceReport = "pace 10° ${"%.2f".format(p10)}, top ${"%.2f".format(top)} px/min (${"%.2f".format(top / p10)}x)"
                }
                // 8. Its pace changes only slowly through the day: nowhere over 4 times the day's mean while it shows. (3.5
                // until the bent foot, 16 December 2026: by the equator, where the Sun climbs straight up and crosses the screen
                // slowest, the low graphics' disc glides by the land at 3.3 px a minute, 3.8 times its mean; check 9's cap
                // of 4.5 px a minute holds it.)
                run {
                    var t = tr; var sum = 0.0; var n = 0; var top = 0.0; val step = 60 * sec
                    while (t + step <= ts) {
                        val v = hypot((g.discX(t + step, r) - g.discX(t, r)).toDouble(), (g.discY(t + step, r) - g.discY(t, r)).toDouble())
                        sum += v; n++; top = maxOf(top, v); t += step
                    }
                    if (n > 30) check(top <= 4.0 * sum / n) { "$where: at its fastest ${"%.2f".format(top)} px a minute, ${"%.1f".format(top / (sum / n))} times its mean" }
                }
                if (s === screens[0] || level == "high")
                    report.append("$where: k ${"%.2f".format(k)}; near ${"%.3f".format(worstNear)}; step ${"%.3f".format(worstStep)}; day ${"%.3f".format(worstDay)}; covered over ${"%.0f".format(touch)} min, clears in ${"%.0f".format(clear)} min; $paceReport\n")
            }
        }
        val out = listOf(File("build"), File("app/build")).first { it.isDirectory }
        File(out, "sun_rise_set.txt").writeText(report.toString())
        File(out, "sun_rise_set_failures.txt").writeText(failures.joinToString("\n"))
        assertTrue(failures.take(60).joinToString("\n"), failures.isEmpty())
        assertTrue("$cases cases", cases >= 600)
    }

    /** The lock bites: 0.36's rule (the point Sun's path, the disc running on ahead over the last 4 minutes) breaks 5 in Dubai today. */
    @Test fun theOldRuleBreaksIt() {
        val p = places.first()
        val sc = scene(p, LocalDate.of(2026, 12, 16), null)
        // (On the 28 dp arch of a 411 dp phone, the header of 0.36, where it was measured; the phones' screens above are the
        // header's since 22 December 2026.)
        val s = floatArrayOf(1080f, 840f, 766.5f, 1039f); val r = SunDisc.radius(true, false, false, s[0], d)
        SunSink.ruleForTests = SunSink.Rule.ON_PATH
        val old = try { SkyGeometry(sc, s[0], s[1], s[2], s[3]) } finally { SunSink.ruleForTests = SunSink.Rule.CENTRE }
        val now = SkyGeometry(sc, s[0], s[1], s[2], s[3], r)
        val sec = 1.0 / 86400
        val ts = truth(sc, true)
        fun fastest(g: SkyGeometry): Double {
            var worst = 0.0; var t = ts - 30 * 60 * sec
            while (t < ts + 10 * 60 * sec) {
                val v = hypot((g.discX(t + 10 * sec, r) - g.discX(t, r)).toDouble(), (g.discY(t + 10 * sec, r) - g.discY(t, r)).toDouble())
                val vTrue = hypot((g.x(t + 10 * sec) - g.x(t)).toDouble(), lift(now, sc, t + 10 * sec, r, s[2]) - lift(now, sc, t, r, s[2]))
                worst = maxOf(worst, v / vTrue); t += 10 * sec
            }
            return worst
        }
        val before = fastest(old); val after = fastest(now)
        println("SunRiseSetSmoothTest: Dubai, 16 December, the last half hour: the disc at most ${"%.1f".format(before)} times the real Sun's pace before, ${"%.2f".format(after)} now")
        assertTrue("0.36's rule: $before", before > 5.0)
        assertTrue("now: $after", after < 1.1)
    }
}
