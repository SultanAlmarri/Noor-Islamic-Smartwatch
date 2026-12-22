package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.HeroTuning
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.today.Terrain
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.astro.SunPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * (22 December 2026) The Sun's arch on the home screen: the header and path of before (the Sun's height, bent at its
 * foot) against room C (the text raised, the horizon lowered: [HeroTuning]) with the day drawn as a wave in time of
 * fullness k ([com.noor.app.ui.today.SimpleArch.waveKForTests]), Dubai and London in December and June, mid-afternoon,
 * under a 48 dp status bar (the owner's Samsung's shape under a 30 dp one, with the app's own wave), the whole header at
 * true scale with the Maghrib end three times larger (build/design/arch_*.png; software renders: the Canvas renderer),
 * with the measures of each line for the medium graphics' disc. A design sheet, not a lock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TodayArchCandidatesDesignTest(private val phone: String, private val inset: Int = 48, private val appOnly: Boolean = false, private val bottom: Int? = null) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A candidate: today's header and wave (the Sun's height, bent at its foot), or room C and the wave in time with fullness k. */
    private class Cand(val name: String, val today: Boolean, val k: Double)
    private val cands = if (appOnly) listOf(Cand("k0.18", false, 0.18))
        else listOf(Cand("today", true, 0.0), Cand("k0", false, 0.0), Cand("k0.10", false, 0.10), Cand("k0.18", false, 0.18))
    private class Case(val city: String, val name: String, val date: LocalDate)
    private val cases = listOf(Case("dxb", "Dubai Dec 22", LocalDate.of(2026, 12, 22)), Case("dxb", "Dubai Jun 21", LocalDate.of(2026, 6, 21)),
        Case("lon", "London Dec 22", LocalDate.of(2026, 12, 22)), Case("lon", "London Jun 21", LocalDate.of(2026, 6, 21)))

    @Test fun sheet() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            // (A phone's status bar: 48 dp, as on the 1080 x 2400 emulator, or the owner's Samsung's 30; Robolectric gives none.)
            TodayContent(u, androidx.compose.foundation.layout.PaddingValues(top = inset.dp, bottom = bottom?.dp ?: pad.calculateBottomPadding()), { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES, scrubHintDone = true)
        h.theme = ThemeMode.DARK
        h.clock = LocalDate.of(2026, 12, 22).atTime(16, 0).atZone(java.time.ZoneId.of("Asia/Dubai")).toInstant()
        h.start()
        val dir = File("build/design").apply { mkdirs() }
        val report = StringBuilder("phone $phone\n")
        val tiles = ArrayList<Triple<String, Bitmap, List<String>>>()
        val crops = ArrayList<Bitmap>()
        for (cs in cases) for (c in cands) {
            HeroTuning.textUp = if (c.today) 0.dp else null; HeroTuning.horizonDown = if (c.today) 0.dp else null
            com.noor.app.ui.today.SimpleArch.timeWaveForTests = !c.today
            com.noor.app.ui.today.SimpleArch.waveKForTests = c.k
            h.settings = RenderHarness.DUBAI.copy(manualCityId = cs.city, skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES, scrubHintDone = true)
            val s0 = h.settings
            val place = PrayerProvider.place(s0)!!
            val profile = PrayerProvider.profile(s0, place)
            val day = DayCache(tables).get(s0, place, profile, cs.date)
            val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            val path = SunPath.of(cs.date, place.point, place.zone)
            var lo = path.start.epochSecond + 12 * 3600L; var hi = lo + 12 * 3600L
            repeat(50) { val m = (lo + hi) / 2; if (path.elevationAt(Instant.ofEpochSecond(m)) < -0.8333) hi = m else lo = m }
            val sunset = Instant.ofEpochSecond((lo + hi) / 2)
            // Mid-afternoon: 60 % of the way from noon to the sunset.
            val noonAt = path.start.plusSeconds((0 until 1440).maxBy { path.elevationAt(path.start.plusSeconds(it * 60L)) } * 60L)
            h.clock = noonAt.plusSeconds(((sunset.epochSecond - noonAt.epochSecond) * 0.6).toLong())
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            val v = MoonLook.viewForTests
            val dp = root.resources.displayMetrics.density
            val header = Bitmap.createBitmap(bmp, 0, 0, bmp.width, (v[1] + 4 * dp).toInt().coerceAtMost(bmp.height))
            // The measures, for the medium graphics' disc (the render is the Canvas renderer's: its white core's path).
            val scene = SkyScene(path, events, h.clock, null, 18, place.point.latitude < 0, Terrain.DUNES, 1L, 1L, latitude = place.point.latitude, longitude = place.point.longitude)
            val w = v[0]; val hy = v[2]; val top = v[3]
            fun measures(r: Float): List<String> {
                val g = SkyGeometry(scene, w, hy, top, hy + (v[1] - hy) * 0.9f, r)
                // The line as drawn: the disc's centre every 20 s, resampled every 3 dp along it, on the screen only.
                val pts = ArrayList<Pair<Float, Float>>()
                var f = g.edgeStart
                while (f <= g.edgeEnd) { val x = g.discX(f, r); if (x in 0f..w) pts += x to g.discY(f, r); f += 20.0 / 86400 }
                val step = 3f * dp
                val rs = ArrayList<Pair<Float, Float>>(); rs += pts.first(); var acc = 0f
                for (i in 1 until pts.size) { acc += hypot(pts[i].first - pts[i - 1].first, pts[i].second - pts[i - 1].second); if (acc >= step) { rs += pts[i]; acc = 0f } }
                val ks = ArrayList<Float>()
                for (i in 1 until rs.size - 1) {
                    val a1 = atan2(rs[i].second - rs[i - 1].second, rs[i].first - rs[i - 1].first)
                    val a2 = atan2(rs[i + 1].second - rs[i].second, rs[i + 1].first - rs[i].first)
                    var da = a2 - a1; while (da > Math.PI) da -= (2 * Math.PI).toFloat(); while (da < -Math.PI) da += (2 * Math.PI).toFloat()
                    ks += abs(da)
                }
                val sharp = ks.max() / ks.average().toFloat()
                // Minutes the land covers the disc at sunset: from its lower edge on the horizon to the true sunset.
                val ts = path.fraction(sunset)
                var k = 0; while (k < 600 && g.discY(ts - k * 10.0 / 86400, r) + r > g.horizonUnder(ts - k * 10.0 / 86400)!!) k++
                val cover = k * 10 / 60f
                val speed = abs(g.discY(ts, r) - g.discY(ts - 60.0 / 86400, r)) / dp
                val across = abs(g.discX(ts, r) - g.discX(ts - 60.0 / 86400, r)) / dp
                // SunSinksTest: three minutes before the true sunset at least a sixth of the disc (2r/6) shows.
                val t3 = ts - 3.0 / 1440
                val sixth = (g.horizonUnder(t3)!! - (g.discY(t3, r) - r)) / (2 * r / 6)
                // Isha and Fajr under Maghrib and Shuruq (dp), and the night's depth at the screen's edge.
                fun at(p: Prayer) = events.firstOrNull { it.first == p }?.second?.let { path.fraction(it) }
                val isha = at(Prayer.ISHA)?.let { (g.discY(it, r) - g.discY(at(Prayer.MAGHRIB)!!, r)) / dp }
                val fajr = at(Prayer.FAJR)?.let { (g.discY(it, r) - g.discY(at(Prayer.SHURUQ)!!, r)) / dp }
                return listOf(String.format("bend %.1f  3 min: %.2f sixths  k %.2f  steeper by %.1f dp", sharp, sixth, g.waveSpec.k, g.waveSpec.sinkPx / dp),
                    String.format("covered %.0f min   at the horizon %.2f dp/min down, %.2f across", cover, speed, across),
                    "Isha ${isha?.let { "%.0f".format(it) } ?: "-"} dp under Maghrib, Fajr ${fajr?.let { "%.0f".format(it) } ?: "-"} under Shuruq")
            }
            val gpu = measures(SunDisc.radius(false, false, true, w, dp))
            val arch = (hy - top) / dp
            val label = listOf("${cs.name} · ${c.name} · arch ${"%.0f".format(arch)} dp · land ${"%.0f".format((v[1] - hy) / dp)} dp") + gpu
            // Each level's own wave (the fullness k is raised where the arch is low against that level's disc).
            val levels = listOf("high" to SunDisc.radius(true, false, false, w, dp), "core" to SunDisc.radius(false, false, false, w, dp),
                "low" to SunDisc.radius(false, true, false, w, dp)).joinToString("  ") { (n, rr) ->
                val gl = SkyGeometry(scene, w, hy, top, hy + (v[1] - hy) * 0.9f, rr); "$n k ${"%.2f".format(gl.waveSpec.k)} +${"%.1f".format(gl.waveSpec.sinkPx / dp)}dp" }
            report.append("${cs.name} | ${c.name} | arch ${"%.1f".format(arch)} dp | ${gpu.joinToString(" | ")} | $levels\n")
            File(dir, "arch_${phone}_${cs.city}_${cs.date.monthValue}_${c.name}.png").outputStream().use { header.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // The Maghrib end, three times larger (nearest neighbour): 80 x 44 dp round where the path meets the horizon.
            val gx = SkyGeometry(scene, w, hy, top, hy + (v[1] - hy) * 0.9f, SunDisc.radius(false, false, false, w, dp))
            val ex = gx.discX(path.fraction(sunset), 0f)
            val cw = (80 * dp).toInt(); val ch = (44 * dp).toInt()
            val cx = (ex - cw / 2).toInt().coerceIn(0, bmp.width - cw); val cy = (hy - ch * 0.55f).toInt().coerceIn(0, bmp.height - ch)
            val crop = Bitmap.createScaledBitmap(Bitmap.createBitmap(bmp, cx, cy, cw, ch), cw * 3, ch * 3, false)
            File(dir, "arch_${phone}_${cs.city}_${cs.date.monthValue}_${c.name}_maghrib3x.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tiles += Triple("", header, label)
            crops += crop
            bmp.recycle()
        }
        HeroTuning.textUp = null; HeroTuning.horizonDown = null
        com.noor.app.ui.today.SimpleArch.timeWaveForTests = true; com.noor.app.ui.today.SimpleArch.waveKForTests = null
        // The sheet: a row per case, a column per candidate, at half size, the measures under each.
        val sc = 0.5f
        val tw = (tiles[0].second.width * sc).toInt(); val th = (tiles.maxOf { it.second.height } * sc).toInt()
        val text = 4 * 30 + 10; val gap = 12
        val sheet = Bitmap.createBitmap(cands.size * (tw + gap) + gap, cases.size * (th + text + gap) + gap, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet); cv.drawColor(Color.rgb(20, 20, 24))
        val paint = Paint().apply { color = Color.WHITE; textSize = 22f; isAntiAlias = true }
        for ((i, t) in tiles.withIndex()) {
            val x = gap + (i % cands.size) * (tw + gap); val y = gap + (i / cands.size) * (th + text + gap)
            cv.drawBitmap(Bitmap.createScaledBitmap(t.second, tw, (t.second.height * sc).toInt(), true), x.toFloat(), y.toFloat(), null)
            for ((j, line) in t.third.withIndex()) cv.drawText(line, x + 4f, y + th + 26f + j * 30f, paint)
        }
        // The Maghrib ends at 3x: a row per case, a column per candidate.
        val cwid = crops[0].width; val chei = crops[0].height
        val cs2 = Bitmap.createBitmap(cands.size * (cwid + gap) + gap, cases.size * (chei + gap + 34) + gap, Bitmap.Config.ARGB_8888)
        val cc = Canvas(cs2); cc.drawColor(Color.rgb(20, 20, 24))
        for ((i, b) in crops.withIndex()) {
            val x = gap + (i % cands.size) * (cwid + gap); val y = gap + (i / cands.size) * (chei + gap + 34)
            cc.drawText(tiles[i].third[0].substringBefore(" · arch"), x + 4f, y + 26f, paint)
            cc.drawBitmap(b, x.toFloat(), (y + 34).toFloat(), null)
        }
        File(dir, "arch_maghrib3x_$phone.png").outputStream().use { cs2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "arch_sheet_$phone.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "arch_measures_$phone.txt").writeText(report.toString())
        println(report)
    }
}

@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TodayArchCandidates411DesignTest : TodayArchCandidatesDesignTest("411dp")

@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class TodayArchCandidates360DesignTest : TodayArchCandidatesDesignTest("360dp")

/** (22 December 2026) The owner's phone: a Samsung, 1080 x 2520 (2.33:1), its status bar some 30 dp: the app's own header and wave. */
@Config(sdk = [34], qualifiers = "w411dp-h960dp-xxhdpi")
class TodayArchSamsung411DesignTest : TodayArchCandidatesDesignTest("samsung411dp", inset = 30, appOnly = true)

/** The same with Samsung's own default, the three-button bar (48 dp) under the 78 dp tab bar: 126 dp at the foot, as measured on the emulator. */
@Config(sdk = [34], qualifiers = "w411dp-h960dp-xxhdpi")
class TodayArchSamsungButtons411DesignTest : TodayArchCandidatesDesignTest("samsungbtn411dp", inset = 30, appOnly = true, bottom = 126)

@Config(sdk = [34], qualifiers = "w360dp-h840dp-xxhdpi")
class TodayArchSamsungButtons360DesignTest : TodayArchCandidatesDesignTest("samsungbtn360dp", inset = 30, appOnly = true, bottom = 126)

@Config(sdk = [34], qualifiers = "w360dp-h840dp-xxhdpi")
class TodayArchSamsung360DesignTest : TodayArchCandidatesDesignTest("samsung360dp", inset = 30, appOnly = true)
