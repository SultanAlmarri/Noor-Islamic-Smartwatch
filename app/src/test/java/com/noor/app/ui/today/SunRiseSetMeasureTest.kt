package com.noor.app.ui.today

import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * (16 December 2026) A measurement, not a lock: where the home screen's Sun is drawn every 10 seconds through today's
 * sunrise and sunset in Dubai (DIFC), for each level's visible disc, on the common phone's arch and a tall one. Writes
 * app/build/sun-1216/<case>.csv (time, true and apparent elevation, the path's point, the disc's centre, the horizon
 * under it, how much of the disc shows, and its speed on screen).
 */
class SunRiseSetMeasureTest {
    private val d = 2.625f
    private val zone = ZoneId.of("Asia/Dubai")
    private val difc = GeoPoint(25.2116, 55.2797)

    private fun scene(date: LocalDate, rim: FloatArray?): SkyScene {
        val cfg = WatchConfig(point = difc, zoneId = zone.id, placeEn = "x", placeAr = null, fromGps = false,
            profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, difc, zone)
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, false, Terrain.DUNES, 1L, 7L,
            latitude = difc.latitude, longitude = difc.longitude, rim = rim)
    }

    @Test fun measure() {
        val out = listOf(File("build"), File("app/build")).first { it.isDirectory }.let { File(it, "sun-1216") }.also { it.mkdirs() }
        val date = LocalDate.of(2026, 12, 16)
        val screens = listOf("28dp" to floatArrayOf(1080f, 840f, 766.5f, 1039f), "137dp" to floatArrayOf(1080f, 888f, 528f, 1128f))
        val summary = StringBuilder()
        for (rule in listOf(SunSink.Rule.ON_PATH, SunSink.Rule.CENTRE)) for ((sn, s) in screens) for ((rn, rim) in listOf("level" to null, "dunes" to HorizonRim.DUNES_HIGH)) {
            val sc = scene(date, rim)
            val tag = if (rule == SunSink.Rule.ON_PATH) "before" else "after"
            summary.append("== $tag $sn $rn: events ").append(sc.events.joinToString { "${it.first}=${it.second.atZone(zone).toLocalTime()}" }).append('\n')
            val levels = listOf("high" to 0.0135f * SunLift.FOCAL * s[0], "gpu" to SunSink.GPU_DISC_DP * d, "core" to SunSink.CORE_DP * d, "low" to SunDisc.LOW_DP * d)
            for ((ln, r) in levels) for ((wn, from, to) in listOf(Triple("rise", "06:30", "08:30"), Triple("set", "16:00", "18:00"))) {
                // (0.36's path was the point Sun's, whatever the level; since 16 December each level's path is its disc's.)
                SunSink.ruleForTests = rule
                val g = try { SkyGeometry(sc, s[0], s[1], s[2], s[3], if (rule == SunSink.Rule.CENTRE) r else 0f) } finally { SunSink.ruleForTests = SunSink.Rule.CENTRE }
                val csv = StringBuilder("time,el,app,pathX,pathY,discX,discY,horizon,shown,speedPxPerMin,discMinusPath\n")
                fun f(hm: String, sec: Int): Double {
                    val (h, m) = hm.split(":").map { it.toInt() }
                    val t = ZonedDateTime.of(date, java.time.LocalTime.of(h, m), zone).toInstant().plusSeconds(sec.toLong())
                    return sc.path.fraction(t)
                }
                var prev: FloatArray? = null
                var maxSpeed = 0f; var maxSpeedAt = ""; var lastShown = -1f; var firstGoneAt = ""; var firstShowAt = ""; var maxOff = 0f
                val total = ((f(to, 0) - f(from, 0)) * 86400).toInt()
                for (sec in 0..total step 10) {
                    val fr = f(from, sec)
                    val el = sc.elevationAt(fr)
                    val px = g.x(fr); val py = g.y(el, fr)
                    val dx = g.discX(fr, r); val dy = g.discY(fr, r)
                    val hz = g.horizonUnder(fr) ?: s[1]
                    val shown = SunSink.seen(dy, hz, r)
                    val sp = prev?.let { kotlin.math.hypot(dx - it[0], dy - it[1]) * 6f } ?: 0f
                    val off = kotlin.math.hypot(dx - px, dy - py)
                    val clock = sc.instantAt(fr).atZone(zone).toLocalTime().toString()
                    if (sp > maxSpeed) { maxSpeed = sp; maxSpeedAt = clock }
                    if (off > maxOff) maxOff = off
                    if (wn == "set" && shown <= 0f && lastShown > 0f) firstGoneAt = clock
                    if (wn == "rise" && shown > 0f && lastShown <= 0f && lastShown >= 0f) firstShowAt = clock
                    lastShown = shown
                    csv.append(String.format(Locale.ROOT, "%s,%.4f,%.4f,%.2f,%.2f,%.2f,%.2f,%.2f,%.3f,%.3f,%.2f\n", clock, el, SkyGeometry.apparent(el), px, py, dx, dy, hz, shown, sp, off))
                    prev = floatArrayOf(dx, dy)
                }
                File(out, "${tag}_${sn}_${rn}_${ln}_$wn.csv").writeText(csv.toString())
                summary.append(String.format(Locale.ROOT, "$tag %s %s %s r=%.1f px: max speed %.2f px/min at %s; disc off its path point at most %.1f px; %s\n",
                    ln, wn, sn, r, maxSpeed, maxSpeedAt, maxOff, if (wn == "set") "gone at $firstGoneAt" else "first shows at $firstShowAt"))
            }
        }
        File(out, "summary.txt").writeText(summary.toString())
        println(summary)
    }
}
