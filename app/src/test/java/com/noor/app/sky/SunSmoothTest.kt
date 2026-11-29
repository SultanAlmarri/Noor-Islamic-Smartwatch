package com.noor.app.sky

import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.Terrain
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
import kotlin.math.asin
import kotlin.math.atan2

/**
 * (0.32) The Sun moves smoothly and one way through its rising and its setting, at every level (the owner, 29 November
 * 2026, on his phone with 0.31: "When the sun is rising and setting, for some reason it keeps jittering a little bit and
 * then goes back to normal").
 *
 * The cause was the high graphics' Sun direction (RealSkyFrame.of): above the horizon the Sun was drawn where the path
 * puts it, below it (true elevation ≤ 0) at the higher of that and its true direction. Since 0.31 the disc sinks under the
 * path over its last radius ([com.noor.app.ui.today.SunSink]), so in the minutes round sunset its drawn centre is already
 * under the level horizon while the true Sun is still over it: as the true elevation passed 0 the disc jumped up to the
 * true Sun (about half a degree), ran down with it for three or four minutes, faster than the path, then gave way to the
 * drawn disc again; at sunrise the same backwards (up with the true Sun, then back down at 0). On the arch of a common
 * phone (28 dp high: its end comes down well under a pixel a minute) that jump was most of the disc's radius.
 *
 * Sampled here every five seconds (since 0.32 the sky follows the clock to the second, `SunSecondsTest`; until then it
 * was told once a minute and the disc stepped at each new minute), from forty minutes before Maghrib to fifteen after
 * (from fifteen before Shuruq to forty after), for every scenery, the high graphics' Sun direction and the medium
 * graphics' disc and glow: one way only, and never more than the true Sun moves in five seconds.
 */
class SunSmoothTest {
    private fun config(place: GeoPoint, zone: String, profile: String) = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
        profileId = profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
        hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

    private class Case(val place: GeoPoint, val zone: String, val profile: String, val date: LocalDate)

    private val cases = listOf(
        Case(GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id, LocalDate.of(2026, 11, 29)),
        Case(GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id, LocalDate.of(2026, 6, 21)),
        Case(GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id, LocalDate.of(2026, 6, 21)),
        Case(GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id, LocalDate.of(2026, 12, 21)),
    )

    private fun degrees(v: FloatArray) = Math.toDegrees(asin(v[1].toDouble().coerceIn(-1.0, 1.0)))
    private fun azimuth(v: FloatArray) = Math.toDegrees(atan2(v[0].toDouble(), v[2].toDouble()))

    /**
     * The sky header as a phone draws it (px): its width, height, density and layout. The first is the home screen of a
     * 411 x 914 dp phone (1080 x 2400 at 420 dpi, as the owner's and the emulators'): the sky 1055 px high, the horizon at
     * 840, the arch's top 28 dp over it (the text above leaves it no more). The second a tall arch (a tablet's sky).
     */
    private val screens = listOf(
        Triple(1080f, 1055f, SceneLayout(cloudTop = 746f / 1055f, arcTop = 766.5f / 1055f, horizon = 840f / 1055f, ground = 1039f / 1055f)),
        Triple(1080f, 2400f, SceneLayout(cloudTop = 0.16f, arcTop = 0.22f, horizon = 0.37f, ground = 0.47f)),
    )

    @Test fun theSunNeverJumpsNorTurnsBackAsItRisesAndSets() {
        val d = 2.625f
        var checked = 0
        for ((w, h, layout) in screens)
        for (c in cases) {
            val day = config(c.place, c.zone, c.profile).day(c.date)
            val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            val path = SunPath.of(c.date, c.place, ZoneId.of(c.zone))
            for (biome in Biome.entries) {
                val rim = HorizonRim.of(biome, high = true)
                val scene = SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.MAGHRIB, 10, false, Terrain.DUNES, 1L, 7L,
                    latitude = c.place.latitude, longitude = c.place.longitude, rim = rim)
                val view = SkyView(scene, w, h, d, layout, false)
                val year = SkyDirector.yearPhase(scene.now, false)
                val weather = SkyDirector.weather(7L, biome, year)
                for (evening in listOf(true, false)) {
                    val at = events.first { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }.second
                    val f0 = path.fraction(at)
                    val step = 5.0 / (path.end.epochSecond - path.start.epochSecond)
                    val where = "${h.toInt()} px ${c.zone} ${c.date} ${biome.id} ${if (evening) "setting" else "rising"}"
                    var lastHigh = Double.NaN; var lastAz = Double.NaN
                    var lastMedium = Float.NaN; var lastGlow = Double.NaN
                    // From 40 minutes before to 15 after Maghrib; from 15 minutes before to 40 after Shuruq.
                    var k = if (evening) -480 else -180
                    val end = if (evening) 180 else 480
                    while (k <= end) {
                        val f = f0 + k * step
                        val look = SkyLook.at(scene, view, f)
                        val frame = RealSkyFrame.of(
                            scene, view, look, biome, weather, year, f, scene.instantAt(f), w, h,
                            textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f),
                            fade = 1f, busy = false, still = false, lapse = 0f,
                        )
                        val el = degrees(frame.sunDir); val az = azimuth(frame.sunDir)
                        // The medium graphics: the GPU disc (7.5 dp) and the direction of the glow (look.drawAltitude).
                        val medium = look.sunDiscY(7.5f * d)
                        val glow = Math.toDegrees(look.drawAltitude)
                        val sec = "$where at ${k * 5} s"
                        if (!lastHigh.isNaN()) {
                            // One way only: down while it sets, up while it rises (a hair's tolerance for float rounding).
                            if (evening) assertTrue("$sec: high, the Sun went back up (${el - lastHigh}°)", el <= lastHigh + 1e-4)
                            else assertTrue("$sec: high, the Sun went back down (${lastHigh - el}°)", el >= lastHigh - 1e-4)
                            // No jump: in five seconds the true Sun moves at most 0.021° (0.25° a minute), the drawn disc
                            // less; a jump between the drawn and the true Sun was 0.3° to 0.6°.
                            assertTrue("$sec: high, a jump of ${abs(el - lastHigh)}°", abs(el - lastHigh) < 0.03)
                            assertTrue("$sec: high, the azimuth jumped ${abs(az - lastAz)}°", abs(az - lastAz) < 0.03)
                            if (evening) assertTrue("$sec: medium, the disc went back up", medium >= lastMedium - 1e-3f)
                            else assertTrue("$sec: medium, the disc went back down", medium <= lastMedium + 1e-3f)
                            // (Its quickest, going under: as quick as the true Sun at the drawn disc's scale, about 0.6 px in five seconds.)
                            assertTrue("$sec: medium, the disc jumped ${abs(medium - lastMedium)} px", abs(medium - lastMedium) < 1.0f)
                            if (evening) assertTrue("$sec: medium, the glow went back up", glow <= lastGlow + 1e-4)
                            else assertTrue("$sec: medium, the glow went back down", glow >= lastGlow - 1e-4)
                            assertTrue("$sec: medium, the glow jumped ${abs(glow - lastGlow)}°", abs(glow - lastGlow) < 0.03)
                        }
                        lastHigh = el; lastAz = az; lastMedium = medium; lastGlow = glow
                        k++; checked++
                    }
                }
            }
        }
        assertTrue("$checked samples", checked > 60_000)
    }
}
