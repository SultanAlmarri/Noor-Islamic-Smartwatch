package com.noor.prayer

import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Background
import com.noor.prayer.face.ColorRole
import com.noor.prayer.face.Edge
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceFont
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.FaceText
import com.noor.prayer.face.Hands
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import com.noor.prayer.face.TapAction
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Minhad Studio (0.18): the design that travels from the phone's editor to the watch, and what the face shows. */
class FaceDesignTest {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 1L,
    )
    private val now: Instant = ZonedDateTime.of(2026, 11, 16, 14, 7, 30, 0, ZoneId.of("Asia/Dubai")).toInstant()

    @Test fun everyTemplateSurvivesTheTrip() {
        for (t in FaceTemplates.all) assertEquals(t, FaceDesign.decode(t.encode()), t.id)
        // A design using every option and an awkward label.
        val full = FaceTemplates.SUN.copy(
            name = "My | face = 100%\nnew", ambient = Ambient.CUSTOM, ambientSlots = setOf(Slot.TOP, Slot.LEFT), pixelShift = false, ambientOutline = true,
            slots = FaceTemplates.SUN.slots + (Slot.TOP to Placement(Element.LABEL, ElementSize.L, ColorRole.CUSTOM, 0xFF123456.toInt(), TapAction.TASBIH, "سبحان الله | 33")),
        )
        assertEquals(full, FaceDesign.decode(full.encode()))
    }

    @Test fun defaultsAndTolerance() {
        // Only a version: every default.
        val bare = FaceDesign.decode("v=1")!!
        assertEquals(FaceDesign(), bare)
        assertTrue(bare.pixelShift); assertEquals(Ambient.DIMMED, bare.ambient); assertEquals(Background.BLACK, bare.theme.background)
        assertNull(FaceDesign.decode("")); assertNull(FaceDesign.decode(null)); assertNull(FaceDesign.decode("garbage"))
        // Unknown keys, unknown values and unknown elements (a newer phone) are ignored, the rest is kept.
        val newer = FaceTemplates.DIAL.encode() + "future=1\nslot.upper=hologram|size:xxl\n"
        val d = FaceDesign.decode(newer)!!
        assertEquals(Hands.CLASSIC, d.hands); assertNull(d.at(Slot.UPPER))
        val odd = FaceDesign.decode("v=1\nhands=sundial\nfont=comic\naccent=xyz\nslot.top=hijri|size:xxl|color:plaid")!!
        // (0.32: "xl" became a size, the extra-large time; "xxl" is still unknown.)
        assertEquals(Hands.NONE, odd.hands); assertEquals(FaceFont.LIGHT, odd.theme.font); assertEquals(FaceDesign().theme.accent, odd.theme.accent)
        assertEquals(Placement(Element.HIJRI), odd.at(Slot.TOP))
        assertEquals(FaceTemplates.DIAL.slots, d.slots)
        // A label is kept short.
        val long = FaceDesign().with(Slot.LOWER, Placement(Element.LABEL, text = "x".repeat(200)))
        assertEquals(FaceDesign.MAX_TEXT, FaceDesign.decode(long.encode())!!.at(Slot.LOWER)!!.text.length)
    }

    @Test fun movingSwapsAndRemoving() {
        val h = FaceTemplates.HORIZON
        val m = h.move(Slot.TOP, Slot.BOTTOM)
        assertEquals(Element.NEXT_PRAYER, m.at(Slot.TOP)!!.element); assertEquals(Element.HIJRI, m.at(Slot.BOTTOM)!!.element)
        val toEmpty = h.move(Slot.TOP, Slot.LEFT)
        assertNull(toEmpty.at(Slot.TOP)); assertEquals(Element.HIJRI, toEmpty.at(Slot.LEFT)!!.element)
        assertEquals(h, h.move(Slot.TOP, Slot.TOP))
        assertNull(h.with(Slot.TOP, null).at(Slot.TOP))
        assertTrue(h.showsTime); assertTrue(FaceTemplates.DIAL.showsTime); assertFalse(FaceDesign().showsTime)
        assertEquals(TapAction.QIBLA, Placement(Element.QIBLA).tapAction)
        assertEquals(TapAction.NONE, Placement(Element.QIBLA, tap = TapAction.NONE).tapAction)
    }

    @Test fun touchesFindTheirSlot() {
        for (s in Slot.entries) {
            val b = FaceGeometry.box(s)
            assertEquals(s, FaceGeometry.slotAt(b.cx, b.cy), s.id)
        }
        assertNull(FaceGeometry.slotAt(0.9f, 0.9f)) // outside the round face
        // Every box stays inside the face.
        for (s in Slot.entries) for (narrow in listOf(false, true)) {
            val b = FaceGeometry.box(s, if (narrow) FaceTemplates.DIAL else null)
            for ((x, y) in listOf(b.left to b.top, b.right to b.top, b.left to b.bottom, b.right to b.bottom)) assertTrue(x * x + y * y < 1f, "${s.id} corner")
        }
        // The centre narrows between left and right, so they never overlap it.
        val c = FaceGeometry.box(Slot.CENTER, FaceTemplates.DIAL)
        assertTrue(c.right < FaceGeometry.box(Slot.RIGHT).left)
    }

    @Test fun faceShowsWhatTheAppCalculates() {
        val d = FaceData.build(FaceTemplates.HORIZON, dubai, now, battery = 0.82f)
        val st = dubai.state(now)
        assertEquals(st.next.prayer, d.next!!.prayer)
        assertEquals(6, d.prayers.size)
        // Each time on the face is the engine's own, to the minute.
        val day = dubai.day(now.atZone(dubai.zone).toLocalDate())
        for (l in d.prayers) {
            val min = day.minutes[l.prayer]!!
            assertEquals(FaceText(false, false, false).hhmm(min / 60, min % 60), l.time.substringBefore(' '), l.prayer.name)
        }
        assertEquals(1, d.prayers.count { it.isNext })
        assertEquals("2:07", d.time); assertEquals("PM", d.ampm)
        assertEquals("Mon 16 Nov", d.date)
        assertEquals("82%", d.battery)
        assertTrue(d.next!!.progress in 0f..1f)
        assertTrue(d.validUntil.isAfter(now) && !d.validUntil.isAfter(now.plusSeconds(30)))
        assertNotNull(d.sun!!.dayFraction); assertNull(d.sun!!.nightFraction)
        assertTrue(d.qibla!!.contains("°"))
    }

    @Test fun arabicDesignsWriteNoLatinLetters() {
        val latin = Regex("[A-Za-z]")
        val arabicLetter = Regex("[؀-ۿ]")
        for (t in FaceTemplates.all) for (hour in listOf(3, 9, 14, 21)) {
            val at = ZonedDateTime.of(2026, 11, 16, hour, 59, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
            val ar = FaceData.build(t.copy(language = FaceLanguage.AR, digits = FaceDigits.ARABIC), dubai, at, battery = 0.5f)
            for (s in texts(ar)) {
                assertFalse(latin.containsMatchIn(s), "${t.id} at $hour: \"$s\"")
                assertFalse(Regex("[0-9]").containsMatchIn(s), "${t.id}: Western digit in \"$s\"")
            }
            // Arabic words with Western digits, when chosen.
            val arW = FaceData.build(t.copy(language = FaceLanguage.AR, digits = FaceDigits.WESTERN), dubai, at)
            for (s in texts(arW)) assertFalse(latin.containsMatchIn(s), "${t.id}: \"$s\"")
            assertTrue(texts(arW).any { Regex("[0-9]").containsMatchIn(it) })
            val en = FaceData.build(t.copy(language = FaceLanguage.EN, digits = FaceDigits.WESTERN), dubai, at)
            for (s in texts(en)) assertFalse(arabicLetter.containsMatchIn(s), "${t.id} en: \"$s\"")
        }
        // Following the app: its language and digits.
        val follow = FaceData.build(FaceTemplates.HORIZON, dubai.copy(language = "ar", arabicDigits = true), now)
        assertEquals("٢:٠٧", follow.time); assertEquals("م", follow.ampm)
        assertEquals("منهاد", follow.appName)
    }

    /** 0.22: on a Friday the face says Jumu'ah, as the watch's app, tile and complications and the phone do. */
    @Test fun onFridayDhuhrIsJumuah() {
        val friday = ZonedDateTime.of(2026, 11, 20, 10, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val en = FaceData.build(FaceTemplates.HORIZON, dubai, friday)
        assertEquals(Prayer.DHUHR, en.next!!.prayer)
        assertEquals("Jumu’ah", en.next!!.name)
        assertEquals("Jumu’ah", en.prayers.first { it.prayer == Prayer.DHUHR }.name)
        val ar = FaceData.build(FaceTemplates.HORIZON.copy(language = FaceLanguage.AR), dubai, friday)
        assertEquals("الجمعة", ar.next!!.name)
        // After it, during Asr's wait, the interval is still named from it.
        val afternoon = FaceData.build(FaceTemplates.HORIZON, dubai, friday.plusSeconds(4 * 3600))
        assertEquals("Jumu’ah", afternoon.next!!.currentName)
        // Any other day it is Dhuhr.
        val thursday = FaceData.build(FaceTemplates.HORIZON, dubai, friday.minusSeconds(86_400))
        assertEquals("Dhuhr", thursday.next!!.name)
    }

    @Test fun withoutAPlaceTheFaceStillTellsTheTime() {
        val d = FaceData.build(FaceTemplates.HORIZON, null, now, ZoneId.of("Asia/Dubai"), device24h = true)
        assertNull(d.next); assertTrue(d.prayers.isEmpty()); assertNull(d.qibla)
        assertEquals("14:07", d.time); assertNull(d.ampm)
        assertEquals("Open Minhad", d.setupHint)
    }

    private fun texts(d: FaceData): List<String> = listOfNotNull(
        d.time, d.ampm, d.date, d.weekday, d.hijri, d.next?.name, d.next?.time, d.next?.countdown, d.next?.countdownShort, d.next?.currentName,
        d.qibla, d.battery, d.appName, d.setupHint, d.next?.detail, d.next?.nameAndShort, d.sun?.sunriseTime, d.sun?.sunsetTime,
        d.heartRate, d.heartUnit, d.steps, d.stepsUnit, d.moon?.day,
    ) + d.prayers.flatMap { listOf(it.name, it.time) } + d.text.numerals + (0..59).map(d.text::twoDigits)

    /**
     * 0.32: every preset but Sport is written only in the words a watch with the first studio format (0.18 to 0.31,
     * `v=1`) understands, so a watch with an older Minhad draws it whole: no element, hand, edge, background, font or
     * always-on look it would drop. Sport alone adds heart rate and steps (level 2, written as `v=2`), which such a
     * watch drops while drawing the rest (below); the phone says it needs updating. The lists are 0.31's own, written out
     * here on purpose: a preset that needs anything else new fails this test until it is gated on the watch's version.
     */
    @Test fun presetsSpeakTheFirstFormat() {
        val keys = setOf("v", "id", "name", "hands", "marks", "edge", "sec", "accent", "text", "soft", "bg", "bg1", "bg2", "font", "aod", "aodSlots",
            "shift", "outline", "lang", "digits", "clock") + listOf("upper", "top", "center", "bottom", "lower", "left", "right").map { "slot.$it" }
        val values = mapOf(
            "v" to setOf("1", "2", "3"), "hands" to setOf("none", "classic", "slim", "bold"), "marks" to setOf("none", "dots", "minutes", "numerals"),
            "edge" to setOf("none", "ring", "day"), "bg" to setOf("black", "solid", "gradient", "dunes"), "font" to setOf("light", "regular", "medium", "kufi"),
            "aod" to setOf("dimmed", "minimal", "time", "custom"), "lang" to setOf("follow", "en", "ar"), "digits" to setOf("follow", "western", "arabic"),
            "clock" to setOf("follow", "12", "24"), "sec" to setOf("true", "false"), "shift" to setOf("true", "false"), "outline" to setOf("true", "false"),
        )
        val elements = setOf("time", "date", "weekday", "hijri", "next", "countdown", "times", "gauge", "sun", "qibla", "battery", "label")
        val parts = mapOf("size" to setOf("s", "m", "l"), "color" to setOf("accent", "text", "soft", "custom"), "tap" to setOf("none", "app", "qibla", "tasbih", "calendar"))
        // (0.32: five; 0.35: those five first, as they were, and four more.)
        assertEquals(9, FaceTemplates.all.size, "the gallery holds nine presets")
        assertEquals(FaceTemplates.FIVE, FaceTemplates.all.take(5), "0.32's five come first, unchanged")
        val every = FaceTemplates.all + FaceTemplates.retired
        assertEquals(every.size, every.map { it.id }.toSet().size, "preset ids are unique")
        assertNotNull(FaceTemplates.byId("tpl_sport"))
        // The presets of 0.31 the gallery no longer offers are still found (names, Reset).
        for (id in listOf("tpl_horizon", "tpl_dial", "tpl_minimal", "tpl_day", "tpl_timetable", "tpl_kufi", "tpl_sun")) assertNotNull(FaceTemplates.byId(id), id)
        assertEquals(setOf(FaceTemplates.MINIMAL, FaceTemplates.SPORT), every.filter { it.level == 2 }.toSet(), "only Minimal (the extra-large time) and Sport (heart rate, steps) need level 2")
        assertEquals(setOf(FaceTemplates.NIGHT, FaceTemplates.MOSAIC, FaceTemplates.PILOT), every.filter { it.level == 3 }.toSet(), "Night, Mosaic and Pilot need level 3")
        for (t in every) {
            assertTrue(t.id.startsWith("tpl_"), t.id)
            assertTrue(t.showsTime, "${t.id} tells the time")
            for (line in t.encode().lines().filter { it.isNotEmpty() }) {
                val k = line.substringBefore('='); val v = line.substringAfter('=')
                assertTrue(k in keys, "${t.id}: key $k is newer than the watch's format")
                // (0.35: a preset of level 3 may use what level 3 adds, and only that: the starry and geometric grounds, bars
                // and quarters.)
                val level3 = mapOf("bg" to setOf("stars", "pattern"), "marks" to setOf("bars", "quarters"))
                values[k]?.let { assertTrue(v in it || (t.level == 3 && v in level3[k].orEmpty()), "${t.id}: $k=$v is newer than the watch's format") }
                if (k.startsWith("slot.")) {
                    val ps = v.split('|')
                    assertTrue(ps[0] in elements || (t.level >= 2 && ps[0] in setOf("heart", "steps")) || (t.level == 3 && ps[0] == "moon"), "${t.id}: element ${ps[0]}")
                    for (p in ps.drop(1)) {
                        val pk = p.substringBefore(':')
                        assertTrue(pk in parts.keys + setOf("rgb", "txt"), "${t.id}: $p")
                        parts[pk]?.let { assertTrue(p.substringAfter(':') in it || (t.level == 2 && p == "size:xl"), "${t.id}: $p") }
                    }
                }
                if (k in setOf("accent", "text", "soft", "bg1", "bg2")) assertNotNull(v.toLongOrNull(16), "${t.id}: $k=$v")
            }
            assertEquals(t, FaceDesign.decode(t.encode()), t.id)
        }
    }

    /**
     * 0.32: a watch app of 0.31 or earlier, sent Sport (level 2): its decoder knows no "heart" or "steps" and drops
     * those two places, keeping everything else; it never fails. (Its decoder is this one but for the two elements: the
     * new ids are stood in for by ids no decoder knows.) And the level is said: v=2 with them, v=1 without.
     */
    @Test fun anOlderWatchDrawsSportWithoutTheNewPlaces() {
        val sport = FaceTemplates.SPORT
        assertEquals(2, sport.level); assertEquals("v=2", sport.encode().lines().first())
        assertEquals(1, FaceTemplates.HORIZON.level); assertEquals("v=1", FaceTemplates.HORIZON.encode().lines().first())
        val asOld = sport.encode().replace("=heart|", "=pulse2026|").replace("=steps|", "=pedometer2026|")
        val d = FaceDesign.decode(asOld)!!
        assertNull(d.at(Slot.TOP)); assertNull(d.at(Slot.BOTTOM))
        assertEquals(sport.copy(slots = sport.slots - Slot.TOP - Slot.BOTTOM), d)
        // Minimal's extra-large time: an older decoder keeps the time, at the medium size.
        val minimal = FaceTemplates.MINIMAL
        assertEquals(2, minimal.level)
        val m = FaceDesign.decode(minimal.encode().replace("|size:xl|", "|size:huge2026|"))!!
        assertEquals(Element.TIME, m.at(Slot.CENTER)!!.element); assertEquals(ElementSize.M, m.at(Slot.CENTER)!!.size)
        // And this build reads it whole.
        assertEquals(sport, FaceDesign.decode(sport.encode()))
        assertTrue(FaceDesign.LEVEL >= sport.level)
    }

    /** 0.32: heart rate and steps on the face: the watch's numbers, "--" while unknown, in the face's digits. */
    @Test fun heartRateAndSteps() {
        val none = FaceData.build(FaceTemplates.SPORT, dubai, now)
        assertEquals("--", none.heartRate); assertEquals("--", none.steps); assertFalse(none.healthSample)
        val en = FaceData.build(FaceTemplates.SPORT, dubai, now, health = com.noor.prayer.face.FaceHealth(heartRate = 64, steps = 12345))
        assertEquals("64", en.heartRate); assertEquals("bpm", en.heartUnit); assertEquals("12,345", en.steps); assertEquals("steps", en.stepsUnit)
        val ar = FaceData.build(FaceTemplates.SPORT.copy(language = FaceLanguage.AR, digits = FaceDigits.ARABIC), dubai, now,
            health = com.noor.prayer.face.FaceHealth(heartRate = 64, steps = 12345))
        assertEquals("٦٤", ar.heartRate); assertEquals("١٢٬٣٤٥", ar.steps); assertEquals("خطوة", ar.stepsUnit)
        // A reading out of any human range is not shown.
        assertEquals("--", FaceData.build(FaceTemplates.SPORT, dubai, now, health = com.noor.prayer.face.FaceHealth(heartRate = 0)).heartRate)
        assertTrue(FaceData.build(FaceTemplates.SPORT, dubai, now, health = com.noor.prayer.face.FaceHealth.SAMPLE).healthSample)
    }

    /** 0.32: an English face with Arabic-Indic digits writes no Western digit (its date wrote "Mon 16 Nov" until 0.31). */
    @Test fun englishWithArabicIndicDigits() {
        val western = Regex("[0-9]")
        for (t in FaceTemplates.all) for (hour in listOf(3, 14)) {
            val at = ZonedDateTime.of(2026, 11, 16, hour, 59, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
            val d = FaceData.build(t.copy(language = FaceLanguage.EN, digits = FaceDigits.ARABIC), dubai, at, battery = 0.5f)
            for (s in texts(d)) assertFalse(western.containsMatchIn(s), "${t.id}: Western digit in \"$s\"")
        }
        assertEquals("Mon ١٦ Nov", FaceData.build(FaceTemplates.HORIZON.copy(language = FaceLanguage.EN, digits = FaceDigits.ARABIC), dubai, now).date)
    }

    /**
     * 0.35: a watch app of 0.34 (level 2), sent a design with what level 3 adds, draws the rest: its decoder does not know
     * "stars" or "pattern" (black), "bars" or "quarters" (no marks) or "moon" (the place empty), and never fails. (Its
     * decoder is this one but for the new values: they are stood in for by values no decoder knows.) The level is said.
     */
    @Test fun anOlderWatchDrawsTheNewOptionsWithout() {
        assertEquals(3, FaceDesign.LEVEL)
        for (t in listOf(FaceTemplates.NIGHT, FaceTemplates.MOSAIC, FaceTemplates.PILOT)) {
            assertEquals(3, t.level, t.id); assertEquals("v=3", t.encode().lines().first(), t.id)
            val asOld = t.encode().replace("bg=stars", "bg=nebula2026").replace("bg=pattern", "bg=tiles2026")
                .replace("marks=bars", "marks=batons2026").replace("marks=quarters", "marks=four2026").replace("=moon|", "=luna2026|")
            val d = FaceDesign.decode(asOld)!!
            assertEquals(t.hands, d.hands, t.id); assertEquals(t.edge, d.edge, t.id)
            assertTrue(d.theme.background == t.theme.background || d.theme.background == Background.BLACK, t.id)
            assertTrue(d.marks == t.marks || d.marks == com.noor.prayer.face.Marks.NONE, t.id)
            for (s in Slot.entries) if (t.at(s)?.element == Element.MOON) assertNull(d.at(s), "${t.id}: the Moon's place") else assertEquals(t.at(s), d.at(s), "${t.id} ${s.id}")
            assertEquals(t, FaceDesign.decode(t.encode()), t.id)
        }
        // Each new option alone makes a design level 3; none of the old ones does.
        val h = FaceTemplates.HORIZON
        assertEquals(1, h.level)
        assertEquals(3, h.copy(theme = h.theme.copy(background = Background.STARS)).level)
        assertEquals(3, h.copy(theme = h.theme.copy(background = Background.PATTERN)).level)
        assertEquals(3, h.copy(marks = com.noor.prayer.face.Marks.BARS).level)
        assertEquals(3, h.copy(marks = com.noor.prayer.face.Marks.QUARTERS).level)
        assertEquals(3, h.with(Slot.UPPER, Placement(Element.MOON)).level)
        // New colour sets are only numbers: any watch draws them.
        for (p in listOf(FaceTemplates.Palette.RUBY, FaceTemplates.Palette.SAGE, FaceTemplates.Palette.COPPER, FaceTemplates.Palette.IVORY))
            assertEquals(1, h.copy(theme = p.apply(h.theme)).level, p.id)
        assertEquals(FaceTemplates.Palette.entries.size, FaceTemplates.Palette.entries.map { it.id }.toSet().size, "palette ids are unique")
    }

    /**
     * 0.35: the Moon on the face is the Moon of the app's own engine at the place, worked out only for a design that shows
     * it; its day is the day of the Hijri month in the face's digits, and the lit part follows the month: little at its
     * start and end, nearly all in the middle.
     */
    @Test fun theMoon() {
        assertNull(FaceData.build(FaceTemplates.HORIZON, dubai, now).moon, "not worked out for a face without it")
        val night = FaceData.build(FaceTemplates.NIGHT, dubai, now).moon!!
        val m = com.noor.prayer.astro.Moon.at(now, dubai.point)
        assertEquals(m.illuminated.toFloat(), night.lit, 1e-6f); assertEquals(m.brightLimb.toFloat(), night.limbDeg, 1e-6f); assertEquals(m.waxing, night.waxing)
        val zone = ZoneId.of("Asia/Dubai")
        for (day in 0 until 60) {
            val at = ZonedDateTime.of(2026, 10, 1, 21, 0, 0, 0, zone).plusDays(day.toLong()).toInstant()
            val hijri = com.noor.prayer.HijriDate.of(at.atZone(zone).toLocalDate())
            val moon = FaceData.build(FaceTemplates.NIGHT, dubai, at).moon!!
            assertEquals(hijri.day.toString(), moon.day)
            assertTrue(moon.lit in 0f..1f)
            if (hijri.day in 13..16) assertTrue(moon.lit > 0.8f, "day ${hijri.day}: ${moon.lit}")
            if (hijri.day <= 2 || hijri.day >= 28) assertTrue(moon.lit < 0.2f, "day ${hijri.day}: ${moon.lit}")
        }
        // Arabic-Indic digits, and before the watch has a place (seen from Makkah).
        assertEquals(FaceData.build(FaceTemplates.NIGHT, dubai, now).moon!!.day.map { '٠' + (it - '0') }.joinToString(""),
            FaceData.build(FaceTemplates.NIGHT.copy(digits = FaceDigits.ARABIC), dubai, now).moon!!.day)
        assertNotNull(FaceData.build(FaceTemplates.NIGHT, null, now).moon)
    }

    @Test fun edgeAndDialEnumsAreAllOffered() {
        assertEquals(Element.entries.size - 1, Element.offered.size)
        assertTrue(Edge.entries.isNotEmpty())
    }
}
