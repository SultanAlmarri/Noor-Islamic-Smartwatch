package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WearSync
import com.noor.app.widget.*
import com.noor.prayer.Prayer
import com.noor.prayer.sky.DayCurve
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * (26 December 2026) The Sun's path on the Sky widget is the one curve Minhad draws it with everywhere ([DayCurve]), its day's part
 * from horizon to horizon: the same in summer and in winter, in Dubai and in London. Measured in the drawing itself, along the gold
 * line, at the size it is placed at and at taller ones (build/widgets/curve). One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSunCurveTest {
    private val out = File("build/widgets/curve").apply { mkdirs() }

    @Test fun theSunsPathIsTheOneCurveEveryDayAndEverywhere() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL)
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>(); val report = StringBuilder()
        for ((city, zone) in listOf("dxb" to "Asia/Dubai", "lon" to "Europe/London")) {
            repo.setManualCity(city)
            for (day in listOf(LocalDate.of(2026, 6, 21), LocalDate.of(2026, 12, 21))) {
                val noon = day.atTime(12, 0).atZone(ZoneId.of(zone)).toInstant()
                val s = repo.settings.first()
                val scene = WidgetScene(s, PrayerProvider.place(s)!!, WearSync.configFor(s, noon.toEpochMilli(), app.container.timetables)!!, noon)
                val rise = scene.day.instant(Prayer.SHURUQ)!!.epochSecond; val set = scene.day.instant(Prayer.MAGHRIB)!!.epochSecond
                val marks = listOf(Prayer.DHUHR, Prayer.ASR).map { (scene.day.instant(it)!!.epochSecond - rise).toFloat() / (set - rise) }
                // (Late in the day: gold nearly all the way, and the Sun's glow away from where it is measured.)
                val at = Instant.ofEpochSecond(rise + ((set - rise) * 0.93).toLong())
                for ((w, h) in SIZES) {
                    var built: Built? = null
                    val views = Widgets.previewBuilt(app, WidgetKind.SKY, WidgetKind.SKY.defaults, w, h, at) { built = it }!!
                    val case = "$city $day ${w}x$h"
                    val arc = built!!.design.spots.firstOrNull { it.role == "arc" }?.box
                    if (arc == null) { problems += "$case: no arc (${built!!.design.layout})"; continue }
                    val pw = (w * d).toInt(); val ph = (h * d).toInt()
                    val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                    WidgetChecks.lay(app, views, pw, ph).draw(Canvas(bmp))
                    File(out, "${city}_${day.monthValue}_${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    // The spot is the arch with 10 (of its 360) above it and 4 under the horizon.
                    val u = built!!.design.scale * minOf(w / built!!.design.scale / 360f, h / built!!.design.scale / 176f)
                    val top = arc.top + 10f * u; val foot = arc.bottom - 4f * u
                    var most = 0f
                    for (i in 6..38) {
                        val f = i / 50f
                        val want = foot - (foot - top) * DayCurve.heightAt(DayCurve.CROSSING + (1 - 2 * DayCurve.CROSSING) * f).toFloat()
                        val got = goldAt(bmp, (arc.left + arc.width() * f) * d, want * d, 6f * u * d)?.div(d)
                        if (got == null) { problems += "$case: no gold line at %.2f of the day".format(Locale.ROOT, f); continue }
                        // (The dots of Dhuhr and Asr hide the line's own middle.)
                        if (marks.any { abs(f - it) < 0.03f }) continue
                        report.append("$case %.2f: %.2f dp, the curve %.2f\n".format(Locale.ROOT, f, got, want))
                        most = maxOf(most, abs(got - want))
                    }
                    report.append("$case: arch ${"%.1f".format(Locale.ROOT, foot - top)} dp high, at most ${"%.2f".format(Locale.ROOT, most)} dp off\n")
                    if (most > 0.5f) problems += "$case: the path runs up to %.2f dp beside the curve".format(Locale.ROOT, most)
                }
            }
        }
        File(out, "report.txt").writeText(report.toString())
        assertTrue("${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** Where the gold line's middle is in the column at [x], within [reach] of [y] (px); null without one. */
    private fun goldAt(bmp: Bitmap, x: Float, y: Float, reach: Float): Float? {
        val rows = ((y - reach).toInt().coerceAtLeast(0)..(y + reach).toInt().coerceAtMost(bmp.height - 1)).toList()
        val gold = rows.map { val p = bmp.getPixel(x.toInt(), it); ((p shr 16) and 255) - (p and 255) }
        val back = gold.sorted()[gold.size / 4]
        val over = gold.map { maxOf(0, it - back - 20).toFloat() }
        return if (over.sum() < 100f) null else rows.indices.sumOf { ((rows[it] + 0.5f) * over[it]).toDouble() }.toFloat() / over.sum()
    }

    private companion object { val SIZES = listOf(360 to 176, 330 to 200, 360 to 272, 400 to 400) }
}
