package com.noor.app.ui.watch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.noor.app.ui.watch.studio.StudioRepository
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.hypot

/**
 * Minhad Studio's presets (0.32: the gallery's five, and the four of 0.31 it no longer offers, which a saved design or a
 * watch may still hold), each drawn by the shared `face` renderer, the code the watch's face draws with, at the Galaxy
 * Watch 5 Pro's size (450 px round, 1.0x), in English and Arabic, each with Western and with Arabic-Indic digits, by day
 * and by night, active and always-on. Heart rate and steps (Sport) drawn with a reading, and without one ("--").
 *
 * Checked on every picture, from the texts the renderer actually draws (their ink, measured with the very paint):
 * - the language: no Latin letter on an Arabic face, no Arabic letter on an English one; with Arabic-Indic digits no
 *   Western digit, with Western digits no Arabic-Indic one;
 * - every text lies inside the round screen (its ink's corners within the circle);
 * - no text is drawn over another (two texts whose ink overlaps by more than a sliver);
 * - the face is not blank; always-on lights less than the face and under 15 % of the screen (OLED guidance).
 * Pictures and contact sheets go to build/design/studio032 (software renders, for review; not how a watch shows them).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StudioPresetRenderTest {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 1L,
    )

    /** A canvas that notes every text it draws and where its ink lies (only plain, untransformed text is measured). */
    private class Recording(b: Bitmap) : Canvas(b) {
        class Drawn(val text: String, val ink: RectF)
        val drawn = mutableListOf<Drawn>()
        private val r = Rect()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            if (text.isNotBlank()) {
                paint.getTextBounds(text, 0, text.length, r)
                val w = paint.measureText(text)
                val left = when (paint.textAlign) { Paint.Align.CENTER -> x - w / 2f; Paint.Align.RIGHT -> x - w; else -> x }
                // The ink: the advance box's left plus the glyphs' own left bearing, to their right edge.
                val ink = RectF(left + r.left, y + r.top, left + r.left + r.width(), y + r.bottom)
                val m = matrix
                if (m.isIdentity) drawn += Drawn(text, ink)
            }
            super.drawText(text, x, y, paint)
        }
    }

    @Test fun everyPresetInBothLanguagesAndBothDigitSets() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val renderer = FaceRenderer(ctx, StudioRepository.fonts(ctx))
        val dir = File("build/design/studio032").apply { mkdirs() }
        val size = 450
        val half = size / 2f
        val bounds = Rect(0, 0, size, size)
        val latin = Regex("[A-Za-z]"); val western = Regex("[0-9]"); val indic = Regex("[٠-٩]")
        // (Arabic letters; not the Arabic-Indic digits nor their decimal and thousands signs, U+066B and U+066C, which
        // belong to the digit set an English face may choose: "٨٬٤٢١" steps.)
        val arabicLetter = Regex("[\\u0600-\\u065F\\u066A\\u066D-\\u06FF]")
        val problems = mutableListOf<String>()
        val moments = listOf("day" to ZonedDateTime.of(2026, 11, 16, 14, 9, 30, 0, ZoneId.of("Asia/Dubai")),
            "night" to ZonedDateTime.of(2026, 11, 16, 2, 41, 12, 0, ZoneId.of("Asia/Dubai")))
        val combos = listOf(
            "en" to (FaceLanguage.EN to FaceDigits.WESTERN), "en-indic" to (FaceLanguage.EN to FaceDigits.ARABIC),
            "ar" to (FaceLanguage.AR to FaceDigits.ARABIC), "ar-western" to (FaceLanguage.AR to FaceDigits.WESTERN),
        )
        val sheets = mutableMapOf<String, MutableList<Bitmap>>()
        var pictures = 0
        val presets = FaceTemplates.all + FaceTemplates.retired
        for (base in presets) for ((lang, ld) in combos) for ((when_, t) in moments) for (read in listOf(true, false)) {
            if (!read && !base.usesHealth) continue
            val name = base.id.removePrefix("tpl_") + if (read) "" else "_nodata"
            val d: FaceDesign = base.copy(language = ld.first, digits = ld.second)
            val health = if (read) FaceHealth(heartRate = 64, steps = 8421) else null
            val data = FaceData.build(d, dubai, t.toInstant(), t.zone, battery = 0.76f, health = health)
            val lit = IntArray(2)
            for ((i, ambient) in listOf(false, true).withIndex()) {
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Recording(bmp)
                renderer.draw(canvas, bounds, d, data, FaceFrame().set(t.hour, t.minute, t.second, ambient))
                pictures++
                lit[i] = litPixels(bmp)
                val tag = "$name $lang $when_${if (ambient) " always-on" else ""}"
                for (x in canvas.drawn) {
                    val s = x.text
                    if (ld.first == FaceLanguage.AR && latin.containsMatchIn(s)) problems += "$tag: Latin in \"$s\""
                    if (ld.first == FaceLanguage.EN && arabicLetter.containsMatchIn(s)) problems += "$tag: Arabic in \"$s\""
                    if (ld.second == FaceDigits.ARABIC && western.containsMatchIn(s)) problems += "$tag: Western digit in \"$s\""
                    if (ld.second == FaceDigits.WESTERN && indic.containsMatchIn(s)) problems += "$tag: Arabic-Indic digit in \"$s\""
                }
                if (!ambient) {
                    // Inside the round screen.
                    for (x in canvas.drawn) {
                        val far = listOf(x.ink.left to x.ink.top, x.ink.right to x.ink.top, x.ink.left to x.ink.bottom, x.ink.right to x.ink.bottom)
                            .maxOf { (px, py) -> hypot(px - half, py - half) }
                        if (far > half * 0.985f) problems += "$tag: \"${x.text}\" reaches the round edge (${"%.3f".format(far / half)} of the radius)"
                    }
                    // No text over another.
                    for (i1 in canvas.drawn.indices) for (i2 in i1 + 1 until canvas.drawn.size) {
                        val a = canvas.drawn[i1].ink; val b = canvas.drawn[i2].ink
                        val ix = minOf(a.right, b.right) - maxOf(a.left, b.left); val iy = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                        if (ix > 1.5f && iy > 1.5f) {
                            val share = ix * iy / minOf(a.width() * a.height(), b.width() * b.height()).coerceAtLeast(1f)
                            if (share > 0.04f) problems += "$tag: \"${canvas.drawn[i1].text}\" and \"${canvas.drawn[i2].text}\" overlap (${"%.0f".format(share * 100)} %)"
                        }
                    }
                }
                if (when_ == "day" && (lang == "en" || lang == "ar") && (read || !ambient)) {
                    val file = "${name}_${lang}${if (ambient) "_aod" else ""}"
                    File(dir, "$file.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    sheets.getOrPut("${lang}${if (ambient) "_aod" else ""}") { mutableListOf() } += bmp
                }
                if (when_ == "night" && lang == "en" && !ambient && read) sheets.getOrPut("en_night") { mutableListOf() } += bmp
                assertTrue("$tag: nothing drawn", canvas.drawn.isNotEmpty() || d.hands != Hands.NONE)
                // Heart rate and steps: the reading, or "--" for each while there is none.
                if (base.usesHealth && !ambient) {
                    val texts = canvas.drawn.map { it.text }
                    if (read) assertTrue("$tag: the reading is not drawn: $texts", texts.contains(data.heartRate) && texts.contains(data.steps) && data.heartRate != "--")
                    else assertTrue("$tag: no \"--\" for each: $texts", texts.count { it == FaceHealth.UNKNOWN } == 2)
                }
            }
            assertTrue("$name $lang $when_: the face is blank (${lit[0]} px)", lit[0] > size * size / 200)
            assertTrue("$name $lang $when_: always-on lights ${lit[1]} px against ${lit[0]}", lit[1] < size * size * 0.15 && lit[1] <= lit[0])
        }
        for ((k, list) in sheets) sheet(list, File(dir, "sheet_$k.png"))
        assertTrue("every preset, four ways, twice a day, active and always-on (and Sport without a reading)",
            pictures == (presets.size + presets.count { it.usesHealth }) * 4 * 2 * 2)
        assertTrue("Problems in the presets' pictures:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }

    /** Six faces a row, on black, 225 px each: for looking at them side by side. */
    private fun sheet(list: List<Bitmap>, to: File) {
        val tile = 225; val cols = 6; val rows = (list.size + cols - 1) / cols
        val out = Bitmap.createBitmap(cols * tile, rows * tile, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(Color.rgb(20, 22, 28))
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        list.forEachIndexed { i, b -> c.drawBitmap(b, null, RectF((i % cols) * tile + 4f, (i / cols) * tile + 4f, (i % cols + 1) * tile - 4f, (i / cols + 1) * tile - 4f), p) }
        to.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun litPixels(b: Bitmap): Int {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.count { (Color.red(it) + Color.green(it) + Color.blue(it)) > 60 }
    }
}
