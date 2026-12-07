package com.noor.wear

import com.noor.prayer.WatchFaces
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import com.noor.wear.facepush.FacePush
import com.noor.wear.studio.HealthSlots
import com.noor.wear.studio.StudioSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** 0.33, the watch's optimisation and bug hunt (docs/WEAR_033_NOTES.md), on the JVM. */
class Wear033Test {
    private val dubai = ZoneId.of("Asia/Dubai")

    /**
     * The Studio face's snapshot is built again when the clock goes back or the zone changes. Until 0.32 only the end of
     * its minute counted: a clock set back an hour left the figures frozen at the time it was built for an hour.
     */
    @Test fun theFacesFiguresFollowTheClockBackAndAcrossZones() {
        val config = TestConfigs.dubai("en")
        val design = FaceTemplates.DEFAULT
        val built = ZonedDateTime.of(2026, 11, 4, 14, 0, 30, 0, dubai).toInstant()
        val d = FaceData.build(design, config, built, dubai)
        assertEquals("2:00", d.time)
        // The next frames of the same minute: kept.
        assertFalse(StudioSnapshot.stale(d.validUntil, built, dubai, built.plusSeconds(15), dubai))
        // The next minute: built again (as before).
        assertTrue(StudioSnapshot.stale(d.validUntil, built, dubai, built.plusSeconds(30), dubai))
        // The clock set back an hour: the old rule kept the snapshot (now is before its end) ...
        val back = built.minusSeconds(3600)
        assertTrue(back.isBefore(d.validUntil))
        // ... the new one builds it again, and the face says 1:00.
        assertTrue(StudioSnapshot.stale(d.validUntil, built, dubai, back, dubai))
        assertEquals("1:00", FaceData.build(design, config, back, dubai).time)
        // A new time zone at the same instant (a flight landed): built again, in the new zone's hour.
        val london = ZoneId.of("Europe/London")
        assertTrue(StudioSnapshot.stale(d.validUntil, built, dubai, built.plusSeconds(5), london))
        assertEquals("10:00", FaceData.build(design, null, built.plusSeconds(5), london).time)
        // Nothing built yet.
        assertTrue(StudioSnapshot.stale(d.validUntil, null, null, built, dubai))
    }

    /** The face listens to the battery only when its design shows it. */
    @Test fun theBatteryOnlyWhenShown() {
        for (t in FaceTemplates.all) {
            val shows = t.slots.values.any { it.element == Element.BATTERY }
            assertEquals(t.id, shows, StudioSnapshot.showsBattery(t))
        }
        val d = FaceTemplates.DEFAULT.with(Slot.LOWER, Placement(Element.BATTERY))
        assertTrue(StudioSnapshot.showsBattery(d))
        assertFalse(StudioSnapshot.showsBattery(Slot.entries.fold(d) { a, s -> if (a.at(s)?.element == Element.BATTERY) a.with(s, null) else a }))
    }

    /** 0.32's reading of a complication's number, kept as it was, to compare the 0.33 one with (compiled once, one pass). */
    private fun parse032(text: String): Int? {
        val western = text.map { ch -> if (ch in '٠'..'٩') '0' + (ch - '٠') else if (ch in '۰'..'۹') '0' + (ch - '۰') else ch }.joinToString("")
        val m = Regex("""\d{1,3}(?:[,٬ ]\d{3})+|\d+""").find(western) ?: return null
        val after = western.substring(m.range.last + 1).trimStart()
        if (after.startsWith(".") || after.firstOrNull()?.let { it == 'k' || it == 'K' } == true) return null
        return m.value.filter { it.isDigit() }.toIntOrNull()
    }

    @Test fun complicationNumbersReadAsBefore() {
        val samples = mutableListOf("72", "6,480", "٦٬٤٨٠", "72 bpm", "6.4K", "--", "", "۷۲", "12 345", "1,234,567", "99999999999", "k", "3k",
            "HR 61", "٠", "0", "steps: 10,000.", "١٢٣ خطوة", " 88 ", "1,23", "8,", "♥ 70", "70 ♥")
        // And a few thousand mixed strings.
        val alphabet = "0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹,٬ .kKbpm-"
        val rnd = java.util.Random(33)
        repeat(5000) { samples += String(CharArray(1 + rnd.nextInt(9)) { alphabet[rnd.nextInt(alphabet.length)] }) }
        // 0.35 (bug hunt): the reading changed on purpose where a sign stands right before a digit: "." groups thousands
        // ("6.480", German, Turkish, Indonesian), a sign followed by one or two digits is a decimal ("6,4", "1,23"), a group
        // of three is never followed by a fourth digit ("1,2345", "1 2345"); Wear035Test checks those readings in every
        // shipped language. Everywhere else it reads as 0.32 and 0.33 did.
        val changedOnPurpose = Regex("""[.,٬ ]\d""")
        var same = 0
        for (s in samples) {
            val western = s.map { ch -> Character.digit(ch, 10).let { if (it >= 0) '0' + it else ch } }.joinToString("")
            if (changedOnPurpose.containsMatchIn(western)) continue
            assertEquals("\"$s\"", parse032(s), HealthSlots.parse(s)); same++
        }
        assertTrue("$same", same > 1500)
    }

    /** The default face is read from the one copy the app carries; the others from faces/. */
    @Test fun theDefaultFaceIsReadFromItsOneCopy() {
        assertEquals("default_watchface.apk", FacePush.Catalogue.assetOf(WatchFaces.DEFAULT.id))
        for (id in WatchFaces.ids) if (id != WatchFaces.DEFAULT.id) assertEquals("faces/$id.apk", FacePush.Catalogue.assetOf(id))
    }
}
