package com.noor.prayer.geo

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.LocalSetup
import com.noor.prayer.Places
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.zone.ZoneRules
import java.time.zone.ZoneRulesProvider
import java.util.NavigableMap
import java.util.TreeMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * (26 December 2026) A place's clock on a phone whose time-zone data is older than the law the place keeps. The phone is a Java of its
 * own here, started with the zones of an older release of IANA's database and nothing else ([OldZones]). What it says it writes line by
 * line ([OldPhone]).
 */
class ZoneLawTest {
    private fun phone(release: String, own: String): List<String> {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val p = ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), "-Djava.time.zone.DefaultZoneRulesProvider=${OldZones::class.java.name}",
            "-Dold.zones=$release", "-Duser.timezone=$own", OldPhone::class.java.name).redirectErrorStream(true).apply { environment().remove("JAVA_TOOL_OPTIONS") }.start()
        val said = p.inputStream.bufferedReader().readLines()
        assertEquals(0, p.waitFor(), said.joinToString("\n"))
        assertEquals("zones of $release, clock $own", said.first(), said.joinToString("\n"))
        return said.drop(1)
    }

    /** Every zone Minhad uses, every hour of 2026 to 2030, on Android 9, 11, 13 and 15 as they came. */
    @Test fun everyPlaceKeepsTheNewestLawOnAnOldPhone() {
        for (release in listOf("2018e", "2020a", "2022a", "2024a")) {
            val said = phone(release, "Asia/Dubai").filter { it.startsWith("zone ") }.map { it.split(' ') }
            assertEquals(ZoneLaw.Law.names, said.map { it[1] }.toSet(), release)
            assertEquals(emptyList(), said.filter { it[3] != "0" }.map { "${it[1]}: ${it[3]} hours by another clock than its own" }, "Android with $release")
            // The phone's own zone wherever that keeps the same clock; Minhad's only where it does not.
            assertEquals(emptyList(), said.filter { (it[2] == "newer") != (it[4] != "0") }.map { "${it[1]} goes by the ${it[2]} law, and the phone's own is ${it[4]} hours out" }, "Android with $release")
            assertTrue(said.count { it[4] != "0" } >= 9, "$release: Morocco, Alberta and others have changed their laws since")
        }
    }

    @Test fun aPhoneAsNewAsMinhadIsNotLookedAt() {
        val said = phone(ZoneLaw.VERSION, "Asia/Dubai").filter { it.startsWith("zone ") }.map { it.split(' ') }
        assertEquals(emptyList(), said.filter { it[2] != "own" || it[3] != "0" })
    }

    /** What must stay as it is until it is decided otherwise: at home on such a phone Minhad's times go by the phone's clock, right or wrong. */
    @Test fun thePhonesOwnClockIsNotCorrected() {
        val mexico = phone("2022a", "America/Mexico_City").filter { it.startsWith("zone ") }.associate { l -> l.split(' ').let { it[1] to it[2] } }
        assertEquals("own", mexico["America/Mexico_City"])
        assertEquals("own", mexico["America/Monterrey"], "to the phone Monterrey has the clock of its own zone")
        assertEquals("newer", mexico["America/Mazatlan"], "another clock, of the same country")
        assertEquals("newer", mexico["Africa/Cairo"])
        val nuuk = phone("2018e", "America/Godthab").filter { it.startsWith("zone ") }.associate { l -> l.split(' ').let { it[1] to it[2] } }
        assertEquals("own", nuuk["America/Nuuk"], "the phone's own zone, by its old name")
        assertEquals("newer", nuuk["America/Scoresbysund"], "another clock of Greenland's")
    }

    /** A summer's day and a winter's, sent by a phone or chosen on the watch: the times of a device with the newest data. */
    @Test fun thePrayersOfAnOldPhoneAreTheNewOnes() {
        fun times(release: String) = phone(release, "Asia/Dubai").filter { it.startsWith("day ") }
        val now = times(ZoneLaw.VERSION)
        assertTrue(now.size > 100, "$now")
        for (release in listOf("2018e", "2022a", "2024a")) assertEquals(now.joinToString("\n"), times(release).joinToString("\n"), release)
        assertTrue(now.any { it.startsWith("day sent Cairo 2027-07-01 DHUHR 12:59") || it.startsWith("day sent Cairo 2027-07-01 DHUHR 13:0") }, "Cairo's noon in summer time: ${now.filter { "Cairo 2027-07-01" in it }}")
    }

    /** By IANA's own pages: Egypt's summer time since 2023, none in Mexico, Jordan, Syria and Iran since 2022, Greenland an hour nearer to Europe. */
    @Test fun lawsThatChanged() {
        fun off(zone: String, at: String) = assertNotNull(ZoneLaw.Law.of(zone), zone).rules.getOffset(Instant.parse(at)).id
        assertEquals("+02:00", off("Africa/Cairo", "2027-04-29T21:59:59Z")); assertEquals("+03:00", off("Africa/Cairo", "2027-04-29T22:00:00Z"))
        assertEquals("+03:00", off("Africa/Cairo", "2027-10-28T20:59:59Z")); assertEquals("+02:00", off("Africa/Cairo", "2027-10-28T21:00:00Z"))
        for ((z, o) in mapOf("America/Mexico_City" to "-06:00", "Asia/Amman" to "+03:00", "Asia/Damascus" to "+03:00", "Asia/Tehran" to "+03:30"))
            for (at in listOf("2027-01-15T12:00:00Z", "2027-07-15T12:00:00Z")) assertEquals(o, off(z, at), "$z $at")
        assertEquals("-02:00", off("America/Nuuk", "2027-01-15T12:00:00Z")); assertEquals("-01:00", off("America/Nuuk", "2027-07-15T12:00:00Z"))
        val summer = ZoneLaw.Law.of("Australia/Sydney")!!.rules
        assertTrue(summer.isDaylightSavings(Instant.parse("2027-01-15T12:00:00Z"))); assertTrue(!summer.isDaylightSavings(Instant.parse("2027-07-15T12:00:00Z")))
    }

    @Test fun everyZoneOfMinhadHasItsLaw() {
        val used = Places.ALL.map { it.zoneId } + KnownZones.STAND_INS.keys + listOf("Asia/Singapore", "Asia/Riyadh")
        assertEquals(emptyList(), used.filter { it !in ZoneLaw.Law.names })
        assertEquals(emptyList(), ZoneLaw.Law.names.filter { ZoneCountries.of(it) == null && !it.startsWith("Etc/") })
        for (z in ZoneLaw.Law.names) assertNotNull(ZoneLaw.Law.of(z), z)
        for ((old, new) in listOf("Europe/Kiev" to "Europe/Kyiv", "Pacific/Enderbury" to "Pacific/Kanton", "America/Godthab" to "America/Nuuk"))
            assertEquals(ZoneLaw.Law.of(new)!!.rules, assertNotNull(ZoneLaw.Law.of(old), old).rules)
    }

    /** What an age that cannot be read, or is none, must not do: put Minhad's law in the place of what the phone knows. */
    @Test fun onlyAnOlderPhoneIsLookedAt() {
        for (r in listOf("2017b", "2025b", "2026a", "2026e")) assertTrue(ZoneLaw.Device { r }.isOlder, r)
        for (r in listOf(null, "", "2026f", "2026g", "2027a", "2030b", "unknown", "39", "2022")) assertTrue(!ZoneLaw.Device { r }.isOlder, "$r")
        assertTrue(!ZoneLaw.Device { error("no such method") }.isOlder)
    }

    companion object {
        fun lines(resource: String): List<String> = ZoneLawTest::class.java.getResourceAsStream(resource)!!.bufferedReader().readLines().filter { it.isNotBlank() }
    }
}

