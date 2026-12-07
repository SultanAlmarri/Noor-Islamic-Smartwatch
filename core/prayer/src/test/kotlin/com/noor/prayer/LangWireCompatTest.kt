package com.noor.prayer

import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.text.Digits
import com.noor.prayer.text.LangWire
import com.noor.prayer.text.Langs
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 0.34 (docs/LANGUAGES_PLAN.md 2.12 point 6): the phone-to-watch configuration and the watch's own settings carry the
 * language as any tag the reader knows, and two new keys beside the old ones: `digits` (beside `arabicDigits`, still
 * written) and `placeLocal` (beside `placeEn`/`placeAr`). [Wire033] is 0.33's reader and writer, frozen: played
 * against the new ones, both ways, every 0.33 choice reads exactly as before, and a newer phone's values (a language
 * or digits 0.33 never had) read on a 0.33 watch as 0.33 read them (the watch's own language, `arabicDigits`).
 */
class LangWireCompatTest {
    private val zone = ZoneId.of("Asia/Dubai")

    private fun configs(): List<WatchConfig> {
        val out = ArrayList<WatchConfig>()
        val cities = listOf(Places.ALL.first(), Places.ALL[Places.ALL.size / 2], Places.ALL.last())
        for (c in cities) for (language in listOf("", "en", "ar")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(false, true))
            for (placeAr in listOf(c.nameAr, null)) for (alerts in listOf(null, AlertSettings(enabled = true))) {
                out += WatchConfig(
                    point = c.point, zoneId = c.zoneId, placeEn = c.nameEn, placeAr = placeAr, fromGps = false,
                    profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
                    offsets = mapOf(Prayer.FAJR to 2, Prayer.ISHA to -3), hijriAdjust = -1, language = language,
                    arabicDigits = arabicDigits, use24h = h24, updatedAtEpochMs = 1_765_000_000_000L, countryCode = c.countryCode,
                    alerts = alerts,
                )
            }
        return out
    }

    @Test fun everyOldChoiceTravelsBothWaysAsBefore() {
        val all = configs()
        for (c in all) {
            // Old phone -> new watch.
            assertEquals(c, WatchConfig.decode(Wire033.encode(c)), "old phone -> new watch: $c")
            // New phone -> old watch.
            assertEquals(Wire033.decode(Wire033.encode(c)), Wire033.decode(c.encode()), "new phone -> old watch: $c")
            assertEquals(c, Wire033.decode(c.encode()))
            // New phone -> new watch.
            assertEquals(c, WatchConfig.decode(c.encode()))
            // What the screens ask: the same digits and the same place name as 0.33 chose.
            assertNull(c.numerals)
            assertEquals(if (c.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, c.digits)
            assertEquals(c.placeAr ?: c.placeEn, c.placeIn(Langs.AR))
            assertEquals(c.placeEn, c.placeIn(Langs.EN))
        }
        println("LangWireCompatTest: ${all.size} configurations, both ways")
    }

    @Test fun laterValuesReachAnOldWatchAsTheOldValues() {
        for (c in configs().filter { it.language == "" }) for (later in listOf("tr", "ur", "in", "bn", "ru", "de")) for (d in Digits.entries) {
            val arabicDigits = d == Digits.ARABIC_INDIC
            val n = c.copy(language = later, arabicDigits = arabicDigits, numerals = LangWire.numerals(d, arabicDigits), placeLocal = "Yer")
            assertEquals(d, n.digits)
            // A 0.33 watch: the language it does not know is "" (its own), the digits are what arabicDigits says, no placeLocal.
            val old = Wire033.decode(n.encode())!!
            assertEquals(c.copy(arabicDigits = arabicDigits), old, "new phone ($later, $d) -> old watch")
            // A 0.34 watch keeps all of it.
            assertEquals(n, WatchConfig.decode(n.encode()), "new phone ($later, $d) -> new watch")
        }
    }

    @Test fun theNewReaderTakesWhatItKnows() {
        val c = configs().first()
        fun read(vararg lines: String) = WatchConfig.decode(c.encode().lines().filter { l -> lines.none { l.startsWith(it.substringBefore('=') + "=") } }
            .plus(lines).joinToString("\n"))!!
        // Languages: any known tag (Indonesian's "id" is "in"); anything else is "" as in 0.33.
        assertEquals("tr", read("lang=tr").language)
        assertEquals("in", read("lang=id").language)
        assertEquals("en", read("lang=en").language)
        for (v in listOf("", "xx", "klingon", "-", "  ")) assertEquals("", read("lang=$v").language, v)
        // Digits: the new key when known, else arabicDigits.
        assertEquals(Digits.PERSIAN, read("digits=persian", "arabicDigits=false").digits)
        assertEquals(Digits.BENGALI, read("digits=bengali", "arabicDigits=true").digits)
        assertEquals(Digits.ARABIC_INDIC, read("digits=later", "arabicDigits=true").digits)
        assertEquals(Digits.WESTERN, read("digits=later", "arabicDigits=false").digits)
        assertNull(read("digits=arab", "arabicDigits=true").numerals)
        // placeLocal: used for its own language only; Arabic and English as in 0.33.
        val tr = read("lang=tr", "placeLocal=Dubai'de")
        assertEquals("Dubai'de", tr.placeIn(Langs.TR))
        assertEquals(tr.placeEn, tr.placeIn(Langs.EN))
        assertEquals(tr.placeAr ?: tr.placeEn, tr.placeIn(Langs.AR))
        assertEquals(tr.placeEn, tr.placeIn(Langs.DE), "another language than the one placeLocal is in")
        assertNull(read("placeLocal=").placeLocal)
    }

    @Test fun theWatchsOwnSettingsTooBothWays() {
        var n = 0
        val places = listOf(null) + Places.ALL.take(3).map { SetupPlace(it.point, it.zoneId, it.nameEn, it.nameAr, it.countryCode, it.region, fromGps = false) }
        for (p in places) for (language in listOf("", "en", "ar")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(null, false, true)) {
            val s = LocalSetup(place = p, language = language, arabicDigits = arabicDigits, use24h = h24, hijriAdjust = 1, alertsOn = true)
            assertEquals(s, LocalSetup.decode(Wire033.encode(s)), "0.33 settings read by 0.34")
            assertEquals(Wire033.decodeSetup(Wire033.encode(s)), Wire033.decodeSetup(s.encode()), "0.34 settings read by 0.33")
            assertEquals(s, LocalSetup.decode(s.encode()))
            assertEquals(LangWire.digits(arabicDigits), s.digits)
            // The watch's digits choice: Western <-> Arabic-Indic, as 0.33's toggle.
            assertEquals(s.copy(arabicDigits = !arabicDigits), s.withDigits(LangWire.digits(!arabicDigits)))
            val config = s.toConfig(0L, zone, false) { null }
            if (p != null) assertEquals(Wire033.encode(config!!), Wire033.encode(Wire033.decode(config.encode())!!))
            n++
        }
        // A later language and digits on the watch, read by a 0.33 watch (a downgrade): its own language, arabicDigits.
        for (d in Digits.entries) {
            val s = LocalSetup(language = "tr").withDigits(d)
            assertEquals(d, s.digits)
            assertEquals(s, LocalSetup.decode(s.encode()))
            assertEquals(LocalSetup(language = "", arabicDigits = d == Digits.ARABIC_INDIC), Wire033.decodeSetup(s.encode()))
            assertEquals(d, s.copy(place = places[1]).toConfig(0L, zone, false) { null }!!.digits)
        }
        println("LangWireCompatTest: $n watch settings, both ways")
    }
}
