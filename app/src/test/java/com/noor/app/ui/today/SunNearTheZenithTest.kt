package com.noor.app.ui.today

import androidx.compose.ui.graphics.PathMeasure
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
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
 * (22 December 2026) The lead, of the device still of Dubai's 21 June at noon on the medium graphics: no disc at the
 * crown, a half disc on the horizon. Where the Sun stands nearly overhead (Dubai from May to July, Makkah on 28 May and
 * 15 July, within a degree of the zenith, Singapore at the equinoxes) and where it passes north of the zenith (Sydney in
 * December, the path right to left), the disc each level draws is where the renderers are told it is: [SkyLook.sunDiscX]
 * and [SkyLook.sunDiscY] (the GPU sky's uSunPos, the real sky's ray), within half a pixel of the drawn line ([sunPath])
 * every minute of the day, at the arch's top at noon; and the medium sky's light for the disc there (SkyLight, the
 * shader's uSunDisc and uSunDir) is finite and no dimmer than at 60 degrees.
 *
 * Both held before this test was written: the still's half disc was the Moon (7.5 degrees up in the east, 43 % lit, drawn
 * where the Sun stood at that bearing, MoonMap), and its Sun was behind the medium sky's baked cloud of that day (the
 * same moment of 20 June, the Sun as high, shows the disc). This keeps the zenith from breaking it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunNearTheZenithTest {
    private val d = 2.625f
    private class Case(val name: String, val point: GeoPoint, val zone: String, val profile: String, val dates: List<LocalDate>)
    private val cases = listOf(
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id,
            listOf(LocalDate.of(2026, 5, 15), LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 15), LocalDate.of(2026, 7, 31))),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", Profiles.MWL.id, listOf(LocalDate.of(2026, 5, 28), LocalDate.of(2026, 7, 15))),
        Case("Singapore", GeoPoint(1.3521, 103.8198), "Asia/Singapore", Profiles.MWL.id, listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 9, 23))),
        Case("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id, listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 21))),
    )

    private fun scene(c: Case, date: LocalDate): SkyScene {
        val cfg = WatchConfig(point = c.point, zoneId = c.zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = c.profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, c.point, ZoneId.of(c.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, c.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = c.point.latitude, longitude = c.point.longitude)
    }

    @Test fun eachLevelsDiscIsOnTheDrawnLineAllDay() {
        val w = 1080f; val h = 2340f
        // The header of a 411 dp phone (room C, an 82 dp arch) and of a short one (a 46 dp arch).
        val layouts = listOf(SceneLayout(cloudTop = 0.12f, arcTop = 672f / h, horizon = 887.25f / h, ground = 1039f / h),
            SceneLayout(cloudTop = 0.12f, arcTop = 0.30f, horizon = 0.30f + 46f * d / h, ground = 0.30f + 110f * d / h))
        val levels = listOf("high" to SunDisc.radius(true, false, false, w, d), "medium" to SunDisc.radius(false, false, true, w, d),
            "canvas" to SunDisc.radius(false, false, false, w, d), "low" to SunDisc.radius(false, true, false, w, d))
        val failures = ArrayList<String>(); var n = 0; var worst = 0f
        for (c in cases) for (date in c.dates) for (layout in layouts) for (rtl in listOf(false, true)) {
            val sc = scene(c, date)
            for ((level, r) in levels) {
                val view = SkyView(sc, w, h, d, layout, rtl, r)
                val g = view.geometry
                if (!g.wave) continue
                n++
                val m = PathMeasure(); m.setPath(sunPath(sc, g, upTo = g.edgeEnd, from = g.edgeStart), false)
                val k = (m.length / 0.25f).toInt()
                val line = List(k + 1) { val o = m.getPosition(m.length * it / k); o.x to o.y }.sortedBy { it.first }
                fun off(x: Float, y: Float): Float {
                    var lo = 0; var hi = line.size
                    while (lo < hi) { val mid = (lo + hi) / 2; if (line[mid].first < x - 1f) lo = mid + 1 else hi = mid }
                    var best = 1f; var i = lo
                    while (i < line.size && line[i].first <= x + 1f) { best = minOf(best, hypot(line[i].first - x, line[i].second - y)); i++ }
                    return best
                }
                var f = g.edgeStart
                while (f <= g.edgeEnd) {
                    val look = SkyLook.at(sc, view, f)
                    val x = look.sunDiscX(r); val y = look.sunDiscY(r)
                    val o = off(x, y); worst = maxOf(worst, o)
                    if (o > 0.5f && failures.size < 40) failures += "${c.name} $date ${((layout.horizon - layout.arcTop) * h / d).toInt()}dp rtl=$rtl $level at ${"%.4f".format(f)}: the disc ${"%.2f".format(o)} px off the line (elevation ${"%.1f".format(sc.elevationAt(f))})"
                    f += 60.0 / 86400
                }
                val noon = SkyLook.at(sc, view, sc.noonFraction)
                if (level == "medium") {
                    fun luma(c: DoubleArray) = 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]
                    val top = SkyLight.compute(SkyLight.key(noon, view, 90.0)).light
                    val at60 = generateSequence(sc.noonFraction) { it - 60.0 / 86400 }.first { sc.elevationAt(it) <= 60.0 || it < g.edgeStart }
                    val mid = SkyLight.compute(SkyLight.key(SkyLook.at(sc, view, at60), view, 90.0)).light
                    val dir = listOf(noon.drawAltitude, noon.sunAzimuth)
                    if (top.sunDisc.any { !it.isFinite() } || dir.any { !it.isFinite() } || luma(top.sunDisc) < 0.99 * luma(mid.sunDisc))
                        failures += "${c.name} $date: the medium disc's light at noon ${top.sunDisc.toList()} (at 60 degrees ${mid.sunDisc.toList()}), its direction $dir"
                }
                if (abs(noon.sunDiscY(r) - layout.arcTop * h) > 1f && failures.size < 40) failures += "${c.name} $date $level: at noon the disc is at ${noon.sunDiscY(r)}, the arch's top ${layout.arcTop * h}"
            }
        }
        println("SunNearTheZenithTest: $n cases, the disc at most ${"%.3f".format(worst)} px off the line")
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
        assertTrue("$n cases", n >= 200)
    }
}
