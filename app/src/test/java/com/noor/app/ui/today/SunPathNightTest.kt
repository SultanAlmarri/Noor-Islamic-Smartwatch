package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.27) Under the horizon the Sun's path goes as deep as the Sun really is (the owner, 28 November 2026: "the path
 * between Maghrib and Isha is too close. It's not ... astronomy accurate"). Checked against the SPA engine itself
 * ([SunPath.elevation], at each instant, not the scene's samples), for Dubai, Makkah and London in summer and winter:
 *
 * - the night's depth is the Sun's apparent depression on the arch's own vertical scale (the arch's height for the noon
 *   Sun's apparent elevation), minute by minute from Maghrib to Isha and from Fajr to Shuruq;
 * - so the drop from Maghrib to Isha stands to the arch's height as the Sun's depth at Isha to its height at noon;
 * - only where Fajr or Isha would not fit the room under the horizon (London in December) the night's scale is smaller,
 *   the same for the morning and the evening, and both marks then fit;
 * - beyond Fajr and Isha the deep night goes on down, never up, and stays above the foot of the scene.
 *
 * Until 0.26 the night was a fixed shallow dip: Isha 6 dp under Maghrib in Dubai in November (the Sun 18° down).
 * (Round 12b, the owner's wave, 9 December 2026: one scale by day and night, the depth under the true horizon softly held
 * to the room under it instead of a smaller night scale; restated below.)
 */
class SunPathNightTest {
    private data class Case(val name: String, val point: GeoPoint, val zone: String, val date: LocalDate, val fits: Boolean)

    private val cases = listOf(
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 11, 18), true),
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 6, 21), true),
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 12, 21), true),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", LocalDate.of(2026, 6, 21), true),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", LocalDate.of(2027, 1, 15), true),
        Case("London", GeoPoint(51.5072, -0.1276), "Europe/London", LocalDate.of(2026, 6, 21), true),
        Case("London", GeoPoint(51.5072, -0.1276), "Europe/London", LocalDate.of(2026, 12, 21), false),
    )
    /** (width, header height, horizon, arc top, density): a 412 dp phone and a small one. */
    private val sizes = listOf(floatArrayOf(412f, 400f, 318f, 237f, 2.625f), floatArrayOf(360f, 252f, 202f, 150f, 2f))

    private fun scene(c: Case): SkyScene {
        val config = WatchConfig(point = c.point, zoneId = c.zone, placeEn = c.name, placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(c.date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(c.date, c.point, ZoneId.of(c.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, c.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = c.point.latitude, longitude = c.point.longitude)
    }

    /** The SPA engine's apparent depression (degrees under the horizon, as the path measures it) at [t]. */
    private fun depression(t: Instant, p: GeoPoint) = maxOf(0.0, -SkyGeometry.apparent(SunPath.elevation(t, p)))

    @Test fun underTheHorizonTheSunIsAsDeepAsItReallyIs() {
        val report = StringBuilder()
        for (c in cases) for (sz in sizes) {
            val s = scene(c)
            val d = sz[4]
            val w = sz[0] * d; val hy = sz[2] * d; val arc = sz[3] * d; val ground = sz[1] * d - 6 * d
            val g = SkyGeometry(s, w, hy, arc, ground)
            val label = "${c.name} ${c.date} ${sz[0]}dp"
            val ev = s.events.toMap()
            val fajr = ev.getValue(Prayer.FAJR); val rise = ev.getValue(Prayer.SHURUQ)
            val set = ev.getValue(Prayer.MAGHRIB); val isha = ev.getValue(Prayer.ISHA)
            fun yAt(t: Instant): Float { val f = s.path.fraction(t); return g.y(s.elevationAt(f), f) }

            // The arch's own scale: its height for the noon Sun's apparent elevation (the SPA's highest, minute by minute).
            var noonEl = -90.0
            var t = rise
            while (t.isBefore(set)) { noonEl = maxOf(noonEl, SunPath.elevation(t, c.point)); t = t.plusSeconds(60) }
            val kArch = (hy - arc) / SkyGeometry.apparent(noonEl).toFloat()
            assertEquals("$label kArch", kArch, g.kArch, 0.002f * kArch)
            // (Round 12b, the owner's wave, 9 December 2026) One scale by day and by night: the arch's. Until then the night
            // had a scale of its own (kNight, made smaller where Fajr and Isha would not fit: London in December), measured
            // from the depth at the Maghrib and Shuruq marks. Now the depth is the Sun's own under the true horizon (0 at
            // the true sunset and sunrise), on the arch's scale, softly held to the room under the horizon,
            // cap·(1 − e^(−k·depth/cap)) with cap = CAP of the room: it leaves the horizon at the arch's own slope, and it
            // can never reach the foot of the scene ([fits] now only names the days that needed a smaller scale before).
            val k = g.kArch
            val cap = SimpleArch.CAP * (ground - hy)
            fun held(dep: Double) = cap * (1f - kotlin.math.exp(-k * dep.toFloat() / cap))
            // (22 December 2026, the lead: "Night: the same wave continued with the same slope at the horizon, spread evenly
            // down to midnight in the room there is.") The path's own height by its formula ([TimeWaveSpec]); until then the
            // SPA's apparent depression on the arch's scale, held to the room: `hy + held(-app)`.
            fun want(m: Instant): Float = TimeWaveSpec.y(g, s, s.path.fraction(m), 0f, arc)

            // Minute by minute from Maghrib to Isha and from Fajr to Shuruq: the real height on that scale (the SPA at each
            // instant, not the scene's six-minute samples).
            for ((a, b, mark) in listOf(Triple(set, isha, set), Triple(fajr, rise, rise))) {
                var last = if (mark == set) 0f else Float.MAX_VALUE
                var m = a
                while (!m.isAfter(b)) {
                    val y = yAt(m)
                    assertEquals("$label depth at $m", want(m), y, 0.35f * d)
                    // Deeper all evening, shallower all morning.
                    if (mark == set) assertTrue("$label going down at $m", y >= last - 0.01f) else assertTrue("$label coming up at $m", y <= last + 0.01f)
                    last = y; m = m.plusSeconds(60)
                }
            }

            // The proportion the owner looked for (0.27: "the path between Maghrib and Isha is too close. It's not ...
            // astronomy accurate"): Isha as deep under the horizon as the Sun really is on the arch's own scale, softly held
            // (never squashed more than 1 − e^(−x) does: at least x − x²/2 of it), and on the screen, above the foot.
            val drop = yAt(isha) - yAt(set)
            val archH = hy - arc
            val real = k * depression(isha, c.point).toFloat()
            // (22 December 2026) Isha's depth is the formula's (until then the SPA's depression held to the room, and at least
            // x − x²/2 of it); and Isha and Fajr stand clearly under Maghrib and Shuruq: a fifth of the arch's height or more.
            assertEquals("$label Isha's depth", want(isha) - hy, yAt(isha) - hy, 0.35f * d)
            assertTrue("$label Isha clearly under Maghrib (${(yAt(isha) - yAt(set)) / d} dp)", yAt(isha) - yAt(set) >= 0.2f * archH)
            assertTrue("$label Fajr clearly under Shuruq (${(yAt(fajr) - yAt(rise)) / d} dp)", yAt(fajr) - yAt(rise) >= 0.2f * archH)
            assertTrue("$label Fajr and Isha under the horizon, above the foot", minOf(yAt(fajr), yAt(isha)) > hy + 2 * d && maxOf(yAt(fajr), yAt(isha)) < hy + cap)

            // Beyond Isha and before Fajr: on down into the night as the Sun goes down, to its lowest (solar midnight, which
            // can fall a few minutes after the clock's), never up before it, and always above the foot of the scene.
            val lowest = s.samples.filter { it.first < s.path.fraction(fajr) }.minByOrNull { it.second }!!.first
            var lastY = yAt(isha)
            var f = s.path.fraction(isha)
            while (f <= 1.0) { val y = g.y(s.elevationAt(f), f); assertTrue("$label deep night at $f", y >= lastY - 0.01f && y < ground); lastY = y; f += 1.0 / 1440 }
            lastY = yAt(fajr); f = s.path.fraction(fajr)
            while (f >= 0.0) { val y = g.y(s.elevationAt(f), f); assertTrue("$label deep night at $f", (f < lowest || y >= lastY - 0.01f) && y < ground); lastY = y; f -= 1.0 / 1440 }

            if (sz[0] == 412f) report.append(String.format("%-6s %s noon %4.1f°  Isha %4.1f° down  arch %.0f dp  Maghrib→Isha %4.1f dp down, %4.1f dp across  Fajr %4.1f dp down  Isha held to %.2f of its real depth\n",
                c.name, c.date, noonEl, depression(isha, c.point), archH / d, drop / d, kotlin.math.abs(g.x(s.path.fraction(isha)) - g.x(s.path.fraction(set))) / d,
                (yAt(fajr) - hy) / d, (yAt(isha) - hy) / real))
        }
        println(report)
    }
}
