package com.noor.app.ui.today

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import kotlin.math.hypot
import kotlin.math.max

/**
 * (22 December 2026, the lead, of the release screenshot: with the horizon lowered, the hint "Drag the sky to follow the
 * Sun" cut across the line and touched the Shuruq and Maghrib marks.) In December and June, at Dubai, Makkah, London
 * and Sydney, on 360 and 411 dp phones of common heights, at text sizes 1, 1.3 and 2, and for the header's text ending
 * anywhere from 10 dp above to 30 dp below its first estimate (the languages' and fonts' real heights lie in there): the
 * capsule's box (the room it is centred in, as wide as it can be; the band it takes, [ScrubHint.BAND_DP] high) never
 * meets a mark (its glow, [PrayerMarkLook.GLOW_DP], and 2 dp of sky) nor the line (its glow, 3 dp). And it is still
 * shown in most of them (printed by phone, text size and month).
 */
class ScrubHintClearTest {
    private class Place(val name: String, val point: GeoPoint, val zone: String, val profile: String)
    private val places = listOf(
        Place("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", Profiles.DUBAI_IACAD.id),
        Place("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", Profiles.MWL.id),
        Place("London", GeoPoint(51.5074, -0.1278), "Europe/London", Profiles.MWL.id),
        Place("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id),
    )

    private fun scene(p: Place, date: LocalDate): SkyScene {
        val cfg = WatchConfig(point = p.point, zoneId = p.zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = p.profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, p.point, ZoneId.of(p.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.point.latitude < 0, Terrain.DUNES, 1L, 7L,
            latitude = p.point.latitude, longitude = p.point.longitude)
    }

    @Test fun theHintNeverMeetsTheLineOrAMark() {
        // (width, height, status bar, bottom: tab bar and navigation) in dp: the 1080 x 2400 emulator, the owner's Samsung
        // (2.33:1, buttons or gestures), a 360 x 800 and a 360 x 740 phone.
        val phones = listOf(listOf(411f, 914f, 48f, 126f), listOf(411f, 914f, 30f, 112f), listOf(360f, 840f, 30f, 126f), listOf(360f, 800f, 24f, 112f), listOf(360f, 740f, 24f, 112f))
        val d = 2.625f
        val stats = sortedMapOf<String, IntArray>(); val rooms = HashMap<String, ArrayList<Float>>()
        val failures = ArrayList<String>(); var cases = 0; var shown = 0; var oldMeets = 0
        for (p in places) for (date in listOf(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 6, 1))) {
            val sc = scene(p, date)
            for ((wDp, hDp, topDp, bottomDp) in phones) for (fs in listOf(1f, 1.3f, 2f)) {
                val home = HomeLayout.of(hDp.dp, topDp.dp, bottomDp.dp, fs, wDp.dp)
                val hero = HeroGeometry(topDp.dp, home.heroHeight)
                if (hero.sideBySide) continue                                    // no hint there
                var tb = hero.textBottom - 10.dp
                while (tb <= hero.textBottom + 30.dp) {
                    val horizon = hero.horizonFor(tb)
                    val arcTop = hero.arcTop(tb, horizon)
                    val h = home.heroHeight
                    val layout = SceneLayout(cloudTop = (arcTop - 8.dp) / h, arcTop = arcTop / h, horizon = horizon / h, ground = hero.ground / h)
                    val headerPx = h.value * d; val w = wDp * d
                    val hintBottom = hero.hintBottom.value * d
                    val at = ScrubHint.place(sc, layout, headerPx, w, d, hintBottom)
                    val l = at?.left ?: 0f; val r = at?.right ?: 0f
                    val bottom = at?.bottom ?: headerPx; val top = ScrubHint.top(bottom, d)
                    cases++
                    val key = "${wDp.toInt()}x${hDp.toInt()}/${topDp.toInt()} text $fs ${if (date.monthValue == 12) "Dec" else "Jun"}"
                    val st = stats.getOrPut(key) { IntArray(2) }; st[0]++
                    rooms.getOrPut(key) { ArrayList() } += (r - l) / d
                    val what = "${p.name} $date ${wDp.toInt()}x${hDp.toInt()} top ${topDp.toInt()} text ${fs}, text bottom ${tb.value.toInt()} dp"
                    if (at != null) {
                        if (r - l < ScrubHint.MIN_ROOM_DP * d || bottom > headerPx - ScrubHint.FOOT_DP * d + 0.5f) failures += "$what: placed in too little room"
                        shown++; st[1]++
                        fun away(x: Float, y: Float): Float = hypot(max(0f, max(l - x, x - r)), max(0f, max(top - y, y - bottom))) / d
                        val g = SkyGeometry(sc, w, headerPx * layout.horizon, headerPx * layout.arcTop, headerPx * layout.ground)
                        var f = g.edgeStart; var nearLine = Float.MAX_VALUE
                        while (f <= g.edgeEnd) { val o = prayerMark(sc, g, f); nearLine = minOf(nearLine, away(o.x, o.y)); f += 15.0 / 86400 }
                        if (nearLine < 3f) failures += "$what: the line ${"%.1f".format(nearLine)} dp from the capsule"
                        for ((pr, t) in sc.events) {
                            val m = sc.path.fraction(t)
                            if (m < g.edgeStart || m > g.edgeEnd) continue
                            val o = prayerMark(sc, g, m)
                            val a = away(o.x, o.y)
                            if (a < PrayerMarkLook.GLOW_DP + 2f) failures += "$what: the $pr mark ${"%.1f".format(a)} dp from the capsule"
                        }
                    }
                    // The rule until now (Fajr and Isha only), for the record: how often it met the line or a mark.
                    if (oldMeets(sc, layout, headerPx, w, d, hintBottom)) oldMeets++
                    tb += 5.dp
                }
            }
        }
        for ((k, v) in stats) println("ScrubHintClearTest $k: shown ${v[1]} of ${v[0]}, room ${rooms.getValue(k).min().toInt()} to ${rooms.getValue(k).max().toInt()} dp")
        println("ScrubHintClearTest: $cases cases, the hint shown in $shown; the old rule's capsule met the line or a mark in $oldMeets")
        assertTrue(failures.take(30).joinToString("\n"), failures.isEmpty())
        assertTrue("shown in only $shown of $cases", shown >= cases * 0.7)
    }

    /** 0.27's room: only Fajr's and Isha's marks kept out of it. */
    private fun oldMeets(sc: SkyScene, layout: SceneLayout, headerPx: Float, w: Float, d: Float, hintBottom: Float): Boolean {
        val g = SkyGeometry(sc, w, headerPx * layout.horizon, headerPx * layout.arcTop, headerPx * layout.ground)
        val band = headerPx - hintBottom - 56 * d
        val ring = 20 * d
        var l = 24 * d; var r = w - l
        for ((p, t) in sc.events) if (p == Prayer.FAJR || p == Prayer.ISHA) {
            val f = sc.path.fraction(t)
            val x = g.x(f); val y = g.y(sc.elevationAt(f), f)
            if (y + ring < band) continue
            if (x < w / 2f) l = maxOf(l, x + ring) else r = minOf(r, x - ring)
        }
        if (r - l < 120 * d) return false
        for ((_, t) in sc.events) {
            val o = prayerMark(sc, g, sc.path.fraction(t))
            if (o.x > l - 8.5f * d && o.x < r + 8.5f * d && o.y > band - 8.5f * d && o.y < headerPx - hintBottom + 8.5f * d) return true
        }
        return false
    }

    private operator fun Dp.div(other: Dp): Float = this.value / other.value
}
