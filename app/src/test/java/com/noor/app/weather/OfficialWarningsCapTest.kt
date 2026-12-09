package com.noor.app.weather

import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

/**
 * (0.36, official warnings) The CAP feeds as the services published them on 9 December 2026 (saved unaltered under
 * test/resources/weather/warnings): Saudi Arabia's NCM in English and Arabic, Kuwait's (both languages in one message),
 * Qatar's and Bahrain's WMO alert-hub feeds, Oman's dormant one. Read with the JDK's XML reader, as the phone's.
 */
class OfficialWarningsCapTest {
    private fun text(name: String) = javaClass.getResource("/weather/warnings/$name")!!.readText()
    private fun t(s: String) = OffsetDateTime.parse(s).toEpochSecond()
    private fun place(lat: Double, lon: Double, cc: String, vararg names: String, arabic: Boolean = false) =
        WarningPlace(GeoPoint(lat, lon), cc, names.toList(), arabic)

    private val riyadh = place(24.7136, 46.6753, "SA", "Riyadh", "الرياض", "Saudi Arabia", "السعودية")
    private val jeddah = place(21.5433, 39.1728, "SA", "Jeddah", "جدة", "Saudi Arabia", "السعودية")

    @Test fun readsNcmRss() {
        val rss = Cap.rss(text("ncm_en_rss.xml"))
        assertEquals(t("2026-12-09T12:05:32Z"), rss.built)
        assertEquals(14, rss.items.size)
        val first = rss.items.first()
        assertEquals("{30031f9e-5996-4159-ab20-341166e3c23d}", first.guid)
        assertEquals("https://www.ncm.gov.sa/cap/en/alerts/30031f9e-5996-4159-ab20-341166e3c23d.xml", first.link)
        assertEquals("Raised dust, Asir", first.title)
        assertEquals(t("2026-12-09T07:46:56Z"), first.pubDate)
        // (The Arabic feed lists the same messages, by the same ids.)
        val ar = Cap.rss(text("ncm_ar_rss.xml"))
        assertEquals(rss.items.map { it.guid }, ar.items.map { it.guid })
        assertEquals("أتربة مثارة, منطقة عسير", ar.items.first().title)
    }

    @Test fun readsNcmMessageInEnglishAndArabic() {
        val en = Cap.message(text("ncm_en_alert.xml"), "sa-ncm", arabic = false)
        assertEquals("641652ff-1afd-4a58-92a6-763f6cbdf5da", en.identifier)
        assertEquals("Actual", en.status); assertEquals("Alert", en.msgType); assertEquals("Public", en.scope)
        val w = en.warning!!
        assertEquals("Raised dust", w.event)
        assertEquals("Advanced Watch, Raised dust", w.headline)
        assertEquals("Raised dust Strong winds reaching speeds of 50–59 km/h, Near lack of horizontal visibility (1-3) km", w.description)
        assertNull(w.instruction)   // (an empty <instruction/>)
        assertEquals(WarningSeverity.SEVERE, w.severity)
        assertEquals(t("2026-12-09T06:42:23+03:00"), w.sent)
        assertEquals(t("2026-12-09T07:00:00+03:00"), w.onset)
        assertEquals(t("2026-12-09T18:00:00+03:00"), w.expires)
        assertEquals(w.expires, w.until)
        assertEquals("Riyadh region - Ad Diriyah : The entire; Riyadh region - Ar Riyadh : The entire governorate", w.areaDesc)
        assertEquals("National Center for Meteorology", w.sender)
        assertEquals("https://www.ncm.gov.sa/en/early-warning/88599", w.web)
        assertFalse(w.arabic)
        assertEquals(2, en.areas.size)
        assertTrue(en.areas.all { it.lats.size > 100 })

        val ar = Cap.message(text("ncm_ar_alert.xml"), "sa-ncm", arabic = true).warning!!
        assertEquals("أتربة مثارة", ar.event)
        assertEquals("الإنذار برتقالي, أتربة مثارة", ar.headline)
        assertEquals("المركز الوطني للأرصاد", ar.sender)
        assertEquals("ar-SA", ar.language)
        assertTrue(ar.arabic)
        assertEquals(w.id, ar.id)
    }

