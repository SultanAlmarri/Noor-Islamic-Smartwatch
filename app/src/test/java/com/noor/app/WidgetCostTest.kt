package com.noor.app

import android.widget.RemoteViews
import com.noor.app.data.LocationMode
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) What one update of a widget costs: the pictures it hands the home screen (how many, how many bytes) and the
 * time to build them, for every kind and layout from its smallest size to a large one, as a home screen asks for it on
 * Android 12 and later (a layout for each size it may show the widget at, portrait and landscape, and each again a
 * little shorter: [Widgets.viewsFor]).
 *
 * Android refuses an update whose pictures together take more than one and a half screens of pixels (AppWidgetService:
 * 6 bytes for each pixel of the screen), and says so only in its log: the widget then simply stops changing. No update
 * may come near that: the sizes are handed over while they fit in three quarters of it ([Widgets.viewsFor]), which
 * every layout at its own size and at the full width of the screen does with all its sizes; made as tall as the
 * screen, a few leave their last size out. A report in build/widgets033/cost.txt. The times are this machine's (a JVM
 * drawing in software), to compare one layout with another, not a phone's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetCostTest {
    @Test fun everyWidgetsPicturesFitWellInsideWhatAndroidAllows() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val at = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val metrics = app.resources.displayMetrics
        // (AppWidgetServiceImpl.computeMaximumWidgetBitmapMemory: 6 × the screen's width × its height, in bytes.)
        val allowed = 6L * metrics.widthPixels * metrics.heightPixels
        val memory = RemoteViews::class.java.getMethod("estimateMemoryUsage")
        val report = StringBuilder("screen ${metrics.widthPixels}×${metrics.heightPixels} px, density ${metrics.density}; Android allows ${allowed / 1024} KB of pictures for one widget's update\n\n")
        val problems = ArrayList<String>()
        var worst = 0.0
        // Each layout as a home screen of four columns shows it: at its own size; filling the width at its own shape; and
        // as tall as the screen allows; with a landscape size beside each, as launchers report.
        for (kind in WidgetKind.entries) for (layout in kind.layouts) {
            val o = kind.defaults.copy(layout = layout, background = WidgetBackground.SKY, hijri = kind.prayers, gregorian = kind.prayers)
            val wide = 380
            val own = layout.baseW to layout.baseH
            val full = wide to (layout.baseH * wide / layout.baseW).coerceAtMost(700)
            val tall = wide to 700
            for ((name, portrait) in listOf("own" to own, "full width" to full, "tall" to tall)) {
                val landscape = (portrait.first * 9 / 5) to (portrait.second * 3 / 5).coerceAtLeast(56)
                val sizes = listOf(portrait, landscape)
                Widgets.printSized(app, kind, o, sizes, at)   // (once before the clock: fonts and tables loaded)
                val t0 = System.nanoTime()
                val (views, print) = Widgets.printSized(app, kind, o, sizes, at)!!
                val ms = (System.nanoTime() - t0) / 1_000_000.0
                val bytes = (memory.invoke(views) as Number).toLong()
                val share = bytes.toDouble() / allowed
                worst = maxOf(worst, share)
                // The same widget built again is the same to the last pixel (so it would not be handed over twice).
                val again = Widgets.printSized(app, kind, o, sizes, at)!!.second
                if (again != print) problems += "${kind.name}/${layout.name} $name: built twice, two fingerprints"
                // What Minhad counts for itself is what Android will count, and no size was left out to fit.
                if (Widgets.lastBytes > bytes || Widgets.lastBytes < bytes / 2) problems += "${kind.name}/${layout.name} $name: counted ${Widgets.lastBytes} bytes, Android ${bytes}"
                if (Widgets.lastLeftOut != 0 && name != "tall") problems += "${kind.name}/${layout.name} $name: ${Widgets.lastLeftOut} sizes left out"
                if (Widgets.lastLeftOut != 0) report.append("        (${Widgets.lastLeftOut} of its sizes left out to stay within three quarters)\n")
                report.append("%-6s %-8s %-10s %3d×%-3d + %3d×%-3d dp: %6d KB (%4.1f %% of what is allowed), built in %5.1f ms\n".format(
                    kind.name, layout.name, name, portrait.first, portrait.second, landscape.first, landscape.second, bytes / 1024, share * 100, ms))
                if (share > 0.76) problems += "${kind.name}/${layout.name} $name (${portrait.first}×${portrait.second}): ${bytes / 1024} KB, ${"%.0f".format(share * 100)} % of what Android allows"
            }
        }
        report.append("\nthe most: %.1f %% of what Android allows\n".format(worst * 100))
        // A home screen that asks for more sizes than fit (sixteen large ones): the sizes that fit are handed over, the
        // rest left out, and the update stays within what Android allows (it was refused whole until 0.32).
        run {
            val kind = WidgetKind.TODAY
            val o = kind.defaults.copy(layout = WidgetLayout.FULL)
            val many = (0 until 8).map { (380 + 6 * it) to (700 + 9 * it) }
            val views = Widgets.printSized(app, kind, o, many, at)!!.first
            val bytes = (memory.invoke(views) as Number).toLong()
            report.append("sixteen large sizes asked for: %d KB handed over (%.0f %%), %d sizes left out\n".format(bytes / 1024, bytes * 100.0 / allowed, Widgets.lastLeftOut))
            if (bytes > allowed) problems += "sixteen large sizes: $bytes bytes, more than Android allows"
            if (Widgets.lastLeftOut == 0) problems += "sixteen large sizes all fitted?"
        }
        File("build/widgets033").mkdirs()
        File("build/widgets033/cost.txt").writeText(report.toString() + "\n" + problems.joinToString("\n"))
        println(report)
        assertTrue("every widget's pictures within three quarters of what Android allows:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @After fun restore() { Widgets.sizeMaps = { true } }
}
