package com.noor.app.weather

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** (0.36, official warnings) What the phone keeps between launches reads back exactly as it was written. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class WarningsKeptTest {
    @Test fun aReportReadsBackAsWritten() {
        val ncm = Cap.message(javaClass.getResource("/weather/warnings/ncm_ar_alert.xml")!!.readText(), "sa-ncm", arabic = true).warning!!
        val bare = OfficialWarning("x", "us-nws", "Wind Advisory", null, null, null, WarningSeverity.UNKNOWN, "", 5L, null, null, null, null, null, null)
        val r = WarningsReport("sa-ncm", "SA|ar|24.714,46.675", 1_796_800_000L, listOf(ncm, bare), elsewhere = 3, stale = false, incomplete = true, failedAt = 1_796_800_100L)
        val back = OfficialWarnings.readReport(JSONObject(JSONObject().put("report", OfficialWarnings.writeReport(r)).toString()))!!
        assertEquals(r.sourceId, back.sourceId); assertEquals(r.key, back.key); assertEquals(r.checkedAt, back.checkedAt)
        assertEquals(3, back.elsewhere); assertEquals(true, back.incomplete); assertEquals(false, back.stale); assertEquals(r.failedAt, back.failedAt)
        assertEquals(listOf(ncm, bare), back.warnings)
        assertNull(back.warnings[1].onset)
        assertNull(OfficialWarnings.readReport(JSONObject()))
    }
}
