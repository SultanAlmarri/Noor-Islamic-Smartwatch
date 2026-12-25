package com.noor.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.hypot

/**
 * 0.37 (25 December 2026): a face with "Today's times" on it, late at night: at 23:00 on a Thursday, a Friday and a Saturday,
 * after midnight before Fajr, and in the far north in summer, where there is no Isha or no night at all. In every language and
 * its digits, with 12 and 24 hours, awake and always-on, at the face's three sizes: every word stands whole inside the round
 * edge, none runs into another, no Latin letter stands on an Arabic or Urdu face, the strip's times are the engine's next ones,
 * and Jumu'ah is the name of a Friday's Dhuhr alone. What was drawn: `build/screenshots/after_isha.txt` and `after_isha*.png`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FaceAfterIshaTest {
    private class Said(val text: String, val box: RectF, val size: Float)

    /** A canvas that notes every text it is asked to draw, with the room its letters take. */
    private class Recording(b: Bitmap) : Canvas(b) {
        val said = mutableListOf<Said>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            val w = paint.measureText(text)
            val left = when (paint.textAlign) { Paint.Align.LEFT -> x; Paint.Align.RIGHT -> x - w; else -> x - w / 2 }
            // (The ink's height; its width as the letters are set.)
            val ink = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
            if (said.none { it.text == text && it.box.left == left && it.box.bottom == y + ink.bottom }) said += Said(text, RectF(left, y + ink.top, left + w, y + ink.bottom), paint.textSize)
            super.drawText(text, x, y, paint)
        }
    }

    private class Moment(val name: String, val config: WatchConfig, val at: ZonedDateTime)

    private fun north(place: String, zone: String, lat: Double, lon: Double, rule: HighLatitudeRule) = WatchConfig(GeoPoint(lat, lon, 0.0), zone, place, null, false,
        Profiles.MWL.id, null, rule, emptyMap(), 0, "en", false, true, 0L, countryCode = "FI")

    private val dubai = TestConfigs.dubai()
    private val dxb: ZoneId = dubai.zone
    private val helsinki = north("Helsinki", "Europe/Helsinki", 60.17, 24.94, HighLatitudeRule.NONE)
    private val tromso = north("Tromso", "Europe/Oslo", 69.65, 18.96, HighLatitudeRule.NONE)
    private fun moments(): List<Moment> = listOf(
        Moment("Thursday 23:00", dubai, ZonedDateTime.of(2026, 12, 24, 23, 0, 0, 0, dxb)),
        Moment("Friday 23:00", dubai, ZonedDateTime.of(2026, 12, 25, 23, 0, 0, 0, dxb)),
        Moment("Saturday 23:00", dubai, ZonedDateTime.of(2026, 12, 26, 23, 0, 0, 0, dxb)),
        Moment("Friday 02:30", dubai, ZonedDateTime.of(2026, 12, 25, 2, 30, 0, 0, dxb)),
        Moment("Saturday 02:30", dubai, ZonedDateTime.of(2026, 12, 26, 2, 30, 0, 0, dxb)),
        Moment("no Isha 23:00", helsinki, ZonedDateTime.of(2027, 6, 24, 23, 0, 0, 0, helsinki.zone)),
        Moment("no Isha 01:00", helsinki, ZonedDateTime.of(2027, 6, 25, 1, 0, 0, 0, helsinki.zone)),
        Moment("no night 23:00", tromso, ZonedDateTime.of(2027, 6, 24, 23, 0, 0, 0, tromso.zone)),
        Moment("no day 23:00", tromso, ZonedDateTime.of(2026, 12, 24, 23, 0, 0, 0, tromso.zone)),
        Moment("angle rule 23:00", tromso.copy(highLatitudeRule = HighLatitudeRule.ANGLE_BASED), ZonedDateTime.of(2027, 6, 24, 23, 0, 0, 0, tromso.zone)),
    )

    private fun p(e: Element, size: ElementSize = ElementSize.M) = Placement(e, size)
    /** Where the strip can stand, as somebody makes it in the Studio from the first face. */
    private fun designs(size: ElementSize): Map<String, FaceDesign> = mapOf(
        "strip" to FaceTemplates.HORIZON.copy(slots = mapOf(Slot.UPPER to p(Element.DATE, ElementSize.S), Slot.TOP to p(Element.NEXT_PRAYER), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.PRAYER_TIMES, size), Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S))),
        "top" to FaceTemplates.HORIZON.copy(slots = mapOf(Slot.UPPER to p(Element.HIJRI, ElementSize.S), Slot.TOP to p(Element.PRAYER_TIMES, size), Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.NEXT_PRAYER))),
        "edges" to FaceTemplates.HORIZON.copy(slots = mapOf(Slot.UPPER to p(Element.PRAYER_TIMES, size), Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.LOWER to p(Element.PRAYER_TIMES, size))),
        "sides" to FaceTemplates.HORIZON.copy(slots = mapOf(Slot.LEFT to p(Element.PRAYER_TIMES, size), Slot.CENTER to p(Element.TIME), Slot.RIGHT to p(Element.BATTERY), Slot.BOTTOM to p(Element.HIJRI))),
        "timetable" to FaceTemplates.TIMETABLE.with(Slot.CENTER, p(Element.PRAYER_TIMES, size)),
        // (0.38: with a word at the foot, where "Tomorrow" stands on the first.)
        "timetable, foot" to FaceTemplates.TIMETABLE.with(Slot.CENTER, p(Element.PRAYER_TIMES, size)).with(Slot.LOWER, p(Element.LABEL, ElementSize.S)),
    )

    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val renderer = FaceRenderer(ctx, StudioStore.fonts(ctx))
    private val frame = FaceFrame()

    private fun draw(c: Canvas, px: Int, d: FaceDesign, w: WatchConfig, at: ZonedDateTime, ambient: Boolean): FaceData {
        val data = FaceData.build(d, w, at.toInstant(), at.zone, 0.76f, deviceArabic = false, health = FaceHealth(heartRate = 128, steps = 12_480))
        frame.set(at.hour, at.minute, 0, ambient)
        renderer.draw(c, Rect(0, 0, px, px), d, data, frame)
        return data
    }

    @Test fun theTimesOnAFaceLateAtNight() {
        val wrong = linkedSetOf<String>(); val small = sortedMapOf<Float, String>(); val gaps = sortedMapOf<Float, String>()
        val lines = mutableListOf<String>()
        val latin = Regex("[A-Za-z]")
        for (px in listOf(384, 480)) for (lang in Langs.shipped) for (digits in if (lang == Langs.AR || lang == Langs.UR || lang == Langs.BN) listOf(false, true) else listOf(false)) for (h24 in listOf(false, true)) {
            for (m in moments()) for (size in listOf(ElementSize.S, ElementSize.M, ElementSize.L)) for ((dn, design) in designs(size)) for (ambient in listOf(false, true)) {
                val c = m.config.copy(language = lang.tag, arabicDigits = digits, use24h = h24)
                val d = design.copy(ambient = if (ambient) Ambient.DIMMED else design.ambient)
                val canvas = Recording(Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888))
                val data = draw(canvas, px, d, c, m.at, ambient)
                val r = px / 2f; val dp = 192f / px
                val what = "$dn ${size.id}, ${m.name}, ${lang.tag}${if (digits) "-digits" else ""}, ${if (h24) 24 else 12} h${if (ambient) ", always-on" else ""}, $px px"
                for (s in canvas.said) {
                    // (In the ring's own thickness from the edge, 0.045 of the radius, no word may stand.)
                    val far = listOf(s.box.left, s.box.right).maxOf { x -> listOf(s.box.top, s.box.bottom).maxOf { y -> hypot(x - r, y - r) } } / r
                    if (far > 0.955f) wrong += "into the edge (%.3f): $what: ${s.text}".format(java.util.Locale.ROOT, far)
                    if (lang.rtl && latin.containsMatchIn(s.text)) wrong += "Latin letters: $what: ${s.text}"
                    if (s.size * dp < 10f) small.merge(s.size * dp, "$what: ${s.text}") { a, _ -> a }
                }
                for (i in canvas.said.indices) for (j in 0 until i) {
                    val a = canvas.said[i]; val b = canvas.said[j]
                    val dx = maxOf(a.box.left - b.box.right, b.box.left - a.box.right); val dy = maxOf(a.box.top - b.box.bottom, b.box.top - a.box.bottom)
                    val gap = maxOf(dx, dy) * dp
                    if (gap < 0f) wrong += "over each other: $what: ${a.text} | ${b.text}"
                    if (gap < 3f) gaps.merge(gap, "$what: ${a.text} | ${b.text}") { x, _ -> x }
                }
                // The times: the engine's next ones, and on the timetable the day's own.
                val coming = (-1L..5L).map { m.at.toLocalDate().plusDays(it) }.flatMap { day -> Prayer.entries.mapNotNull { q -> c.day(day).instant(q)?.let { Triple(q, day, it) } } }
                    .filter { it.third.isAfter(m.at.toInstant()) }.sortedBy { it.third }
                fun name(q: Prayer, day: LocalDate) = data.text.name(q, day)
                if (!dn.startsWith("timetable")) {
                    val told = coming.take(3).map { (q, day, at) -> name(q, day) to data.text.clock(at.atZone(c.zone)) }
                    val strip = data.coming.map { it.name to it.time }
                    if (strip != told) wrong += "not the coming times: $what: $strip, the engine: $told"
                    val count = when (dn) { "edges" -> 2; "sides" -> 1; else -> 3 }.coerceAtMost(told.size)
                    for ((l, t) in data.coming.zip(told).take(count)) {
                        if (canvas.said.none { it.text == l.name || it.text == l.short }) wrong += "not drawn: $what: ${l.name}"
                        if (canvas.said.none { it.text == t.second }) wrong += "not drawn: $what: ${t.second}"
                    }
                }
                // The whole day's list (0.38): the next day's from the last time on, and "Tomorrow" with it; never else.
                val today = m.at.toLocalDate(); val listDay = coming.first().second
                val word = data.text.words.tomorrow
                if (canvas.said.count { it.text == word } != (if (dn.startsWith("timetable") && listDay != today) 1 else 0)) wrong += "tomorrow said ${canvas.said.count { it.text == word }} times: $what"
                if (dn.startsWith("timetable")) {
                    val day = Prayer.entries.mapNotNull { q -> c.day(listDay).instant(q)?.let { q to data.text.clock(it.atZone(c.zone)) } }
                    val drawn = canvas.said.map { it.text }.filter { s -> s.any { it.isDigit() } }.drop(1)
                    if (drawn != day.map { it.second }) wrong += "not the day's times: $what: $drawn, the engine: $day"
                    val marked = (if (listDay == today) data.prayers else data.tomorrow).filter { it.isNext }.map { it.prayer }
                    if (marked != listOf(coming.first().first)) wrong += "marked $marked: $what"
                }
                // Jumu'ah: a Friday's Dhuhr alone.
                val jumuah = data.text.name(Prayer.DHUHR, LocalDate.of(2026, 12, 25)); val dhuhr = data.text.name(Prayer.DHUHR, LocalDate.of(2026, 12, 24))
                check(jumuah != dhuhr) { "$lang: Jumu'ah has no name of its own" }
                val shownDhuhr = if (dn.startsWith("timetable")) listDay else coming.take(when (dn) { "edges" -> 2; "sides" -> 1; else -> 3 }).firstOrNull { it.first == Prayer.DHUHR }?.second
                val nextDhuhr = coming.first().takeIf { it.first == Prayer.DHUHR && !dn.startsWith("timetable") }?.second
                val short = data.text.shortName(Prayer.DHUHR, LocalDate.of(2026, 12, 25))
                val may = listOfNotNull(shownDhuhr, nextDhuhr).any { it.dayOfWeek == DayOfWeek.FRIDAY }
                // (The whole word: a Friday's date begins with the same one in Arabic and Urdu.)
                val says = canvas.said.any { it.text == jumuah || it.text == short }
                if (says != may) wrong += "Jumu'ah ${if (says) "said" else "not said"}: $what"
                if (px == 480 && size == ElementSize.M && !ambient && lang.tag in listOf("en", "ar", "ur")) lines += "$what: " + canvas.said.joinToString(" | ") { it.text }
            }
        }
        File("build/screenshots").apply { mkdirs() }.resolve("after_isha.txt").writeText("${wrong.size} wrong\n" + wrong.joinToString("\n") + "\n\nNearer than 3 dp (192 dp watch):\n" +
            gaps.entries.joinToString("\n") { "%.1f dp: %s".format(java.util.Locale.ROOT, it.key, it.value) } + "\n\nUnder 10 dp on a 192 dp watch:\n" +
            small.entries.joinToString("\n") { "%.1f dp: %s".format(java.util.Locale.ROOT, it.key, it.value) } + "\n\n" + lines.joinToString("\n"))
        pictures()
        assertEquals(wrong.take(60).joinToString("\n") + "\n", 0, wrong.size)
    }

    /** What a person sees: English above, Arabic under it, one column a night. */
    private fun pictures() {
        val m = moments().associateBy { it.name }
        val nights = listOf("Thursday 23:00", "Friday 23:00", "Saturday 23:00", "Saturday 02:30", "no Isha 23:00")
        class Shot(val label: String, val design: FaceDesign, val lang: String, val digits: Boolean, val h24: Boolean, val ambient: Boolean, val moment: String, val px: Int)
        val d = designs(ElementSize.M)
        fun row(design: String, lang: String, digits: Boolean, h24: Boolean, ambient: Boolean, px: Int = 480) = nights.map { n ->
            Shot("$n, ${if (h24) 24 else 12} h${if (ambient) ", always-on" else ""}${if (px != 480) ", 192 dp" else ""}", d.getValue(design).copy(ambient = Ambient.DIMMED), lang, digits, h24, ambient, n, px)
        }
        fun sheet(name: String, rows: List<List<Shot>>) {
            val cell = 500; val head = 44
            val all = Bitmap.createBitmap(cell * nights.size, (cell + head) * rows.size, Bitmap.Config.ARGB_8888)
            val c = Canvas(all).apply { drawColor(Color.rgb(70, 74, 80)) }
            val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 26f; textAlign = Paint.Align.CENTER }
            rows.forEachIndexed { y, row -> row.forEachIndexed { x, s ->
                val face = Bitmap.createBitmap(s.px, s.px, Bitmap.Config.ARGB_8888)
                val moment = m.getValue(s.moment)
                draw(Canvas(face), s.px, s.design, moment.config.copy(language = s.lang, arabicDigits = s.digits, use24h = s.h24), moment.at, s.ambient)
                val round = android.graphics.BitmapFactory.decodeFile(Shots.save(face, "after_isha_one").path)
                val left = x * cell + (cell - s.px) / 2f; val top = y * (cell + head) + head + (cell - s.px) / 2f
                c.drawText("${s.lang}: ${s.label}", x * cell + cell / 2f, y * (cell + head) + 34f, words)
                c.drawBitmap(round, left, top, null)
            } }
            all.compress(Bitmap.CompressFormat.PNG, 100, File(Shots.dir, "$name.png").outputStream())
            File(Shots.dir, "after_isha_one.png").delete()
        }
        sheet("after_isha", listOf(row("strip", "en", false, false, false), row("strip", "ar", true, false, false), row("timetable", "en", false, true, false), row("timetable", "ar", true, true, false)))
        sheet("after_isha_foot", listOf(row("timetable, foot", "en", false, false, false), row("timetable, foot", "ar", true, false, false), row("timetable", "de", false, false, false), row("timetable", "ur", true, false, true, 384)))
        sheet("after_isha_always_on", listOf(row("strip", "en", false, false, true), row("strip", "ar", true, false, true), row("timetable", "en", false, true, true), row("strip", "ur", false, true, true)))
        sheet("after_isha_more", listOf(row("strip", "ur", true, false, false), row("edges", "en", false, false, false), row("edges", "ar", true, false, false), row("sides", "en", false, false, false), row("sides", "ar", true, false, false), row("strip", "en", false, false, false, 384), row("strip", "ar", true, false, false, 384)))
    }
}
