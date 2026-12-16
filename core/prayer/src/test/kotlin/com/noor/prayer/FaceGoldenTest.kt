package com.noor.prayer

import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceClock
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.FaceWff
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 0.34 step B (docs/LANGUAGES_PLAN.md 2.13): every text Minhad Studio's face shows, and every face it exports, is
 * what 0.33 wrote, byte for byte. The digests below were taken from 0.33's code (FaceData, FaceText and FaceWff
 * before they moved onto `com.noor.prayer.text`), over: every language, digits and clock choice of a design; no
 * place, and a place with each of the app's languages, digit sets and clocks; the watch in English or Arabic, 12 or
 * 24 h; 50 moments over three days (a Friday among them); batteries and health readings known and not. The full text
 * is written to `build/face-golden/` so that a difference can be found with `diff`.
 */
class FaceGoldenTest {
    private val zone = ZoneId.of("Asia/Dubai")

    private fun config(language: String, arabicDigits: Boolean, h24: Boolean) = WatchConfig(
        GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", false, Profiles.DUBAI_IACAD.id, null,
        HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, language, arabicDigits, h24, 0L, countryCode = "AE",
    )

    private fun dump(d: FaceData): String = buildString {
        append(d.time).append('|').append(d.ampm).append('|').append(d.date).append('|').append(d.weekday).append('|').append(d.hijri)
        d.next?.let { n -> append("|next:").append(n.prayer).append(',').append(n.name).append(',').append(n.time).append(',').append(n.countdown).append(',')
            .append(n.countdownShort).append(',').append(n.progress).append(',').append(n.currentName).append(',').append(n.detail).append(',').append(n.nameAndShort) }
        for (l in d.prayers) append("|").append(l)
        d.sun?.let { s -> append("|sun:").append(s.dayFraction).append(',').append(s.nightFraction).append(',').append(s.marks).append(',').append(s.now)
            .append(',').append(s.nextPrayer).append(',').append(s.sunriseTime).append(',').append(s.sunsetTime) }
        append('|').append(d.qibla).append('|').append(d.qiblaDeg).append('|').append(d.battery).append('|').append(d.batteryLevel)
        append('|').append(d.appName).append('|').append(d.setupHint).append('|').append(d.validUntil)
        append('|').append(d.heartRate).append('|').append(d.heartUnit).append('|').append(d.steps).append('|').append(d.stepsUnit).append('|').append(d.healthSample)
        val t = d.text
        append("|text:").append(t.arabic).append(',').append(t.arabicDigits).append(',').append(t.h24).append(',').append(t.numerals)
        append(',').append((0..59).joinToString(",") { t.twoDigits(it) })
        append(',').append(t.qiblaShort(258.4f)).append(',').append(t.qiblaShort(359.6f))
    }

