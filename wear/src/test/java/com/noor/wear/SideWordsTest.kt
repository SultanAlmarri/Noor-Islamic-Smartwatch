package com.noor.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import com.noor.prayer.text.Langs
import com.noor.wear.studio.StudioStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * 0.37 (night of 25 December 2026): the words of a face's two side places keep clear of the time between them. Horizon with
 * "Minhad" at its left read "Minhad 5:38 AM" as one line: the words filled the place, 0.03 of the radius from the time's.
 * Now they are at most 0.36 wide about the place's middle (0.53), unless a long word would fall under 10 dp on the smallest
 * watch: that one may fill the place, as before. Every element that is words, in every language, at the face's three sizes.
 * What was drawn: `build/screenshots/side_words.txt`; pictures `side_<element>_<lang>_<dp>.png` (software renders).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SideWordsTest {
    private class Said(val text: String, val x: Float, val width: Float, val size: Float)
    /** A canvas that notes every text it is asked to draw. */
    private class Recording(b: Bitmap) : Canvas(b) {
        val said = mutableListOf<Said>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { said += Said(text, x, paint.measureText(text), paint.textSize); super.drawText(text, x, y, paint) }
    }

    @Test fun theWordsBesideTheTimeKeepClearOfIt() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val renderer = FaceRenderer(ctx, StudioStore.fonts(ctx))
        val zone = TestConfigs.dubai().zone
        // A long date, a Friday, a two-figure hour; and a Wednesday in the year's longest Hijri month names.
        val moments = listOf(ZonedDateTime.of(2026, 12, 25, 5, 38, 0, 0, zone), ZonedDateTime.of(2027, 9, 22, 12, 28, 0, 0, zone), ZonedDateTime.of(2026, 11, 4, 22, 58, 0, 0, zone))
        val words = listOf(Element.LABEL, Element.DATE, Element.WEEKDAY, Element.HIJRI, Element.NEXT_PRAYER, Element.COUNTDOWN, Element.PRAYER_TIMES, Element.HEART_RATE, Element.STEPS)
        val health = FaceHealth(heartRate = 128, steps = 12_480)
        val wrong = linkedSetOf<String>()
        val small = sortedMapOf<Float, String>()
        val r = 240f
        val frame = FaceFrame()
        for (lang in Langs.shipped) for (digits in if (lang == Langs.AR || lang == Langs.UR) listOf(false, true) else listOf(false)) {
            val c = TestConfigs.dubai(lang.tag, digits)
            for (at in moments) for (e in words) for (size in listOf(ElementSize.S, ElementSize.M, ElementSize.L)) {
                // (The time in the middle and the two places beside it, nothing above or below.)
                val own = FaceTemplates.HORIZON.copy(slots = mapOf(Slot.CENTER to Placement(Element.TIME), Slot.LEFT to Placement(e, size), Slot.RIGHT to Placement(e, size)))
                fun said(d: com.noor.prayer.face.FaceDesign): List<Said> {
                    val canvas = Recording(Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888))
                    val data = FaceData.build(d, c, at.toInstant(), zone, 0.76f, deviceArabic = false, health = health)
                    frame.set(at.hour, at.minute, 0, false)
                    renderer.draw(canvas, Rect(0, 0, 480, 480), d, data, frame)
                    return canvas.said
                }
                val beside = said(own).filter { s -> abs(s.x - r) > 0.4f * r }.also { check(it.size >= 2) { "nothing drawn beside the time: $e" } }
                for (s in beside) {
                    val what = "${lang.tag}${if (digits) "-digits" else ""} ${e.id} ${size.id}: \"${s.text}\" ${"%.3f".format(s.width / r)} wide, ${"%.1f".format(s.size / r * 96)} dp on a 192 dp watch"
                    if (abs(abs(s.x - r) - 0.53f * r) > 0.5f) wrong += "not about its place's middle: $what"
                    // (A word that keeps its size of before: its place, and half a pixel for each letter, whose width is rounded.)
                    if (s.width > 0.4f * r + 0.5f * s.text.length) wrong += "wider than its place: $what"
                    if (s.width > 0.36f * r + 0.6f && s.size > 0.104f * r + 0.05f) wrong += "too near the time: $what"
                    if (s.size < 0.104f * r - 0.05f) small.merge(s.size / r * 96, what) { a, _ -> a }
                }
            }
        }
        File("build/screenshots").apply { mkdirs() }.resolve("side_words.txt").writeText("${wrong.size} wrong\n" + wrong.joinToString("\n") +
            "\n\nUnder 10 dp on a 192 dp watch, smallest first:\n" + small.values.joinToString("\n"))
        for (l in listOf("en", "de", "ar")) for ((name, e) in listOf("label" to Element.LABEL, "weekday" to Element.WEEKDAY)) for (dp in listOf(192, 240)) {
            val d = FaceTemplates.HORIZON.with(Slot.LEFT, Placement(e))
            val at = if (e == Element.LABEL) moments[0] else ZonedDateTime.of(2026, 12, 24, 5, 38, 0, 0, zone)
            val b = Bitmap.createBitmap(dp * 2, dp * 2, Bitmap.Config.ARGB_8888)
            frame.set(at.hour, at.minute, 0, false)
            renderer.draw(Canvas(b), Rect(0, 0, dp * 2, dp * 2), d, FaceData.build(d, TestConfigs.dubai(l, l == "ar"), at.toInstant(), zone, 0.76f, deviceArabic = false, health = health), frame)
            Shots.save(b, "side_${name}_${l}_$dp")
        }
        assertEquals(wrong.take(60).joinToString("\n") + "\n", 0, wrong.size)
    }
}
