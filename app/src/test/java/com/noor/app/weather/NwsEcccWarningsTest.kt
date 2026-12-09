package com.noor.app.weather

import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.OffsetDateTime

/**
 * (0.36, official warnings) The US National Weather Service's and Environment and Climate Change Canada's answers as
 * they came on 9 December 2026 (Alaska's active alerts; Canada's alerts in a box around Antigonish, Nova Scotia; the
 * NWS's empty answer for New York). Robolectric: Android's org.json is only a stand-in in plain unit tests.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class NwsEcccWarningsTest {
    private fun text(name: String) = javaClass.getResource("/weather/warnings/$name")!!.readText()
    private fun t(s: String) = OffsetDateTime.parse(s).toEpochSecond()

    @Test fun readsBothServices() {
        // The NWS: eight alerts, none with a shape of its own (zone-based); the event's end is kept apart from the message's.
        val nws = Feeds.nws(text("nws_ak.json"), "us-nws")
        assertEquals(8, nws.size)
        val (w, areas) = nws.first()
        assertEquals("urn:oid:2.49.0.1.840.0.6c0d714390a13ffcf180e748bb80ca813d0f4dc5.001.1", w.id)
        assertEquals("Wind Advisory", w.event)
        assertEquals("Wind Advisory issued December 9 at 2:51AM AKST until December 12 at 3:00AM AKST by NWS Fairbanks AK", w.headline)
        assertTrue(w.description!!.startsWith("* WHAT...South winds 20 to 30 mph with gusts up to 65 mph expected."))
        assertTrue(w.instruction!!.startsWith("Winds this strong can make driving difficult"))
        assertEquals(WarningSeverity.MODERATE, w.severity)
        assertEquals("Eastern Alaska Range North of Trims Camp", w.areaDesc)
        assertEquals(t("2026-12-11T03:00:00-09:00"), w.onset)
        assertEquals(t("2026-12-09T16:00:00-09:00"), w.expires)
        assertEquals(t("2026-12-12T03:00:00-09:00"), w.ends)
        assertEquals(w.ends, w.until)
        assertEquals("NWS Fairbanks AK", w.sender)
        assertTrue(areas.isEmpty())
        // (A statement with no end of its own runs to its message's expiry.)
        val sps = nws.last().first
        assertNull(sps.ends); assertEquals(sps.expires, sps.until)
        // The service matched them to the point it was asked for: kept, shapes or not.
        val fairbanks = WarningPlace(GeoPoint(64.84, -147.72), "US", listOf("Fairbanks"), false)
        assertEquals(8, OfficialWarnings.matchedHere(nws, fairbanks).size)
        // The empty answer is an answer (none in force), not a failure.
        assertTrue(Feeds.nws(text("nws_point_empty.json"), "us-nws").isEmpty())

        // Canada: one statement over Antigonish County, its polygon checked on the phone.
        val eccc = Feeds.eccc(text("eccc_bbox.json"), "ca-eccc", t("2026-12-09T12:00:00Z"))
        assertEquals(1, eccc.size)
        val (c, shapes) = eccc.first()
        assertEquals("eccc:504023851739007486202612080506", c.id)
        assertEquals("Special weather statement", c.event)
        assertEquals(WarningSeverity.MINOR, c.severity)
        assertEquals("Antigonish County", c.areaDesc)
        assertTrue(c.description!!.startsWith("A wintery mix to potentially affect Nova Scotia on Friday."))
        assertEquals(t("2026-12-12T06:00:00Z"), c.until)
        assertEquals(1, shapes.size)
        val antigonish = WarningPlace(GeoPoint(45.6236, -61.9937), "CA", listOf("Antigonish"), false)
        val halifax = WarningPlace(GeoPoint(44.6488, -63.5752), "CA", listOf("Halifax"), false)
        assertEquals(1, OfficialWarnings.matchedHere(eccc, antigonish).size)
        assertEquals(0, OfficialWarnings.matchedHere(eccc, halifax).size)
        // Past its message's expiry, Canada's alert is dropped (Canada re-issues before then while it lasts).
        assertTrue(Feeds.eccc(text("eccc_bbox.json"), "ca-eccc", t("2026-12-10T01:00:00Z")).isEmpty())
    }
}
