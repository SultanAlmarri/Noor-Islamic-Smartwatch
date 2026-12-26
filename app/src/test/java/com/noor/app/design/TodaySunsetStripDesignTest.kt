package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SunSink
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.today.Terrain
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.prayer.astro.SunPath
import com.noor.testing.steadyComposeRule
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

/**
 * (0.33) The Sun going down and coming up on the home screen, as a film strip of a drag: the medium graphics over the
 * dunes and the low graphics, Dubai (setting and rising) and London (setting), 29 November 2026, every minute from 30
 * minutes before the true sunset to 3 after (from 3 before the true sunrise to 30 after), cropped round where the Sun
 * sets and drawn three times larger, one contact sheet per rule: 0.32's (a few minutes' dive), round 2's (a window in
 * space) and round 3's (the Sun each level shows, its turn capped). Software renders
 * (build/design/strip_*.png: the Canvas renderer, as phones below Android 13 draw the medium graphics), not device photos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
abstract class TodaySunsetStripDesignTest internal constructor(private val rules: List<SunSink.Rule>, part: Int = 0, parts: Int = 1) {
    /** (Round 11) Its contact sheets in several processes side by side ([com.noor.app.Part]). */
    private val cases = com.noor.app.Part(part, parts)
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun filmStrips() {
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
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES)
        h.theme = ThemeMode.DARK
        val date = LocalDate.of(2026, 11, 29)
        h.clock = date.atTime(12, 0).atZone(java.time.ZoneId.of("Asia/Dubai")).toInstant()
        h.start()
        val dir = File("build/design").apply { mkdirs() }
        // (0.33 round 3) The sheets, each under all three rules (0.32: strip_032_*, round 2: strip_033_*, round 3, the
        // visible Sun: strip_033b_*), made by the same code: Dubai setting and rising, London setting, at the medium and
        // low graphics.
        class Sheet(val city: String, val cityName: String, val zone: String, val morning: Boolean, val rule: SunSink.Rule)
        val sheets = rules.flatMap { r ->
            listOf(Sheet("dxb", "Dubai", "Asia/Dubai", false, r), Sheet("dxb", "Dubai", "Asia/Dubai", true, r), Sheet("lon", "London", "Europe/London", false, r))
        }
        for (sh in sheets) for ((level, lv) in listOf(SkyGraphics.MEDIUM to "medium_dunes", SkyGraphics.LOW to "low")) {
            if (!cases.mine()) continue
            val morning = sh.morning
            h.settings = RenderHarness.DUBAI.copy(manualCityId = sh.city, skyGraphics = level, scenery = Scenery.DUNES)
            val s0 = h.settings
            val place = PrayerProvider.place(s0)!!
            val profile = PrayerProvider.profile(s0, place)
            val day = DayCache(tables).get(s0, place, profile, date)
            val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            val path = SunPath.of(date, place.point, place.zone)
            fun crossing(morning: Boolean): Instant {
                var lo = path.start.epochSecond + if (morning) 0 else 12 * 3600L; var hi = lo + 12 * 3600L
                repeat(50) { val m = (lo + hi) / 2; if ((path.elevationAt(Instant.ofEpochSecond(m)) < -0.8333) == morning) lo = m else hi = m }
                return Instant.ofEpochSecond((lo + hi) / 2)
            }
            SunSink.ruleForTests = sh.rule
            try {
                val truth = crossing(morning)
                val minutes = if (morning) (-3..30) else (-30..3)
                val frames = ArrayList<Pair<Int, Bitmap>>()
                for (k in minutes) {
                    h.clock = truth.plusSeconds(k * 60L)
                    rule.mainClock.advanceTimeBy(1500)
                    rule.waitForIdle()
                    val root = rule.activity.window.decorView
                    val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bmp))
                    // Where the Sun goes under: the path's x at the true moment, on the header's horizon.
                    val v = MoonLook.viewForTests
                    val scene = SkyScene(path, events, h.clock, null, 18, false, Terrain.DUNES, 1L, 1L, latitude = place.point.latitude, longitude = place.point.longitude)
                    val g = SkyGeometry(scene, v[0], v[2], v[3], v[2] + 50f)
                    val dp = root.resources.displayMetrics.density
                    val cw = (60 * dp).toInt(); val ch = (40 * dp).toInt()
                    val cx = (g.x(path.fraction(truth)) - cw / 2).toInt().coerceIn(0, bmp.width - cw)
                    val cy = (v[2] - ch * 0.6f).toInt().coerceIn(0, bmp.height - ch)
                    frames += k to Bitmap.createScaledBitmap(Bitmap.createBitmap(bmp, cx, cy, cw, ch), cw * 3, ch * 3, true)
                    bmp.recycle()
                }
                val cols = 7; val fw = frames[0].second.width; val fh = frames[0].second.height; val gap = 6
                val rows = (frames.size + cols - 1) / cols
                val sheet = Bitmap.createBitmap(cols * (fw + gap) + gap, rows * (fh + gap) + gap + 60, Bitmap.Config.ARGB_8888)
                val c = Canvas(sheet); c.drawColor(Color.rgb(20, 20, 24))
                val paint = Paint().apply { color = Color.WHITE; textSize = 34f; isAntiAlias = true }
                val ruleName = when (sh.rule) { SunSink.Rule.TIMED_032 -> "0.32 (a few minutes' dive)"; SunSink.Rule.WINDOW_033A -> "0.33 round 2 (a window in space)"; SunSink.Rule.VISIBLE -> "0.33 round 3 (the visible Sun)"; SunSink.Rule.ON_PATH -> "0.36 (on its own path)"; SunSink.Rule.CENTRE -> "16 Dec 2026 (the disc's own path, the real pace)" }
                c.drawText("$ruleName · $lv · ${sh.cityName} 29 Nov 2026 · ${if (morning) "sunrise" else "sunset"} · minutes from the true ${if (morning) "sunrise" else "sunset"}", 12f, 44f, paint)
                for ((i, f) in frames.withIndex()) {
                    val x = gap + (i % cols) * (fw + gap); val y = 60 + gap + (i / cols) * (fh + gap)
                    c.drawBitmap(f.second, x.toFloat(), y.toFloat(), null)
                    c.drawText((if (f.first > 0) "+" else "") + f.first, x + 10f, y + 38f, paint)
                }
                File(dir, "strip_${when (sh.rule) { SunSink.Rule.TIMED_032 -> "032"; SunSink.Rule.WINDOW_033A -> "033"; SunSink.Rule.VISIBLE -> "033b"; SunSink.Rule.ON_PATH -> "036"; SunSink.Rule.CENTRE -> "1216" }}_${if (sh.city == "dxb") "" else "${sh.city}_"}${lv}_${if (morning) "rise" else "set"}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally { SunSink.ruleForTests = SunSink.Rule.CENTRE }
        }
    }
}

/** Today's rule: six strips. */
class TodaySunsetStripDesignTest1 : TodaySunsetStripDesignTest(listOf(SunSink.Rule.CENTRE))

// The four rules before it, 24 strips: only with -Pdrawings (app/test-drawings.txt).
private const val OLD_PARTS = 3
private val OldRules = SunSink.Rule.entries - SunSink.Rule.CENTRE
class TodaySunsetOldStripsDesignTest1 : TodaySunsetStripDesignTest(OldRules, 0, OLD_PARTS)
class TodaySunsetOldStripsDesignTest2 : TodaySunsetStripDesignTest(OldRules, 1, OLD_PARTS)
class TodaySunsetOldStripsDesignTest3 : TodaySunsetStripDesignTest(OldRules, 2, OLD_PARTS)