/** (zone_laws_old.txt: tools/geo/build_zone_law.py --old.) java.time's zones as the release "old.zones" of IANA's database has them (named to Java as its only source of zones). */
class OldZones : ZoneRulesProvider() {
    private val release = System.getProperty("old.zones")!!
    private val laws = TreeMap<String, String>().apply {
        for (l in ZoneLawData.LAWS.lines()) for (z in l.substringBefore('|').split(' ')) put(z, l)
        // (The zones Minhad has no use for but an old phone's own clock, or a stand-in, may be.)
        for ((old, new) in listOf("Europe/Kiev" to "Europe/Kyiv", "Pacific/Enderbury" to "Pacific/Kanton")) put(old, getValue(new))
        for (l in ZoneLawTest.lines(OLD)) if (l.startsWith("$release ")) { val z = l.substring(release.length + 1).substringBefore('|'); if (l.endsWith("|unknown")) remove(z) else put(z, l) }
        // (Greenland under its old name: three hours behind, an hour less in summer by Europe's days.)
        if ("America/Nuuk" !in this) put("America/Godthab", "|-180||<-03>3<-02>,M3.5.0/-2,M10.5.0/-1")
        put("UTC", "|0||")
    }
    override fun provideZoneIds(): Set<String> = laws.keys
    override fun provideRules(zoneId: String, forCaching: Boolean): ZoneRules = ZoneLaw.Law.read(laws.getValue(zoneId)).rules
    override fun provideVersions(zoneId: String): NavigableMap<String, ZoneRules> = TreeMap<String, ZoneRules>().apply { put(release, provideRules(zoneId, false)) }
    companion object { const val OLD = "/zone_laws_old.txt" }
}

