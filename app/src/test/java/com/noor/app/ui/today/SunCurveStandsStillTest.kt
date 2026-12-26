package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Places
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * The owner, 26 December 2026: "for the sun path shape It does not have to match reality 100%. It just needs to look good.
 * So I don't want this changing throughout the year or changing when I'm changing my location. No, it should be constant."
 *
 * Every place of the app's list, every day of a year, on two phones' headers and with each level's disc: the drawn path is
 * the same points of the screen, to a twentieth of a pixel, gone through from left to right. The reference is written here on its own, not read from the app:
 * a cosine over the width, noon in the middle at the arch's top, the horizon crossed at 22 % and 78 % of the width. And the
 * day's own truth still holds on it: at the true sunrise and sunset (found by bisection) the disc is at those two places,
 * its upper edge on the horizon.
 */
class SunCurveStandsStillTest {
    private val d = 2.625f
    /** Width, horizon, arch's top, foot (px): a 411 dp phone's header and a 360 dp phone's (SunRiseSetSmoothTest's). */
    private val screens = listOf(floatArrayOf(1080f, 868f, 662f, 1039f), floatArrayOf(945f, 807.25f, 629.5f, 950f))

    @Test fun theCurveIsTheSamePointsInEveryPlaceEveryDay() {
        val failures = ArrayList<String>(); var days = 0; var without = 0; var worst = 0f
        fun check(ok: Boolean, what: () -> String) { if (!ok && failures.size < 100) failures += what() }
        val cut = cos(2 * PI * 0.28)
        for (city in Places.ALL) {
            val zone = ZoneId.of(city.zoneId)
            val cfg = WatchConfig(point = city.point, zoneId = city.zoneId, placeEn = "x", placeAr = null, fromGps = false,
                profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
                hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
            var date = LocalDate.of(2026, 12, 26)
            repeat(365) {
                val day = cfg.day(date)
                val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
                val path = SunPath.of(date, city.point, zone)
                val sc = SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, city.point.latitude < 0, Terrain.DUNES, 1L, 7L,
                    latitude = city.point.latitude, longitude = city.point.longitude)
                val s = screens[(days + without) % 2]
                val r = when (it % 4) { 0 -> SunDisc.radius(true, false, false, s[0], d); 1 -> SunDisc.radius(false, false, true, s[0], d)
                    2 -> SunDisc.radius(false, false, false, s[0], d); else -> SunDisc.radius(false, true, false, s[0], d) }
                val g = SkyGeometry(sc, s[0], s[1], s[2], s[3], r)
                val where = "${city.id} $date w=${s[0].toInt()} r=${"%.1f".format(r)}"
                if (!g.wave) without++ else {
                    days++
                    check(g.travel == 1 && g.x(sc.noonFraction - 0.1) < g.x(sc.noonFraction + 0.1)) { "$where: the Sun goes from right to left" }
                    val arch = s[1] + r - s[2]
                    var last = Float.NaN
                    // Every ten minutes from midnight to midnight: the point drawn is on the one curve.
                    for (i in 0..144) {
                        val t = g.edgeStart + (g.edgeEnd - g.edgeStart) * i / 144
                        val x = g.x(t); val y = g.y(0.0, t)
                        val curve = s[1] + r - arch * ((cos(2 * PI * (x / s[0] - 0.5)) - cut) / (1 - cut)).toFloat()
                        worst = maxOf(worst, abs(y - curve))
                        check(abs(y - curve) <= 0.05f) { "$where: at ${"%.4f".format(t)} the path is ${y - curve} px off the one curve" }
                        check(last.isNaN() || (x - last) * g.travel > 0f) { "$where: goes back across at ${"%.4f".format(t)}" }
                        last = x
                    }
                    check(abs(g.x(g.edgeStart) - (if (g.travel > 0) 0f else s[0])) < 0.05f && abs(g.x(g.edgeEnd) - (if (g.travel > 0) s[0] else 0f)) < 0.05f) { "$where: its ends are not the screen's edges" }
                    check(abs(g.x(sc.noonFraction) - s[0] / 2) < 0.05f && abs(g.y(0.0, sc.noonFraction) - s[2]) < 0.05f) { "$where: noon is not the top in the middle" }
                    val (rise, set) = TimeWaveSpec.truths(sc)
                    for ((t, u) in listOf(rise to 0.22f, set to 0.78f)) {
                        val x = if (g.travel > 0) u * s[0] else (1 - u) * s[0]
                        check(abs(g.x(t) - x) < 0.05f) { "$where: at the true ${if (u < 0.5f) "sunrise" else "sunset"} it is ${g.x(t) - x} px beside its place" }
                        check(abs(g.y(0.0, t) - r - s[1]) < 0.05f) { "$where: at the true ${if (u < 0.5f) "sunrise" else "sunset"} its upper edge is ${g.y(0.0, t) - r - s[1]} px off the horizon" }
                    }
                }
                date = date.plusDays(1)
            }
        }
        println("SunCurveStandsStillTest: ${Places.ALL.size} places, $days days on the one curve (at most ${"%.4f".format(worst)} px off it), $without without a sunrise or a sunset")
        assertTrue("${failures.size} failures:\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
        assertTrue("${Places.ALL.size} places", Places.ALL.size >= 39)
        assertTrue("$days days, $without without", days >= 39 * 365 - 200)
    }
}
