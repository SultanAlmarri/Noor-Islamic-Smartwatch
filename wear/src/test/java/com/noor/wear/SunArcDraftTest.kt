package com.noor.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import com.noor.face.ArcDraft
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.FaceTemplates
import com.noor.wear.studio.StudioStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZonedDateTime

/** Draft pictures only, never to be committed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunArcDraftTest {
    @Test fun pictures() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val renderer = FaceRenderer(ctx, StudioStore.fonts(ctx)); val frame = FaceFrame()
        val dir = File("build/screenshots").apply { mkdirs() }
        val c = TestConfigs.dubai()
        val times = listOf(7 to 5, 9 to 30, 12 to 20, 15 to 30, 17 to 25, 22 to 0)
        for ((name, d) in listOf("sun" to FaceTemplates.SUN, "daylight" to FaceTemplates.DAYLIGHT)) for (px in listOf(384, 450)) {
            val sheet = Bitmap.createBitmap(px * times.size, px * 3, Bitmap.Config.ARGB_8888); val sc = Canvas(sheet)
            for (kind in 0..2) times.forEachIndexed { i, (h, m) ->
                ArcDraft.kind = kind
                val at = ZonedDateTime.of(2026, 12, 26, h, m, 0, 0, c.zone); val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val data = FaceData.build(d, c, at.toInstant(), at.zone, 0.76f, deviceArabic = false, health = FaceHealth(heartRate = 72, steps = 8_480))
                frame.set(h, m, 0, false); renderer.draw(Canvas(b), Rect(0, 0, px, px), d, data, frame)
                sc.drawBitmap(b, (i * px).toFloat(), (kind * px).toFloat(), null)
            }
            File(dir, "arc_${name}_${px / 2}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        ArcDraft.kind = 0
    }
}