/**
 * What such a phone says: of every zone whose law Minhad goes by there, the phone's "own" or its "newer" one, how many hours of 2026 to
 * 2030 that is wrong, and how many the phone's own is; and some places' prayers.
 */
object OldPhone {
    @JvmStatic fun main(a: Array<String>) {
        val release = ZoneRulesProvider.getVersions("Asia/Dubai").lastEntry().key
        ZoneLaw.device = ZoneLaw.Device { release } // (As the apps do when they start.)
        println("zones of $release, clock ${ZoneId.systemDefault()}")
        val from = Instant.parse("2026-01-01T00:00:00Z").epochSecond; val to = Instant.parse("2031-01-01T00:00:00Z").epochSecond
        for (z in ZoneLaw.Law.names.sorted()) {
            val law = ZoneLaw.Law.of(z)!!.rules; val here = ZoneId.of(KnownZones.of(z)!!)
            fun wrong(clock: (Instant) -> ZoneOffset) = (from until to step 3600).count { Instant.ofEpochSecond(it).let { t -> clock(t) != law.getOffset(t) } }
            println("zone $z ${if (here.byNewerLaw) "newer" else "own"} ${wrong(here::offsetAt)} ${wrong(here.rules::getOffset)}")
        }
        class At(val name: String, val lat: Double, val lon: Double, val zone: String, val cc: String)
        for (p in listOf(At("Cairo", 30.0444, 31.2357, "Africa/Cairo", "EG"), At("Monterrey", 25.6866, -100.3161, "America/Monterrey", "MX"), At("Amman", 31.9539, 35.9106, "Asia/Amman", "JO"),
            At("Nuuk", 64.1835, -51.7216, "America/Nuuk", "GL"), At("Almaty", 43.2389, 76.8897, "Asia/Almaty", "KZ"), At("Dubai", 25.2048, 55.2708, "Asia/Dubai", "AE"))) {
            val sent = WatchConfig(point = GeoPoint(p.lat, p.lon), zoneId = p.zone, placeEn = p.name, placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
                highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = true,
                updatedAtEpochMs = Instant.parse("2027-01-15T10:00:00Z").toEpochMilli(), countryCode = p.cc)
            val chosen = LocalSetup.decode("v=1\nlat=${p.lat}\nlon=${p.lon}\nzone=${p.zone}\nnameEn=${p.name}\ncc=${p.cc}\ngps=false\n")!!.toConfig(sent.updatedAtEpochMs, ZoneId.systemDefault(), true) { null }!!
            for ((how, c) in listOf("sent" to WatchConfig.decode(sent.encode())!!, "chosen" to WatchConfig.decode(chosen.encode())!!)) {
                // (By its own name, or on a phone at home there by the phone's own zone.)
                check(KnownZones.same(c.zoneId, p.zone)) { "$how: ${p.name} is saved in ${c.zoneId}" }
                for (d in listOf("2027-01-15", "2027-03-20", "2027-07-01", "2027-10-30").map(LocalDate::parse)) for (q in Prayer.entries) {
                    val at = c.day(d).instant(q); println("day $how ${p.name} $d $q ${at?.clockIn(c.zone)?.toLocalTime()} ${at?.epochSecond}")
                }
            }
        }
    }
}
