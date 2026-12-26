package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.noor.app.data.LocationMode
import com.noor.app.widget.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/** Not for the app: pictures for a choice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetAutoLookTest {
    private val out = File("build/widgets/auto").apply { mkdirs() }
    @Test fun pictures() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val at = ZonedDateTime.of(2026, 12, 26, 3, 46, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val d = app.resources.displayMetrics.density
        val say = StringBuilder()
        for ((w, h) in listOf(303 to 272, 303 to 200, 303 to 172, 360 to 176, 360 to 272, 250 to 232, 250 to 160, 176 to 176, 146 to 172)) {
            say.append("${w}x$h automatic: ${WidgetRender.autoLayout(WidgetKind.TODAY, w, h)}\n")
            for (l in WidgetKind.TODAY.layouts) {
                val s = minOf(w.toFloat() / l.baseW, h.toFloat() / l.baseH)
                var b: Built? = null
                val v = Widgets.previewBuilt(app, WidgetKind.TODAY, WidgetKind.TODAY.defaults.copy(layout = l), w, h, at) { b = it }!!
                say.append("  $l scale %.2f, reads from %.2f, smallest text %.1f dp, countdown ${b!!.design.count != null}\n".format(s, WidgetRender.legibleFrom(WidgetKind.TODAY, l), b!!.design.drawn.minOf { it.size }))
                val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
                WidgetChecks.lay(app, v, bmp.width, bmp.height).draw(Canvas(bmp))
                File(out, "${w}x${h}_$l.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        File(out, "say.txt").writeText(say.toString())
    }
}
