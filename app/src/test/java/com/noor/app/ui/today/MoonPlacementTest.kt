package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * (0.27) The true Moon on the home screen ([MoonMap], [MoonLook], [MoonDisc]); [Moon] itself is tested against JPL's DE421
 * in core (MoonTest). Here: the map puts the Sun exactly where the Sun's path draws it all day, keeps the horizon, keeps
 * the order of things both ways (monotone), has no jumps, keeps the zenith on the screen; the Moon is hidden under the
 * horizon; the drawn phase and tilt are the computed ones (measured on the drawn pixels); the face is turned by the axis.
 */
class MoonPlacementTest {
    private data class Case(val name: String, val point: GeoPoint, val zone: String, val date: LocalDate)

    private val cases = listOf(
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 11, 28)),
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 6, 21)),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", LocalDate.of(2026, 6, 21)),
        Case("London", GeoPoint(51.5074, -0.1278), "Europe/London", LocalDate.of(2026, 12, 21)),
        Case("London", GeoPoint(51.5074, -0.1278), "Europe/London", LocalDate.of(2026, 6, 21)),
        Case("Reykjavik", GeoPoint(64.1466, -21.9426), "Atlantic/Reykjavik", LocalDate.of(2026, 3, 3)),
        Case("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", LocalDate.of(2026, 9, 10)),
        Case("Tromso", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 6, 21)),
        Case("Tromso", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 12, 21)),
    )
    private val d = 2.625f
    private val w = 412f * d; private val hy = 318f * d; private val arc = 237f * d; private val ground = 394f * d

    private fun scene(c: Case): SkyScene {
        val config = WatchConfig(point = c.point, zoneId = c.zone, placeEn = c.name, placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(c.date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(c.date, c.point, ZoneId.of(c.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, c.point.latitude < 0, Terrain.HILLS, 1L, 7L,
            latitude = c.point.latitude, longitude = c.point.longitude)
    }

    @Test fun theMapPutsTheSunWhereItsPathDrawsItAndKeepsTheOrderOfThings() {
        var worst = 0.0; var exact = 0; var total = 0
        for (c in cases) {
            val s = scene(c)
            val g = SkyGeometry(s, w, hy, arc, ground)
            val map = g.moonMap
            val label = "${c.name} ${c.date}"
            // The Sun, all through its day (above the horizon): drawn exactly where the path draws it. (Not in a polar day:
            // there the arch draws the midnight Sun on the horizon while it stands a few degrees up, and no map that keeps
            // the horizon and the order of heights can follow it there.)
            val polarDay = s.events.none { it.first == Prayer.SHURUQ } && s.path.minElevation > -0.8333
            for (i in 0..400) {
                if (polarDay) break
                val f = i / 400.0
                if (f < g.rise || f > g.set) continue
                val a = SkyGeometry.apparent(s.elevationAt(f))
                if (a <= 0.05) continue
                val x = map.x(s.panorama.acrossAt(f), a); val y = map.y(x, a)
                val e = maxOf(abs(x - g.x(f)), abs(y - g.y(0.0, f))).toDouble()
                // (In the tropics' summer the Sun's azimuth turns back for hours after sunrise while the arch moves it
                // on: there the map cannot follow it (MoonMap); everywhere else it is exact.)
                if (abs(c.point.latitude) > 23.5) {
                    assertTrue("$label: the Sun at $f is ${e}px from the path (x $x vs ${g.x(f)}, y $y vs ${g.y(0.0, f)})", e < 1.5)
                    worst = maxOf(worst, e)
                } else { total++; if (e < 1.5) exact++ }
            }
            // Monotone across (azimuth) and up (altitude), with no jumps; the horizon and the zenith where they belong.
            var lastX = Float.NEGATIVE_INFINITY
            var a = -134.0
            while (a <= 134.0) {
                val x = map.x(a)
                assertTrue("$label: x not increasing at $a", x > lastX)
                if (lastX.isFinite()) assertTrue("$label: x jumps at $a (${x - lastX}px for 0.5°)", x - lastX < 0.06f * w)
                lastX = x
                assertEquals("$label: the horizon at $a", (hy - g.rimAt(x)).toDouble(), map.y(x, 0.0).toDouble(), 0.01)
                var lastY = Float.POSITIVE_INFINITY
                for (h in 0..90) {
                    val y = map.y(x, h.toDouble())
                    assertTrue("$label: y not rising at across $a, altitude $h", y < lastY + 1e-3f)
                    lastY = y
                }
                assertTrue("$label: the zenith is on the screen ($lastY)", lastY >= map.topY - 1f && lastY <= arc)
                a += 0.5
            }
        }
        // (Makkah on 21 June: the Sun's bearing runs against the arch for about five hours after sunrise and before
        // sunset; it is on the map around noon.)
        assertTrue("in the tropics the Sun is on the map around noon at least ($exact of $total)", exact >= 0.05 * total)
        println("MoonMap: the Sun within ${"%.2f".format(worst)} px of its path outside the tropics; in the tropics $exact of $total samples within 1.5 px")
    }

    @Test fun theMoonIsHiddenUnderTheHorizonAndDrawnWithItsTruePhaseAndTilt() {
        var limbWorst = 0.0; var litWorst = 0.0; var n = 0
        for (c in cases) {
            val s = scene(c)
            val g = SkyGeometry(s, w, hy, arc, ground)
            for (i in 0 until 48) {
                val f = (i + 0.5) / 48
                val look = MoonLook.at(s, g, f, 1f)
                val m = look.state
                if (m.apparentAltitude + m.semidiameter < 0) assertEquals("${c.name}: hidden under the horizon", 0f, look.visibility)
                // The light vector: lit side towards the bright limb's angle from up, phase from the true phase angle.
                val l = look.light
                // (26 December 2026: where the person faces north the picture is the mirror image, the Moon's lit side with it.)
                val limb = if (g.facingNorth) 360.0 - m.brightLimb else m.brightLimb
                assertEquals(cos(Math.toRadians(m.phaseAngle)), l[2].toDouble(), 1e-4)
                if (m.phaseAngle in 5.0..175.0) {
                    val ang = MoonLook.screenAngle(l[0].toDouble(), l[1].toDouble())
                    assertTrue("${c.name} $f: light at $ang°, bright limb $limb°", angle(ang, limb) < 0.01)
                }
                // Measured on the drawn pixels: the lit part's centroid points at the bright limb, its area is the lit fraction.
                if (i % 6 == 0 && m.phaseAngle in 20.0..160.0) {
                    val r = 60f; val size = 124
                    val px = IntArray(size * size)
                    MoonDisc.render(px, size, r, look.light, look.face, 0f, 0f, look.illumination, null)
                    var sx = 0.0; var sy = 0.0; var lit = 0.0; var disc = 0.0
                    for (y in 0 until size) for (x in 0 until size) {
                        val dx = x + 0.5 - size / 2.0; val dy = y + 0.5 - size / 2.0
                        if (dx * dx + dy * dy <= r * r) disc++
                        val alpha = (px[y * size + x] ushr 24) / 255.0
                        if (alpha > 0.5) { lit++; sx += dx; sy += dy }
                    }
                    val ang = MoonLook.screenAngle(sx, sy)
                    limbWorst = maxOf(limbWorst, angle(ang, limb))
                    assertTrue("${c.name}: drawn lit side at $ang°, bright limb $limb°", angle(ang, limb) < 2.0)
                    litWorst = maxOf(litWorst, abs(lit / disc - m.illuminated))
                    assertTrue("${c.name}: drawn lit share ${lit / disc} vs ${m.illuminated}", abs(lit / disc - m.illuminated) < 0.03)
                    n++
                }
            }
        }
        assertTrue(n > 20)
        println("MoonDisc: $n drawn Moons, lit side within ${"%.2f".format(limbWorst)}°, lit share within ${"%.3f".format(litWorst)}")
    }

    @Test fun theFaceIsTurnedByTheAxisAndTheLibration() {
        for (k in 0 until 40) {
            val t = 1.79e9 + k * 7.3 * 86400 + k * 3333.0
            val m = Moon.at(t, 25.2048, 55.2708)
            val face = MoonLook.faceOf(m)
            // The disc's centre is the point the libration names.
            val c = floatArrayOf(face[0][2], face[1][2], face[2][2])
            assertEquals(m.librationLon, Math.toDegrees(atan2(c[1].toDouble(), c[0].toDouble())), 1e-3)
            assertEquals(m.librationLat, Math.toDegrees(kotlin.math.asin(c[2].toDouble())), 1e-3)
            // Mare Crisium (17.0° N, 58.8° E) on the disc: by the orthographic view of a globe centred on the libration's
            // point, it stands at an angle clockwise from the Moon's north on the disc, so at (axis − that angle)
            // counter-clockwise from up.
            val lat = Math.toRadians(17.0); val lon = Math.toRadians(58.8)
            val sel = doubleArrayOf(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat))
            // The rows are orthonormal: the disc point is their transpose times the selenographic point.
            val nx = face[0][0] * sel[0] + face[1][0] * sel[1] + face[2][0] * sel[2]
            val ny = face[0][1] * sel[0] + face[1][1] * sel[1] + face[2][1] * sel[2]
            val nz = face[0][2] * sel[0] + face[1][2] * sel[1] + face[2][2] * sel[2]
            assertTrue("Crisium on the near side", nz > 0)
            assertEquals(1.0, sqrt(nx * nx + ny * ny + nz * nz), 1e-4)
            val ang = MoonLook.screenAngle(nx, ny)
            val lb = Math.toRadians(m.librationLat); val dl = lon - Math.toRadians(m.librationLon)
            val east = cos(lat) * sin(dl)
            val north = sin(lat) * cos(lb) - cos(lat) * cos(dl) * sin(lb)
            val expected = m.axis - Math.toDegrees(atan2(east, north))
            assertTrue("Crisium at $ang°, expected $expected° (axis ${m.axis}°)", angle(ang, expected) < 0.5)
        }
    }

    /**
     * (26 December 2026) The picture always goes from left to right. Under a northern Sun it is the mirror image, all of it:
     * the Moon as far from the Sun and on the same side of it (after it by day when waxing), its lit side towards the Sun,
     * its face never a mirror image (a turn, no reflection), the lit side of it the side the Sun lights.
     */
    @Test fun underANorthernSunTheMoonGoesTheSunsWayAndFacesIt() {
        val point = GeoPoint(-33.8688, 151.2093); var n = 0
        for (date in listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 17), LocalDate.of(2027, 1, 4), LocalDate.of(2027, 6, 10))) {
            val s = scene(Case("Sydney", point, "Australia/Sydney", date)); val g = SkyGeometry(s, w, hy, arc, ground)
            assertTrue("the noon Sun in the north", g.facingNorth); assertEquals(1, g.travel)
            var last: MoonLook? = null
            for (i in 0..288) {
                val look = MoonLook.at(s, g, i / 288.0, 1f); val m = look.state
                // It goes from left to right, as the Sun does.
                last?.let { if (it.visibility > 0f && look.visibility > 0f) { assertTrue("$date: it goes back at ${i / 288.0}", look.x >= it.x - 0.5f); n++ } }
                last = look
                // Its face is a turn (determinant 1), and its near side's east is lit on a waxing Moon, its west on a waning one.
                val f = look.face
                val det = f[0][0] * (f[1][1] * f[2][2] - f[1][2] * f[2][1]) - f[0][1] * (f[1][0] * f[2][2] - f[1][2] * f[2][0]) + f[0][2] * (f[1][0] * f[2][1] - f[1][1] * f[2][0])
                assertEquals("a turn, no mirror", 1f, det, 1e-4f)
                val litEast = (0..2).sumOf { (f[1][it] * look.light[it]).toDouble() }
                val truly = MoonLook.faceOf(m).let { t -> val l = MoonLook.lightOf(m); (0..2).sumOf { (t[1][it] * l[it]).toDouble() } }
                assertEquals("the side of its face that is lit", truly, litEast, 1e-4)
            }
        }
        assertTrue("$n steps", n > 200)
    }

    @Test fun theYoungCrescentLiesOnItsBackInSpringAtDubaiAndLeansInWinterAtLondon() {
        // The second evening after a new moon, the Sun 9° down. In March the evening ecliptic stands nearly upright over
        // Dubai's horizon: the Sun is under the young Moon, which lies on its back (bright limb near 180° from the
        // zenith). In December at London the ecliptic lies low: the Sun is off to the lower right.
        fun evening(from: String, lat: Double, lon: Double): Double {
            val newMoon = Moon.nextPhase(java.time.Instant.parse(from).epochSecond.toDouble(), Moon.NEW)
            var t = newMoon + 1.4 * 86400
            while (true) {
                val s = com.noor.prayer.astro.SolarPosition.elevation(t, lat, lon, 0.0, 69.2)
                val ds = com.noor.prayer.astro.SolarPosition.elevation(t + 60, lat, lon, 0.0, 69.2) - s
                if (s < -9 && ds < 0) return Moon.at(t, lat, lon).brightLimb
                t += 60
            }
        }
        val dubai = evening("2027-03-01T00:00:00Z", 25.2048, 55.2708); val london = evening("2026-12-01T00:00:00Z", 51.5074, -0.1278)
        println("Young crescent's bright limb from the zenith: Dubai in March $dubai°, London in December $london°")
        assertTrue("Dubai: lit from below (lying on its back): $dubai", angle(dubai, 180.0) < 25)
        assertTrue("London: lit from the lower right (leaning): $london", london in 200.0..260.0)
    }

    /** What 0.26 drew (the Moon on the Sun's arch by the Hijri day) next to the true Moon, for the notes (printed). */
    @Test fun beforeAndAfter() {
        val moments = listOf(
            Triple(cases[0].copy(date = LocalDate.of(2026, 12, 11)), 18 * 60 + 5, "Dubai crescent"),
            Triple(cases[0].copy(date = LocalDate.of(2026, 12, 23)), 18 * 60 + 25, "Dubai full Moon rising"),
            Triple(cases[0].copy(date = LocalDate.of(2026, 12, 31)), 6 * 60 + 35, "Dubai last quarter"),
            Triple(cases[3].copy(date = LocalDate.of(2026, 12, 11)), 16 * 60 + 50, "London crescent"),
            Triple(cases[3].copy(date = LocalDate.of(2026, 12, 23)), 16 * 60 + 40, "London full Moon rising"),
            Triple(cases[3].copy(date = LocalDate.of(2026, 12, 31)), 7 * 60 + 35, "London last quarter"),
        )
        for ((c, minute, label) in moments) {
            val s = scene(c)
            val t = c.date.atStartOfDay(ZoneId.of(c.zone)).plusMinutes(minute.toLong()).toInstant()
            val f = s.path.fraction(t)
            val hd = com.noor.prayer.HijriDate.of(c.date, 0).day
            val age = ((hd - 1).coerceIn(0, 29) + 0.5) / 29.53
            val oldF = ((f - age) % 1.0 + 1.0) % 1.0
            val oldEl = s.elevationAt(oldF)
            val oldAz = s.path.azimuthAt(s.instantAt(oldF))
            val oldLit = (1 - cos(2 * Math.PI * (((hd - 1).coerceIn(0, 29) + 1.0) / 29.53))) / 2
            val m = Moon.at(t, c.point)
            println("$label (Hijri day $hd): 0.26 drew it at ${"%.1f".format(oldEl)}° up, azimuth ${"%.0f".format(oldAz)}°, ${"%.0f".format(oldLit * 100)}% lit (and only when over 2°); " +
                "the true Moon: ${"%.1f".format(m.apparentAltitude)}° up, azimuth ${"%.0f".format(m.azimuth)}°, ${"%.1f".format(m.illuminated * 100)}% lit, " +
                "bright limb ${"%.0f".format(m.brightLimb)}° from the zenith, axis ${"%.0f".format(m.axis)}°")
            assertEquals(m.illuminated, MoonLook.at(s, SkyGeometry(s, w, hy, arc, ground), f, 1f).state.illuminated, 1e-6)
        }
    }

    private fun angle(a: Double, b: Double): Double { var x = (a - b) % 360.0; if (x > 180) x -= 360; if (x < -180) x += 360; return abs(x) }
}