    private fun sha(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun write(name: String, s: String) {
        val dir = File("build/face-golden").apply { mkdirs() }
        File(dir, name).writeText(s)
    }

    @Test fun faceDataIsWhat033Wrote() {
        val designs = FaceLanguage.entries.flatMap { l -> FaceDigits.entries.flatMap { g -> FaceClock.entries.map { c -> FaceTemplates.HORIZON.copy(language = l, digits = g, clock = c) } } }
        val configs = listOf<WatchConfig?>(null) + listOf("", "en", "ar").flatMap { l -> listOf(false, true).flatMap { a -> listOf(false, true).map { h -> config(l, a, h) } } }
        // 50 moments: through Thursday 19, Friday 20 and Saturday 21 November 2026, every prayer's minute before and after included.
        val start = ZonedDateTime.of(2026, 11, 19, 0, 0, 0, 0, zone).toInstant()
        val moments = (0 until 44).map { start.plusSeconds(it * 5_903L) } +
            listOf("04:58:59", "05:00:30", "12:10:00", "15:14:00", "17:40:59", "18:58:00").map { Instant.parse("2026-11-20T00:00:00Z").plusSeconds(java.time.LocalTime.parse(it).toSecondOfDay().toLong() - 4 * 3600) }
        val health = listOf(null, FaceHealth.SAMPLE, FaceHealth(heartRate = 300, steps = -1), FaceHealth(heartRate = 61, steps = 1_234_567))
        val md = MessageDigest.getInstance("SHA-256")
        var n = 0
        var chars = 0L
        var wholeHours = 0
        val wholeHourEn = Regex("in ([0-9٠-٩]+) h(?! [0-9٠-٩])")
        val wholeHourAr = Regex("بعد ([0-9٠-٩]+) س(?! [0-9٠-٩])")
        fun zero(n: String) = if (n[0] in '٠'..'٩') "٠" else "0"
        File("build/face-golden").mkdirs()
        File("build/face-golden/facedata.txt").bufferedWriter().use { out ->
            for (d in designs) for (c in configs) for (devAr in listOf(false, true)) for (dev24 in listOf(false, true)) for ((i, at) in moments.withIndex()) {
                val battery = if (i % 3 == 0) null else (i % 7) / 6f
                val data = FaceData.build(d, c, at, zone, battery, devAr, dev24, health[i % health.size])
                val line = "${d.language}${d.digits}${d.clock}${c?.language}${c?.arabicDigits}${c?.use24h}$devAr$dev24$i: ${dump(data)}\n"
                // (Polish hunt, 16 December 2026) A whole hour's countdown is "in 2 h" / "بعد ٢ س" now, 0.33's "in 2 h 0 min" /
                // "بعد ٢ س ٠ د" before: written back in 0.33's form for the digest, so every other character is still 0.33's.
                val as033 = wholeHourEn.replace(wholeHourAr.replace(line) { m -> "بعد ${m.groupValues[1]} س ${zero(m.groupValues[1])} د" }) { m ->
                    "in ${m.groupValues[1]} h ${zero(m.groupValues[1])} min" }
                if (as033 != line) wholeHours++
                assertTrue(!Regex("(h|س) [0٠] (min|د)").containsMatchIn(line), line)
                md.update(as033.toByteArray()); out.write(line)
                n++; chars += line.length
            }
        }
        assertTrue(wholeHours > 0, "the sweep has whole hours")
        val digest = md.digest().joinToString("") { "%02x".format(it) }
        println("FaceGoldenTest: $wholeHours whole hours; $n snapshots, $chars characters, sha256 $digest")
        assertEquals(FACE_DATA_SHA, digest)
    }

    @Test fun exportedFacesAreWhat033Wrote() {
        // (0.32's five: what 0.33 exported; 0.35's four presets are new and have no 0.33 bytes to match.)
        val base = FaceTemplates.FIVE + FaceTemplates.HORIZON.with(Slot.LOWER, Placement(Element.LABEL)) +
            FaceTemplates.CLASSIC.with(Slot.UPPER, Placement(Element.LABEL)).with(Slot.LOWER, Placement(Element.QIBLA))
        val sb = StringBuilder()
        for (d in base) for (l in FaceLanguage.entries) for (g in FaceDigits.entries) for (c in FaceClock.entries) {
            val r = FaceWff.write(d.copy(language = l, digits = g, clock = c))
            sb.append(d.id).append(l).append(g).append(c).append('\n').append(r.xml).append('\n').append(r.unsupported).append('\n')
            // And the design itself, as it travels to the watch.
            sb.append(d.copy(language = l, digits = g, clock = c).encode()).append('\n')
        }
        val text = sb.toString()
        write("facewff.txt", text)
        println("FaceGoldenTest: exported faces ${text.length} characters, sha256 ${sha(text)}")
        assertEquals(FACE_WFF_SHA, sha(text))
    }

    private companion object {
        const val FACE_DATA_SHA = "8dbe641509b23d9f7e868779f44d3ee5a556aa45591d1d86a2f821e47287f642"
        const val FACE_WFF_SHA = "a806e741111ae335ffb6627cbbc10f18ae69ce36825d0ee8cfe29139baf2c7ea"
    }
}