    @Test fun kuwaitCarriesBothLanguagesInOneMessage() {
        val en = Cap.message(text("kw_cap.xml"), "kw-met", arabic = false).warning!!
        assertEquals("Fresh Wind + Thunder rain", en.event)
        assertEquals("Take appropriate action", en.instruction)
        assertEquals("STATE OF KUWAIT", en.areaDesc)
        assertEquals(WarningSeverity.MODERATE, en.severity)
        val ar = Cap.message(text("kw_cap.xml"), "kw-met", arabic = true).warning!!
        assertEquals("رياح نشطة + امطار رعدية", ar.event)
        assertEquals("اتخاذ التدابير اللازمة", ar.instruction)
        assertEquals("دولة الكويت", ar.areaDesc)
        assertEquals(t("2026-12-03T08:45:00+03:00"), ar.expires)
    }

    @Test fun readsTheAlertHubFeeds() {
        // (Qatar's and Bahrain's messages carry a "cap:" prefix on every element.)
        val qa = Cap.message(text("qa_en_alert.xml"), "qa-caa", arabic = false)
        assertEquals("urn:oid:2.49.0.1.634.0.2026.12.9.4.51.7", qa.identifier)
        assertEquals("strong wind", qa.warning!!.event)
        assertEquals("North-westerly winds to be fresh to strong", qa.warning!!.headline)
        assertEquals("Qatar", qa.warning!!.areaDesc)
        assertEquals(t("2026-12-12T07:50:08+03:00"), qa.warning!!.expires)
        assertEquals(1, qa.areas.size)
        val bh = Cap.message(text("bh_ar_alert.xml"), "bh-meteo", arabic = true).warning!!
        assertEquals("رياح قوية السرعة وأمواج عالية", bh.headline)
        assertEquals("مملكة البحرين والمناطق المحيطة بها", bh.areaDesc)
        assertEquals(6, Cap.rss(text("bh_ar_rss.xml")).items.size)
        val om = Cap.rss(text("om_en_rss.xml"))
        assertTrue(om.items.isEmpty())
        assertEquals(t("2023-10-26T06:45:31Z"), om.built)
    }

    @Test fun matchesAreasByShape() {
        val ncm = Cap.message(text("ncm_en_alert.xml"), "sa-ncm", false)
        val w = ncm.warning!!
        assertTrue(Areas.covers(ncm.areas, w.areaDesc, riyadh))
        assertTrue(Areas.covers(ncm.areas, w.areaDesc, place(24.7340, 46.5750, "SA")))   // Diriyah, the first polygon
        assertFalse(Areas.covers(ncm.areas, w.areaDesc, jeddah))
        assertFalse(Areas.covers(ncm.areas, w.areaDesc, place(24.155, 47.334, "SA", "Al Kharj")))
        val kw = Cap.message(text("kw_cap.xml"), "kw-met", false)
        assertTrue(Areas.covers(kw.areas, kw.warning!!.areaDesc, place(29.3759, 47.9774, "KW")))
        val qa = Cap.message(text("qa_en_alert.xml"), "qa-caa", false)
        assertTrue(Areas.covers(qa.areas, "Qatar", place(25.2854, 51.5310, "QA")))
        assertFalse(Areas.covers(qa.areas, "Qatar", place(25.2048, 55.2708, "AE", "Dubai")))
        val bh = Cap.message(text("bh_ar_alert.xml"), "bh-meteo", true)
        assertTrue(Areas.covers(bh.areas, bh.warning!!.areaDesc, place(26.2285, 50.5860, "BH")))
    }

