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
import kotlin.math.hypot

/**
 * (26 December 2026) While the Moon is up its whole disc is in the picture, from its rising to its setting, and it never hurries.
 * On the Sun's constant curve London's winter Moon went out by the side while still 20° up, on 65 risings and settings in a year;
 * and a Moon passing just north of straight overhead (Dubai, 34 times in a year; an older fault) went out at the left side and
 * came in at the right within minutes.
 */
class MoonStaysInThePictureTest {
    private class Place(val name: String, val point: GeoPoint, val zone: String, /** Its days are looked at every so many. */ val every: Int = 1)
    private val places = listOf(
        Place("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"),
        Place("London", GeoPoint(51.5074, -0.1278), "Europe/London"),
        Place("Oslo", GeoPoint(59.9139, 10.7522), "Europe/Oslo"),
        Place("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney"),
        Place("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", 2),
        Place("Jakarta", GeoPoint(-6.2088, 106.8456), "Asia/Jakarta", 2),
    )

    private fun scene(c: Place, date: LocalDate): SkyScene {
        val config = WatchConfig(point = c.point, zoneId = c.zone, placeEn = c.name, placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(date, c.point, ZoneId.of(c.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, c.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = c.point.latitude, longitude = c.point.longitude)
    }

    @Test fun theWholeDiscIsInThePictureFromRisingToSettingAndNeverHurries() {
        val d = 2.625f; val w = 412f * d; val step = 3
        val wrong = ArrayList<String>()
        for (c in places) {
            var past = 0; var hidden = 0; var worst = ""; var over = 0f; var events = 0; var wasUp: Boolean? = null
            var fastest = 0f; var fastestAt = ""
            for (n in 0 until 365 step c.every) {
                val date = LocalDate.of(2027, 1, 1).plusDays(n.toLong())
                val g = SkyGeometry(scene(c, date).also { s = it }, w, 318f * d, 237f * d, 394f * d)
                var before: MoonLook? = null
                // (The day's own picture, as the finger takes it through the day: a jump here is a jump under the finger.)
                for (m in 0..1440 step step) {
                    val look = MoonLook.at(s, g, m / 1440.0, 1f)
                    val up = look.state.apparentAltitude + look.state.semidiameter > 0
                    if (wasUp != null && wasUp != up) events++; wasUp = up
                    if (!up) { before = null; continue }
                    val at = "$date %d:%02d, %.0f° up".format(java.util.Locale.ROOT, m / 60, m % 60, look.state.apparentAltitude)
                    val out = abs(look.x - w / 2) + look.radius - w / 2
                    if (out > 0) { past += step; if (out > over) { over = out; worst = at } }
                    if (look.visibility <= 0f) hidden += step
                    before?.let { b -> val v = hypot(look.x - b.x, look.y - b.y) / d / step; if (v > fastest) { fastest = v; fastestAt = at } }
                    before = look
                }
            }
            println("MOONWAY ${c.name}: $events risings and settings; past the side $past min in the year (worst $worst, %.0f dp); not shown though up $hidden min; fastest %.2f dp a minute ($fastestAt)"
                .format(java.util.Locale.ROOT, over / d, fastest))
            if (past > 0) wrong += "${c.name}: the disc is past the side for $past minutes of the year (worst $worst)"
            if (hidden > 0) wrong += "${c.name}: the Moon is up and not shown for $hidden minutes of the year"
            if (fastest > 12f) wrong += "${c.name}: the Moon runs, %.0f dp a minute ($fastestAt)".format(java.util.Locale.ROOT, fastest)
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
    private lateinit var s: SkyScene

    /** The total eclipse of 2 August 2027 over Makkah, the Sun nearly overhead: the Moon stands on the Sun in the picture too. */
    @Test fun inTheEclipseTheMoonStandsOnTheSun() {
        val d = 2.625f; val s = scene(places.first { it.name == "Makkah" }, LocalDate.of(2027, 8, 2))
        val g = SkyGeometry(s, 412f * d, 318f * d, 237f * d, 394f * d)
        var least = 9.0; var apart = 0f; var minute = 0
        for (m in 11 * 60..15 * 60) {
            val f = m / 1440.0; val look = MoonLook.at(s, g, f, 1f)
            val sunUp = Math.toRadians(SkyGeometry.apparent(s.elevationAt(f))); val moonUp = Math.toRadians(look.state.apparentAltitude + look.state.semidiameter)
            val turn = Math.toRadians(look.state.azimuth - 180 - s.panorama.acrossAt(f))
            val away = Math.toDegrees(kotlin.math.acos((kotlin.math.sin(sunUp) * kotlin.math.sin(moonUp) + kotlin.math.cos(sunUp) * kotlin.math.cos(moonUp) * kotlin.math.cos(turn)).coerceIn(-1.0, 1.0)))
            if (away < least) { least = away; minute = m; apart = hypot(look.x - g.x(f), look.y - g.y(0.0, f)) / d }
        }
        println("MOONWAY eclipse at Makkah, %d:%02d: %.2f° apart in the sky, %.1f dp in the picture".format(java.util.Locale.ROOT, minute / 60, minute % 60, least, apart))
        assertTrue("no eclipse found: $least° apart at the nearest", least < 0.1)
        assertTrue("the Moon is $apart dp from the Sun in the eclipse", apart < 2f)
    }
}