    @Test fun anEdgeAndACircle() {
        // A square of about 11 km a side; the place's point is a town's, so within 1 km of the edge counts.
        val sq = WarningArea(doubleArrayOf(25.0, 25.0, 25.1, 25.1), doubleArrayOf(55.0, 55.1, 55.1, 55.0))
        assertTrue(Areas.covers(sq, 25.05, 55.05, 1.0))
        assertTrue(Areas.covers(sq, 25.05, 55.1045, 1.0))    // ~0.45 km east of the edge
        assertFalse(Areas.covers(sq, 25.05, 55.13, 1.0))     // ~3 km east
        val circle = Cap.circle("25.0,55.0 10")!!
        assertTrue(Areas.covers(circle, 25.05, 55.05, 1.0))  // ~7.4 km from the centre
        assertFalse(Areas.covers(circle, 25.2, 55.0, 1.0))   // ~22 km
        assertNull(Cap.polygon("25.0,55.0 25.1,55.1"))       // two points are no shape
    }

    @Test fun withoutAShapeTheWordsMustNameThePlace() {
        val kuwait = place(29.3759, 47.9774, "KW", "Kuwait City", "مدينة الكويت", "Kuwait", "الكويت")
        assertTrue(Areas.covers(emptyList(), "STATE OF KUWAIT", kuwait))
        assertTrue(Areas.covers(emptyList(), "دولة الكويت", kuwait))
        assertFalse(Areas.covers(emptyList(), "Asir", riyadh))
        // (Arabic letter forms are folded: "منطقة الرياض" names "الرياض"; "إ" and "ا" are one.)
        assertTrue(Areas.covers(emptyList(), "منطقة الرياض - الدرعية", riyadh))
        assertTrue(Areas.covers(emptyList(), "الامارات", place(25.2, 55.3, "AE", "الإمارات")))
        // (A name of two letters names nothing.)
        assertFalse(Areas.covers(emptyList(), "Abha", place(18.2, 42.5, "SA", "Ab")))
    }

    @Test fun inForceDropsExpiredCancelledAndReplaced() {
        val ncm = Cap.message(text("ncm_en_alert.xml"), "sa-ncm", false)
        val during = t("2026-12-09T10:00:00+03:00")
        val after = t("2026-12-09T18:00:00+03:00")
        assertEquals(1, Cap.inForce(listOf(ncm), during).size)
        assertEquals(0, Cap.inForce(listOf(ncm), after).size)   // (expired at 18:00 exactly)
        val cancel = Cap.message(text("ncm_en_alert.xml").replace("<msgType>Alert</msgType>", "<msgType>Cancel</msgType>")
            .replace("<identifier>641652ff-1afd-4a58-92a6-763f6cbdf5da</identifier>", "<identifier>c1</identifier><references>cr@ncm.gov.sa,641652ff-1afd-4a58-92a6-763f6cbdf5da,2026-12-09T06:42:23+03:00</references>"),
            "sa-ncm", false)
        assertEquals(listOf("641652ff-1afd-4a58-92a6-763f6cbdf5da"), cancel.references)
        assertTrue(Cap.inForce(listOf(ncm, cancel), during).isEmpty())
        val exercise = Cap.message(text("ncm_en_alert.xml").replace("<status>Actual</status>", "<status>Exercise</status>"), "sa-ncm", false)
        assertTrue(Cap.inForce(listOf(exercise), during).isEmpty())
    }

    @Test fun nationalFeedReports() {
        val rss = Cap.rss(text("ncm_en_rss.xml"))
        val ncm = Cap.message(text("ncm_en_alert.xml"), "sa-ncm", false)
        val during = t("2026-12-09T10:00:00+03:00")
        val src = OfficialWarnings.sourceFor("SA")!!
        // Riyadh: the raised dust warning covers it.
        val atRiyadh = OfficialWarnings.capReport("sa-ncm", rss, listOf(ncm), 0, riyadh, during)
        assertEquals(1, atRiyadh.warnings.size); assertEquals(0, atRiyadh.elsewhere)
        assertEquals(WarningsStatus.IN_FORCE, OfficialWarnings.status(src, atRiyadh, riyadh, during))
        // Jeddah: none here, one elsewhere in the country; the feed answered, so "none in force".
        val atJeddah = OfficialWarnings.capReport("sa-ncm", rss, listOf(ncm), 0, jeddah, during)
        assertTrue(atJeddah.warnings.isEmpty()); assertEquals(1, atJeddah.elsewhere)
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(src, atJeddah, jeddah, during))
        // A message that could not be fetched: never "none in force".
        val partial = OfficialWarnings.capReport("sa-ncm", rss, listOf(ncm), 1, jeddah, during)
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, partial, jeddah, during))
        // ...but what was read and covers the place is still shown.
        assertEquals(WarningsStatus.IN_FORCE, OfficialWarnings.status(src, OfficialWarnings.capReport("sa-ncm", rss, listOf(ncm), 1, riyadh, during), riyadh, during))

        // Kuwait on 9 December: its last warning ended on the 3rd, and its feed was updated on the 2nd: none in force.
        val kwNow = t("2026-12-09T12:00:00+03:00")
        val kuwait = place(29.3759, 47.9774, "KW", "Kuwait City")
        val kw = OfficialWarnings.capReport("kw-met", Cap.rss(text("kw_rss.xml")), listOf(Cap.message(text("kw_cap.xml"), "kw-met", false)), 0, kuwait, kwNow)
        assertFalse(kw.stale)
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(OfficialWarnings.sourceFor("KW"), kw, kuwait, kwNow))

        // Oman: the feed answers, but was last updated in October 2023: no data, never "no warnings".
        val muscat = place(23.588, 58.3829, "OM", "Muscat")
        val om = OfficialWarnings.capReport("om-met", Cap.rss(text("om_en_rss.xml")), emptyList(), 0, muscat, kwNow)
        assertTrue(om.stale)
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(OfficialWarnings.sourceFor("OM"), om, muscat, kwNow))
    }

    @Test fun noneInForceOnlyAfterARecentAnswer() {
        val src = OfficialWarnings.sourceFor("SA")!!
        val now = 2_000_000_000L
        fun answered(ago: Long, warnings: List<OfficialWarning> = emptyList()) = WarningsReport("sa-ncm", riyadh.key, now - ago, warnings)
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, null, riyadh, now))
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, WarningsReport("sa-ncm", riyadh.key, 0, emptyList(), failedAt = now), riyadh, now))
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(src, answered(10 * 60), riyadh, now))
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(src, answered(60 * 60), riyadh, now))
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, answered(61 * 60), riyadh, now))
        // (Another place's or another language's answer says nothing here.)
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, answered(60), jeddah, now))
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, WarningsReport("kw-met", riyadh.key, now, emptyList()), riyadh, now))
        // A warning kept from an older answer is still shown while it lasts; once over, no data rather than "none".
        val w = warning("a", until = now + 3600)
        assertEquals(WarningsStatus.IN_FORCE, OfficialWarnings.status(src, answered(3 * 3600, listOf(w)), riyadh, now))
        val over = warning("b", until = now - 1)
        assertEquals(WarningsStatus.NO_DATA, OfficialWarnings.status(src, answered(3 * 3600, listOf(over)), riyadh, now))
        assertEquals(WarningsStatus.NONE_IN_FORCE, OfficialWarnings.status(src, answered(60, listOf(over)), riyadh, now))
        // The UAE: a link; a country with no feed: nothing.
        assertEquals(WarningsStatus.LINK_ONLY, OfficialWarnings.status(OfficialWarnings.sourceFor("AE"), null, null, now))
        assertEquals(WarningsStatus.NO_SOURCE, OfficialWarnings.status(OfficialWarnings.sourceFor("FR"), null, null, now))
        assertNull(OfficialWarnings.sourceFor(null))
        assertEquals("us-nws", OfficialWarnings.sourceFor("pr")!!.id)
        // (Israel has no source here; nothing is shown for it either way.)
        assertNull(OfficialWarnings.sourceFor("IL"))
    }

    @Test fun newOnesAreToldOnceAndMostSevereFirst() {
        val now = 2_000_000_000L
        val minor = warning("m", until = now + 3600, severity = WarningSeverity.MINOR)
        val severe = warning("s", until = now + 3600, severity = WarningSeverity.SEVERE)
        val over = warning("o", until = now - 60)
        val r = WarningsReport("sa-ncm", riyadh.key, now, listOf(minor, over, severe))
        assertEquals(listOf("s", "m"), OfficialWarnings.shown(r, now).map { it.id })
        assertEquals(listOf("s", "m"), OfficialWarnings.newOnes(r, emptySet(), now).map { it.id })
        assertEquals(listOf("m"), OfficialWarnings.newOnes(r, setOf("s"), now).map { it.id })
        assertTrue(OfficialWarnings.newOnes(r, setOf("s", "m"), now).isEmpty())
        assertTrue(OfficialWarnings.newOnes(null, emptySet(), now).isEmpty())
        assertNotNull(OfficialWarnings.source("ae-ncm"))
    }

    /**
     * (Bug hunt, 9 Dec 2026) Five moderate-or-worse warnings at once: the three most severe are told now and only they
     * are recorded as told, so the other two are told at the next check (they were recorded as told and never shown);
     * minor ones are never notified.
     */
    @Test fun atMostThreeAtOnceTheRestNextTime() {
        val now = 2_000_000_000L
        val ws = listOf(
            warning("a", now + 6 * 3600), warning("b", now + 6 * 3600, WarningSeverity.EXTREME), warning("c", now + 6 * 3600),
            warning("d", now + 6 * 3600, WarningSeverity.SEVERE), warning("e", now + 6 * 3600), warning("f", now + 6 * 3600, WarningSeverity.MINOR))
        val r = WarningsReport("sa-ncm", riyadh.key, now, ws)
        val told = mutableMapOf<String, Long>()
        val first = OfficialWarnings.toTell(OfficialWarnings.newOnes(r, told.keys, now))
        assertEquals(3, first.size)
        assertEquals(listOf(WarningSeverity.EXTREME, WarningSeverity.SEVERE, WarningSeverity.MODERATE), first.map { it.severity })
        val inForce = OfficialWarnings.shown(r, now).map { it.id }.toSet()
        OfficialWarnings.remember(told, first, inForce, now)
        val second = OfficialWarnings.toTell(OfficialWarnings.newOnes(r, told.keys, now + 3600))
        assertEquals(2, second.size)
        assertTrue(second.none { it.id in first.map { f -> f.id } })
        OfficialWarnings.remember(told, second, inForce, now + 3600)
        assertTrue(OfficialWarnings.toTell(OfficialWarnings.newOnes(r, told.keys, now + 7200)).isEmpty())
    }

    /** (Bug hunt, 9 Dec 2026) A warning in force for nine days is told once; its id is forgotten a week after it ends. */
    @Test fun aLongWarningIsToldOnce() {
        val start = 2_000_000_000L; val day = 86_400L
        val w = warning("long", start + 9 * day)
        val told = mutableMapOf<String, Long>()
        for (d in 0..9) {
            val now = start + d * day
            val r = WarningsReport("sa-ncm", riyadh.key, now, listOf(w))
            val fresh = OfficialWarnings.toTell(OfficialWarnings.newOnes(r, told.keys, now))
            assertEquals("day $d", if (d == 0) 1 else 0, fresh.size)
            OfficialWarnings.remember(told, fresh, OfficialWarnings.shown(r, now).map { it.id }.toSet(), now)
        }
        OfficialWarnings.remember(told, emptyList(), emptySet(), start + 17 * day)
        assertTrue(told.isEmpty())
    }

    private fun warning(id: String, until: Long, severity: WarningSeverity = WarningSeverity.MODERATE) = OfficialWarning(
        id, "sa-ncm", "Raised dust", null, null, null, severity, "Riyadh", until - 7200, null, until, null, null, "en", null)
}
